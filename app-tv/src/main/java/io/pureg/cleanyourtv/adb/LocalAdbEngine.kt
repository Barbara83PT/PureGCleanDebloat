package io.pureg.cleanyourtv.adb

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import io.pureg.adb.AdbConnection
import io.pureg.adb.AdbHostPolicy
import io.pureg.adb.AdbKeyVault
import io.pureg.adb.AdbMdnsDiscoverer
import io.pureg.adb.AdbSessionManager
import io.pureg.adb.AdbTarget
import io.pureg.adb.PairingResult
import io.pureg.cleanyourtv.cleanyourtv.CleanYourTvParser
import io.pureg.cleanyourtv.cleanyourtv.ProtectedServicesPolicy
import io.pureg.cleanyourtv.system.LauncherCompanionLocator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

typealias AdbConnectionStatus = io.pureg.adb.AdbConnectionStatus

data class VerifiedPackageStates(
    val allPackages: Set<String>,
    val disabledPackages: Set<String>,
    val enabledPackages: Set<String>,
)

/**
 * Motor ADB local da versão TV (`:app`), assente em [AdbSessionManager] do módulo `:core-adb`
 * com política estrita [AdbHostPolicy.LocalOnly]:
 * 1. Ligação primária `127.0.0.1:5555`
 * 2. Fallback Android 11+ via mDNS (`_adb-tls-connect._tcp` / `_adb-tls-pairing._tcp`)
 * 3. Reutilização de socket durante operações em lote com libertação automática após inatividade
 * 4. Execução estrita pela lista branca [AdbCommandWhitelist] e [ProtectedServicesPolicy]
 * 5. Validação real obrigatória após comandos de alteração de estado (`pm list packages -d / -e`)
 */
class LocalAdbEngine(context: Context) {
    private val appContext = context.applicationContext
    private val sessionManager = AdbSessionManager(
        context = appContext,
        hostPolicy = AdbHostPolicy.LocalOnly,
        keyLabel = AdbKeyVault.DEFAULT_TV_KEY_LABEL,
        idleSocketTimeoutMs = IDLE_SOCKET_TIMEOUT_MS,
    )

    val status: StateFlow<AdbConnectionStatus> = sessionManager.status
    val activeEndpoint: StateFlow<String?> = sessionManager.activeEndpoint

    fun keyFingerprint(): String = sessionManager.keyFingerprint()

    suspend fun loadOrCreateKeyFingerprint(): String = sessionManager.loadOrCreateKeyFingerprint()

    suspend fun discoverWirelessPorts(): AdbMdnsDiscoverer.DiscoveredWirelessPorts {
        return sessionManager.discoverWirelessPorts()
    }

    suspend fun pairWireless(port: Int, pairingCode: String, host: String? = null): Boolean {
        return withContext(Dispatchers.IO) {
            val hostsToTry = listOfNotNull(host, AdbMdnsDiscoverer.LOCALHOST).distinct()
            hostsToTry.any { candidateHost ->
                sessionManager.pairWireless(
                    host = candidateHost,
                    port = port,
                    pairingCode = pairingCode,
                ) is PairingResult.Success
            }
        }
    }

    suspend fun connectAndAutoGrant(
        preferredTlsPort: Int? = null,
        approvalWaitTimeoutMs: Int = DEFAULT_APPROVAL_WAIT_TIMEOUT_MS,
    ): AdbConnectionStatus {
        val candidates = buildLocalCandidates(preferredTlsPort)
        return sessionManager.connectCandidates(
            candidates = candidates,
            approvalWaitTimeoutMs = approvalWaitTimeoutMs,
            fallbackMdnsDiscovery = true,
            onConnected = { conn -> grantEssentialLauncherPermissions(conn) },
        )
    }

    /**
     * Fecha e liberta imediatamente o socket ADB ativo para poupar memória em boxes <= 2 GB RAM.
     */
    suspend fun releaseConnection() {
        sessionManager.releaseConnection()
    }

    fun close() {
        sessionManager.close()
    }

    suspend fun executeWhitelisted(command: AdbCommandWhitelist.AllowedAdbCommand): Result<String> {
        return withContext(Dispatchers.IO) {
            val shellCmd = buildWhitelistedShellCommand(command).getOrElse { err ->
                return@withContext Result.failure(err)
            }
            sessionManager.executeShell(
                shellCommand = shellCmd,
                reconnectCandidates = buildLocalCandidates(preferredTlsPort = null),
                fallbackMdnsDiscovery = true,
                approvalWaitTimeoutMs = DEFAULT_APPROVAL_WAIT_TIMEOUT_MS,
                onConnected = { conn -> grantEssentialLauncherPermissions(conn) },
                allowReconnect = true,
            )
        }
    }

    suspend fun executeReadOnlyWhitelisted(command: AdbCommandWhitelist.AllowedAdbCommand): Result<String> {
        return withContext(Dispatchers.IO) {
            if (status.value != AdbConnectionStatus.CONNECTED) {
                return@withContext Result.failure(
                    IllegalStateException("Ligação ADB indisponível em modo passivo."),
                )
            }
            val shellCmd = buildWhitelistedShellCommand(command).getOrElse { err ->
                return@withContext Result.failure(err)
            }
            sessionManager.executeShell(
                shellCommand = shellCmd,
                reconnectCandidates = null,
                fallbackMdnsDiscovery = false,
                approvalWaitTimeoutMs = READ_ONLY_APPROVAL_WAIT_TIMEOUT_MS,
                onConnected = null,
                allowReconnect = false,
            )
        }
    }

    private fun buildWhitelistedShellCommand(command: AdbCommandWhitelist.AllowedAdbCommand): Result<String> {
        return runCatching {
            val activeKeyboards = ProtectedServicesPolicy.resolveActiveKeyboardPackages(appContext)
            val isTargetSystem = resolveIsTargetSystemPackage(
                command = command,
                isSystemPackageLookup = ::isSystemPackage,
            )
            AdbCommandWhitelist.validateAndBuildShellCommand(
                command = command,
                allowedSelfPackage = appContext.packageName,
                allowedCompanionPackages = trustedLauncherPackageSet(),
                extraProtectedPackages = activeKeyboards,
                isTargetSystemPackage = isTargetSystem,
            )
        }
    }

    /**
     * Consulta o estado real dos pacotes instalados, desativados e ativos via `pm list packages`
     * para garantir leitura real (nunca baseada apenas no código de retorno do comando).
     */
    suspend fun queryVerifiedPackageStates(): Result<VerifiedPackageStates> {
        return withContext(Dispatchers.IO) {
            runCatching {
                val allOut = executePmListWithUser0Fallback(filterFlag = null)
                val disabledOut = executePmListWithUser0Fallback(filterFlag = "-d")
                val enabledOut = executePmListWithUser0Fallback(filterFlag = "-e")

                val allSet = CleanYourTvParser.parsePmListPackagesOutput(allOut)
                val disabledSet = CleanYourTvParser.parsePmListPackagesOutput(disabledOut)
                val enabledSet = CleanYourTvParser.parsePmListPackagesOutput(enabledOut)

                VerifiedPackageStates(
                    allPackages = allSet + disabledSet + enabledSet,
                    disabledPackages = disabledSet,
                    enabledPackages = enabledSet,
                )
            }
        }
    }

    /**
     * Valida obrigatoriamente o estado real de um pacote específico após `pm disable-user` ou `pm enable`.
     */
    suspend fun verifyPackageDisabledState(packageName: String, expectedDisabled: Boolean): Boolean {
        return withContext(Dispatchers.IO) {
            val disabledOut = runCatching { executePmListWithUser0Fallback("-d") }.getOrNull() ?: return@withContext false
            val enabledOut = runCatching { executePmListWithUser0Fallback("-e") }.getOrNull() ?: return@withContext false

            val disabledSet = CleanYourTvParser.parsePmListPackagesOutput(disabledOut)
            val enabledSet = CleanYourTvParser.parsePmListPackagesOutput(enabledOut)

            if (expectedDisabled) {
                packageName in disabledSet && packageName !in enabledSet
            } else {
                packageName in enabledSet && packageName !in disabledSet
            }
        }
    }

    private fun buildLocalCandidates(preferredTlsPort: Int?): List<AdbTarget> {
        return buildList {
            add(AdbTarget(AdbMdnsDiscoverer.LOCALHOST, AdbMdnsDiscoverer.DEFAULT_ADB_PORT))
            preferredTlsPort?.takeIf { it > 0 && it != AdbMdnsDiscoverer.DEFAULT_ADB_PORT }?.let {
                add(AdbTarget(AdbMdnsDiscoverer.LOCALHOST, it))
            }
            sessionManager.activeTarget.value?.let(::add)
        }.distinct()
    }

    private suspend fun executePmListWithUser0Fallback(filterFlag: String?): String {
        val user0Res = executeWhitelisted(
            AdbCommandWhitelist.AllowedAdbCommand.ListPackages(filterFlag = filterFlag, userZero = true),
        )
        val user0Out = user0Res.getOrNull()
        if (user0Out != null && !hasPmError(user0Out) && (filterFlag != null || user0Out.contains("package:"))) {
            return user0Out
        }
        return executeWhitelisted(
            AdbCommandWhitelist.AllowedAdbCommand.ListPackages(filterFlag = filterFlag, userZero = false),
        ).getOrThrow()
    }

    private fun hasPmError(output: String): Boolean {
        val lower = output.lowercase()
        return "exception" in lower || "error:" in lower || "unknown option" in lower || "failure" in lower
    }

    private fun trustedLauncherPackageSet(): Set<String> {
        val verified = LauncherCompanionLocator.findVerifiedLauncherPackage(appContext)
        return if (verified != null) setOf(verified) else emptySet()
    }

    private fun grantEssentialLauncherPermissions(conn: AdbConnection) {
        val grantWriteSecure = AdbCommandWhitelist.validateAndBuildShellCommand(
            command = AdbCommandWhitelist.AllowedAdbCommand.GrantWriteSecureSettings(
                appContext.packageName,
            ),
            allowedSelfPackage = appContext.packageName,
        )
        runCatching { conn.executeShell(grantWriteSecure) }

        val verifiedLauncherPkg = LauncherCompanionLocator.findVerifiedLauncherPackage(appContext)
        if (verifiedLauncherPkg != null) {
            val hasLauncherTvPerm = appContext.packageManager.checkPermission(
                READ_TV_LISTINGS_PERMISSION,
                verifiedLauncherPkg,
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasLauncherTvPerm) {
                val grantLauncherTvCmd = AdbCommandWhitelist.validateAndBuildShellCommand(
                    command = AdbCommandWhitelist.AllowedAdbCommand.GrantReadTvListings(
                        verifiedLauncherPkg,
                    ),
                    allowedSelfPackage = appContext.packageName,
                    allowedCompanionPackages = setOf(verifiedLauncherPkg),
                )
                runCatching { conn.executeShell(grantLauncherTvCmd) }
            }
        }
    }

    private fun isSystemPackage(packageName: String): Boolean {
        return runCatching {
            val pm = appContext.packageManager
            val flags = PackageManager.MATCH_DISABLED_COMPONENTS or PackageManager.MATCH_UNINSTALLED_PACKAGES
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, flags)
            }
            (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
                (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        }.getOrDefault(true) // Fail-closed se não for possível determinar
    }

    internal companion object {
        private const val DEFAULT_APPROVAL_WAIT_TIMEOUT_MS = 15_000
        internal const val READ_ONLY_APPROVAL_WAIT_TIMEOUT_MS = 0
        private const val IDLE_SOCKET_TIMEOUT_MS = 25_000L
        private const val READ_TV_LISTINGS_PERMISSION = "android.permission.READ_TV_LISTINGS"

        internal fun resolveIsTargetSystemPackage(
            command: AdbCommandWhitelist.AllowedAdbCommand,
            isSystemPackageLookup: (String) -> Boolean,
        ): Boolean = when (command) {
            is AdbCommandWhitelist.AllowedAdbCommand.DisablePackageForUser0 ->
                isSystemPackageLookup(command.packageName)
            is AdbCommandWhitelist.AllowedAdbCommand.SetAppOpMode ->
                if (command.packageName in AdbCommandWhitelist.AUTHORIZED_PUREG_LAUNCHER_PACKAGES) {
                    false
                } else {
                    isSystemPackageLookup(command.packageName)
                }
            else -> true
        }
    }
}
