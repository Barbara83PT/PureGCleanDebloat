package io.pureg.cleanyourtv.adb

import io.pureg.adb.AdbInputTextEncoder
import io.pureg.adb.AdbPackageNameValidator
import io.pureg.adb.AdbPathValidator
import io.pureg.cleanyourtv.cleanyourtv.ProtectedServicesPolicy

/**
 * Lista branca estrita de comandos ADB permitidos pelo motor partilhado PureG.
 * Bloqueia `pm uninstall` destrutivo, qualquer tentativa de injeção de comandos shell
 * e qualquer tentativa de desativação de pacotes protegidos por [ProtectedServicesPolicy].
 */
object AdbCommandWhitelist {

    private const val WRITE_SECURE_SETTINGS_PERMISSION =
        "android.permission.WRITE_SECURE_SETTINGS"
    private const val READ_TV_LISTINGS_PERMISSION =
        "android.permission.READ_TV_LISTINGS"

    private const val CMD_RESOLVE_DEFAULT_HOME =
        "cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME"
    private const val CMD_QUERY_HOME_ACTIVITIES =
        "cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME"

    enum class AllowedDeviceProp(val propName: String) {
        MANUFACTURER("ro.product.manufacturer"),
        BRAND("ro.product.brand"),
        MODEL("ro.product.model"),
        DEVICE("ro.product.device"),
        ANDROID_RELEASE("ro.build.version.release"),
        SDK_INT("ro.build.version.sdk"),
        ADB_TLS_PORT("service.adb.tls.port"),
    }

    enum class AllowedSecureSetting(val settingKey: String) {
        DEFAULT_INPUT_METHOD("default_input_method"),
        ENABLED_INPUT_METHODS("enabled_input_methods"),
        ENABLED_ACCESSIBILITY_SERVICES("enabled_accessibility_services"),
        ACCESSIBILITY_ENABLED("accessibility_enabled"),
    }

    enum class AllowedGlobalSetting(val settingKey: String) {
        PRIVATE_DNS_MODE("private_dns_mode"),
        PRIVATE_DNS_SPECIFIER("private_dns_specifier"),
        WINDOW_ANIMATION_SCALE("window_animation_scale"),
        TRANSITION_ANIMATION_SCALE("transition_animation_scale"),
        ANIMATOR_DURATION_SCALE("animator_duration_scale"),
        WIFI_ON("wifi_on"),
    }

    private val ALLOWED_ANIMATION_SETTINGS = setOf(
        AllowedGlobalSetting.WINDOW_ANIMATION_SCALE,
        AllowedGlobalSetting.TRANSITION_ANIMATION_SCALE,
        AllowedGlobalSetting.ANIMATOR_DURATION_SCALE,
    )
    private val ALLOWED_ANIMATION_SCALES = setOf("0", "0.5", "1")
    private val ALLOWED_PRIVATE_DNS_MODES = setOf("off", "opportunistic", "hostname")
    private val STRICT_FQDN_REGEX = Regex(
        "^[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?(\\.[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?)+$",
    )
    private val STAGED_APK_FILENAME_REGEX = Regex("^pureg_install_[a-zA-Z0-9_-]{1,40}\\.apk$")
    private const val MAX_MULTI_APK_COUNT = 10

    const val MIN_DISPLAY_SIZE_PX = 120
    const val MAX_DISPLAY_SIZE_PX = 7680
    const val MIN_DISPLAY_DENSITY_DPI = 120
    const val MAX_DISPLAY_DENSITY_DPI = 1000
    private const val MAX_ACCESSIBILITY_SERVICES = 32

    /** Pacotes oficiais da PureG Launcher autorizados a desbloquear ACCESS_RESTRICTED_SETTINGS. */
    val AUTHORIZED_PUREG_LAUNCHER_PACKAGES: Set<String> = setOf(
        ProtectedServicesPolicy.PUREG_BASE_PACKAGE,
        "${ProtectedServicesPolicy.PUREG_BASE_PACKAGE}.debug",
    )

    enum class AllowedPermission(val androidName: String) {
        WRITE_SECURE_SETTINGS(WRITE_SECURE_SETTINGS_PERMISSION),
        READ_TV_LISTINGS(READ_TV_LISTINGS_PERMISSION),
    }

    enum class AppOp(val opName: String) {
        SYSTEM_ALERT_WINDOW("SYSTEM_ALERT_WINDOW"),
        REQUEST_INSTALL_PACKAGES("REQUEST_INSTALL_PACKAGES"),
        ACCESS_RESTRICTED_SETTINGS("ACCESS_RESTRICTED_SETTINGS"),
    }

    enum class AppOpMode(val modeName: String) {
        ALLOW("allow"),
        DENY("deny"),
        DEFAULT("default"),
    }

    sealed interface AllowedAdbCommand {
        data class ListPackages(
            val filterFlag: String? = null,
            val userZero: Boolean = false,
        ) : AllowedAdbCommand

        data class DisablePackageForUser0(val packageName: String) : AllowedAdbCommand
        data class EnablePackage(val packageName: String) : AllowedAdbCommand
        data class GrantWriteSecureSettings(val puregPackageName: String) : AllowedAdbCommand
        data class GrantReadTvListings(val puregPackageName: String) : AllowedAdbCommand
        data class RevokeWriteSecureSettings(val puregPackageName: String) : AllowedAdbCommand
        data class RevokeReadTvListings(val puregPackageName: String) : AllowedAdbCommand
        data class SetHomeActivity(val componentName: String) : AllowedAdbCommand
        data class ContentQueryTv(val uri: String, val projection: String) : AllowedAdbCommand
        data class GetDeviceProp(val prop: AllowedDeviceProp) : AllowedAdbCommand
        data class GetSecureSetting(val setting: AllowedSecureSetting) : AllowedAdbCommand
        data object ResolveDefaultHome : AllowedAdbCommand
        data object QueryHomeActivities : AllowedAdbCommand
        data class CheckPackagePermission(
            val packageName: String,
            val permission: AllowedPermission,
        ) : AllowedAdbCommand

        data class SendText(val rawText: String) : AllowedAdbCommand
        data class SendKeyEvent(val keyEvent: AdbInputTextEncoder.AdbKeyEvent) : AllowedAdbCommand
        data class SendGamepadKeyEvent(
            val keyEvent: AdbInputTextEncoder.AdbKeyEvent,
        ) : AllowedAdbCommand

        data class SendTap(val x: Int, val y: Int) : AllowedAdbCommand
        data object ReadStorageStats : AllowedAdbCommand
        data object ReadMemoryInfo : AllowedAdbCommand
        data object ReadUptime : AllowedAdbCommand
        data object ReadRunningProcesses : AllowedAdbCommand
        data object ReadRunningProcessesLegacy : AllowedAdbCommand
        data class GetGlobalSetting(val setting: AllowedGlobalSetting) : AllowedAdbCommand
        data class SetAnimationScale(
            val setting: AllowedGlobalSetting,
            val scaleValue: String,
        ) : AllowedAdbCommand
        data class SetPrivateDnsMode(val mode: String) : AllowedAdbCommand
        data class SetPrivateDnsSpecifier(val hostname: String) : AllowedAdbCommand
        data object TrimAppCaches : AllowedAdbCommand
        data class LaunchApp(val packageName: String) : AllowedAdbCommand
        data class ForceStopApp(val packageName: String) : AllowedAdbCommand
        data class UninstallUserApp(val packageName: String) : AllowedAdbCommand
        data class ClearPackageData(val packageName: String) : AllowedAdbCommand
        data class HidePackage(val packageName: String) : AllowedAdbCommand
        data class UnhidePackage(val packageName: String) : AllowedAdbCommand
        data class SuspendPackage(val packageName: String) : AllowedAdbCommand
        data class UnsuspendPackage(val packageName: String) : AllowedAdbCommand
        data class InstallExistingPackage(val packageName: String) : AllowedAdbCommand
        data class SetAppOpMode(
            val packageName: String,
            val appOp: AppOp,
            val mode: AppOpMode,
        ) : AllowedAdbCommand

        data class GetAppOpMode(
            val packageName: String,
            val appOp: AppOp,
        ) : AllowedAdbCommand

        data object RebootDevice : AllowedAdbCommand
        data object PowerShutdown : AllowedAdbCommand
        data class SetWifiEnabled(val enabled: Boolean) : AllowedAdbCommand
        data object CaptureScreenshotPng : AllowedAdbCommand
        data class InstallStagedApk(val safeFileName: String) : AllowedAdbCommand
        data class RemoveStagedApk(val safeFileName: String) : AllowedAdbCommand
        data class InstallMultipleStagedApks(val safeFileNames: List<String>) : AllowedAdbCommand
        data class CreateDirectory(val path: String) : AllowedAdbCommand
        data class RenamePath(val fromPath: String, val toPath: String) : AllowedAdbCommand
        data class DeletePath(val path: String) : AllowedAdbCommand
        data class CaptureScreenshotToFile(val path: String) : AllowedAdbCommand
        data class RemoveTempPath(val path: String) : AllowedAdbCommand
        data class ReadStorageStatsForPath(val path: String) : AllowedAdbCommand
        data object ReadCpuStat : AllowedAdbCommand
        data object ReadNetworkDev : AllowedAdbCommand
        data object ReadThermalZone : AllowedAdbCommand
        data object ReadDisplayState : AllowedAdbCommand
        data object ReadAudioState : AllowedAdbCommand
        data object ReadHdmiState : AllowedAdbCommand
        data object ReadBluetoothState : AllowedAdbCommand
        data object ReadPowerState : AllowedAdbCommand
        data object ReadWindowFocus : AllowedAdbCommand
        data object ReadConnectivityState : AllowedAdbCommand
        data object ReadWifiState : AllowedAdbCommand
        data object ReadAccessibilityState : AllowedAdbCommand
        data object ReadDisplaySize : AllowedAdbCommand
        data object ReadDisplayDensity : AllowedAdbCommand
        data class SetDisplaySize(val widthPx: Int, val heightPx: Int) : AllowedAdbCommand
        data object ResetDisplaySize : AllowedAdbCommand
        data class SetDisplayDensity(val dpi: Int) : AllowedAdbCommand
        data object ResetDisplayDensity : AllowedAdbCommand
        data class SetAccessibilityEnabled(val enabled: Boolean) : AllowedAdbCommand
        data class SetAccessibilityServices(val services: List<String>) : AllowedAdbCommand
    }

    fun isValidPackageName(packageName: String): Boolean =
        AdbPackageNameValidator.isValidPackageName(packageName)

    fun isValidComponentName(componentName: String): Boolean =
        AdbPackageNameValidator.isValidComponentName(componentName)

    private fun requireSafeUserPackage(
        packageName: String,
        operation: String,
        allowedSelfPackage: String,
        authorizedTargetPackages: Set<String>,
        extraProtectedPackages: Set<String>,
    ) {
        require(isValidPackageName(packageName)) {
            "Pacote inválido para $operation."
        }
        require(packageName !in authorizedTargetPackages) {
            "Não é permitido $operation à PureG ou à aplicação companion."
        }
        if (ProtectedServicesPolicy.isProtected(
                packageName = packageName,
                selfPackageName = allowedSelfPackage,
                extraProtectedPackages = extraProtectedPackages + authorizedTargetPackages,
                isSystemPackage = false,
            )
        ) {
            throw SecurityException(
                "Pacote protegido permanentemente por ProtectedServicesPolicy: $packageName",
            )
        }
    }

    fun validateAndBuildShellCommand(
        command: AllowedAdbCommand,
        allowedSelfPackage: String,
        allowedCompanionPackages: Set<String> = emptySet(),
        extraProtectedPackages: Set<String> = emptySet(),
        isTargetSystemPackage: Boolean = true,
    ): String {
        require(isValidPackageName(allowedSelfPackage)) {
            "Nome de pacote próprio inválido."
        }
        val authorizedTargetPackages = buildSet {
            add(allowedSelfPackage)
            allowedCompanionPackages.filter(::isValidPackageName).forEach(::add)
        }

        return when (command) {
            is AllowedAdbCommand.ListPackages -> {
                val base = when (command.filterFlag) {
                    null -> "pm list packages"
                    "-d", "-e", "-s", "-3", "-a", "-u" -> "pm list packages ${command.filterFlag}"
                    else -> throw IllegalArgumentException("Filtro pm list packages não autorizado.")
                }
                if (command.userZero) "$base --user 0" else base
            }

            is AllowedAdbCommand.DisablePackageForUser0 -> {
                require(isValidPackageName(command.packageName)) {
                    "Pacote inválido para desativação."
                }
                require(command.packageName !in authorizedTargetPackages) {
                    "Não é permitido desativar a PureG Launcher ou a CleanYourTV."
                }
                if (ProtectedServicesPolicy.isProtected(
                        packageName = command.packageName,
                        selfPackageName = allowedSelfPackage,
                        extraProtectedPackages = extraProtectedPackages + authorizedTargetPackages,
                        isSystemPackage = isTargetSystemPackage,
                    )
                ) {
                    throw SecurityException(
                        "Pacote protegido permanentemente por ProtectedServicesPolicy: ${command.packageName}",
                    )
                }
                "pm disable-user --user 0 ${command.packageName}"
            }

            is AllowedAdbCommand.EnablePackage -> {
                require(isValidPackageName(command.packageName)) {
                    "Pacote inválido para reativação."
                }
                "pm enable --user 0 ${command.packageName}"
            }

            is AllowedAdbCommand.GrantWriteSecureSettings -> {
                require(command.puregPackageName in authorizedTargetPackages) {
                    "pm grant restrito exclusivamente aos pacotes PureG autorizados."
                }
                "pm grant ${command.puregPackageName} $WRITE_SECURE_SETTINGS_PERMISSION"
            }

            is AllowedAdbCommand.GrantReadTvListings -> {
                require(command.puregPackageName in authorizedTargetPackages) {
                    "pm grant restrito exclusivamente aos pacotes PureG autorizados."
                }
                "pm grant ${command.puregPackageName} $READ_TV_LISTINGS_PERMISSION"
            }

            is AllowedAdbCommand.RevokeWriteSecureSettings -> {
                require(command.puregPackageName in authorizedTargetPackages) {
                    "pm revoke restrito exclusivamente aos pacotes PureG autorizados."
                }
                "pm revoke ${command.puregPackageName} $WRITE_SECURE_SETTINGS_PERMISSION"
            }

            is AllowedAdbCommand.RevokeReadTvListings -> {
                require(command.puregPackageName in authorizedTargetPackages) {
                    "pm revoke restrito exclusivamente aos pacotes PureG autorizados."
                }
                "pm revoke ${command.puregPackageName} $READ_TV_LISTINGS_PERMISSION"
            }

            is AllowedAdbCommand.SetHomeActivity -> {
                require(isValidComponentName(command.componentName)) {
                    "Componente inválido para launcher inicial."
                }
                "cmd package set-home-activity ${command.componentName}"
            }

            is AllowedAdbCommand.ContentQueryTv -> {
                require(
                    command.uri == "content://android.media.tv/watch_next_program" ||
                        command.uri == "content://android.media.tv/preview_program" ||
                        command.uri == "content://android.media.tv/channel",
                ) {
                    "URI de ContentProvider não autorizada: ${command.uri}"
                }
                require(command.projection.matches(Regex("^[a-z0-9_]+(:[a-z0-9_]+)*$"))) {
                    "Projeção inválida para content query."
                }
                "content query --uri ${command.uri} --projection ${command.projection}"
            }

            is AllowedAdbCommand.GetDeviceProp -> "getprop ${command.prop.propName}"

            is AllowedAdbCommand.GetSecureSetting -> "settings get secure ${command.setting.settingKey}"

            AllowedAdbCommand.ResolveDefaultHome -> CMD_RESOLVE_DEFAULT_HOME

            AllowedAdbCommand.QueryHomeActivities -> CMD_QUERY_HOME_ACTIVITIES

            is AllowedAdbCommand.CheckPackagePermission -> {
                require(isValidPackageName(command.packageName)) {
                    "Pacote inválido para inspeção de permissões."
                }
                "dumpsys package ${command.packageName}"
            }

            is AllowedAdbCommand.SendText -> {
                AdbInputTextEncoder.encodeInputTextCommand(command.rawText).getOrThrow()
            }

            is AllowedAdbCommand.SendKeyEvent -> {
                AdbInputTextEncoder.encodeKeyEventCommand(command.keyEvent)
            }

            is AllowedAdbCommand.SendGamepadKeyEvent -> {
                AdbInputTextEncoder.encodeGamepadKeyEventCommand(command.keyEvent)
            }

            is AllowedAdbCommand.SendTap -> {
                AdbInputTextEncoder.encodeInputTapCommand(command.x, command.y).getOrThrow()
            }

            AllowedAdbCommand.ReadStorageStats -> "df -k /data"

            AllowedAdbCommand.ReadMemoryInfo -> "cat /proc/meminfo"

            AllowedAdbCommand.ReadUptime -> "cat /proc/uptime"

            AllowedAdbCommand.ReadRunningProcesses -> "ps -A -o PID,RSS,NAME"

            AllowedAdbCommand.ReadRunningProcessesLegacy -> "ps"

            is AllowedAdbCommand.GetGlobalSetting -> {
                "settings get global ${command.setting.settingKey}"
            }

            is AllowedAdbCommand.SetAnimationScale -> {
                require(command.setting in ALLOWED_ANIMATION_SETTINGS) {
                    "Definição global não autorizada para escala de animação."
                }
                require(command.scaleValue in ALLOWED_ANIMATION_SCALES) {
                    "Escala de animação inválida: ${command.scaleValue}"
                }
                "settings put global ${command.setting.settingKey} ${command.scaleValue}"
            }

            is AllowedAdbCommand.SetPrivateDnsMode -> {
                require(command.mode in ALLOWED_PRIVATE_DNS_MODES) {
                    "Modo de DNS Privado inválido: ${command.mode}"
                }
                "settings put global private_dns_mode ${command.mode}"
            }

            is AllowedAdbCommand.SetPrivateDnsSpecifier -> {
                val host = command.hostname.trim()
                require(host.length <= 253 && STRICT_FQDN_REGEX.matches(host)) {
                    "Hostname de DNS Privado inválido."
                }
                "settings put global private_dns_specifier $host"
            }

            AllowedAdbCommand.TrimAppCaches -> "pm trim-caches 999999999999"

            is AllowedAdbCommand.LaunchApp -> {
                require(isValidPackageName(command.packageName)) {
                    "Pacote inválido para abrir."
                }
                "monkey -p ${command.packageName} 1"
            }

            is AllowedAdbCommand.ForceStopApp -> {
                require(isValidPackageName(command.packageName)) {
                    "Pacote inválido para forçar paragem."
                }
                if (ProtectedServicesPolicy.isProtected(
                        packageName = command.packageName,
                        selfPackageName = allowedSelfPackage,
                        extraProtectedPackages = extraProtectedPackages + authorizedTargetPackages,
                        isSystemPackage = isTargetSystemPackage,
                    )
                ) {
                    throw SecurityException(
                        "Pacote protegido permanentemente por ProtectedServicesPolicy: ${command.packageName}",
                    )
                }
                "am force-stop ${command.packageName}"
            }

            is AllowedAdbCommand.UninstallUserApp -> {
                require(isValidPackageName(command.packageName)) {
                    "Pacote inválido para desinstalação."
                }
                require(!isTargetSystemPackage) {
                    "Desinstalação permitida exclusivamente para aplicações instaladas pelo utilizador."
                }
                require(command.packageName !in authorizedTargetPackages) {
                    "Não é permitido desinstalar a PureG Launcher ou aplicações PureG."
                }
                if (ProtectedServicesPolicy.isProtected(
                        packageName = command.packageName,
                        selfPackageName = allowedSelfPackage,
                        extraProtectedPackages = extraProtectedPackages + authorizedTargetPackages,
                        isSystemPackage = false,
                    )
                ) {
                    throw SecurityException(
                        "Pacote protegido permanentemente por ProtectedServicesPolicy: ${command.packageName}",
                    )
                }
                "pm uninstall -k --user 0 ${command.packageName}"
            }

            is AllowedAdbCommand.ClearPackageData -> {
                require(!isTargetSystemPackage) {
                    "Limpeza de dados restrita a aplicações instaladas pelo utilizador."
                }
                requireSafeUserPackage(
                    packageName = command.packageName,
                    operation = "limpar dados",
                    allowedSelfPackage = allowedSelfPackage,
                    authorizedTargetPackages = authorizedTargetPackages,
                    extraProtectedPackages = extraProtectedPackages,
                )
                "pm clear ${command.packageName}"
            }

            is AllowedAdbCommand.HidePackage -> {
                require(!isTargetSystemPackage) {
                    "Ocultação restrita a aplicações instaladas pelo utilizador."
                }
                requireSafeUserPackage(
                    packageName = command.packageName,
                    operation = "ocultar",
                    allowedSelfPackage = allowedSelfPackage,
                    authorizedTargetPackages = authorizedTargetPackages,
                    extraProtectedPackages = extraProtectedPackages,
                )
                "pm hide ${command.packageName}"
            }

            is AllowedAdbCommand.UnhidePackage -> {
                require(isValidPackageName(command.packageName)) {
                    "Pacote inválido para mostrar."
                }
                require(command.packageName !in authorizedTargetPackages) {
                    "Não é permitido alterar a visibilidade da PureG ou da aplicação companion."
                }
                "pm unhide ${command.packageName}"
            }

            is AllowedAdbCommand.SuspendPackage -> {
                require(!isTargetSystemPackage) {
                    "Suspensão restrita a aplicações instaladas pelo utilizador."
                }
                requireSafeUserPackage(
                    packageName = command.packageName,
                    operation = "suspender",
                    allowedSelfPackage = allowedSelfPackage,
                    authorizedTargetPackages = authorizedTargetPackages,
                    extraProtectedPackages = extraProtectedPackages,
                )
                "pm suspend --user 0 ${command.packageName}"
            }

            is AllowedAdbCommand.UnsuspendPackage -> {
                require(isValidPackageName(command.packageName)) {
                    "Pacote inválido para retomar."
                }
                require(command.packageName !in authorizedTargetPackages) {
                    "Não é permitido alterar a suspensão da PureG ou da aplicação companion."
                }
                "pm unsuspend --user 0 ${command.packageName}"
            }

            is AllowedAdbCommand.InstallExistingPackage -> {
                require(isValidPackageName(command.packageName)) {
                    "Pacote inválido para reposição."
                }
                require(command.packageName !in authorizedTargetPackages) {
                    "A reposição de aplicações PureG é gerida pelo instalador do sistema."
                }
                "pm install-existing --user 0 ${command.packageName}"
            }

            is AllowedAdbCommand.SetAppOpMode -> {
                val isAuthorizedPuregRestrictedUnlock =
                    command.appOp == AppOp.ACCESS_RESTRICTED_SETTINGS &&
                        command.mode == AppOpMode.ALLOW &&
                        command.packageName in AUTHORIZED_PUREG_LAUNCHER_PACKAGES
                if (!isAuthorizedPuregRestrictedUnlock) {
                    require(!isTargetSystemPackage) {
                        "Permissões especiais restritas a aplicações instaladas pelo utilizador."
                    }
                    requireSafeUserPackage(
                        packageName = command.packageName,
                        operation = "alterar permissões especiais",
                        allowedSelfPackage = allowedSelfPackage,
                        authorizedTargetPackages = authorizedTargetPackages,
                        extraProtectedPackages = extraProtectedPackages,
                    )
                }
                "appops set ${command.packageName} ${command.appOp.opName} ${command.mode.modeName}"
            }

            is AllowedAdbCommand.GetAppOpMode -> {
                require(isValidPackageName(command.packageName)) {
                    "Pacote inválido para inspecionar permissões especiais."
                }
                "appops get ${command.packageName} ${command.appOp.opName}"
            }

            AllowedAdbCommand.RebootDevice -> "svc power reboot"

            AllowedAdbCommand.PowerShutdown -> "svc power shutdown"

            is AllowedAdbCommand.SetWifiEnabled -> {
                if (command.enabled) "svc wifi enable" else "svc wifi disable"
            }

            AllowedAdbCommand.CaptureScreenshotPng -> "screencap -p"

            is AllowedAdbCommand.InstallStagedApk -> {
                require(STAGED_APK_FILENAME_REGEX.matches(command.safeFileName)) {
                    "Nome de ficheiro APK temporário inválido."
                }
                "pm install -r /data/local/tmp/${command.safeFileName}"
            }

            is AllowedAdbCommand.RemoveStagedApk -> {
                require(STAGED_APK_FILENAME_REGEX.matches(command.safeFileName)) {
                    "Nome de ficheiro APK temporário inválido."
                }
                "rm -f /data/local/tmp/${command.safeFileName}"
            }

            is AllowedAdbCommand.InstallMultipleStagedApks -> {
                val names = command.safeFileNames.distinct()
                require(names.isNotEmpty() && names.size <= MAX_MULTI_APK_COUNT) {
                    "Lista de APKs inválida para instalação múltipla."
                }
                names.forEach { name ->
                    require(STAGED_APK_FILENAME_REGEX.matches(name)) {
                        "Nome de ficheiro APK temporário inválido: $name"
                    }
                }
                "pm install-multiple -r " + names.joinToString(" ") {
                    "/data/local/tmp/$it"
                }
            }

            is AllowedAdbCommand.CreateDirectory -> {
                require(AdbPathValidator.isValidUserPath(command.path)) {
                    "Diretório de utilizador inválido."
                }
                "mkdir -p ${AdbPathValidator.quoteForShell(command.path)}"
            }

            is AllowedAdbCommand.RenamePath -> {
                require(AdbPathValidator.isValidUserPath(command.fromPath)) {
                    "Origem inválida para renomear."
                }
                require(AdbPathValidator.isValidUserPath(command.toPath)) {
                    "Destino inválido para renomear."
                }
                require(!AdbPathValidator.isUserRoot(command.fromPath)) {
                    "Não é permitido renomear a raiz do armazenamento."
                }
                require(!AdbPathValidator.isUserRoot(command.toPath)) {
                    "Não é permitido substituir a raiz do armazenamento."
                }
                "mv ${AdbPathValidator.quoteForShell(command.fromPath)} " +
                    AdbPathValidator.quoteForShell(command.toPath)
            }

            is AllowedAdbCommand.DeletePath -> {
                require(AdbPathValidator.isValidUserPath(command.path)) {
                    "Caminho inválido para apagar."
                }
                require(!AdbPathValidator.isUserRoot(command.path)) {
                    "Não é permitido apagar a raiz do armazenamento."
                }
                "rm -rf ${AdbPathValidator.quoteForShell(command.path)}"
            }

            is AllowedAdbCommand.CaptureScreenshotToFile -> {
                require(AdbPathValidator.isValidTempPath(command.path)) {
                    "Caminho temporário inválido para captura de ecrã."
                }
                "screencap -p ${AdbPathValidator.quoteForShell(command.path)}"
            }

            is AllowedAdbCommand.RemoveTempPath -> {
                require(AdbPathValidator.isValidTempPath(command.path)) {
                    "Caminho temporário inválido para remoção."
                }
                "rm -f ${AdbPathValidator.quoteForShell(command.path)}"
            }

            is AllowedAdbCommand.ReadStorageStatsForPath -> {
                require(AdbPathValidator.isValidStoragePath(command.path)) {
                    "Caminho inválido para estatísticas de armazenamento."
                }
                "df -k ${AdbPathValidator.quoteForShell(command.path)}"
            }

            AllowedAdbCommand.ReadCpuStat -> "cat /proc/stat"

            AllowedAdbCommand.ReadNetworkDev -> "cat /proc/net/dev"

            AllowedAdbCommand.ReadThermalZone ->
                "cat /sys/class/thermal/thermal_zone0/temp"

            AllowedAdbCommand.ReadDisplayState -> "dumpsys display"

            AllowedAdbCommand.ReadAudioState -> "dumpsys audio"

            AllowedAdbCommand.ReadHdmiState -> "dumpsys hdmi_control"

            AllowedAdbCommand.ReadBluetoothState -> "dumpsys bluetooth_manager"

            AllowedAdbCommand.ReadPowerState -> "dumpsys power"

            AllowedAdbCommand.ReadWindowFocus -> "dumpsys window"

            AllowedAdbCommand.ReadConnectivityState -> "dumpsys connectivity"

            AllowedAdbCommand.ReadWifiState -> "dumpsys wifi"

            AllowedAdbCommand.ReadAccessibilityState -> "dumpsys accessibility"

            AllowedAdbCommand.ReadDisplaySize -> "wm size"

            AllowedAdbCommand.ReadDisplayDensity -> "wm density"

            is AllowedAdbCommand.SetDisplaySize -> {
                require(
                    command.widthPx in MIN_DISPLAY_SIZE_PX..MAX_DISPLAY_SIZE_PX &&
                        command.heightPx in MIN_DISPLAY_SIZE_PX..MAX_DISPLAY_SIZE_PX,
                ) {
                    "Resolução inválida: ${command.widthPx}x${command.heightPx}."
                }
                "wm size ${command.widthPx}x${command.heightPx}"
            }

            AllowedAdbCommand.ResetDisplaySize -> "wm size reset"

            is AllowedAdbCommand.SetDisplayDensity -> {
                require(command.dpi in MIN_DISPLAY_DENSITY_DPI..MAX_DISPLAY_DENSITY_DPI) {
                    "Densidade inválida: ${command.dpi} dpi."
                }
                "wm density ${command.dpi}"
            }

            AllowedAdbCommand.ResetDisplayDensity -> "wm density reset"

            is AllowedAdbCommand.SetAccessibilityEnabled -> {
                "settings put secure accessibility_enabled ${if (command.enabled) 1 else 0}"
            }

            is AllowedAdbCommand.SetAccessibilityServices -> {
                val services = command.services.distinct()
                require(services.size <= MAX_ACCESSIBILITY_SERVICES) {
                    "Demasiados serviços de acessibilidade."
                }
                services.forEach { service ->
                    require(isValidComponentName(service)) {
                        "Serviço de acessibilidade inválido: $service"
                    }
                    require(AdbPackageNameValidator.containsForbiddenShellChars(service).not()) {
                        "Serviço de acessibilidade com caracteres proibidos: $service"
                    }
                }
                val value = services.joinToString(":")
                "settings put secure enabled_accessibility_services '$value'"
            }
        }
    }

    fun isValidRawShellCommand(
        rawCommand: String,
        allowedSelfPackage: String,
        isTargetSystemPackage: Boolean = true,
    ): Boolean {
        val trimmed = rawCommand.trim()
        if (trimmed.isEmpty() || AdbPackageNameValidator.containsForbiddenShellChars(trimmed)) return false

        val parsed: AllowedAdbCommand = when {
            trimmed == "pm list packages" -> AllowedAdbCommand.ListPackages(null, userZero = false)
            trimmed == "pm list packages --user 0" -> AllowedAdbCommand.ListPackages(null, userZero = true)
            trimmed.startsWith("pm list packages ") -> {
                val rest = trimmed.removePrefix("pm list packages ").trim()
                val userZero = rest.endsWith(" --user 0")
                val flag = if (userZero) {
                    rest.removeSuffix(" --user 0").trim().ifEmpty { null }
                } else {
                    rest
                }
                AllowedAdbCommand.ListPackages(flag, userZero = userZero)
            }
            trimmed.startsWith("pm disable-user --user 0 ") -> {
                val pkg = trimmed.removePrefix("pm disable-user --user 0 ").trim()
                AllowedAdbCommand.DisablePackageForUser0(pkg)
            }
            trimmed.startsWith("pm enable --user 0 ") -> {
                val pkg = trimmed.removePrefix("pm enable --user 0 ").trim()
                AllowedAdbCommand.EnablePackage(pkg)
            }
            trimmed.startsWith("pm uninstall -k --user 0 ") -> {
                val pkg = trimmed.removePrefix("pm uninstall -k --user 0 ").trim()
                AllowedAdbCommand.UninstallUserApp(pkg)
            }
            trimmed.startsWith("pm clear ") -> {
                AllowedAdbCommand.ClearPackageData(trimmed.removePrefix("pm clear ").trim())
            }
            trimmed.startsWith("pm hide ") -> {
                AllowedAdbCommand.HidePackage(trimmed.removePrefix("pm hide ").trim())
            }
            trimmed.startsWith("pm unhide ") -> {
                AllowedAdbCommand.UnhidePackage(trimmed.removePrefix("pm unhide ").trim())
            }
            trimmed.startsWith("pm suspend --user 0 ") -> {
                AllowedAdbCommand.SuspendPackage(trimmed.removePrefix("pm suspend --user 0 ").trim())
            }
            trimmed.startsWith("pm unsuspend --user 0 ") -> {
                AllowedAdbCommand.UnsuspendPackage(trimmed.removePrefix("pm unsuspend --user 0 ").trim())
            }
            trimmed.startsWith("pm install-existing --user 0 ") -> {
                AllowedAdbCommand.InstallExistingPackage(
                    trimmed.removePrefix("pm install-existing --user 0 ").trim(),
                )
            }
            trimmed == "pm grant $allowedSelfPackage $WRITE_SECURE_SETTINGS_PERMISSION" -> {
                AllowedAdbCommand.GrantWriteSecureSettings(allowedSelfPackage)
            }
            trimmed == "pm grant $allowedSelfPackage $READ_TV_LISTINGS_PERMISSION" -> {
                AllowedAdbCommand.GrantReadTvListings(allowedSelfPackage)
            }
            trimmed == "pm revoke $allowedSelfPackage $WRITE_SECURE_SETTINGS_PERMISSION" -> {
                AllowedAdbCommand.RevokeWriteSecureSettings(allowedSelfPackage)
            }
            trimmed == "pm revoke $allowedSelfPackage $READ_TV_LISTINGS_PERMISSION" -> {
                AllowedAdbCommand.RevokeReadTvListings(allowedSelfPackage)
            }
            trimmed.startsWith("cmd package set-home-activity ") -> {
                val comp = trimmed.removePrefix("cmd package set-home-activity ").trim()
                AllowedAdbCommand.SetHomeActivity(comp)
            }
            trimmed == CMD_RESOLVE_DEFAULT_HOME -> AllowedAdbCommand.ResolveDefaultHome
            trimmed == CMD_QUERY_HOME_ACTIVITIES -> AllowedAdbCommand.QueryHomeActivities
            trimmed == "svc power reboot" -> AllowedAdbCommand.RebootDevice
            trimmed == "svc power shutdown" -> AllowedAdbCommand.PowerShutdown
            trimmed == "cat /proc/stat" -> AllowedAdbCommand.ReadCpuStat
            trimmed == "cat /proc/meminfo" -> AllowedAdbCommand.ReadMemoryInfo
            trimmed == "cat /proc/uptime" -> AllowedAdbCommand.ReadUptime
            trimmed == "ps -A -o PID,RSS,NAME" -> AllowedAdbCommand.ReadRunningProcesses
            trimmed == "ps" -> AllowedAdbCommand.ReadRunningProcessesLegacy
            trimmed == "cat /proc/net/dev" -> AllowedAdbCommand.ReadNetworkDev
            trimmed == "cat /sys/class/thermal/thermal_zone0/temp" -> AllowedAdbCommand.ReadThermalZone
            trimmed == "dumpsys display" -> AllowedAdbCommand.ReadDisplayState
            trimmed == "dumpsys audio" -> AllowedAdbCommand.ReadAudioState
            trimmed == "dumpsys hdmi_control" -> AllowedAdbCommand.ReadHdmiState
            trimmed == "dumpsys bluetooth_manager" -> AllowedAdbCommand.ReadBluetoothState
            trimmed == "dumpsys power" -> AllowedAdbCommand.ReadPowerState
            trimmed == "dumpsys window" -> AllowedAdbCommand.ReadWindowFocus
            trimmed == "dumpsys connectivity" -> AllowedAdbCommand.ReadConnectivityState
            trimmed == "dumpsys wifi" -> AllowedAdbCommand.ReadWifiState
            trimmed == "dumpsys accessibility" -> AllowedAdbCommand.ReadAccessibilityState
            trimmed == "wm size" -> AllowedAdbCommand.ReadDisplaySize
            trimmed == "wm density" -> AllowedAdbCommand.ReadDisplayDensity
            trimmed == "wm size reset" -> AllowedAdbCommand.ResetDisplaySize
            trimmed == "wm density reset" -> AllowedAdbCommand.ResetDisplayDensity
            trimmed.startsWith("wm size ") -> {
                val dims = trimmed.removePrefix("wm size ").trim().split('x')
                if (dims.size != 2) return false
                val width = dims[0].toIntOrNull() ?: return false
                val height = dims[1].toIntOrNull() ?: return false
                AllowedAdbCommand.SetDisplaySize(width, height)
            }
            trimmed.startsWith("wm density ") -> {
                val dpi = trimmed.removePrefix("wm density ").trim().toIntOrNull() ?: return false
                AllowedAdbCommand.SetDisplayDensity(dpi)
            }
            trimmed.startsWith("settings put secure accessibility_enabled ") -> {
                val value = trimmed.removePrefix("settings put secure accessibility_enabled ").trim()
                when (value) {
                    "1" -> AllowedAdbCommand.SetAccessibilityEnabled(true)
                    "0" -> AllowedAdbCommand.SetAccessibilityEnabled(false)
                    else -> return false
                }
            }
            trimmed.startsWith("settings put secure enabled_accessibility_services ") -> {
                val raw = trimmed
                    .removePrefix("settings put secure enabled_accessibility_services ")
                    .trim()
                    .removeSurrounding("'")
                val services = if (raw.isEmpty()) {
                    emptyList()
                } else {
                    raw.split(':').map { it.trim() }
                }
                AllowedAdbCommand.SetAccessibilityServices(services)
            }
            trimmed == "svc wifi enable" -> AllowedAdbCommand.SetWifiEnabled(enabled = true)
            trimmed == "svc wifi disable" -> AllowedAdbCommand.SetWifiEnabled(enabled = false)
            trimmed.startsWith("getprop ") -> {
                val propName = trimmed.removePrefix("getprop ").trim()
                val prop = AllowedDeviceProp.entries.firstOrNull { it.propName == propName } ?: return false
                AllowedAdbCommand.GetDeviceProp(prop)
            }
            trimmed.startsWith("settings get secure ") -> {
                val key = trimmed.removePrefix("settings get secure ").trim()
                val setting = AllowedSecureSetting.entries.firstOrNull { it.settingKey == key } ?: return false
                AllowedAdbCommand.GetSecureSetting(setting)
            }
            trimmed.startsWith("settings get global ") -> {
                val key = trimmed.removePrefix("settings get global ").trim()
                val setting = AllowedGlobalSetting.entries.firstOrNull { it.settingKey == key } ?: return false
                AllowedAdbCommand.GetGlobalSetting(setting)
            }
            trimmed.startsWith("dumpsys package ") -> {
                val pkg = trimmed.removePrefix("dumpsys package ").trim()
                AllowedAdbCommand.CheckPackagePermission(pkg, AllowedPermission.READ_TV_LISTINGS)
            }
            trimmed.startsWith("input gamepad keyevent ") -> {
                val code = trimmed.removePrefix("input gamepad keyevent ").trim().toIntOrNull() ?: return false
                val event = AdbInputTextEncoder.AdbKeyEvent.entries.firstOrNull { it.keyCode == code }
                    ?: return false
                AllowedAdbCommand.SendGamepadKeyEvent(event)
            }
            trimmed.startsWith("input keyevent ") -> {
                val code = trimmed.removePrefix("input keyevent ").trim().toIntOrNull() ?: return false
                val event = AdbInputTextEncoder.AdbKeyEvent.entries.firstOrNull { it.keyCode == code }
                    ?: return false
                AllowedAdbCommand.SendKeyEvent(event)
            }
            trimmed.startsWith("input tap ") -> {
                val parts = trimmed.removePrefix("input tap ").trim().split(' ')
                if (parts.size != 2) return false
                val x = parts[0].toIntOrNull() ?: return false
                val y = parts[1].toIntOrNull() ?: return false
                AllowedAdbCommand.SendTap(x, y)
            }
            trimmed.startsWith("appops set ") -> {
                val parts = trimmed.removePrefix("appops set ").trim().split(' ')
                if (parts.size != 3) return false
                val op = AppOp.entries.firstOrNull { it.opName == parts[1] } ?: return false
                val mode = AppOpMode.entries.firstOrNull { it.modeName == parts[2] } ?: return false
                AllowedAdbCommand.SetAppOpMode(parts[0], op, mode)
            }
            trimmed.startsWith("appops get ") -> {
                val parts = trimmed.removePrefix("appops get ").trim().split(' ')
                if (parts.size != 2) return false
                val op = AppOp.entries.firstOrNull { it.opName == parts[1] } ?: return false
                AllowedAdbCommand.GetAppOpMode(parts[0], op)
            }
            trimmed.startsWith("content query --uri ") -> {
                val rest = trimmed.removePrefix("content query --uri ").trim()
                val parts = rest.split(" --projection ")
                if (parts.size == 2) {
                    AllowedAdbCommand.ContentQueryTv(parts[0].trim(), parts[1].trim())
                } else {
                    return false
                }
            }
            else -> return false
        }

        return runCatching {
            validateAndBuildShellCommand(
                command = parsed,
                allowedSelfPackage = allowedSelfPackage,
                isTargetSystemPackage = isTargetSystemPackage,
            )
            true
        }.getOrDefault(false)
    }
}
