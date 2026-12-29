package io.pureg.cleanyourtv.bridge

import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import androidx.core.content.ContextCompat
import io.pureg.cleanyourtv.BuildConfig
import io.pureg.cleanyourtv.CleanYourTvApplication
import io.pureg.cleanyourtv.R
import io.pureg.cleanyourtv.adb.AdbCommandWhitelist
import io.pureg.cleanyourtv.adb.AdbConnectionStatus
import io.pureg.cleanyourtv.adb.AdbContentQueryParser
import io.pureg.cleanyourtv.adb.LocalAdbEngine
import io.pureg.cleanyourtv.system.LauncherCompanionLocator
import io.pureg.cleanyourtv.ui.CleanYourTvController
import io.pureg.cleanyourtv.ui.theme.AppearancePreferenceStore
import io.pureg.cleanyourtv.watchnext.WatchNextMapper
import io.pureg.cleanyourtv.watchnext.WatchNextOrigin
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicInteger

/**
 * Serviço Binder IPC exposto exclusivamente à PureG Launcher oficial
 * (protegido por permissão `signature` e validação mútua SHA-256).
 */
class CleanYourTvBridgeService : Service() {

    private lateinit var controller: CleanYourTvController
    private val activeBridgeCalls = AtomicInteger(0)

    private inline fun <T> trackedBridgeCall(block: () -> T): T {
        activeBridgeCalls.incrementAndGet()
        return try {
            block()
        } finally {
            activeBridgeCalls.decrementAndGet()
        }
    }

    override fun onCreate() {
        super.onCreate()
        controller = (application as CleanYourTvApplication).container.controller
    }

    override fun onDestroy() {
        controller.releaseAdbConnectionIfIdle(activeBridgeCalls.get())
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? {
        if (intent?.action != CleanYourTvBridgeContract.ACTION_BRIDGE_SERVICE) {
            return null
        }
        return binder
    }

    private fun enforceTrustedCaller(preferredHostPackage: String?): String {
        val callingUid = Binder.getCallingUid()
        if (callingUid == android.os.Process.myUid()) {
            return LauncherCompanionLocator.findVerifiedLauncherPackage(applicationContext, preferredHostPackage)
                ?: CleanYourTvBridgeContract.LAUNCHER_PACKAGE
        }
        val packages = packageManager.getPackagesForUid(callingUid)
            ?.takeIf { it.isNotEmpty() }
            ?: throw SecurityException("Chamador sem pacote associado.")
        for (pkg in packages) {
            val trust = CompanionSignatureVerifier.verifyCallerPackage(applicationContext, pkg)
            if (trust is CompanionSignatureVerifier.TrustResult.Trusted) {
                return pkg
            }
        }
        throw SecurityException("Assinatura do chamador não corresponde ao certificado oficial PureG.")
    }

    private val binder = object : ICleanYourTvBridge.Stub() {
        override fun getStatus(hostLauncherPackage: String?): Bundle = trackedBridgeCall {
            val callerPkg = enforceTrustedCaller(hostLauncherPackage)
            controller.setPreferredHostLauncherPackage(callerPkg)
            val launcherInfo = LauncherCompanionLocator.inspectLauncher(applicationContext, callerPkg)
            val adbStatus = controller.adbEngine.status.value
            val hasWriteSecure = ContextCompat.checkSelfPermission(
                applicationContext,
                android.Manifest.permission.WRITE_SECURE_SETTINGS,
            ) == PackageManager.PERMISSION_GRANTED

            Bundle().apply {
                CleanYourTvBridgeStatusCodec.writeStatusFields(
                    adbStatus = adbStatus.name,
                    activeEndpoint = controller.adbEngine.activeEndpoint.value,
                    hasWriteSecureSettings = hasWriteSecure,
                    hasReadTvListings = launcherInfo?.hasReadTvListings == true,
                    isPureGDefaultHome = launcherInfo?.isDefaultHome == true,
                    companionVersionName = BuildConfig.VERSION_NAME,
                    companionVersionCode = BuildConfig.VERSION_CODE.toLong(),
                    putString = ::putString,
                    putBoolean = ::putBoolean,
                    putLong = ::putLong,
                )
            }
        }

        override fun grantReadTvListings(hostLauncherPackage: String?): Boolean = trackedBridgeCall {
            val callerPkg = enforceTrustedCaller(hostLauncherPackage)
            runBlocking {
                controller.grantReadTvListingsToLauncherSync(callerPkg)
            }
        }

        override fun repairRecoveryHome(hostLauncherPackage: String?): Boolean = trackedBridgeCall {
            val callerPkg = enforceTrustedCaller(hostLauncherPackage)
            runBlocking {
                controller.repairGoogleTvRecoveryConflictSilently(callerPkg)
            }
        }

        override fun queryWatchNext(includeAppChannels: Boolean, hostLauncherPackage: String?): Bundle =
            trackedBridgeCall {
                val callerPkg = enforceTrustedCaller(hostLauncherPackage)
                runBlocking {
                    val engine = controller.adbEngine
                    val startedAtNanos = System.nanoTime()
                    var status = engine.status.value
                    if (status != AdbConnectionStatus.CONNECTED) {
                        status = engine.connectAndAutoGrant(
                            approvalWaitTimeoutMs = CleanYourTvBridgeServerPolicy.INTERACTIVE_APPROVAL_WAIT_TIMEOUT_MS,
                        )
                    }
                    if (status != AdbConnectionStatus.CONNECTED) {
                        return@runBlocking Bundle().apply {
                            putString(CleanYourTvBridgeContract.KEY_ADB_STATUS, status.name)
                            putString(
                                CleanYourTvBridgeContract.KEY_ADB_DIAGNOSTIC_SUMMARY,
                                getString(R.string.companion_watch_next_adb_disconnected, status.name),
                            )
                            putString(CleanYourTvBridgeContract.KEY_WATCH_NEXT_JSON, "[]")
                        }
                    }

                    val (wnOutput, wnError) = if (
                        CleanYourTvBridgeServerPolicy.hasWatchNextBudget(startedAtNanos, System.nanoTime())
                    ) {
                        executeTvContentQueryWithFallback(
                            engine = engine,
                            uri = "content://android.media.tv/watch_next_program",
                            primaryProjection = AdbContentQueryParser.WATCH_NEXT_PROJECTION,
                            fallbackProjection = AdbContentQueryParser.WATCH_NEXT_MINIMAL_PROJECTION,
                            budgetStartedAtNanos = startedAtNanos,
                        )
                    } else {
                        "" to "watch_next_budget_exhausted"
                    }
                    val (chOutput, chError) = if (includeAppChannels) {
                        if (CleanYourTvBridgeServerPolicy.hasWatchNextBudget(startedAtNanos, System.nanoTime())) {
                            executeTvContentQueryWithFallback(
                                engine = engine,
                                uri = "content://android.media.tv/channel",
                                primaryProjection = AdbContentQueryParser.CHANNEL_PROJECTION,
                                fallbackProjection = null,
                                budgetStartedAtNanos = startedAtNanos,
                            )
                        } else {
                            "" to "channel_budget_exhausted"
                        }
                    } else {
                        "" to null
                    }
                    val (prevOutput, prevError) = if (includeAppChannels) {
                        if (CleanYourTvBridgeServerPolicy.hasWatchNextBudget(startedAtNanos, System.nanoTime())) {
                            executeTvContentQueryWithFallback(
                                engine = engine,
                                uri = "content://android.media.tv/preview_program",
                                primaryProjection = AdbContentQueryParser.PREVIEW_PROGRAM_PROJECTION,
                                fallbackProjection = AdbContentQueryParser.PREVIEW_PROGRAM_MINIMAL_PROJECTION,
                                budgetStartedAtNanos = startedAtNanos,
                            )
                        } else {
                            "" to "preview_budget_exhausted"
                        }
                    } else {
                        "" to null
                    }

                    val wnRows = AdbContentQueryParser.parseRows(wnOutput)
                    val chRows = AdbContentQueryParser.parseRows(chOutput)
                    val prevRows = AdbContentQueryParser.parseRows(prevOutput)
                    val channelMap = AdbContentQueryParser.parseChannelMap(
                        channelRows = chRows,
                        selfPackage = callerPkg,
                    )

                    val wnItems = wnRows.mapNotNull { row ->
                        AdbContentQueryParser.mapToProgramItem(
                            context = applicationContext,
                            row = row,
                            origin = WatchNextOrigin.WATCH_NEXT_PROVIDER,
                        )
                    }.filterNot { it.packageName == callerPkg || it.packageName == packageName }

                    val prevItems = prevRows.mapNotNull { row ->
                        AdbContentQueryParser.mapToProgramItem(
                            context = applicationContext,
                            row = row,
                            origin = WatchNextOrigin.PREVIEW_CHANNEL,
                            channelMap = channelMap,
                        )
                    }.filterNot { it.packageName == callerPkg || it.packageName == packageName }

                    val merged = (wnItems + prevItems).distinctBy { item ->
                        "${item.packageName}|${item.title.lowercase()}|${item.episodeTitle.orEmpty().lowercase()}"
                    }

                    val noneLabel = getString(R.string.watch_next_diag_none)
                    val wnPkgs = wnItems.map { it.packageName }.distinct().ifEmpty { listOf(noneLabel) }.joinToString(", ")
                    val prevPkgs = prevItems.map { it.packageName }.distinct().ifEmpty { listOf(noneLabel) }.joinToString(", ")
                    val errorSummary = listOfNotNull(
                        wnError?.let { "watch_next: $it" },
                        chError?.let { "channel: $it" },
                        prevError?.let { "preview: $it" },
                    ).takeIf { it.isNotEmpty() }?.joinToString("; ")
                    val finalStatus = engine.status.value

                    Bundle().apply {
                        putString(CleanYourTvBridgeContract.KEY_ADB_STATUS, finalStatus.name)
                        putString(
                            CleanYourTvBridgeContract.KEY_WATCH_NEXT_JSON,
                            WatchNextMapper.serializeItemsToJson(merged),
                        )
                        putString(
                            CleanYourTvBridgeContract.KEY_ADB_DIAGNOSTIC_SUMMARY,
                            getString(
                                R.string.companion_watch_next_adb_connected,
                                finalStatus.name,
                                wnRows.size,
                                wnPkgs,
                                prevRows.size,
                                prevPkgs,
                            ),
                        )
                        putString(CleanYourTvBridgeContract.KEY_ADB_ERROR_DETAILS, errorSummary)
                        putInt(CleanYourTvBridgeContract.KEY_WATCH_NEXT_RAW_COUNT, wnRows.size)
                        putInt(CleanYourTvBridgeContract.KEY_PREVIEW_RAW_COUNT, prevRows.size)
                        putInt(CleanYourTvBridgeContract.KEY_CHANNEL_RAW_COUNT, chRows.size)
                    }
                }
            }

        override fun pinDefaultHome(hostLauncherPackage: String?, activityComponent: String?): Boolean =
            trackedBridgeCall {
                val callerPkg = enforceTrustedCaller(hostLauncherPackage)
                runBlocking {
                    controller.pinPureGAsHomeLauncherSync(
                        targetLauncherPackage = callerPkg,
                        explicitComponent = activityComponent,
                    )
                }
            }

        override fun restoreStockLauncher(
            hostLauncherPackage: String?,
            reenableDisabledPackages: Boolean,
        ): Boolean = trackedBridgeCall {
            val callerPkg = enforceTrustedCaller(hostLauncherPackage)
            runBlocking {
                controller.restoreStockLauncherSync(
                    reactivateAll = reenableDisabledPackages,
                    targetLauncherPackage = callerPkg,
                )
            }
        }

        override fun syncAppearance(
            hostLauncherPackage: String?,
            profileName: String?,
            dayNightMode: String?,
        ): Boolean = trackedBridgeCall {
            enforceTrustedCaller(hostLauncherPackage)
            val current = AppearancePreferenceStore.load(applicationContext)
            val nextProfile = AppearancePreferenceStore.parseProfile(profileName) ?: current.first
            val nextDayNight = AppearancePreferenceStore.parseDayNight(dayNightMode) ?: current.second
            AppearancePreferenceStore.save(applicationContext, nextProfile, nextDayNight)
            true
        }

        override fun grantRestrictedSettings(hostLauncherPackage: String?): Boolean = trackedBridgeCall {
            val callerPkg = enforceTrustedCaller(hostLauncherPackage)
            runBlocking {
                controller.grantRestrictedSettingsToLauncherSync(callerPkg)
            }
        }
    }

    private suspend fun executeTvContentQueryWithFallback(
        engine: LocalAdbEngine,
        uri: String,
        primaryProjection: String,
        fallbackProjection: String?,
        budgetStartedAtNanos: Long,
    ): Pair<String, String?> {
        val primaryResult = engine.executeReadOnlyWhitelisted(
            AdbCommandWhitelist.AllowedAdbCommand.ContentQueryTv(uri = uri, projection = primaryProjection),
        )
        val primaryText = primaryResult.getOrElse { err ->
            return "" to (err.message ?: err::class.simpleName ?: "ADB error")
        }
        val primaryError = AdbContentQueryParser.extractProviderError(primaryText)
        if (primaryError == null ||
            fallbackProjection == null ||
            !CleanYourTvBridgeServerPolicy.hasWatchNextBudget(budgetStartedAtNanos, System.nanoTime())
        ) {
            return primaryText to primaryError
        }
        val fallbackResult = engine.executeReadOnlyWhitelisted(
            AdbCommandWhitelist.AllowedAdbCommand.ContentQueryTv(uri = uri, projection = fallbackProjection),
        )
        val fallbackText = fallbackResult.getOrElse { err ->
            return "" to (err.message ?: primaryError)
        }
        val fallbackError = AdbContentQueryParser.extractProviderError(fallbackText)
        return fallbackText to fallbackError
    }
}

/**
 * Serializador tipado dos campos de estado da ponte AIDL (`getStatus`), garantindo que
 * `companion_version_code` é sempre gravado como `Long` (alinhado com `getLong` da PureG Launcher).
 */
internal object CleanYourTvBridgeStatusCodec {
    fun writeStatusFields(
        adbStatus: String,
        activeEndpoint: String?,
        hasWriteSecureSettings: Boolean,
        hasReadTvListings: Boolean,
        isPureGDefaultHome: Boolean,
        companionVersionName: String,
        companionVersionCode: Long,
        putString: (String, String?) -> Unit,
        putBoolean: (String, Boolean) -> Unit,
        putLong: (String, Long) -> Unit,
    ) {
        putString(CleanYourTvBridgeContract.KEY_ADB_STATUS, adbStatus)
        putString(CleanYourTvBridgeContract.KEY_ACTIVE_ENDPOINT, activeEndpoint)
        putBoolean(CleanYourTvBridgeContract.KEY_HAS_WRITE_SECURE_SETTINGS, hasWriteSecureSettings)
        putBoolean(CleanYourTvBridgeContract.KEY_HAS_READ_TV_LISTINGS, hasReadTvListings)
        putBoolean(CleanYourTvBridgeContract.KEY_IS_PUREG_DEFAULT_HOME, isPureGDefaultHome)
        putString(CleanYourTvBridgeContract.KEY_COMPANION_VERSION_NAME, companionVersionName)
        putLong(CleanYourTvBridgeContract.KEY_COMPANION_VERSION_CODE, companionVersionCode)
    }
}
