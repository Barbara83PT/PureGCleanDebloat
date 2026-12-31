package io.pureg.cleanyourtv.ui

import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import io.pureg.cleanyourtv.R
import io.pureg.cleanyourtv.adb.AdbConnectionStatus
import io.pureg.cleanyourtv.bridge.CleanYourTvBridgeContract
import io.pureg.cleanyourtv.cleanyourtv.CleanCategory
import io.pureg.cleanyourtv.cleanyourtv.CleanCategoryCatalog
import io.pureg.cleanyourtv.cleanyourtv.CleanCategoryGroup
import io.pureg.cleanyourtv.cleanyourtv.CleanPresetMode
import io.pureg.cleanyourtv.cleanyourtv.CleanYourTvParser
import io.pureg.cleanyourtv.cleanyourtv.ManagedPackageItem
import io.pureg.cleanyourtv.cleanyourtv.TargetDeviceSpec
import io.pureg.cleanyourtv.core.R as CoreR
import io.pureg.cleanyourtv.system.LauncherCompanionLocator
import io.pureg.cleanyourtv.ui.components.PureGActionRowCard
import io.pureg.cleanyourtv.ui.components.PureGFilterChip
import io.pureg.cleanyourtv.ui.components.PureGGlassDialogSurface
import io.pureg.cleanyourtv.ui.components.PureGLinearProgressBar
import io.pureg.cleanyourtv.ui.components.PureGSectionCard
import io.pureg.cleanyourtv.ui.components.PureGStatusPill
import io.pureg.cleanyourtv.ui.components.PureGTvDialog
import io.pureg.cleanyourtv.ui.components.PureGTvTextField
import io.pureg.cleanyourtv.ui.components.verticalFadingEdges
import io.pureg.cleanyourtv.ui.theme.LocalPureGVisualScheme
import io.pureg.cleanyourtv.ui.theme.LocalUltraLightMode
import io.pureg.cleanyourtv.ui.theme.TvFocusDefaults
import io.pureg.cleanyourtv.updater.GitHubUpdaterController
import io.pureg.cleanyourtv.updater.UpdatePhase
import java.text.DateFormat
import java.util.Date
import java.util.Locale

internal object CompanionUiHelpers {
    /**
     * Resolve o subtítulo do cartão «Fixar PureG Launcher no Botão Home» refletindo
     * o estado real do ADB e da launcher predefinida.
     */
    fun resolvePinHomeSubtitleRes(
        isPureGDefaultHome: Boolean,
        adbStatus: AdbConnectionStatus,
    ): Int = when {
        isPureGDefaultHome -> CoreR.string.debloat_pureg_default_home_badge
        adbStatus == AdbConnectionStatus.CONNECTED -> R.string.companion_pin_pureg_home_adb_ready
        else -> CoreR.string.home_button_adb_required
    }

    /**
     * Formata rótulo de ação do rodapé em pt-PT com pluralização correta (`1 app` vs `N apps`).
     */
    fun formatCleanActionLabelPt(selectedCount: Int, isDisabledView: Boolean): String {
        val verb = if (isDisabledView) "Reativar" else "Desativar"
        val noun = if (selectedCount == 1) "app" else "apps"
        return "$verb $selectedCount $noun"
    }
}

private enum class CompanionTab(val key: String) {
    CLEAN(CleanYourTvBridgeContract.TAB_OVERVIEW),
    MONITOR(CleanYourTvBridgeContract.TAB_MONITOR),
    HOME(CleanYourTvBridgeContract.TAB_HOME),
    ADB_UPDATES(CleanYourTvBridgeContract.TAB_ADB),
    ;

    companion object {
        fun fromKey(key: String?): CompanionTab = when (key) {
            CleanYourTvBridgeContract.TAB_MONITOR -> MONITOR
            CleanYourTvBridgeContract.TAB_HOME -> HOME
            CleanYourTvBridgeContract.TAB_ADB -> ADB_UPDATES
            CleanYourTvBridgeContract.TAB_OVERVIEW,
            CleanYourTvBridgeContract.TAB_PACKAGES,
            -> CLEAN
            else -> CLEAN
        }
    }
}

@Composable
fun CleanYourTvAppScreen(
    controller: CleanYourTvController,
    updaterController: GitHubUpdaterController,
    initialTabKey: String = CleanYourTvBridgeContract.TAB_OVERVIEW,
    onRegisterBackHandler: ((() -> Boolean)?) -> Unit = {},
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by controller.uiState.collectAsStateWithLifecycle()
    val monitorState by controller.monitorController.uiState.collectAsStateWithLifecycle()
    val updaterState by updaterController.uiState.collectAsStateWithLifecycle()

    var activeTab by remember(initialTabKey) {
        mutableStateOf(CompanionTab.fromKey(initialTabKey))
    }

    // Amostragem de 2000 ms ativa exclusivamente no separador Monitor e com Activity em RESUMED
    DisposableEffect(activeTab, lifecycleOwner, controller) {
        if (activeTab != CompanionTab.MONITOR) {
            controller.monitorController.stopPolling()
            return@DisposableEffect onDispose { }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> controller.monitorController.startPolling(controller.adbEngine)
                Lifecycle.Event.ON_STOP -> controller.monitorController.stopPolling()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            controller.monitorController.startPolling(controller.adbEngine)
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            controller.monitorController.stopPolling()
        }
    }
    var activePreset by remember { mutableStateOf(CleanPresetMode.RECOMMENDED_SAFE) }
    var selectedPackages by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectionInitialized by remember { mutableStateOf(false) }

    var showAdbWizardDialog by remember { mutableStateOf(false) }
    var showRestoreStockDialog by remember { mutableStateOf(false) }
    var showInlineUpdatesPane by remember { mutableStateOf(false) }
    var restoreUpdatesEntryFocus by remember { mutableStateOf(false) }
    var restoreAdbWizardEntryFocus by remember { mutableStateOf(false) }
    var restoreStockEntryFocus by remember { mutableStateOf(false) }
    var restoreDangerEntryFocus by remember { mutableStateOf(false) }
    var isContentFocused by remember { mutableStateOf(false) }
    var lastBackHandledUptimeMs by remember { mutableLongStateOf(0L) }
    var consumedBackDown by remember { mutableStateOf(false) }
    var pendingDangerBatch by remember { mutableStateOf<Pair<Map<String, Boolean>, Int>?>(null) }
    val sidebarFocusRequesters = remember {
        CompanionNavItems.associate { it.key to FocusRequester() }
    }
    val primaryFocusRequester = sidebarFocusRequesters.getValue(CompanionNavItems.first().key)
    val cleanActiveTabFocusRequester = remember { FocusRequester() }
    val monitorFirstFocusRequester = remember { FocusRequester() }
    val homeFirstFocusRequester = remember { FocusRequester() }
    val restoreStockFocusRequester = remember { FocusRequester() }
    val adbFirstFocusRequester = remember { FocusRequester() }
    val inlineUpdatesFirstFocusRequester = remember { FocusRequester() }
    val updatesEntryFocusRequester = remember { FocusRequester() }
    val adbScrollState = rememberScrollState()

    val hasModalOpen = showAdbWizardDialog || showRestoreStockDialog || pendingDangerBatch != null

    val activeSidebarFocusRequester = sidebarFocusRequesters[activeTab.key] ?: primaryFocusRequester
    val activeContentFocusRequester = when (activeTab) {
        CompanionTab.CLEAN -> cleanActiveTabFocusRequester
        CompanionTab.MONITOR -> monitorFirstFocusRequester
        CompanionTab.HOME -> homeFirstFocusRequester
        CompanionTab.ADB_UPDATES -> if (showInlineUpdatesPane) {
            inlineUpdatesFirstFocusRequester
        } else {
            adbFirstFocusRequester
        }
    }

    val handleBackFromInlineUpdates = {
        showInlineUpdatesPane = false
        restoreUpdatesEntryFocus = true
    }

    fun handleCompanionBack(): Boolean {
        if (hasModalOpen) return false
        val now = SystemClock.uptimeMillis()
        if (now - lastBackHandledUptimeMs in 0L..120L) return true
        return when (
            CompanionUpdatesPolicy.resolveBackAction(
                activeTabKey = activeTab.key,
                isInlineUpdatesOpen = showInlineUpdatesPane,
                isContentFocused = isContentFocused,
            )
        ) {
            CompanionBackAction.CLOSE_INLINE_UPDATES -> {
                lastBackHandledUptimeMs = now
                handleBackFromInlineUpdates()
                true
            }
            CompanionBackAction.FOCUS_NAV_BAR -> {
                lastBackHandledUptimeMs = now
                isContentFocused = false
                runCatching { activeSidebarFocusRequester.requestFocus() }
                true
            }
            CompanionBackAction.CLOSE_APP -> {
                lastBackHandledUptimeMs = now
                isContentFocused = false
                onClose()
                true
            }
        }
    }

    DisposableEffect(onRegisterBackHandler, activeTab, showInlineUpdatesPane, isContentFocused, hasModalOpen) {
        onRegisterBackHandler { handleCompanionBack() }
        onDispose { onRegisterBackHandler(null) }
    }

    BackHandler(enabled = !hasModalOpen) {
        handleCompanionBack()
    }

    val backPreviewModifier = Modifier.onPreviewKeyEvent { keyEvent ->
        if (hasModalOpen) return@onPreviewKeyEvent false
        val isBackKey = keyEvent.key == Key.Back ||
            keyEvent.key == Key.Escape ||
            keyEvent.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_BACK ||
            keyEvent.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_ESCAPE
        if (!isBackKey) return@onPreviewKeyEvent false
        when (keyEvent.type) {
            KeyEventType.KeyDown -> {
                if (keyEvent.nativeKeyEvent.repeatCount == 0) {
                    consumedBackDown = handleCompanionBack()
                }
                consumedBackDown
            }
            KeyEventType.KeyUp -> {
                if (consumedBackDown) {
                    consumedBackDown = false
                    true
                } else {
                    false
                }
            }
            else -> false
        }
    }

    val actualDisabledCount = remember(state.allPackages) {
        CleanCategoryCatalog.countActualDisabled(state.allPackages)
    }

    // Inicializa a pré-seleção assim que o catálogo de pacotes é carregado ou o estado real muda
    val inventorySignature = remember(state.allPackages) {
        state.allPackages.joinToString("|") { "${it.packageName}:${it.isDisabled}:${it.isRecommendedSafe}:${it.isRecommendedHard}" }
    }
    LaunchedEffect(inventorySignature, activePreset) {
        if (state.allPackages.isNotEmpty()) {
            selectedPackages = CleanCategoryCatalog.defaultSelection(state.allPackages, activePreset)
            selectionInitialized = true
        } else if (!selectionInitialized) {
            selectedPackages = emptySet()
        }
    }

    LaunchedEffect(initialTabKey) {
        val targetTab = CompanionTab.fromKey(initialTabKey)
        val targetRequester = sidebarFocusRequesters[targetTab.key] ?: primaryFocusRequester
        withFrameNanos { }
        runCatching { targetRequester.requestFocus() }
    }

    LaunchedEffect(restoreAdbWizardEntryFocus) {
        if (restoreAdbWizardEntryFocus) {
            withFrameNanos { }
            runCatching { adbFirstFocusRequester.requestFocus() }
            restoreAdbWizardEntryFocus = false
        }
    }

    LaunchedEffect(restoreStockEntryFocus) {
        if (restoreStockEntryFocus) {
            withFrameNanos { }
            runCatching { restoreStockFocusRequester.requestFocus() }
            restoreStockEntryFocus = false
        }
    }

    LaunchedEffect(restoreDangerEntryFocus) {
        if (restoreDangerEntryFocus) {
            withFrameNanos { }
            runCatching { cleanActiveTabFocusRequester.requestFocus() }
            restoreDangerEntryFocus = false
        }
    }

    // Aviso discreto de atualização disponível detetada pelo auto-check do arranque (1x por sessão)
    var updateAnnounced by remember { mutableStateOf(false) }
    LaunchedEffect(updaterState.phase) {
        if (updaterState.phase == UpdatePhase.UPDATE_AVAILABLE && !updateAnnounced) {
            updateAnnounced = true
            val release = updaterState.latestRelease ?: return@LaunchedEffect
            if (release.isNewerThanCurrent) {
                Toast.makeText(
                    context,
                    resources.getString(
                        CoreR.string.updater_status_available,
                        release.tagName,
                        release.apkAsset.name,
                    ),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    LaunchedEffect(controller) {
        controller.events.collect { event ->
            val msg = when (event) {
                is CleanYourTvEvent.WirelessPaired -> if (event.success) {
                    resources.getString(CoreR.string.adb_wireless_pair_success)
                } else {
                    resources.getString(CoreR.string.adb_wireless_pair_failed)
                }
                is CleanYourTvEvent.CatalogSynced -> if (event.success) {
                    resources.getString(
                        CoreR.string.cleanyourtv_sync_status_synced,
                        state.catalog.commitSha.take(7),
                        state.catalog.profiles.size,
                    )
                } else {
                    resources.getString(CoreR.string.cleanyourtv_sync_failed)
                }
                is CleanYourTvEvent.OperationCompleted -> if (event.failedCount > 0) {
                    resources.getString(CoreR.string.debloat_operation_partial, event.updatedCount, event.failedCount)
                } else {
                    resources.getString(CoreR.string.cleanyourtv_action_completed, event.updatedCount)
                }
                is CleanYourTvEvent.PackageToggleVerified -> {
                    val label = if (event.disabled) {
                        resources.getString(CoreR.string.debloat_state_disabled)
                    } else {
                        resources.getString(CoreR.string.debloat_state_active)
                    }
                    if (event.success) {
                        resources.getString(CoreR.string.debloat_single_toggle_verified, label)
                    } else {
                        resources.getString(CoreR.string.debloat_single_toggle_rejected, event.packageName)
                    }
                }
                CleanYourTvEvent.AdbRequired -> resources.getString(CoreR.string.cleanyourtv_action_requires_adb)
                CleanYourTvEvent.StockLauncherRequiresPureGDefault ->
                    resources.getString(CoreR.string.debloat_stock_launcher_blocked_msg)
                CleanYourTvEvent.TvListingsPermissionGranted ->
                    resources.getString(R.string.companion_grant_tv_listings_done)
                CleanYourTvEvent.RestrictedSettingsGranted ->
                    resources.getString(R.string.companion_grant_restricted_done)
                CleanYourTvEvent.RestrictedSettingsLauncherMissing ->
                    resources.getString(R.string.companion_launcher_missing)
                is CleanYourTvEvent.RestrictedSettingsFailed ->
                    resources.getString(R.string.companion_grant_restricted_failed, event.detail)
                CleanYourTvEvent.RecoveryConflictRepaired ->
                    resources.getString(R.string.companion_repair_done)
                CleanYourTvEvent.RecoveryConflictNotNeeded ->
                    resources.getString(R.string.companion_repair_not_needed)
                else -> null
            }
            if (msg != null) {
                val duration = if (event is CleanYourTvEvent.RestrictedSettingsFailed) {
                    Toast.LENGTH_LONG
                } else {
                    Toast.LENGTH_SHORT
                }
                Toast.makeText(context, msg, duration).show()
            }
        }
    }

    LaunchedEffect(controller) {
        controller.homePinEvents.collect { event ->
            val msg = when (event) {
                is CleanYourTvEvent.HomeButtonPinned -> resources.getString(CoreR.string.home_button_adb_pin_success)
                CleanYourTvEvent.HomeButtonPinRequiresAdb -> resources.getString(CoreR.string.home_button_adb_required)
                is CleanYourTvEvent.HomeButtonPinFailed ->
                    resources.getString(CoreR.string.home_button_adb_pin_failed, event.detail)
                else -> null
            }
            if (msg != null) {
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    LaunchedEffect(controller) {
        controller.restoreEvents.collect { event ->
            when (event) {
                is CleanYourTvEvent.StockRestored -> {
                    Toast.makeText(
                        context,
                        resources.getString(CoreR.string.restore_stock_switched, event.componentName),
                        Toast.LENGTH_SHORT,
                    ).show()
                    showRestoreStockDialog = false
                }
                CleanYourTvEvent.StockRestoreRequiresAdb -> {
                    Toast.makeText(
                        context,
                        resources.getString(CoreR.string.restore_stock_adb_warning),
                        Toast.LENGTH_LONG,
                    ).show()
                }
                else -> Unit
            }
        }
    }

    CompanionThemedShell(
        state = state,
        activeTabKey = activeTab.key,
        onSelectTabKey = { key ->
            val nextTab = CompanionTab.fromKey(key)
            if (nextTab != activeTab) {
                showInlineUpdatesPane = false
                isContentFocused = false
            }
            activeTab = nextTab
        },
        onClose = onClose,
        sidebarFocusRequesters = sidebarFocusRequesters,
        activeContentFocusRequester = activeContentFocusRequester,
        isInlineUpdatesOpen = showInlineUpdatesPane,
        onContentFocusChange = { focused -> isContentFocused = focused },
        modifier = backPreviewModifier,
    ) {
        when (activeTab) {
            CompanionTab.CLEAN -> CleanTabContent(
                state = state,
                activePreset = activePreset,
                selectedPackages = selectedPackages,
                actualDisabledCount = actualDisabledCount,
                activeTabFocusRequester = cleanActiveTabFocusRequester,
                activeSidebarFocusRequester = activeSidebarFocusRequester,
                onSelectPreset = { preset ->
                    activePreset = preset
                    selectedPackages = CleanCategoryCatalog.defaultSelection(state.allPackages, preset)
                },
                onToggleCategory = { group ->
                    selectedPackages = CleanCategoryCatalog.toggleCategory(selectedPackages, group)
                },
                onTogglePackage = { pkg ->
                    selectedPackages = CleanCategoryCatalog.togglePackage(selectedPackages, pkg)
                },
                onRefresh = {
                    if (state.adbStatus == AdbConnectionStatus.CONNECTED) {
                        controller.refreshPackagesViaAdb()
                    } else {
                        controller.testConnection()
                    }
                },
                onRestoreAll = { controller.restoreAllPackages() },
                onOpenMonitor = { activeTab = CompanionTab.MONITOR },
                onDismissImpactReport = { controller.dismissImpactReport() },
                onApplySelection = { visibleSelected ->
                    if (visibleSelected.isNotEmpty()) {
                        val shouldDisable = activePreset != CleanPresetMode.DISABLED
                        val desiredMap = visibleSelected.associateWith { shouldDisable }
                        if (CleanCategoryCatalog.requiresDangerConfirmation(
                                preset = activePreset,
                                items = state.allPackages,
                                selectedPackages = visibleSelected,
                            )
                        ) {
                            val unlistedCount = CleanCategoryCatalog.selectedUnlistedPackages(
                                items = state.allPackages,
                                selectedPackages = visibleSelected,
                            ).size
                            pendingDangerBatch = desiredMap to unlistedCount
                        } else {
                            controller.applyCustomChanges(desiredMap)
                        }
                    }
                },
                modifier = Modifier.weight(1f),
            )

            CompanionTab.MONITOR -> MonitorTabContent(
                state = state,
                monitorState = monitorState,
                onConnectAdb = { controller.testConnection() },
                firstFocusRequester = monitorFirstFocusRequester,
                activeSidebarFocusRequester = activeSidebarFocusRequester,
                modifier = Modifier.weight(1f),
            )

            CompanionTab.HOME -> HomeAndLauncherTabContent(
                state = state,
                firstFocusRequester = homeFirstFocusRequester,
                restoreStockFocusRequester = restoreStockFocusRequester,
                activeSidebarFocusRequester = activeSidebarFocusRequester,
                onPinPuregHome = { controller.pinPureGAsHomeLauncher() },
                onRepairRecovery = { controller.repairRecoveryConflictNow() },
                onGrantTvListings = { controller.grantReadTvListingsToLauncher() },
                onGrantRestrictedSettings = { controller.grantRestrictedSettingsToLauncher() },
                onOpenRestoreStock = { showRestoreStockDialog = true },
                onOpenLauncher = { LauncherCompanionLocator.openLauncher(context, state.verifiedLauncherPackage) },
                modifier = Modifier.weight(1f),
            )

            CompanionTab.ADB_UPDATES -> if (showInlineUpdatesPane) {
                GitHubUpdaterInlinePane(
                    controller = updaterController,
                    onBack = handleBackFromInlineUpdates,
                    activeSidebarFocusRequester = activeSidebarFocusRequester,
                    entryFocusRequester = inlineUpdatesFirstFocusRequester,
                    modifier = Modifier.weight(1f),
                )
            } else {
                LaunchedEffect(restoreUpdatesEntryFocus) {
                    if (restoreUpdatesEntryFocus) {
                        withFrameNanos { }
                        adbScrollState.scrollTo(adbScrollState.maxValue)
                        withFrameNanos { }
                        val focused = runCatching { updatesEntryFocusRequester.requestFocus() }.isSuccess
                        if (!focused) {
                            withFrameNanos { }
                            runCatching { updatesEntryFocusRequester.requestFocus() }
                        }
                        restoreUpdatesEntryFocus = false
                    }
                }
                AdbAndUpdatesTabContent(
                    state = state,
                    updaterState = updaterState,
                    scrollState = adbScrollState,
                    firstFocusRequester = adbFirstFocusRequester,
                    updatesEntryFocusRequester = updatesEntryFocusRequester,
                    activeSidebarFocusRequester = activeSidebarFocusRequester,
                    onTestAdb = { controller.testConnection() },
                    onOpenAdbWizard = { showAdbWizardDialog = true },
                    onSyncCatalog = { controller.syncCatalog() },
                    onOpenUpdater = { showInlineUpdatesPane = true },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    if (showAdbWizardDialog) {
        AdbWizardDialog(
            state = state,
            onTestConnection = { controller.testConnection() },
            onDiscoverWireless = { controller.discoverWirelessPorts() },
            onPairWireless = { port, code -> controller.pairWireless(port, code) },
            onDismiss = {
                showAdbWizardDialog = false
                restoreAdbWizardEntryFocus = true
            },
        )
    }

    if (showRestoreStockDialog) {
        RestoreStockDialog(
            disabledCount = actualDisabledCount,
            onReenableAllAndRestore = { controller.restoreStockLauncher(reactivateAll = true) },
            onKeepOptimizationsAndRestore = { controller.restoreStockLauncher(reactivateAll = false) },
            onFallbackPicker = {
                showRestoreStockDialog = false
                restoreStockEntryFocus = true
                LauncherCompanionLocator.openDefaultHomePicker(context)
            },
            onDismiss = {
                showRestoreStockDialog = false
                restoreStockEntryFocus = true
            },
        )
    }

    pendingDangerBatch?.let { (desiredMap, unlistedCount) ->
        UnlistedDangerConfirmDialog(
            unlistedCount = unlistedCount,
            onConfirm = {
                pendingDangerBatch = null
                restoreDangerEntryFocus = true
                controller.applyCustomChanges(desiredMap)
            },
            onDismiss = {
                pendingDangerBatch = null
                restoreDangerEntryFocus = true
            },
        )
    }
}

@Composable
private fun CleanTabContent(
    state: CleanYourTvUiState,
    activePreset: CleanPresetMode,
    selectedPackages: Set<String>,
    actualDisabledCount: Int,
    activeTabFocusRequester: FocusRequester,
    activeSidebarFocusRequester: FocusRequester,
    onSelectPreset: (CleanPresetMode) -> Unit,
    onToggleCategory: (CleanCategoryGroup) -> Unit,
    onTogglePackage: (String) -> Unit,
    onRefresh: () -> Unit,
    onRestoreAll: () -> Unit,
    onOpenMonitor: () -> Unit,
    onDismissImpactReport: () -> Unit,
    onApplySelection: (Set<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalPureGVisualScheme.current
    val ultraLight = LocalUltraLightMode.current
    val isTopTabs = LocalCompanionIsTopTabsLayout.current
    val listState = rememberLazyListState()

    LaunchedEffect(activePreset) {
        listState.scrollToItem(0)
    }

    val groups = remember(state.allPackages, activePreset) {
        CleanCategoryCatalog.groupPackages(state.allPackages, activePreset)
    }
    val visiblePackageSet = remember(groups) {
        groups.flatMap { it.items }.mapTo(HashSet()) { it.packageName }
    }
    val visibleSelectedPackages = remember(selectedPackages, visiblePackageSet) {
        selectedPackages.filterTo(LinkedHashSet()) { it in visiblePackageSet }
    }
    val effectiveSelectedCount = visibleSelectedPackages.size
    val deviceTitle = remember(state.brand, state.manufacturer, state.model, state.device) {
        TargetDeviceSpec.formatDisplayName(
            brand = state.brand,
            manufacturer = state.manufacturer,
            model = state.model,
            device = state.device,
        )
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Cabeçalho compacto: equipamento + contagem do catálogo + recarregar + Restaurar Tudo (N)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = deviceTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.companion_clean_catalog_count, state.allPackages.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }

            PureGFilterChip(
                label = stringResource(R.string.companion_clean_refresh),
                selected = false,
                onClick = onRefresh,
                modifier = if (isTopTabs) {
                    Modifier.focusProperties {
                        up = activeSidebarFocusRequester
                    }
                } else {
                    Modifier
                },
            )

            if (actualDisabledCount > 0) {
                PureGFilterChip(
                    label = stringResource(R.string.companion_clean_restore_all, actualDisabledCount),
                    selected = false,
                    onClick = onRestoreAll,
                    modifier = if (isTopTabs) {
                        Modifier.focusProperties {
                            up = activeSidebarFocusRequester
                        }
                    } else {
                        Modifier
                    },
                )
            }
        }

        // 5 abas curtas e 100% disjuntas numa única linha horizontal com navegação D-Pad contínua
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(horizontal = 2.dp),
        ) {
            item(key = "preset_safe") {
                PureGFilterChip(
                    label = stringResource(R.string.companion_clean_preset_safe),
                    selected = activePreset == CleanPresetMode.RECOMMENDED_SAFE,
                    onClick = { onSelectPreset(CleanPresetMode.RECOMMENDED_SAFE) },
                    compact = true,
                    modifier = Modifier
                        .then(
                            if (activePreset == CleanPresetMode.RECOMMENDED_SAFE) {
                                Modifier.focusRequester(activeTabFocusRequester)
                            } else {
                                Modifier
                            },
                        )
                        .focusProperties {
                            left = if (isTopTabs) FocusRequester.Cancel else activeSidebarFocusRequester
                        },
                )
            }
            item(key = "preset_max") {
                PureGFilterChip(
                    label = stringResource(R.string.companion_clean_preset_max),
                    selected = activePreset == CleanPresetMode.MAXIMUM_ADVANCED,
                    onClick = { onSelectPreset(CleanPresetMode.MAXIMUM_ADVANCED) },
                    compact = true,
                    modifier = if (activePreset == CleanPresetMode.MAXIMUM_ADVANCED) {
                        Modifier.focusRequester(activeTabFocusRequester)
                    } else {
                        Modifier
                    },
                )
            }
            item(key = "preset_streaming") {
                PureGFilterChip(
                    label = stringResource(R.string.companion_clean_preset_streaming),
                    selected = activePreset == CleanPresetMode.STREAMING,
                    onClick = { onSelectPreset(CleanPresetMode.STREAMING) },
                    compact = true,
                    modifier = if (activePreset == CleanPresetMode.STREAMING) {
                        Modifier.focusRequester(activeTabFocusRequester)
                    } else {
                        Modifier
                    },
                )
            }
            item(key = "preset_unlisted") {
                PureGFilterChip(
                    label = stringResource(R.string.companion_clean_preset_unlisted),
                    selected = activePreset == CleanPresetMode.UNLISTED_DANGER,
                    onClick = { onSelectPreset(CleanPresetMode.UNLISTED_DANGER) },
                    leadingIcon = Icons.Rounded.Warning,
                    leadingIconTint = scheme.warning,
                    compact = true,
                    modifier = if (activePreset == CleanPresetMode.UNLISTED_DANGER) {
                        Modifier.focusRequester(activeTabFocusRequester)
                    } else {
                        Modifier
                    },
                )
            }
            item(key = "preset_disabled") {
                PureGFilterChip(
                    label = stringResource(R.string.companion_clean_preset_disabled, actualDisabledCount),
                    selected = activePreset == CleanPresetMode.DISABLED,
                    onClick = { onSelectPreset(CleanPresetMode.DISABLED) },
                    compact = true,
                    modifier = if (activePreset == CleanPresetMode.DISABLED) {
                        Modifier.focusRequester(activeTabFocusRequester)
                    } else {
                        Modifier
                    },
                )
            }
        }

        if (activePreset == CleanPresetMode.UNLISTED_DANGER) {
            UnlistedDangerBanner()
        }

        state.lastImpactReport?.let { impactReport ->
            DebloatImpactReportCard(
                report = impactReport,
                onOpenMonitor = onOpenMonitor,
                onDismiss = onDismissImpactReport,
            )
        }

        // Lista em árvore agrupada por categorias com checkboxes e desvanecimento suave
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalFadingEdges(
                    topHeight = if (listState.canScrollBackward) 14.dp else 0.dp,
                    bottomHeight = if (listState.canScrollForward) 18.dp else 0.dp,
                    enabled = !ultraLight,
                ),
            contentPadding = PaddingValues(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (groups.isEmpty()) {
                item(key = "clean_empty") {
                    val emptyMessage = when (activePreset) {
                        CleanPresetMode.DISABLED -> stringResource(R.string.companion_clean_empty_disabled)
                        CleanPresetMode.STREAMING -> stringResource(R.string.companion_clean_empty_streaming)
                        CleanPresetMode.UNLISTED_DANGER -> stringResource(R.string.companion_clean_empty_unlisted)
                        CleanPresetMode.RECOMMENDED_SAFE,
                        CleanPresetMode.MAXIMUM_ADVANCED,
                        -> stringResource(R.string.companion_clean_empty_active)
                    }
                    PureGSectionCard(
                        title = emptyMessage,
                        description = "",
                        iconRes = R.drawable.ic_shield_clean,
                        accentColor = scheme.primary,
                    )
                }
            } else {
                groups.forEach { group ->
                    val selectedInGroup = group.items.count { it.packageName in visibleSelectedPackages }
                    item(key = "cat_${group.category.name}") {
                        CategoryHeaderRow(
                            category = group.category,
                            selectedCount = selectedInGroup,
                            totalCount = group.items.size,
                            activeSidebarFocusRequester = activeSidebarFocusRequester,
                            onClick = { onToggleCategory(group) },
                        )
                    }
                    items(
                        items = group.items,
                        key = { "pkg_${group.category.name}_${it.packageName}" },
                    ) { pkgItem ->
                        PackageCheckboxRow(
                            item = pkgItem,
                            activePreset = activePreset,
                            checked = pkgItem.packageName in visibleSelectedPackages,
                            activeSidebarFocusRequester = activeSidebarFocusRequester,
                            onToggle = { onTogglePackage(pkgItem.packageName) },
                        )
                    }
                }
            }
        }

        // Rodapé fixo: progresso durante execução ou botão principal Desativar / Reativar X apps
        CleanFooterActionBar(
            progress = state.progress,
            isDisabledView = activePreset == CleanPresetMode.DISABLED,
            selectedCount = effectiveSelectedCount,
            activeSidebarFocusRequester = activeSidebarFocusRequester,
            onApply = { onApplySelection(visibleSelectedPackages) },
        )
    }
}

@Composable
private fun UnlistedDangerBanner() {
    val scheme = LocalPureGVisualScheme.current
    val shape = RoundedCornerShape(scheme.controlRadius)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        colors = SurfaceDefaults.colors(
            containerColor = scheme.dangerContainer,
            contentColor = scheme.onDangerContainer,
        ),
        border = Border(
            border = BorderStroke(1.dp, scheme.onDangerContainer.copy(alpha = 0.35f)),
            shape = shape,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Warning,
                contentDescription = null,
                tint = scheme.onDangerContainer,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = stringResource(R.string.companion_clean_unlisted_banner),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onDangerContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CategoryHeaderRow(
    category: CleanCategory,
    selectedCount: Int,
    totalCount: Int,
    activeSidebarFocusRequester: FocusRequester,
    onClick: () -> Unit,
) {
    val scheme = LocalPureGVisualScheme.current
    val isTopTabs = LocalCompanionIsTopTabsLayout.current
    val rowRadius = if (scheme.profile.isMaterial) 18.dp else scheme.controlRadius
    val shape = RoundedCornerShape(rowRadius)
    var isFocused by remember { mutableStateOf(false) }

    val checkState = when {
        totalCount > 0 && selectedCount == totalCount -> CheckboxVisualState.CHECKED
        selectedCount > 0 -> CheckboxVisualState.INDETERMINATE
        else -> CheckboxVisualState.UNCHECKED
    }

    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .focusProperties {
                left = if (isTopTabs) FocusRequester.Cancel else activeSidebarFocusRequester
            },
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        colors = TvFocusDefaults.cardColors(
            containerColor = scheme.surfaceContainerHigh,
            contentColor = scheme.onSurface,
        ),
        border = TvFocusDefaults.cardBorder(shape = shape),
        scale = TvFocusDefaults.cardScale(isListRow = true),
        glow = TvFocusDefaults.cardGlow(),
    ) {
        val textColor = if (isFocused) scheme.itemFocusedText else LocalContentColor.current
        val countColor = if (isFocused) scheme.focusSubtext else scheme.onSurfaceVariant

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PureGCheckboxIndicator(
                state = checkState,
                isParentFocused = isFocused,
            )
            Text(
                text = stringResource(categoryTitleRes(category)),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (scheme.profile.isNothing) {
                    "[$selectedCount/$totalCount]"
                } else {
                    stringResource(R.string.companion_clean_category_count, selectedCount, totalCount)
                },
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = if (scheme.profile.isNothing) scheme.labelFont else scheme.bodyFont,
                    fontFeatureSettings = if (scheme.profile.isNothing) "tnum" else null,
                ),
                fontWeight = FontWeight.SemiBold,
                color = countColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PackageCheckboxRow(
    item: ManagedPackageItem,
    activePreset: CleanPresetMode,
    checked: Boolean,
    activeSidebarFocusRequester: FocusRequester,
    onToggle: () -> Unit,
) {
    val scheme = LocalPureGVisualScheme.current
    val isTopTabs = LocalCompanionIsTopTabsLayout.current
    val rowRadius = if (scheme.profile.isMaterial) 18.dp else scheme.controlRadius
    val shape = RoundedCornerShape(rowRadius)
    var isFocused by remember { mutableStateOf(false) }
    val isStreaming = CleanCategoryCatalog.isStreamingItem(item)
    val isUnlisted = CleanCategoryCatalog.isUnlistedOutsideCleanYourTv(item)
    val isMaxOnly = CleanCategoryCatalog.isMaximumOnly(item)
    val shortNote = if (isStreaming) {
        stringResource(R.string.companion_clean_note_streaming)
    } else {
        shortPackageNoteOrNull(
            item = item,
            includeCatalogImpactForMaxOnly = isMaxOnly &&
                (activePreset == CleanPresetMode.MAXIMUM_ADVANCED || activePreset == CleanPresetMode.DISABLED),
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Conector vertical + horizontal subtil da vista em árvore
        Box(
            modifier = Modifier
                .width(16.dp)
                .height(44.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height(44.dp)
                    .background(scheme.dividerSubtle),
            )
            Box(
                modifier = Modifier
                    .padding(start = 2.dp)
                    .width(10.dp)
                    .height(2.dp)
                    .background(scheme.dividerSubtle),
            )
        }

        Surface(
            onClick = onToggle,
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { isFocused = it.isFocused }
                .focusProperties {
                    left = if (isTopTabs) FocusRequester.Cancel else activeSidebarFocusRequester
                },
            shape = ClickableSurfaceDefaults.shape(shape = shape),
            colors = TvFocusDefaults.cardColors(
                containerColor = scheme.cardSurface,
                contentColor = scheme.onSurface,
            ),
            border = TvFocusDefaults.cardBorder(shape = shape),
            scale = TvFocusDefaults.cardScale(isListRow = true),
            glow = TvFocusDefaults.cardGlow(),
        ) {
            val titleColor = if (isFocused) scheme.itemFocusedText else LocalContentColor.current
            val subtitleColor = if (isFocused) scheme.focusSubtext else scheme.onSurfaceVariant
            val noteColor = when {
                isFocused -> scheme.itemFocusedText
                isStreaming -> subtitleColor
                else -> scheme.warning
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PureGCheckboxIndicator(
                    state = if (checked) CheckboxVisualState.CHECKED else CheckboxVisualState.UNCHECKED,
                    isParentFocused = isFocused,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = item.displayName,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = titleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (isUnlisted) {
                            UnlistedDangerBadge(isParentFocused = isFocused)
                        } else if (isMaxOnly &&
                            (activePreset == CleanPresetMode.MAXIMUM_ADVANCED || activePreset == CleanPresetMode.DISABLED)
                        ) {
                            MaximumOnlyBadge(isParentFocused = isFocused)
                        }
                    }
                    Text(
                        text = item.packageName,
                        style = MaterialTheme.typography.bodySmall,
                        color = subtitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (shortNote != null) {
                        Text(
                            text = shortNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = noteColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UnlistedDangerBadge(isParentFocused: Boolean) {
    val scheme = LocalPureGVisualScheme.current
    val pillShape = RoundedCornerShape(999.dp)
    val borderColor = if (isParentFocused) {
        scheme.itemFocusedText.copy(alpha = 0.45f)
    } else {
        scheme.onDangerContainer.copy(alpha = 0.35f)
    }

    Row(
        modifier = Modifier
            .clip(pillShape)
            .background(scheme.dangerContainer, pillShape)
            .border(1.dp, borderColor, pillShape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Warning,
            contentDescription = null,
            tint = scheme.onDangerContainer,
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = stringResource(R.string.companion_clean_badge_unlisted),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = scheme.onDangerContainer,
            maxLines = 1,
        )
    }
}

@Composable
private fun MaximumOnlyBadge(isParentFocused: Boolean) {
    val scheme = LocalPureGVisualScheme.current
    val pillShape = RoundedCornerShape(999.dp)
    val bgColor = if (isParentFocused) {
        scheme.itemFocusedText.copy(alpha = 0.16f)
    } else {
        scheme.secondaryContainer
    }
    val fgColor = if (isParentFocused) {
        scheme.itemFocusedText
    } else {
        scheme.onSecondaryContainer
    }

    Text(
        text = stringResource(R.string.companion_clean_badge_maximum),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = fgColor,
        maxLines = 1,
        modifier = Modifier
            .clip(pillShape)
            .background(bgColor, pillShape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

private enum class CheckboxVisualState {
    UNCHECKED,
    INDETERMINATE,
    CHECKED,
}

@Composable
private fun PureGCheckboxIndicator(
    state: CheckboxVisualState,
    isParentFocused: Boolean,
) {
    val scheme = LocalPureGVisualScheme.current
    val shape = RoundedCornerShape(6.dp)
    val isFilled = state != CheckboxVisualState.UNCHECKED

    val fillColor = when {
        isParentFocused && isFilled -> scheme.itemFocusedText
        isFilled -> scheme.primary
        else -> Color.Transparent
    }
    val borderColor = when {
        isParentFocused -> scheme.itemFocusedText
        isFilled -> scheme.primary
        else -> scheme.outline
    }
    val markColor = when {
        isParentFocused -> scheme.itemFocusedBg
        else -> scheme.onPrimary
    }

    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(shape)
            .background(fillColor, shape)
            .border(1.5.dp, borderColor, shape),
        contentAlignment = Alignment.Center,
    ) {
        when (state) {
            CheckboxVisualState.CHECKED -> Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = markColor,
                modifier = Modifier.size(15.dp),
            )
            CheckboxVisualState.INDETERMINATE -> Box(
                modifier = Modifier
                    .width(10.dp)
                    .height(2.5.dp)
                    .background(markColor, RoundedCornerShape(2.dp)),
            )
            CheckboxVisualState.UNCHECKED -> Unit
        }
    }
}

@Composable
private fun CleanFooterActionBar(
    progress: OperationProgress?,
    isDisabledView: Boolean,
    selectedCount: Int,
    activeSidebarFocusRequester: FocusRequester,
    onApply: () -> Unit,
) {
    val scheme = LocalPureGVisualScheme.current
    val isTopTabs = LocalCompanionIsTopTabsLayout.current
    val barShape = RoundedCornerShape(if (scheme.profile.isMaterial) 18.dp else scheme.cardRadius)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = barShape,
        colors = SurfaceDefaults.colors(
            containerColor = scheme.surfaceContainerHigh,
            contentColor = scheme.onSurface,
        ),
        border = if (scheme.profile.isMaterial) {
            Border.None
        } else {
            Border(
                border = BorderStroke(1.dp, scheme.sheetBorder),
                shape = barShape,
            )
        },
    ) {
        if (progress != null) {
            val fraction = if (progress.total > 0) {
                (progress.current.toFloat() / progress.total.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(
                        CoreR.string.cleanyourtv_progress_format,
                        progress.current,
                        progress.total,
                        progress.currentPackage,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                PureGLinearProgressBar(
                    progress = fraction,
                    color = scheme.primary,
                    trackColor = scheme.surfaceContainer,
                )
            }
        } else {
            val buttonShape = RoundedCornerShape(if (scheme.profile.isGlass) 999.dp else scheme.controlRadius)
            var actionFocused by remember { mutableStateOf(false) }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (selectedCount > 0) {
                        if (isDisabledView) {
                            pluralStringResource(
                                R.plurals.companion_clean_footer_summary_enable,
                                selectedCount,
                                selectedCount,
                            )
                        } else {
                            pluralStringResource(
                                R.plurals.companion_clean_footer_summary_disable,
                                selectedCount,
                                selectedCount,
                            )
                        }
                    } else {
                        stringResource(R.string.companion_clean_action_none_selected)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (selectedCount > 0) scheme.onSurface else scheme.onSurfaceVariant,
                    fontWeight = if (selectedCount > 0) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                if (selectedCount > 0) {
                    Spacer(modifier = Modifier.width(12.dp))
                    Surface(
                        onClick = onApply,
                        modifier = Modifier
                            .onFocusChanged { actionFocused = it.isFocused }
                            .focusProperties {
                                down = FocusRequester.Cancel
                                right = FocusRequester.Cancel
                                left = if (isTopTabs) FocusRequester.Cancel else activeSidebarFocusRequester
                            },
                        shape = ClickableSurfaceDefaults.shape(shape = buttonShape),
                        colors = ClickableSurfaceDefaults.colors(
                            containerColor = scheme.primary,
                            contentColor = scheme.onPrimary,
                            focusedContainerColor = scheme.itemFocusedBg,
                            focusedContentColor = scheme.itemFocusedText,
                            pressedContainerColor = scheme.itemSelectedBg,
                            pressedContentColor = scheme.itemSelectedText,
                        ),
                        border = TvFocusDefaults.cardBorder(shape = buttonShape),
                        scale = TvFocusDefaults.cardScale(),
                        glow = TvFocusDefaults.cardGlow(),
                    ) {
                        val labelColor = if (actionFocused) scheme.itemFocusedText else scheme.onPrimary
                        Text(
                            text = if (isDisabledView) {
                                pluralStringResource(
                                    R.plurals.companion_clean_action_enable_plural,
                                    selectedCount,
                                    selectedCount,
                                )
                            } else {
                                pluralStringResource(
                                    R.plurals.companion_clean_action_disable_plural,
                                    selectedCount,
                                    selectedCount,
                                )
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = labelColor,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun categoryTitleRes(category: CleanCategory): Int = when (category) {
    CleanCategory.TELEMETRY_ADS -> R.string.companion_clean_cat_telemetry
    CleanCategory.PREINSTALLED_APPS -> R.string.companion_clean_cat_preinstalled
    CleanCategory.RECOMMENDATIONS_GOOGLE_TV -> R.string.companion_clean_cat_recommendations
    CleanCategory.OEM_SYSTEM_SERVICES -> R.string.companion_clean_cat_oem_system
    CleanCategory.OTHER -> R.string.companion_clean_cat_other
}

@Composable
private fun shortPackageNoteOrNull(
    item: ManagedPackageItem,
    includeCatalogImpactForMaxOnly: Boolean = false,
): String? {
    val lower = item.packageName.lowercase(Locale.ROOT)
    return when {
        "talkback" in lower -> stringResource(R.string.companion_clean_note_talkback)
        item.hasMicWarning || CleanYourTvParser.isVoiceAssistantPackage(lower) ->
            stringResource(R.string.companion_clean_note_voice)
        CleanYourTvParser.isStockLauncherPackage(lower) ->
            stringResource(R.string.companion_clean_note_stock_launcher)
        includeCatalogImpactForMaxOnly && item.impactDescriptionRes != 0 ->
            stringResource(item.impactDescriptionRes)
        else -> null
    }
}

@Composable
private fun UnlistedDangerConfirmDialog(
    unlistedCount: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = LocalPureGVisualScheme.current
    val cancelFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { cancelFocusRequester.requestFocus() }
    }

    PureGTvDialog(onDismissRequest = onDismiss) {
        PureGGlassDialogSurface(modifier = Modifier.widthIn(min = 480.dp, max = 660.dp)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(scheme.controlRadius))
                            .background(scheme.dangerContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = scheme.onDangerContainer,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Text(
                        text = stringResource(R.string.companion_clean_danger_dialog_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                }

                Text(
                    text = stringResource(R.string.companion_clean_danger_dialog_message, unlistedCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                ) {
                    PureGFilterChip(
                        label = stringResource(R.string.companion_clean_danger_dialog_cancel),
                        selected = true,
                        onClick = onDismiss,
                        modifier = Modifier.focusRequester(cancelFocusRequester),
                    )
                    PureGFilterChip(
                        label = stringResource(R.string.companion_clean_danger_dialog_confirm),
                        selected = false,
                        onClick = onConfirm,
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeAndLauncherTabContent(
    state: CleanYourTvUiState,
    firstFocusRequester: FocusRequester,
    restoreStockFocusRequester: FocusRequester,
    activeSidebarFocusRequester: FocusRequester,
    onPinPuregHome: () -> Unit,
    onRepairRecovery: () -> Unit,
    onGrantTvListings: () -> Unit,
    onGrantRestrictedSettings: () -> Unit,
    onOpenRestoreStock: () -> Unit,
    onOpenLauncher: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalPureGVisualScheme.current
    val ultraLight = LocalUltraLightMode.current
    val isTopTabs = LocalCompanionIsTopTabsLayout.current
    val listState = rememberLazyListState()
    val pinHomeSubtitleRes = CompanionUiHelpers.resolvePinHomeSubtitleRes(
        isPureGDefaultHome = state.isPureGDefaultHome,
        adbStatus = state.adbStatus,
    )
    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .verticalFadingEdges(
                topHeight = if (listState.canScrollBackward) 12.dp else 0.dp,
                bottomHeight = if (listState.canScrollForward) 16.dp else 0.dp,
                enabled = !ultraLight,
            ),
        contentPadding = PaddingValues(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "home_group_label") {
            Text(
                text = stringResource(R.string.companion_section_home_group).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
        item(key = "pin_home") {
            PureGActionRowCard(
                title = stringResource(R.string.companion_pin_pureg_home),
                subtitle = stringResource(pinHomeSubtitleRes),
                iconVector = Icons.Rounded.Home,
                accentColor = if (state.isPureGDefaultHome) scheme.success else scheme.primary,
                onClick = onPinPuregHome,
                modifier = Modifier
                    .focusRequester(firstFocusRequester)
                    .focusProperties {
                        if (isTopTabs) {
                            up = activeSidebarFocusRequester
                            left = FocusRequester.Cancel
                        } else {
                            left = activeSidebarFocusRequester
                        }
                    },
            )
        }
        item(key = "restore_stock") {
            PureGActionRowCard(
                title = stringResource(CoreR.string.restore_stock_dialog_title),
                subtitle = stringResource(CoreR.string.restore_stock_option_keep_optimizations_desc),
                iconRes = R.drawable.ic_restore,
                accentColor = scheme.primary,
                trailingText = stringResource(R.string.settings_restore_stock_action),
                onClick = onOpenRestoreStock,
                modifier = Modifier
                    .focusRequester(restoreStockFocusRequester)
                    .focusProperties {
                        left = if (isTopTabs) FocusRequester.Cancel else activeSidebarFocusRequester
                    },
            )
        }
        if (state.verifiedLauncherPackage != null) {
            item(key = "open_launcher") {
                PureGActionRowCard(
                    title = stringResource(R.string.companion_open_launcher),
                    subtitle = state.verifiedLauncherPackage,
                    iconVector = Icons.Rounded.Home,
                    accentColor = scheme.success,
                    onClick = onOpenLauncher,
                    modifier = Modifier.focusProperties {
                        left = if (isTopTabs) FocusRequester.Cancel else activeSidebarFocusRequester
                    },
                )
            }
        }
        item(key = "permissions_group_label") {
            Text(
                text = stringResource(R.string.companion_section_permissions_group).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 2.dp),
            )
        }
        item(key = "grant_restricted") {
            PureGActionRowCard(
                title = stringResource(R.string.companion_grant_restricted),
                subtitle = stringResource(R.string.companion_grant_restricted_desc),
                iconRes = R.drawable.ic_shield_clean,
                accentColor = scheme.primary,
                onClick = onGrantRestrictedSettings,
                modifier = Modifier.focusProperties {
                    left = if (isTopTabs) FocusRequester.Cancel else activeSidebarFocusRequester
                },
            )
        }
        item(key = "grant_tv") {
            PureGActionRowCard(
                title = stringResource(R.string.companion_grant_tv_listings),
                subtitle = if (state.hasReadTvListings) {
                    stringResource(R.string.common_active)
                } else {
                    "android.permission.READ_TV_LISTINGS"
                },
                iconRes = R.drawable.ic_tv,
                accentColor = if (state.hasReadTvListings) scheme.success else scheme.primary,
                onClick = onGrantTvListings,
                modifier = Modifier.focusProperties {
                    left = if (isTopTabs) FocusRequester.Cancel else activeSidebarFocusRequester
                },
            )
        }
        item(key = "repair_recovery") {
            PureGActionRowCard(
                title = stringResource(R.string.companion_repair_recovery),
                subtitle = "Google TV (launcherx / setupwraith)",
                iconRes = R.drawable.ic_shield_clean,
                accentColor = scheme.tertiary,
                onClick = onRepairRecovery,
                modifier = Modifier.focusProperties {
                    left = if (isTopTabs) FocusRequester.Cancel else activeSidebarFocusRequester
                },
            )
        }
    }
}

@Composable
private fun AdbAndUpdatesTabContent(
    state: CleanYourTvUiState,
    updaterState: io.pureg.cleanyourtv.updater.GitHubUpdaterUiState,
    scrollState: androidx.compose.foundation.ScrollState,
    firstFocusRequester: FocusRequester,
    updatesEntryFocusRequester: FocusRequester,
    activeSidebarFocusRequester: FocusRequester,
    onTestAdb: () -> Unit,
    onOpenAdbWizard: () -> Unit,
    onSyncCatalog: () -> Unit,
    onOpenUpdater: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalPureGVisualScheme.current
    val ultraLight = LocalUltraLightMode.current
    val isTopTabs = LocalCompanionIsTopTabsLayout.current
    val lastSync = remember(state.catalog.syncedAtMillis) {
        if (state.catalog.syncedAtMillis > 0L) {
            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                .format(Date(state.catalog.syncedAtMillis))
        } else {
            null
        }
    }
    val canOfferUpdate = remember(updaterState.currentVersionName, updaterState.latestRelease?.tagName) {
        CompanionUpdatesPolicy.canOfferUpdateAction(updaterState)
    }
    val updaterSubtitle = when {
        updaterState.phase == UpdatePhase.DOWNLOADING -> stringResource(
            CoreR.string.updater_status_downloading,
            updaterState.downloadProgressPercent.coerceIn(0, 100),
        )
        updaterState.phase == UpdatePhase.VERIFYING_SHA256 ->
            stringResource(R.string.companion_updater_status_verifying)
        canOfferUpdate && updaterState.latestRelease != null -> stringResource(
            CoreR.string.updater_status_available,
            updaterState.latestRelease.tagName,
            updaterState.latestRelease.apkAsset.name,
        )
        updaterState.phase == UpdatePhase.UP_TO_DATE -> stringResource(
            R.string.companion_updater_up_to_date,
            CompanionUpdatesPolicy.formatVersionTag(updaterState.currentVersionName),
        )
        else -> stringResource(R.string.companion_updater_desc)
    }
    val updaterBadge = when {
        updaterState.phase == UpdatePhase.DOWNLOADING ->
            "${updaterState.downloadProgressPercent.coerceIn(0, 100)}%"
        updaterState.phase == UpdatePhase.VERIFYING_SHA256 ->
            stringResource(R.string.companion_updater_step_verify)
        canOfferUpdate && updaterState.latestRelease != null ->
            CompanionUpdatesPolicy.formatVersionTag(updaterState.latestRelease.tagName)
        else -> stringResource(CoreR.string.settings_updater_badge)
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalFadingEdges(
                topHeight = if (scrollState.canScrollBackward) 12.dp else 0.dp,
                bottomHeight = if (scrollState.canScrollForward) 16.dp else 0.dp,
                enabled = !ultraLight,
            )
            .verticalScroll(scrollState)
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PureGActionRowCard(
            title = stringResource(CoreR.string.adb_wizard_title),
            subtitle = stringResource(CoreR.string.adb_key_fingerprint_format, state.keyFingerprint),
            iconRes = R.drawable.ic_wifi,
            accentColor = scheme.primary,
            onClick = onOpenAdbWizard,
            modifier = Modifier
                .focusRequester(firstFocusRequester)
                .focusProperties {
                    if (isTopTabs) {
                        up = activeSidebarFocusRequester
                        left = FocusRequester.Cancel
                    } else {
                        left = activeSidebarFocusRequester
                    }
                },
        )
        PureGActionRowCard(
            title = stringResource(CoreR.string.adb_test_connection),
            subtitle = if (state.hasWriteSecureSettings) {
                stringResource(CoreR.string.adb_write_secure_granted)
            } else {
                stringResource(CoreR.string.adb_write_secure_pending)
            },
            iconVector = Icons.Rounded.Refresh,
            accentColor = if (state.adbStatus == AdbConnectionStatus.CONNECTED) {
                scheme.success
            } else {
                scheme.primary
            },
            onClick = onTestAdb,
            modifier = Modifier.focusProperties {
                left = if (isTopTabs) FocusRequester.Cancel else activeSidebarFocusRequester
            },
        )
        PureGActionRowCard(
            title = stringResource(CoreR.string.cleanyourtv_sync_button),
            subtitle = if (lastSync != null) {
                stringResource(CoreR.string.debloat_last_sync_format, lastSync)
            } else {
                stringResource(CoreR.string.debloat_last_sync_offline)
            },
            iconVector = Icons.Rounded.Refresh,
            accentColor = scheme.primary,
            onClick = onSyncCatalog,
            modifier = Modifier.focusProperties {
                left = if (isTopTabs) FocusRequester.Cancel else activeSidebarFocusRequester
            },
        )
        PureGActionRowCard(
            title = stringResource(CoreR.string.settings_updater_title),
            subtitle = updaterSubtitle,
            iconRes = R.drawable.ic_shield_clean,
            accentColor = if (canOfferUpdate) scheme.secondary else scheme.success,
            trailingText = updaterBadge,
            onClick = onOpenUpdater,
            modifier = Modifier
                .focusRequester(updatesEntryFocusRequester)
                .focusProperties {
                    left = if (isTopTabs) FocusRequester.Cancel else activeSidebarFocusRequester
                    down = FocusRequester.Cancel
                },
        )
    }
}

@Composable
private fun AdbWizardDialog(
    state: CleanYourTvUiState,
    onTestConnection: () -> Unit,
    onDiscoverWireless: () -> Unit,
    onPairWireless: (Int, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    var portInput by remember { mutableStateOf("") }
    var codeInput by remember { mutableStateOf("") }
    val testRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { testRequester.requestFocus() }
    }

    PureGTvDialog(onDismissRequest = onDismiss) {
        PureGGlassDialogSurface(modifier = Modifier.widthIn(min = 520.dp, max = 720.dp)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(CoreR.string.adb_wizard_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = LocalPureGVisualScheme.current.onSurface,
                )
                Text(
                    text = stringResource(CoreR.string.adb_wizard_step_1),
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalPureGVisualScheme.current.onSurfaceVariant,
                )
                Text(
                    text = stringResource(CoreR.string.adb_wizard_step_2),
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalPureGVisualScheme.current.onSurfaceVariant,
                )
                Text(
                    text = stringResource(CoreR.string.adb_wizard_step_3),
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalPureGVisualScheme.current.onSurfaceVariant,
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PureGFilterChip(
                        label = stringResource(CoreR.string.adb_test_connection),
                        selected = true,
                        onClick = onTestConnection,
                        modifier = Modifier.focusRequester(testRequester),
                    )
                    PureGFilterChip(
                        label = stringResource(CoreR.string.adb_wizard_open_dev_options),
                        selected = false,
                        onClick = { LauncherCompanionLocator.openSystemSettings(context) },
                    )
                    PureGFilterChip(
                        label = stringResource(CoreR.string.adb_wireless_discover_mdns),
                        selected = false,
                        onClick = onDiscoverWireless,
                    )
                }

                if (state.discoveredPairingPorts.isNotEmpty()) {
                    Text(
                        text = stringResource(
                            CoreR.string.adb_wireless_discovered_ports,
                            state.discoveredPairingPorts.joinToString(", "),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalPureGVisualScheme.current.primary,
                    )
                }

                PureGTvTextField(
                    value = portInput,
                    onValueChange = { portInput = it.filter(Char::isDigit).take(5) },
                    placeholder = stringResource(CoreR.string.adb_wireless_port_label),
                    keyboardType = KeyboardType.Number,
                )
                PureGTvTextField(
                    value = codeInput,
                    onValueChange = { codeInput = it.filter(Char::isDigit).take(6) },
                    placeholder = stringResource(CoreR.string.adb_wireless_code_label),
                    keyboardType = KeyboardType.Number,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                ) {
                    PureGFilterChip(
                        label = stringResource(CoreR.string.adb_wireless_pair_button),
                        selected = true,
                        onClick = {
                            val port = portInput.toIntOrNull()
                            if (port != null && port in 1024..65535 && codeInput.length == 6) {
                                onPairWireless(port, codeInput)
                            } else {
                                Toast.makeText(
                                    context,
                                    resources.getString(CoreR.string.adb_wireless_invalid_input),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                    )
                    PureGFilterChip(
                        label = stringResource(R.string.app_menu_close),
                        selected = false,
                        onClick = onDismiss,
                    )
                }
            }
        }
    }
}

@Composable
private fun RestoreStockDialog(
    disabledCount: Int,
    onReenableAllAndRestore: () -> Unit,
    onKeepOptimizationsAndRestore: () -> Unit,
    onFallbackPicker: () -> Unit,
    onDismiss: () -> Unit,
) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }

    PureGTvDialog(onDismissRequest = onDismiss) {
        PureGGlassDialogSurface(modifier = Modifier.widthIn(min = 480.dp, max = 660.dp)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(CoreR.string.restore_stock_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = LocalPureGVisualScheme.current.onSurface,
                )
                Text(
                    text = stringResource(CoreR.string.restore_stock_dialog_question),
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalPureGVisualScheme.current.onSurfaceVariant,
                )
                PureGActionRowCard(
                    title = stringResource(CoreR.string.restore_stock_option_keep_optimizations),
                    subtitle = stringResource(CoreR.string.restore_stock_option_keep_optimizations_desc),
                    iconRes = R.drawable.ic_restore,
                    onClick = onKeepOptimizationsAndRestore,
                    modifier = Modifier.focusRequester(firstFocus),
                )
                PureGActionRowCard(
                    title = stringResource(CoreR.string.restore_stock_option_reenable_all),
                    subtitle = stringResource(CoreR.string.restore_stock_option_reenable_all_desc, disabledCount),
                    iconRes = R.drawable.ic_shield_clean,
                    onClick = onReenableAllAndRestore,
                )
                PureGActionRowCard(
                    title = stringResource(CoreR.string.restore_stock_open_system_picker),
                    subtitle = stringResource(R.string.settings_restore_stock_action),
                    iconVector = Icons.Rounded.Home,
                    onClick = onFallbackPicker,
                )
                PureGActionRowCard(
                    title = stringResource(R.string.app_menu_close),
                    subtitle = "",
                    iconVector = Icons.Rounded.Close,
                    onClick = onDismiss,
                )
            }
        }
    }
}
