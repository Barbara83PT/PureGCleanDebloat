package io.pureg.cleanyourtv.ui

import android.Manifest
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import io.pureg.cleanyourtv.adb.AdbCommandWhitelist
import io.pureg.cleanyourtv.adb.AdbConnectionStatus
import io.pureg.cleanyourtv.adb.LocalAdbEngine
import io.pureg.cleanyourtv.adb.VerifiedPackageStates
import io.pureg.cleanyourtv.bridge.CleanYourTvBridgeServerPolicy
import io.pureg.cleanyourtv.cleanyourtv.CleanCategoryCatalog
import io.pureg.cleanyourtv.cleanyourtv.CleanYourTvCatalog
import io.pureg.cleanyourtv.cleanyourtv.CleanYourTvCatalogDefaults
import io.pureg.cleanyourtv.cleanyourtv.CleanYourTvListVariant
import io.pureg.cleanyourtv.cleanyourtv.CleanYourTvParser
import io.pureg.cleanyourtv.cleanyourtv.CleanYourTvSyncRepository
import io.pureg.cleanyourtv.cleanyourtv.DebloatHistoryEntry
import io.pureg.cleanyourtv.cleanyourtv.DebloatHistoryStore
import io.pureg.cleanyourtv.cleanyourtv.DebloatImpactReport
import io.pureg.cleanyourtv.cleanyourtv.DebloatProfileTier
import io.pureg.cleanyourtv.cleanyourtv.GoogleTvRecoverySafetyPolicy
import io.pureg.cleanyourtv.cleanyourtv.ManagedPackageItem
import io.pureg.cleanyourtv.cleanyourtv.PackageRoleCategory
import io.pureg.cleanyourtv.cleanyourtv.ProtectedServicesPolicy
import io.pureg.cleanyourtv.cleanyourtv.StockLauncherResolver
import io.pureg.cleanyourtv.cleanyourtv.SystemTelemetryParser
import io.pureg.cleanyourtv.cleanyourtv.TargetDeviceSpec
import io.pureg.cleanyourtv.system.LauncherCompanionLocator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Locale

@Immutable
data class OperationProgress(
    val current: Int,
    val total: Int,
    val currentPackage: String,
)

@Immutable
data class CleanYourTvUiState(
    val adbStatus: AdbConnectionStatus = AdbConnectionStatus.DISCONNECTED,
    val activeEndpoint: String? = null,
    val keyFingerprint: String = "-",
    val hasWriteSecureSettings: Boolean = false,
    val hasReadTvListings: Boolean = false,
    val isPureGDefaultHome: Boolean = false,
    val verifiedLauncherPackage: String? = null,
    val discoveredConnectPorts: List<Int> = emptyList(),
    val discoveredPairingPorts: List<Int> = emptyList(),
    val discoveredPairingHost: String? = null,
    val catalog: CleanYourTvCatalog = CleanYourTvCatalogDefaults.baselineCatalog(),
    val isSyncingCatalog: Boolean = false,
    val isLoadingPackages: Boolean = false,
    val isGoogleTv: Boolean = false,
    val manufacturer: String = Build.MANUFACTURER.orEmpty(),
    val brand: String = Build.BRAND.orEmpty(),
    val model: String = Build.MODEL.orEmpty(),
    val device: String = Build.DEVICE.orEmpty(),
    val androidVersion: String = Build.VERSION.RELEASE.orEmpty(),
    val sdkInt: Int = Build.VERSION.SDK_INT,
    val matchedProfileName: String? = null,
    val matchedProfileDisplayName: String? = null,
    val safestVariantFileName: String? = null,
    val availableVariants: List<CleanYourTvListVariant> = emptyList(),
    val selectedManualVariantFileName: String? = null,
    val allPackages: List<ManagedPackageItem> = emptyList(),
    val safePendingPackages: List<ManagedPackageItem> = emptyList(),
    val safeAlreadyDisabledCount: Int = 0,
    val hardPendingPackages: List<ManagedPackageItem> = emptyList(),
    val hardAlreadyDisabledCount: Int = 0,
    val autoRecommendedPackages: List<String> = emptyList(),
    val autoAlreadyDisabledCount: Int = 0,
    val totalDisabledEligibleCount: Int = 0,
    val rollbackEntries: List<DebloatHistoryEntry> = emptyList(),
    val progress: OperationProgress? = null,
    val lastImpactReport: DebloatImpactReport? = null,
)

sealed interface CleanYourTvEvent {
    data class WirelessPaired(val success: Boolean) : CleanYourTvEvent
    data class CatalogSynced(val success: Boolean) : CleanYourTvEvent
    data class OperationCompleted(val updatedCount: Int, val failedCount: Int = 0) : CleanYourTvEvent
    data class PackageToggleVerified(
        val packageName: String,
        val disabled: Boolean,
        val success: Boolean,
    ) : CleanYourTvEvent

    data object AdbRequired : CleanYourTvEvent
    data object StockLauncherRequiresPureGDefault : CleanYourTvEvent
    data class StockRestored(val componentName: String) : CleanYourTvEvent
    data object StockRestoreRequiresAdb : CleanYourTvEvent
    data class HomeButtonPinned(val componentName: String) : CleanYourTvEvent
    data object HomeButtonPinRequiresAdb : CleanYourTvEvent
    data class HomeButtonPinFailed(val detail: String) : CleanYourTvEvent
    data object TvListingsPermissionGranted : CleanYourTvEvent
    data object RestrictedSettingsGranted : CleanYourTvEvent
    data object RestrictedSettingsLauncherMissing : CleanYourTvEvent
    data class RestrictedSettingsFailed(val detail: String) : CleanYourTvEvent
    data object RecoveryConflictRepaired : CleanYourTvEvent
    data object RecoveryConflictNotNeeded : CleanYourTvEvent
}

internal sealed interface RestrictedSettingsGrantResult {
    data object Granted : RestrictedSettingsGrantResult
    data object LauncherNotFound : RestrictedSettingsGrantResult
    data object AdbRequired : RestrictedSettingsGrantResult
    data class Failed(val detail: String) : RestrictedSettingsGrantResult
}

/**
 * Orquestra o motor ADB local, sincronização em tempo real com `Gathin23/cleanyourtv`,
 * proteção inviolável [ProtectedServicesPolicy], perfis Seguro/Hard, validação real de pacotes e rollback.
 */
class CleanYourTvController(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val adbEngine = LocalAdbEngine(appContext)
    val monitorController = LiveSystemMonitorController(appContext)
    private val syncRepository = CleanYourTvSyncRepository(appContext)
    private val historyStore = DebloatHistoryStore(appContext)

    private val _uiState = MutableStateFlow(CleanYourTvUiState())
    val uiState: StateFlow<CleanYourTvUiState> = _uiState.asStateFlow()

    @Volatile
    private var preferredHostLauncherPackage: String? = null

    fun setPreferredHostLauncherPackage(packageName: String?) {
        val cleaned = packageName?.trim()?.takeIf { it.isNotEmpty() } ?: return
        preferredHostLauncherPackage = cleaned
        refreshSystemFlags()
    }

    private val _events = MutableSharedFlow<CleanYourTvEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<CleanYourTvEvent> = _events.asSharedFlow()

    private val _restoreEvents = MutableSharedFlow<CleanYourTvEvent>(extraBufferCapacity = 8)
    val restoreEvents: SharedFlow<CleanYourTvEvent> = _restoreEvents.asSharedFlow()

    private val _homePinEvents = MutableSharedFlow<CleanYourTvEvent>(extraBufferCapacity = 8)
    val homePinEvents: SharedFlow<CleanYourTvEvent> = _homePinEvents.asSharedFlow()

    private val refreshMutex = Mutex()
    private val operationMutex = Mutex()
    private val recoveryRepairMutex = Mutex()

    private data class PackageLocalMeta(
        val label: String,
        val activityName: String,
        val isSystemApp: Boolean,
        val isEnabled: Boolean,
    )

    init {
        scope.launch {
            syncRepository.ensureCacheLoaded()
            historyStore.ensureLoaded()
            val fingerprint = adbEngine.loadOrCreateKeyFingerprint()
            val launcherInfo = LauncherCompanionLocator.inspectLauncher(appContext, preferredHostLauncherPackage)
            _uiState.update {
                it.copy(
                    keyFingerprint = fingerprint,
                    hasWriteSecureSettings = checkWriteSecureSettings(),
                    hasReadTvListings = launcherInfo?.hasReadTvListings == true,
                    isPureGDefaultHome = launcherInfo?.isDefaultHome == true,
                    verifiedLauncherPackage = launcherInfo?.packageName,
                    catalog = syncRepository.catalog.value,
                    rollbackEntries = historyStore.entries.value,
                )
            }
            loadInitialInventoryFromPackageManager()

            launch {
                adbEngine.status.collect { status ->
                    val currentLauncherInfo = LauncherCompanionLocator.inspectLauncher(appContext, preferredHostLauncherPackage)
                    _uiState.update {
                        it.copy(
                            adbStatus = status,
                            activeEndpoint = adbEngine.activeEndpoint.value,
                            hasWriteSecureSettings = checkWriteSecureSettings(),
                            hasReadTvListings = currentLauncherInfo?.hasReadTvListings == true,
                            isPureGDefaultHome = currentLauncherInfo?.isDefaultHome == true,
                            verifiedLauncherPackage = currentLauncherInfo?.packageName,
                        )
                    }
                }
            }
            launch {
                syncRepository.catalog.collect { catalog ->
                    _uiState.update { it.copy(catalog = catalog) }
                    if (_uiState.value.allPackages.isEmpty()) {
                        loadInitialInventoryFromPackageManager()
                    } else {
                        recomputePackageRecommendations()
                    }
                }
            }
            launch {
                historyStore.entries.collect { entries ->
                    _uiState.update { it.copy(rollbackEntries = entries) }
                }
            }
        }
    }

    fun refreshSystemFlags() {
        val launcherInfo = LauncherCompanionLocator.inspectLauncher(appContext, preferredHostLauncherPackage)
        _uiState.update {
            it.copy(
                hasWriteSecureSettings = checkWriteSecureSettings(),
                hasReadTvListings = launcherInfo?.hasReadTvListings == true,
                isPureGDefaultHome = launcherInfo?.isDefaultHome == true,
                verifiedLauncherPackage = launcherInfo?.packageName,
            )
        }
    }

    fun testConnection() {
        scope.launch {
            val status = adbEngine.connectAndAutoGrant()
            val launcherInfo = LauncherCompanionLocator.inspectLauncher(appContext, preferredHostLauncherPackage)
            _uiState.update {
                it.copy(
                    adbStatus = status,
                    activeEndpoint = adbEngine.activeEndpoint.value,
                    hasWriteSecureSettings = checkWriteSecureSettings(),
                    hasReadTvListings = launcherInfo?.hasReadTvListings == true,
                    isPureGDefaultHome = launcherInfo?.isDefaultHome == true,
                    verifiedLauncherPackage = launcherInfo?.packageName,
                )
            }
            if (status == AdbConnectionStatus.CONNECTED) {
                refreshPackagesViaAdbInternal()
            }
        }
    }

    fun releaseAdbConnection() {
        scope.launch {
            adbEngine.releaseConnection()
        }
    }

    fun releaseAdbConnectionIfIdle(activeBridgeCalls: Int = 0) {
        fun canRelease(): Boolean = CleanYourTvBridgeServerPolicy.shouldReleaseAdbConnection(
            operationLocked = operationMutex.isLocked,
            refreshLocked = refreshMutex.isLocked,
            repairLocked = recoveryRepairMutex.isLocked,
            monitorSampling = monitorController.uiState.value.isSampling,
            activeBridgeCalls = activeBridgeCalls,
        )
        if (!canRelease()) return
        scope.launch {
            if (!canRelease()) return@launch
            adbEngine.releaseConnection()
        }
    }

    fun shutdown() {
        runCatching { monitorController.shutdown() }
        runCatching { adbEngine.close() }
        scope.cancel()
    }

    fun dismissImpactReport() {
        _uiState.update { it.copy(lastImpactReport = null) }
    }

    fun discoverWirelessPorts() {
        scope.launch {
            val discovered = adbEngine.discoverWirelessPorts()
            _uiState.update {
                it.copy(
                    discoveredConnectPorts = discovered.connectPorts,
                    discoveredPairingPorts = discovered.pairingPorts,
                    discoveredPairingHost = discovered.pairingEndpoints.firstOrNull()?.host,
                )
            }
        }
    }

    fun pairWireless(port: Int, code: String) {
        scope.launch {
            val host = _uiState.value.discoveredPairingHost
            val paired = adbEngine.pairWireless(port, code, host = host)
            _events.tryEmit(CleanYourTvEvent.WirelessPaired(paired))
            if (paired) {
                val discovered = adbEngine.discoverWirelessPorts()
                val preferredPort = discovered.connectPorts.firstOrNull()
                _uiState.update {
                    it.copy(
                        discoveredConnectPorts = discovered.connectPorts,
                        discoveredPairingPorts = discovered.pairingPorts,
                        discoveredPairingHost = discovered.pairingEndpoints.firstOrNull()?.host,
                    )
                }
                val status = adbEngine.connectAndAutoGrant(preferredTlsPort = preferredPort)
                if (status == AdbConnectionStatus.CONNECTED) {
                    refreshPackagesViaAdbInternal()
                }
            }
        }
    }

    fun syncCatalog() {
        scope.launch {
            _uiState.update { it.copy(isSyncingCatalog = true) }
            val result = syncRepository.syncFromGithub(
                targetDevice = TargetDeviceSpec.fromLocalBuild(_uiState.value.isGoogleTv),
            )
            _uiState.update { it.copy(isSyncingCatalog = false) }
            _events.tryEmit(CleanYourTvEvent.CatalogSynced(result.isSuccess))
        }
    }

    fun refreshPackagesViaAdb() {
        scope.launch {
            refreshPackagesViaAdbInternal()
        }
    }

    private suspend fun loadInitialInventoryFromPackageManager() = refreshMutex.withLock {
        val localMeta = loadPackageMetaMap(packages = null)
        if (localMeta.isEmpty()) return@withLock
        val installedPackages = localMeta.keys
        val disabledSet = localMeta.filterValues { !it.isEnabled }.keys
        applyInventorySnapshot(
            installedPackages = installedPackages,
            disabledSet = disabledSet,
            metaByPackage = localMeta,
        )
    }

    private data class BatchExecutionResult(
        val confirmedCount: Int,
        val failedCount: Int,
        val verifiedStates: VerifiedPackageStates?,
    )

    private suspend fun refreshPackagesViaAdbInternal(): Boolean = refreshMutex.withLock {
        _uiState.update { it.copy(isLoadingPackages = true) }
        val statesRes = adbEngine.queryVerifiedPackageStates()
        if (statesRes.isFailure) {
            _uiState.update { it.copy(isLoadingPackages = false) }
            return@withLock false
        }

        applyVerifiedPackageStatesLocked(statesRes.getOrThrow())
        true
    }

    private suspend fun applyVerifiedPackageStates(states: VerifiedPackageStates) = refreshMutex.withLock {
        applyVerifiedPackageStatesLocked(states)
    }

    private suspend fun applyVerifiedPackageStatesLocked(states: VerifiedPackageStates) {
        val localMeta = loadPackageMetaMap(packages = states.allPackages)
        val installedPackages = states.allPackages + localMeta.keys
        applyInventorySnapshot(
            installedPackages = installedPackages,
            disabledSet = states.disabledPackages,
            metaByPackage = localMeta,
        )
    }

    private fun applyInventorySnapshot(
        installedPackages: Set<String>,
        disabledSet: Set<String>,
        metaByPackage: Map<String, PackageLocalMeta>,
    ) {
        val selfPackage = appContext.packageName
        val activeKeyboards = ProtectedServicesPolicy.resolveActiveKeyboardPackages(appContext)
        val systemPackages = metaByPackage.filterValues { it.isSystemApp }.keys
        val isGoogleTv = GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE in installedPackages
        val historySet = historyStore.recordedPackages()
        val catalog = _uiState.value.catalog

        val match = CleanYourTvParser.matchDeviceProfile(
            catalog = catalog,
            manufacturer = Build.MANUFACTURER.orEmpty(),
            brand = Build.BRAND.orEmpty(),
            model = Build.MODEL.orEmpty(),
            device = Build.DEVICE.orEmpty(),
            sdkInt = Build.VERSION.SDK_INT,
            isGoogleTv = isGoogleTv,
        )

        val safeHard = CleanYourTvParser.resolveSafeAndHardTargets(
            catalog = catalog,
            manufacturer = Build.MANUFACTURER.orEmpty(),
            brand = Build.BRAND.orEmpty(),
            model = Build.MODEL.orEmpty(),
            device = Build.DEVICE.orEmpty(),
            sdkInt = Build.VERSION.SDK_INT,
            isGoogleTv = isGoogleTv,
            installedPackages = installedPackages,
            selfPackageName = selfPackage,
            extraProtectedPackages = activeKeyboards,
            systemPackages = systemPackages,
        )
        val safeSet = safeHard.safePackages.toHashSet()
        val hardSet = safeHard.hardPackages.toHashSet()

        val allProfilePkgs = (
            catalog.universalSafePackages +
                catalog.universalHardPackages +
                (match.profile?.resolvedVariants()?.flatMap { it.packages }.orEmpty())
            ).toHashSet()

        val currentManualChoice = _uiState.value.selectedManualVariantFileName
        val activeManualVariant = match.availableVariants
            .firstOrNull { it.fileName == currentManualChoice }
            ?: match.safestVariant
        val manualRecommendedSet = CleanYourTvParser.filterRecommendedPackages(
            variantPackages = activeManualVariant?.packages,
            universalFallbackPackages = catalog.universalSafePackages,
            hasMatchedProfile = match.profile != null,
            installedPackages = installedPackages,
            selfPackageName = selfPackage,
            extraProtectedPackages = activeKeyboards,
            systemPackages = systemPackages,
        ).toHashSet()

        val items = installedPackages
            .asSequence()
            .filterNot { pkg ->
                val isSys = metaByPackage[pkg]?.isSystemApp ?: true
                val isProtected = ProtectedServicesPolicy.isProtected(
                    packageName = pkg,
                    selfPackageName = selfPackage,
                    extraProtectedPackages = activeKeyboards,
                    isSystemPackage = isSys,
                )
                !ProtectedServicesPolicy.shouldIncludeInInventory(
                    isProtected = isProtected,
                    isDisabled = pkg in disabledSet,
                )
            }
            .filter { pkg ->
                val isSys = metaByPackage[pkg]?.isSystemApp ?: true
                isEligibleForDisplay(
                    packageName = pkg,
                    isDisabled = pkg in disabledSet,
                    isDisabledByPureG = pkg in historySet,
                    isInSafeOrHardOrProfile = pkg in safeSet || pkg in hardSet || pkg in allProfilePkgs,
                    isSystemApp = isSys,
                )
            }
            .map { pkg ->
                val meta = metaByPackage[pkg]
                val role = CleanYourTvParser.classifyPackageRole(pkg)
                ManagedPackageItem(
                    packageName = pkg,
                    displayName = meta?.label ?: CleanYourTvParser.friendlyFallbackLabel(pkg),
                    activityName = meta?.activityName.orEmpty(),
                    roleCategory = role,
                    impactDescriptionRes = CleanYourTvParser.friendlyImpactDescriptionRes(pkg, role),
                    hasMicWarning = CleanYourTvParser.isVoiceAssistantPackage(pkg),
                    isDisabled = pkg in disabledSet,
                    isRecommendedSafe = pkg in safeSet,
                    isRecommendedHard = pkg in hardSet,
                    isRecommendedByCleanYourTv = pkg in safeSet || pkg in hardSet,
                    isDisabledByPureG = pkg in historySet,
                    isSystemApp = meta?.isSystemApp ?: true,
                )
            }
            .sortedWith(
                compareBy<ManagedPackageItem> { it.roleCategory.ordinal }
                    .thenByDescending { it.isRecommendedSafe }
                    .thenByDescending { it.isRecommendedHard }
                    .thenBy { it.displayName.lowercase(Locale.ROOT) },
            )
            .toList()

        val itemsByPkg = items.associateBy { it.packageName }
        val safePendingItems = safeHard.safePackages.mapNotNull { pkg ->
            itemsByPkg[pkg]?.takeIf { !it.isDisabled }
        }
        val safeDisabledCount = safeHard.safePackages.count { pkg -> pkg in disabledSet }

        val hardPendingItems = safeHard.hardPackages.mapNotNull { pkg ->
            itemsByPkg[pkg]?.takeIf { !it.isDisabled }
        }
        val hardDisabledCount = safeHard.hardPackages.count { pkg -> pkg in disabledSet }

        val totalDisabledEligible = items.count { it.isDisabled }

        val launcherInfo = LauncherCompanionLocator.inspectLauncher(appContext, preferredHostLauncherPackage)
        _uiState.update {
            it.copy(
                isLoadingPackages = false,
                isGoogleTv = isGoogleTv,
                isPureGDefaultHome = launcherInfo?.isDefaultHome == true,
                verifiedLauncherPackage = launcherInfo?.packageName,
                matchedProfileName = match.profile?.slug,
                matchedProfileDisplayName = match.profile?.tvName,
                safestVariantFileName = match.safestVariant?.fileName,
                availableVariants = match.availableVariants,
                selectedManualVariantFileName = activeManualVariant?.fileName,
                allPackages = items,
                safePendingPackages = safePendingItems,
                safeAlreadyDisabledCount = safeDisabledCount,
                hardPendingPackages = hardPendingItems,
                hardAlreadyDisabledCount = hardDisabledCount,
                autoRecommendedPackages = safePendingItems.map { item -> item.packageName },
                autoAlreadyDisabledCount = safeDisabledCount,
                totalDisabledEligibleCount = totalDisabledEligible,
            )
        }
    }

    private fun isEligibleForDisplay(
        packageName: String,
        isDisabled: Boolean,
        isDisabledByPureG: Boolean,
        isInSafeOrHardOrProfile: Boolean,
        isSystemApp: Boolean,
    ): Boolean {
        if (isDisabled || isDisabledByPureG || isInSafeOrHardOrProfile) return true
        if (CleanCategoryCatalog.isStreamingApp(packageName)) return true
        if (CleanYourTvParser.isStockLauncherPackage(packageName)) return true
        if (CleanYourTvParser.isVoiceAssistantPackage(packageName)) return true
        if (!isSystemApp) return false
        val lower = packageName.lowercase(Locale.ROOT)
        return "ads" in lower ||
            "promo" in lower ||
            "recommend" in lower ||
            "analytics" in lower ||
            "telemetry" in lower ||
            "feedback" in lower ||
            "talkback" in lower ||
            "printspooler" in lower ||
            "dreamx" in lower ||
            "backdrop" in lower ||
            "samba" in lower ||
            "partner" in lower ||
            "bloat" in lower ||
            "shop" in lower ||
            "market" in lower ||
            "demo" in lower ||
            lower.startsWith("com.tcl.") ||
            lower.startsWith("com.sony.dtv.") ||
            lower.startsWith("com.xiaomi.mitv.") ||
            lower.startsWith("com.miui.") ||
            lower.startsWith("com.hisense.") ||
            lower.startsWith("org.droidtv.") ||
            lower.startsWith("com.nvidia.")
    }

    fun selectManualVariant(fileName: String) {
        _uiState.update { it.copy(selectedManualVariantFileName = fileName) }
        recomputePackageRecommendations()
    }

    fun runProfileDebloat(tier: DebloatProfileTier) {
        scope.launch {
            operationMutex.withLock {
                if (!ensureAdbConnectedAndLoaded()) {
                    _events.tryEmit(CleanYourTvEvent.AdbRequired)
                    return@withLock
                }

                val targets = when (tier) {
                    DebloatProfileTier.SAFE -> _uiState.value.safePendingPackages.map { it.packageName }
                    DebloatProfileTier.HARD -> _uiState.value.hardPendingPackages.map { it.packageName }
                }
                if (targets.isEmpty()) {
                    _events.tryEmit(CleanYourTvEvent.OperationCompleted(updatedCount = 0, failedCount = 0))
                    return@withLock
                }

                val modeLabel = if (tier == DebloatProfileTier.SAFE) MODE_SAFE else MODE_HARD
                val batchResult = executeVerifiedBatch(
                    targets = targets,
                    shouldDisable = true,
                    historyMode = modeLabel,
                )
                if (batchResult.verifiedStates != null) {
                    applyVerifiedPackageStates(batchResult.verifiedStates)
                } else {
                    refreshPackagesViaAdbInternal()
                }
                _events.tryEmit(
                    CleanYourTvEvent.OperationCompleted(
                        updatedCount = batchResult.confirmedCount,
                        failedCount = batchResult.failedCount,
                    ),
                )
            }
        }
    }

    fun runAutoOptimization() {
        runProfileDebloat(DebloatProfileTier.SAFE)
    }

    fun toggleSinglePackage(packageName: String, shouldDisable: Boolean) {
        scope.launch {
            operationMutex.withLock {
                if (shouldDisable) {
                    val isPureGDefaultHome = isPuregLauncherDefaultHome()
                    if (!GoogleTvRecoverySafetyPolicy.canDisableStockLauncher(packageName, isPureGDefaultHome)) {
                        _events.tryEmit(CleanYourTvEvent.StockLauncherRequiresPureGDefault)
                        return@withLock
                    }
                    val isSys = _uiState.value.allPackages
                        .firstOrNull { it.packageName == packageName }
                        ?.isSystemApp ?: true
                    val activeKeyboards = ProtectedServicesPolicy.resolveActiveKeyboardPackages(appContext)
                    if (ProtectedServicesPolicy.isProtected(
                            packageName = packageName,
                            selfPackageName = appContext.packageName,
                            extraProtectedPackages = activeKeyboards,
                            isSystemPackage = isSys,
                        )
                    ) {
                        _events.tryEmit(
                            CleanYourTvEvent.PackageToggleVerified(
                                packageName = packageName,
                                disabled = false,
                                success = false,
                            ),
                        )
                        return@withLock
                    }
                } else {
                    val launcherXInstalled = StockLauncherResolver.isPackageInstalled(
                        appContext,
                        GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE,
                    )
                    val launcherXDisabled = StockLauncherResolver.isPackageDisabled(
                        appContext,
                        GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE,
                    )
                    if (GoogleTvRecoverySafetyPolicy.shouldSkipSetupWraithEnable(
                            packageName = packageName,
                            isLauncherXInstalled = launcherXInstalled,
                            isLauncherXCurrentlyDisabled = launcherXDisabled,
                        )
                    ) {
                        _events.tryEmit(
                            CleanYourTvEvent.PackageToggleVerified(
                                packageName = packageName,
                                disabled = true,
                                success = false,
                            ),
                        )
                        return@withLock
                    }
                }

                if (adbEngine.status.value != AdbConnectionStatus.CONNECTED) {
                    val status = adbEngine.connectAndAutoGrant()
                    if (status != AdbConnectionStatus.CONNECTED) {
                        _events.tryEmit(CleanYourTvEvent.AdbRequired)
                        return@withLock
                    }
                }

                if (shouldDisable && packageName == GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE) {
                    val setupWraithInstalled = StockLauncherResolver.isPackageInstalled(
                        appContext,
                        GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE,
                    )
                    val setupWraithDisabled = StockLauncherResolver.isPackageDisabled(
                        appContext,
                        GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE,
                    )
                    if (setupWraithInstalled && !setupWraithDisabled) {
                        val swOk = executePackageToggleWithSingleVerify(
                            pkg = GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE,
                            shouldDisable = true,
                            historyMode = MODE_HOME_PIN,
                        )
                        if (!swOk) {
                            _events.tryEmit(
                                CleanYourTvEvent.PackageToggleVerified(
                                    packageName = packageName,
                                    disabled = false,
                                    success = false,
                                ),
                            )
                            return@withLock
                        }
                    }
                }

                val ok = executePackageToggleWithSingleVerify(
                    pkg = packageName,
                    shouldDisable = shouldDisable,
                    historyMode = MODE_CUSTOM,
                )
                refreshPackagesViaAdbInternal()
                _events.tryEmit(
                    CleanYourTvEvent.PackageToggleVerified(
                        packageName = packageName,
                        disabled = shouldDisable,
                        success = ok,
                    ),
                )
            }
        }
    }

    fun applyCustomChanges(desiredDisabledMap: Map<String, Boolean>) {
        scope.launch {
            operationMutex.withLock {
                if (!ensureAdbConnectedAndLoaded()) {
                    _events.tryEmit(CleanYourTvEvent.AdbRequired)
                    return@withLock
                }

                val isPureGDefaultHome = isPuregLauncherDefaultHome()
                val activeKeyboards = ProtectedServicesPolicy.resolveActiveKeyboardPackages(appContext)
                val blockedStockLauncher = desiredDisabledMap.any { (pkg, wantDisable) ->
                    wantDisable && !GoogleTvRecoverySafetyPolicy.canDisableStockLauncher(pkg, isPureGDefaultHome)
                }
                val sanitizedStock = desiredDisabledMap.filter { (pkg, wantDisable) ->
                    !wantDisable || GoogleTvRecoverySafetyPolicy.canDisableStockLauncher(pkg, isPureGDefaultHome)
                }
                val sanitizedDesired = ProtectedServicesPolicy.filterProtectedDisableRequests(
                    desiredDisabledMap = sanitizedStock,
                    isProtected = { pkg ->
                        val isSys = _uiState.value.allPackages
                            .firstOrNull { it.packageName == pkg }
                            ?.isSystemApp ?: true
                        ProtectedServicesPolicy.isProtected(
                            packageName = pkg,
                            selfPackageName = appContext.packageName,
                            extraProtectedPackages = activeKeyboards,
                            isSystemPackage = isSys,
                        )
                    },
                )

                val launcherXInstalled = StockLauncherResolver.isPackageInstalled(
                    appContext,
                    GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE,
                )
                val launcherXDisabled = StockLauncherResolver.isPackageDisabled(
                    appContext,
                    GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE,
                )
                val setupWraithInstalled = StockLauncherResolver.isPackageInstalled(
                    appContext,
                    GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE,
                )
                val setupWraithDisabled = StockLauncherResolver.isPackageDisabled(
                    appContext,
                    GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE,
                )
                val currentItems = _uiState.value.allPackages
                val inventoryStates = currentItems.associate { it.packageName to it.isDisabled }
                val currentStates = GoogleTvRecoverySafetyPolicy.currentStatesIncludingActualRecoveryPackages(
                    inventoryStates = inventoryStates,
                    launcherXInstalled = launcherXInstalled,
                    launcherXDisabled = launcherXDisabled,
                    setupWraithInstalled = setupWraithInstalled,
                    setupWraithDisabled = setupWraithDisabled,
                )
                val plan = GoogleTvRecoverySafetyPolicy.planSafeCustomOperations(
                    currentDisabledStates = currentStates,
                    desiredDisabledMap = sanitizedDesired,
                )

                if (blockedStockLauncher) {
                    _events.tryEmit(CleanYourTvEvent.StockLauncherRequiresPureGDefault)
                    if (plan.operations.isEmpty()) {
                        return@withLock
                    }
                }

                if (plan.operations.isEmpty()) {
                    _events.tryEmit(CleanYourTvEvent.OperationCompleted(0, 0))
                    return@withLock
                }

                val targetPackages = plan.operations.map { it.packageName }.distinct()
                val isRestoreBatch = plan.operations.all { !it.shouldDisable }
                val beforeSnapshot = monitorController.captureSnapshot(adbEngine)

                var launcherXCurrentlyDisabled = launcherXDisabled

                var updated = 0
                var failed = 0
                var disabledLauncherXInBatch = false
                var setupWraithDisableFailed = false
                plan.operations.forEachIndexed { index, op ->
                    _uiState.update {
                        it.copy(progress = OperationProgress(index + 1, plan.operations.size, op.packageName))
                    }
                    if (GoogleTvRecoverySafetyPolicy.shouldSkipLauncherXDisableAfterSetupWraithFailure(
                            setupWraithDisableFailed = setupWraithDisableFailed,
                            operation = op,
                        )
                    ) {
                        failed++
                        return@forEachIndexed
                    }
                    if (!op.shouldDisable &&
                        GoogleTvRecoverySafetyPolicy.shouldSkipSetupWraithEnable(
                            packageName = op.packageName,
                            isLauncherXInstalled = launcherXInstalled,
                            isLauncherXCurrentlyDisabled = launcherXCurrentlyDisabled,
                        )
                    ) {
                        return@forEachIndexed
                    }

                    val historyMode = if (op.shouldDisable && op.packageName in plan.autoDisabledCompanionPackages) {
                        MODE_HOME_PIN
                    } else {
                        MODE_CUSTOM
                    }
                    if (executePackageToggleWithSingleVerify(op.packageName, op.shouldDisable, historyMode)) {
                        updated++
                        if (op.packageName == GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE) {
                            launcherXCurrentlyDisabled = op.shouldDisable
                            if (op.shouldDisable) {
                                disabledLauncherXInBatch = true
                            }
                        }
                    } else {
                        failed++
                        if (op.shouldDisable &&
                            op.packageName == GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE
                        ) {
                            setupWraithDisableFailed = true
                        }
                    }
                }

                if (disabledLauncherXInBatch &&
                    !isPuregLauncherDefaultHome()
                ) {
                    setPureGAsSystemHomeActivity()
                }

                _uiState.update { it.copy(progress = null) }
                refreshPackagesViaAdbInternal()
                if (updated > 0) {
                    delay(POST_DEBLOAT_SETTLE_MS)
                    val afterSnapshot = monitorController.captureSnapshot(adbEngine)
                    val report = SystemTelemetryParser.buildDebloatImpactReport(
                        before = beforeSnapshot,
                        after = afterSnapshot,
                        targetPackages = targetPackages,
                        isRestoreOperation = isRestoreBatch,
                    )
                    _uiState.update { it.copy(lastImpactReport = report) }
                }
                _events.tryEmit(CleanYourTvEvent.OperationCompleted(updated, failed))
            }
        }
    }

    fun restoreAllPackages() {
        scope.launch {
            operationMutex.withLock {
                if (!ensureAdbConnectedAndLoaded()) {
                    _events.tryEmit(CleanYourTvEvent.AdbRequired)
                    return@withLock
                }

                val targetsToRestore = collectPackagesToRestore()
                val beforeSnapshot = monitorController.captureSnapshot(adbEngine)
                val (updated, failed) = executeSafeRestoreBatch(targetsToRestore)
                refreshPackagesViaAdbInternal()
                if (updated > 0) {
                    delay(POST_DEBLOAT_SETTLE_MS)
                    val afterSnapshot = monitorController.captureSnapshot(adbEngine)
                    val report = SystemTelemetryParser.buildDebloatImpactReport(
                        before = beforeSnapshot,
                        after = afterSnapshot,
                        targetPackages = targetsToRestore,
                        isRestoreOperation = true,
                    )
                    _uiState.update { it.copy(lastImpactReport = report) }
                }
                _events.tryEmit(CleanYourTvEvent.OperationCompleted(updated, failed))
            }
        }
    }

    fun restoreStockLauncher(reactivateAll: Boolean) {
        scope.launch {
            operationMutex.withLock {
                if (adbEngine.status.value != AdbConnectionStatus.CONNECTED) {
                    val status = adbEngine.connectAndAutoGrant()
                    if (status != AdbConnectionStatus.CONNECTED) {
                        _restoreEvents.tryEmit(CleanYourTvEvent.StockRestoreRequiresAdb)
                        return@withLock
                    }
                }

                if (reactivateAll) {
                    if (_uiState.value.allPackages.isEmpty()) {
                        refreshPackagesViaAdbInternal()
                    }
                    executeSafeRestoreBatch(collectPackagesToRestore())
                }

                val stock = StockLauncherResolver.resolveStockLauncher(appContext)
                if (stock == null) {
                    if (reactivateAll) {
                        refreshPackagesViaAdbInternal()
                    }
                    _restoreEvents.tryEmit(CleanYourTvEvent.StockRestoreRequiresAdb)
                    return@withLock
                }

                val launcherXInstalled = StockLauncherResolver.isPackageInstalled(
                    appContext,
                    GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE,
                )
                var launcherXCurrentlyDisabled = StockLauncherResolver.isPackageDisabled(
                    appContext,
                    GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE,
                )

                val homePinPackages = if (!reactivateAll) {
                    historyStore.entries.value
                        .filter { it.mode == MODE_HOME_PIN }
                        .map { it.packageName }
                } else {
                    emptyList()
                }
                val orderedPackages = (listOf(stock.packageName) +
                    homePinPackages.filterNot { it == GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE } +
                    homePinPackages.filter { it == GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE }
                    ).distinct()

                var enabledAnyHomePkg = false
                var stockLauncherEnabled = !StockLauncherResolver.isPackageDisabled(appContext, stock.packageName)
                for (pkg in orderedPackages) {
                    if (GoogleTvRecoverySafetyPolicy.shouldSkipSetupWraithEnable(
                            packageName = pkg,
                            isLauncherXInstalled = launcherXInstalled,
                            isLauncherXCurrentlyDisabled = launcherXCurrentlyDisabled,
                        )
                    ) {
                        continue
                    }
                    if (executePackageToggleWithSingleVerify(pkg, shouldDisable = false, historyMode = MODE_HOME_PIN)) {
                        enabledAnyHomePkg = true
                        if (pkg == stock.packageName) {
                            stockLauncherEnabled = true
                        }
                        if (pkg == GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE) {
                            launcherXCurrentlyDisabled = false
                        }
                    }
                }

                if (!stockLauncherEnabled) {
                    if (reactivateAll || enabledAnyHomePkg) {
                        refreshPackagesViaAdbInternal()
                    }
                    _restoreEvents.tryEmit(CleanYourTvEvent.StockRestoreRequiresAdb)
                    return@withLock
                }

                val setHomeResult = adbEngine.executeWhitelisted(
                    AdbCommandWhitelist.AllowedAdbCommand.SetHomeActivity(stock.componentName),
                )
                if (reactivateAll || enabledAnyHomePkg) {
                    refreshPackagesViaAdbInternal()
                }
                if (isShellOperationSucceeded(setHomeResult, expectedStateKeyword = null)) {
                    _restoreEvents.tryEmit(CleanYourTvEvent.StockRestored(stock.packageName))
                } else {
                    _restoreEvents.tryEmit(CleanYourTvEvent.StockRestoreRequiresAdb)
                }
            }
        }
    }

    /**
     * Versão síncrona para invocação via ponte IPC (retorna true se o restore teve sucesso).
     */
    suspend fun restoreStockLauncherSync(
        reactivateAll: Boolean,
        targetLauncherPackage: String? = null,
    ): Boolean {
        targetLauncherPackage?.let { setPreferredHostLauncherPackage(it) }
        return operationMutex.withLock {
            if (_uiState.value.adbStatus != AdbConnectionStatus.CONNECTED) {
                val status = adbEngine.connectAndAutoGrant()
                if (status != AdbConnectionStatus.CONNECTED) return@withLock false
            }
            if (reactivateAll) {
                executeSafeRestoreBatch(collectPackagesToRestore())
            }
            val stock = StockLauncherResolver.resolveStockLauncher(appContext) ?: return@withLock false
            val launcherXInstalled = StockLauncherResolver.isPackageInstalled(
                appContext,
                GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE,
            )
            var launcherXCurrentlyDisabled = StockLauncherResolver.isPackageDisabled(
                appContext,
                GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE,
            )
            val homePinPackages = if (!reactivateAll) {
                historyStore.entries.value
                    .filter { it.mode == MODE_HOME_PIN }
                    .map { it.packageName }
            } else {
                emptyList()
            }
            val orderedPackages = (listOf(stock.packageName) +
                homePinPackages.filterNot { it == GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE } +
                homePinPackages.filter { it == GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE }
                ).distinct()
            var stockLauncherEnabled = !StockLauncherResolver.isPackageDisabled(appContext, stock.packageName)
            for (pkg in orderedPackages) {
                if (GoogleTvRecoverySafetyPolicy.shouldSkipSetupWraithEnable(
                        packageName = pkg,
                        isLauncherXInstalled = launcherXInstalled,
                        isLauncherXCurrentlyDisabled = launcherXCurrentlyDisabled,
                    )
                ) {
                    continue
                }
                if (executePackageToggleWithSingleVerify(pkg, shouldDisable = false, historyMode = MODE_HOME_PIN)) {
                    if (pkg == stock.packageName) stockLauncherEnabled = true
                    if (pkg == GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE) launcherXCurrentlyDisabled = false
                }
            }
            if (!stockLauncherEnabled) return@withLock false
            val setHomeResult = adbEngine.executeWhitelisted(
                AdbCommandWhitelist.AllowedAdbCommand.SetHomeActivity(stock.componentName),
            )
            refreshPackagesViaAdbInternal()
            isShellOperationSucceeded(setHomeResult, expectedStateKeyword = null)
        }
    }

    /**
     * Define a PureG Launcher como launcher principal via ADB (e desativa bloqueadores concorrentes se necessário).
     */
    fun pinPureGAsHomeLauncher() {
        scope.launch {
            val result = pinPureGAsHomeLauncherInternal(
                preferredHostLauncherPackage,
                approvalWaitTimeoutMs = CleanYourTvBridgeServerPolicy.INTERACTIVE_APPROVAL_WAIT_TIMEOUT_MS,
            )
            if (result.requiresAdb) {
                _homePinEvents.tryEmit(CleanYourTvEvent.HomeButtonPinRequiresAdb)
            } else if (result.success) {
                _homePinEvents.tryEmit(CleanYourTvEvent.HomeButtonPinned(result.componentName))
            } else {
                _homePinEvents.tryEmit(CleanYourTvEvent.HomeButtonPinFailed(result.errorDetail ?: "HOME_RESOLVE_FAILED"))
            }
        }
    }

    suspend fun pinPureGAsHomeLauncherSync(
        targetLauncherPackage: String? = null,
        explicitComponent: String? = null,
    ): Boolean {
        return pinPureGAsHomeLauncherInternal(
            targetLauncherPackage = targetLauncherPackage,
            explicitComponent = explicitComponent,
            approvalWaitTimeoutMs = CleanYourTvBridgeServerPolicy.INTERACTIVE_APPROVAL_WAIT_TIMEOUT_MS,
        ).success
    }

    private data class HomePinOutcome(
        val success: Boolean,
        val requiresAdb: Boolean = false,
        val componentName: String = "",
        val errorDetail: String? = null,
    )

    private suspend fun pinPureGAsHomeLauncherInternal(
        targetLauncherPackage: String? = null,
        explicitComponent: String? = null,
        approvalWaitTimeoutMs: Int = CleanYourTvBridgeServerPolicy.INTERACTIVE_APPROVAL_WAIT_TIMEOUT_MS,
    ): HomePinOutcome = operationMutex.withLock {
        val launcherInfo = LauncherCompanionLocator.inspectLauncher(
            appContext,
            targetLauncherPackage ?: preferredHostLauncherPackage,
        ) ?: return@withLock HomePinOutcome(success = false, errorDetail = "PUREG_LAUNCHER_NOT_FOUND")

        if (adbEngine.status.value != AdbConnectionStatus.CONNECTED) {
            val status = adbEngine.connectAndAutoGrant(approvalWaitTimeoutMs = approvalWaitTimeoutMs)
            if (status != AdbConnectionStatus.CONNECTED) {
                return@withLock HomePinOutcome(success = false, requiresAdb = true)
            }
        }

        val competingPackages = StockLauncherResolver.resolveCompetingActiveHomePackages(appContext)
        for (pkg in competingPackages) {
            val disabled = executePackageToggleWithSingleVerify(
                pkg = pkg,
                shouldDisable = true,
                historyMode = MODE_HOME_PIN,
            )
            if (!disabled && pkg == GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE) {
                return@withLock HomePinOutcome(success = false, errorDetail = "SETUPWRAITH_DISABLE_FAILED")
            }
        }

        val targetComponent = explicitComponent?.takeIf { it.isNotBlank() }
            ?: launcherInfo.homeActivityComponent
            ?: "${launcherInfo.packageName}/io.pureg.launcher.MainActivity"
        val setHomeRes = adbEngine.executeWhitelisted(
            AdbCommandWhitelist.AllowedAdbCommand.SetHomeActivity(targetComponent),
        )
        refreshPackagesViaAdbInternal()

        val resolvedDefault = LauncherCompanionLocator.resolveCurrentDefaultHomePackage(appContext)
        return@withLock if (isShellOperationSucceeded(setHomeRes, expectedStateKeyword = null) &&
            resolvedDefault == launcherInfo.packageName
        ) {
            HomePinOutcome(success = true, componentName = targetComponent)
        } else {
            val errMsg = setHomeRes.exceptionOrNull()?.message
                ?: resolvedDefault
                ?: setHomeRes.getOrNull().orEmpty().ifBlank { "HOME_RESOLVE_FAILED" }
            HomePinOutcome(success = false, errorDetail = errMsg)
        }
    }

    /**
     * Auto-reparação silenciosa (sem janela de autorização RSA): se `launcherx` estiver
     * desativado enquanto `setupwraith` permanece ativo e a ameaçar o intent `HOME`,
     * desativa `setupwraith` e restabelece a PureG Launcher como Home predefinida.
     */
    suspend fun repairGoogleTvRecoveryConflictSilently(targetLauncherPackage: String? = null): Boolean =
        recoveryRepairMutex.withLock {
            if (!StockLauncherResolver.isGoogleTvRecoveryConflict(appContext)) {
                return@withLock false
            }
            val verifiedLauncher = LauncherCompanionLocator.findVerifiedLauncherPackage(
                appContext,
                targetLauncherPackage ?: preferredHostLauncherPackage,
            ) ?: return@withLock false
            val resolvedHomePkg = LauncherCompanionLocator.resolveCurrentDefaultHomePackage(appContext)
            val isHijackedBySetupWraith = resolvedHomePkg == GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE
            val isPureGDefaultHome = resolvedHomePkg == verifiedLauncher
            if (!isHijackedBySetupWraith && !isPureGDefaultHome) {
                return@withLock false
            }

            if (adbEngine.status.value != AdbConnectionStatus.CONNECTED) {
                val status = adbEngine.connectAndAutoGrant(
                    approvalWaitTimeoutMs = CleanYourTvBridgeServerPolicy.SILENT_APPROVAL_WAIT_TIMEOUT_MS,
                )
                if (status != AdbConnectionStatus.CONNECTED) {
                    return@withLock false
                }
            }

            val disabled = executePackageToggleWithSingleVerify(
                pkg = GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE,
                shouldDisable = true,
                historyMode = MODE_HOME_PIN,
            )
            if (!disabled) {
                return@withLock false
            }

            if (isHijackedBySetupWraith) {
                setPureGAsSystemHomeActivity(verifiedLauncher)
            }
            if (_uiState.value.allPackages.isNotEmpty()) {
                refreshPackagesViaAdbInternal()
            }
            true
        }

    suspend fun grantReadTvListingsToLauncherSync(targetLauncherPackage: String? = null): Boolean {
        val verifiedLauncher = LauncherCompanionLocator.findVerifiedLauncherPackage(
            appContext,
            targetLauncherPackage ?: preferredHostLauncherPackage,
        ) ?: return false
        val alreadyGranted = appContext.packageManager.checkPermission(
            READ_TV_LISTINGS_PERMISSION,
            verifiedLauncher,
        ) == PackageManager.PERMISSION_GRANTED
        if (alreadyGranted) return true

        if (adbEngine.status.value != AdbConnectionStatus.CONNECTED) {
            val status = adbEngine.connectAndAutoGrant(
                approvalWaitTimeoutMs = CleanYourTvBridgeServerPolicy.INTERACTIVE_APPROVAL_WAIT_TIMEOUT_MS,
            )
            if (status != AdbConnectionStatus.CONNECTED) return false
        }
        adbEngine.executeWhitelisted(
            AdbCommandWhitelist.AllowedAdbCommand.GrantReadTvListings(verifiedLauncher),
        )
        val grantedNow = appContext.packageManager.checkPermission(
            READ_TV_LISTINGS_PERMISSION,
            verifiedLauncher,
        ) == PackageManager.PERMISSION_GRANTED
        refreshSystemFlags()
        return grantedNow
    }

    fun grantReadTvListingsToLauncher() {
        scope.launch {
            val granted = grantReadTvListingsToLauncherSync()
            _events.tryEmit(
                if (granted) {
                    CleanYourTvEvent.TvListingsPermissionGranted
                } else {
                    CleanYourTvEvent.AdbRequired
                },
            )
        }
    }

    internal suspend fun grantRestrictedSettingsDetailed(
        targetLauncherPackage: String? = null,
    ): RestrictedSettingsGrantResult {
        val verifiedLauncher = LauncherCompanionLocator.findVerifiedLauncherPackage(
            appContext,
            targetLauncherPackage ?: preferredHostLauncherPackage,
        ) ?: return RestrictedSettingsGrantResult.LauncherNotFound

        if (adbEngine.status.value != AdbConnectionStatus.CONNECTED) {
            val status = adbEngine.connectAndAutoGrant(
                approvalWaitTimeoutMs = CleanYourTvBridgeServerPolicy.INTERACTIVE_APPROVAL_WAIT_TIMEOUT_MS,
            )
            if (status != AdbConnectionStatus.CONNECTED) {
                return RestrictedSettingsGrantResult.AdbRequired
            }
        }
        val setResult = adbEngine.executeWhitelisted(
            AdbCommandWhitelist.AllowedAdbCommand.SetAppOpMode(
                packageName = verifiedLauncher,
                appOp = AdbCommandWhitelist.AppOp.ACCESS_RESTRICTED_SETTINGS,
                mode = AdbCommandWhitelist.AppOpMode.ALLOW,
            ),
        )
        if (setResult.isFailure) {
            val detail = setResult.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
                ?: setResult.exceptionOrNull()?.javaClass?.simpleName
                ?: "ADB error"
            return RestrictedSettingsGrantResult.Failed(detail)
        }
        if (!isShellOperationSucceeded(setResult, expectedStateKeyword = null)) {
            val detail = setResult.getOrNull()?.trim()?.take(120)?.ifBlank { null }
                ?: "appops set failed"
            return RestrictedSettingsGrantResult.Failed(detail)
        }

        val checkResult = adbEngine.executeWhitelisted(
            AdbCommandWhitelist.AllowedAdbCommand.GetAppOpMode(
                packageName = verifiedLauncher,
                appOp = AdbCommandWhitelist.AppOp.ACCESS_RESTRICTED_SETTINGS,
            ),
        )
        val checkOutput = checkResult.getOrNull()?.trim().orEmpty()
        val allowedNow = isExplicitAppOpAllowConfirmed(checkOutput)
        refreshSystemFlags()
        if (allowedNow) {
            return RestrictedSettingsGrantResult.Granted
        }
        if (checkResult.isFailure) {
            val detail = checkResult.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
                ?: "appops get failed"
            return RestrictedSettingsGrantResult.Failed(detail)
        }
        if (!isShellOperationSucceeded(checkResult, expectedStateKeyword = null)) {
            return RestrictedSettingsGrantResult.Failed(checkOutput.take(120).ifBlank { "appops get error" })
        }
        val detail = checkOutput.take(120).ifBlank { "appops get sem confirmação de allow" }
        return RestrictedSettingsGrantResult.Failed(detail)
    }

    suspend fun grantRestrictedSettingsToLauncherSync(targetLauncherPackage: String? = null): Boolean {
        return grantRestrictedSettingsDetailed(targetLauncherPackage) is RestrictedSettingsGrantResult.Granted
    }

    fun grantRestrictedSettingsToLauncher() {
        scope.launch {
            val event = when (val result = grantRestrictedSettingsDetailed()) {
                RestrictedSettingsGrantResult.Granted -> CleanYourTvEvent.RestrictedSettingsGranted
                RestrictedSettingsGrantResult.LauncherNotFound ->
                    CleanYourTvEvent.RestrictedSettingsLauncherMissing
                RestrictedSettingsGrantResult.AdbRequired -> CleanYourTvEvent.AdbRequired
                is RestrictedSettingsGrantResult.Failed ->
                    CleanYourTvEvent.RestrictedSettingsFailed(result.detail)
            }
            _events.tryEmit(event)
        }
    }

    fun repairRecoveryConflictNow() {
        scope.launch {
            val repaired = repairGoogleTvRecoveryConflictSilently()
            refreshSystemFlags()
            _events.tryEmit(
                if (repaired) {
                    CleanYourTvEvent.RecoveryConflictRepaired
                } else {
                    CleanYourTvEvent.RecoveryConflictNotNeeded
                },
            )
        }
    }

    private suspend fun executeVerifiedBatch(
        targets: List<String>,
        shouldDisable: Boolean,
        historyMode: String,
    ): BatchExecutionResult {
        val activeKeyboards = ProtectedServicesPolicy.resolveActiveKeyboardPackages(appContext)
        val filteredTargets = if (shouldDisable) {
            ProtectedServicesPolicy.filterProtectedPackages(
                candidates = targets,
                selfPackageName = appContext.packageName,
                extraProtectedPackages = activeKeyboards,
            )
        } else {
            targets
        }

        if (filteredTargets.isEmpty()) return BatchExecutionResult(0, 0, verifiedStates = null)

        val attempted = ArrayList<String>(filteredTargets.size)
        filteredTargets.forEachIndexed { index, pkg ->
            _uiState.update {
                it.copy(progress = OperationProgress(index + 1, filteredTargets.size, pkg))
            }
            val cmd = if (shouldDisable) {
                AdbCommandWhitelist.AllowedAdbCommand.DisablePackageForUser0(pkg)
            } else {
                AdbCommandWhitelist.AllowedAdbCommand.EnablePackage(pkg)
            }
            val res = adbEngine.executeWhitelisted(cmd)
            val expectedWord = if (shouldDisable) "disabled" else "enabled"
            if (isShellOperationSucceeded(res, expectedStateKeyword = expectedWord)) {
                attempted.add(pkg)
            }
        }

        // Validação real obrigatória após lote via pm list packages -d / -e
        val verifiedStates = adbEngine.queryVerifiedPackageStates().getOrNull()
        var confirmedCount = 0
        var failedCount = 0

        for (pkg in filteredTargets) {
            val isConfirmed = if (verifiedStates != null) {
                if (shouldDisable) {
                    pkg in verifiedStates.disabledPackages && pkg !in verifiedStates.enabledPackages
                } else {
                    pkg in verifiedStates.enabledPackages && pkg !in verifiedStates.disabledPackages
                }
            } else {
                pkg in attempted
            }

            if (isConfirmed) {
                confirmedCount++
                if (shouldDisable) {
                    historyStore.recordDisabled(pkg, mode = historyMode)
                } else {
                    historyStore.removeRestored(pkg)
                }
            } else {
                failedCount++
            }
        }

        _uiState.update { it.copy(progress = null) }
        return BatchExecutionResult(
            confirmedCount = confirmedCount,
            failedCount = failedCount,
            verifiedStates = verifiedStates,
        )
    }

    private suspend fun executeSafeRestoreBatch(rawCandidates: List<String>): Pair<Int, Int> {
        val toRestore = planSafeRestoreCandidates(rawCandidates)
        val launcherXInstalled = StockLauncherResolver.isPackageInstalled(
            appContext,
            GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE,
        )
        var launcherXCurrentlyDisabled = StockLauncherResolver.isPackageDisabled(
            appContext,
            GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE,
        )

        var updated = 0
        var failed = 0
        toRestore.forEachIndexed { index, pkg ->
            _uiState.update {
                it.copy(progress = OperationProgress(index + 1, toRestore.size, pkg))
            }
            if (GoogleTvRecoverySafetyPolicy.shouldSkipSetupWraithEnable(
                    packageName = pkg,
                    isLauncherXInstalled = launcherXInstalled,
                    isLauncherXCurrentlyDisabled = launcherXCurrentlyDisabled,
                )
            ) {
                return@forEachIndexed
            }
            if (executePackageToggleWithSingleVerify(pkg, shouldDisable = false, historyMode = MODE_SAFE)) {
                updated++
                if (pkg == GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE) {
                    launcherXCurrentlyDisabled = false
                }
            } else {
                failed++
            }
        }
        _uiState.update { it.copy(progress = null) }
        return updated to failed
    }

    private suspend fun executePackageToggleWithSingleVerify(
        pkg: String,
        shouldDisable: Boolean,
        historyMode: String,
    ): Boolean {
        val cmd = if (shouldDisable) {
            AdbCommandWhitelist.AllowedAdbCommand.DisablePackageForUser0(pkg)
        } else {
            AdbCommandWhitelist.AllowedAdbCommand.EnablePackage(pkg)
        }
        val res = adbEngine.executeWhitelisted(cmd)
        val expectedWord = if (shouldDisable) "disabled" else "enabled"
        if (!isShellOperationSucceeded(res, expectedStateKeyword = expectedWord)) {
            return false
        }

        // Validação real obrigatória após o comando (`pm list packages -d / -e`)
        val verified = adbEngine.verifyPackageDisabledState(pkg, expectedDisabled = shouldDisable)
        if (verified) {
            if (shouldDisable) {
                historyStore.recordDisabled(pkg, mode = historyMode)
            } else {
                historyStore.removeRestored(pkg)
            }
        }
        return verified
    }

    private fun isPuregLauncherDefaultHome(): Boolean {
        return LauncherCompanionLocator.inspectLauncher(
            appContext,
            preferredHostLauncherPackage,
        )?.isDefaultHome == true
    }

    private fun puregHomeComponentName(explicitLauncherPackage: String? = null): String {
        val pkg = LauncherCompanionLocator.findVerifiedLauncherPackage(
            appContext,
            explicitLauncherPackage ?: preferredHostLauncherPackage,
        ) ?: ProtectedServicesPolicy.PUREG_BASE_PACKAGE
        return LauncherCompanionLocator.resolveHomeActivityComponent(appContext, pkg)
            ?: "$pkg/io.pureg.launcher.MainActivity"
    }

    private suspend fun setPureGAsSystemHomeActivity(explicitLauncherPackage: String? = null): Result<String> {
        return adbEngine.executeWhitelisted(
            AdbCommandWhitelist.AllowedAdbCommand.SetHomeActivity(puregHomeComponentName(explicitLauncherPackage)),
        )
    }

    private fun planSafeRestoreCandidates(candidates: List<String>): List<String> {
        val launcherXInstalled = StockLauncherResolver.isPackageInstalled(
            appContext,
            GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE,
        )
        val launcherXDisabled = StockLauncherResolver.isPackageDisabled(
            appContext,
            GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE,
        )
        return GoogleTvRecoverySafetyPolicy.planSafeRestorePackages(
            candidates = candidates,
            isLauncherXInstalled = launcherXInstalled,
            isLauncherXDisabled = launcherXDisabled,
            knownStockLauncherPackages = StockLauncherResolver.KNOWN_STOCK_LAUNCHER_PACKAGES,
        )
    }

    private suspend fun ensureAdbConnectedAndLoaded(): Boolean {
        if (adbEngine.status.value != AdbConnectionStatus.CONNECTED) {
            val status = adbEngine.connectAndAutoGrant()
            if (status != AdbConnectionStatus.CONNECTED) {
                return false
            }
            return refreshPackagesViaAdbInternal()
        }
        if (_uiState.value.allPackages.isEmpty()) {
            return refreshPackagesViaAdbInternal()
        }
        return true
    }

    private fun isShellOperationSucceeded(
        result: Result<String>,
        expectedStateKeyword: String?,
    ): Boolean {
        val output = result.getOrNull() ?: return false
        val lower = output.lowercase(Locale.ROOT)
        if ("exception" in lower ||
            "error:" in lower ||
            "failure" in lower ||
            "unknown package" in lower ||
            "cannot change component state" in lower ||
            "securityexception" in lower ||
            "killed" in lower
        ) {
            return false
        }
        if (expectedStateKeyword != null && lower.isNotBlank() && expectedStateKeyword !in lower) {
            // Se houve output explícito mas não indica o estado esperado nem "new state", falha fechado
            if ("new state" !in lower) {
                return false
            }
        }
        return true
    }

    private fun collectPackagesToRestore(): List<String> {
        val fromHistory = historyStore.recordedPackages()
        val fromCurrentDisabled = _uiState.value.allPackages
            .filter { it.isDisabled }
            .map { it.packageName }
        return (fromHistory + fromCurrentDisabled).distinct()
    }

    private fun recomputePackageRecommendations() {
        val current = _uiState.value
        if (current.allPackages.isEmpty()) return
        val installed = current.allPackages.map { it.packageName }.toSet()
        val disabledSet = current.allPackages.filter { it.isDisabled }.mapTo(HashSet()) { it.packageName }
        val metaMap = current.allPackages.associate { item ->
            item.packageName to PackageLocalMeta(
                label = item.displayName,
                activityName = item.activityName,
                isSystemApp = item.isSystemApp,
                isEnabled = !item.isDisabled,
            )
        }
        applyInventorySnapshot(
            installedPackages = installed,
            disabledSet = disabledSet,
            metaByPackage = metaMap,
        )
    }

    private suspend fun loadPackageMetaMap(packages: Set<String>?): Map<String, PackageLocalMeta> {
        return withContext(Dispatchers.IO) {
            val pm = appContext.packageManager
            val flags = PackageManager.MATCH_DISABLED_COMPONENTS or PackageManager.MATCH_UNINSTALLED_PACKAGES
            val result = HashMap<String, PackageLocalMeta>()

            if (packages == null) {
                val installed = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(flags.toLong()))
                    } else {
                        @Suppress("DEPRECATION")
                        pm.getInstalledApplications(flags)
                    }
                }.getOrDefault(emptyList())

                for (info in installed) {
                    val label = runCatching { pm.getApplicationLabel(info).toString().trim() }.getOrNull()
                    val isSys = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
                        (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
                    val act = pm.getLeanbackLaunchIntentForPackage(info.packageName)?.component?.className
                        ?: pm.getLaunchIntentForPackage(info.packageName)?.component?.className
                        ?: ""
                    result[info.packageName] = PackageLocalMeta(
                        label = CleanCategoryCatalog.resolveFriendlyName(label, info.packageName),
                        activityName = act,
                        isSystemApp = isSys,
                        isEnabled = info.enabled,
                    )
                }
                return@withContext result
            }

            for (pkg in packages) {
                val info = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(flags.toLong()))
                    } else {
                        @Suppress("DEPRECATION")
                        pm.getApplicationInfo(pkg, flags)
                    }
                }.getOrNull()
                if (info != null) {
                    val label = runCatching { pm.getApplicationLabel(info).toString().trim() }.getOrNull()
                    val isSys = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
                        (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
                    val act = pm.getLeanbackLaunchIntentForPackage(pkg)?.component?.className
                        ?: pm.getLaunchIntentForPackage(pkg)?.component?.className
                        ?: ""
                    result[pkg] = PackageLocalMeta(
                        label = CleanCategoryCatalog.resolveFriendlyName(label, pkg),
                        activityName = act,
                        isSystemApp = isSys,
                        isEnabled = info.enabled,
                    )
                }
            }
            result
        }
    }

    private fun checkWriteSecureSettings(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.WRITE_SECURE_SETTINGS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun checkReadTvListings(): Boolean {
        return LauncherCompanionLocator.inspectLauncher(
            appContext,
            preferredHostLauncherPackage,
        )?.hasReadTvListings == true
    }

    companion object {
        const val MODE_HOME_PIN = "HOME_PIN"
        const val MODE_SAFE = "SAFE"
        const val MODE_HARD = "HARD"
        const val MODE_CUSTOM = "CUSTOM"
        private const val POST_DEBLOAT_SETTLE_MS = 1_500L
        private const val READ_TV_LISTINGS_PERMISSION = "android.permission.READ_TV_LISTINGS"

        internal fun isExplicitAppOpAllowConfirmed(rawOutput: String?): Boolean {
            val output = rawOutput?.trim().orEmpty()
            if (output.isEmpty()) return false
            val allowLineRegex = Regex("(?i)(?:^|[:\\s])allow\\s*;?\\s*$")
            return output.lineSequence().any { line ->
                val normalized = line.trim().trimEnd(';').trim()
                normalized.equals("allow", ignoreCase = true) || allowLineRegex.containsMatchIn(normalized)
            }
        }
    }
}
