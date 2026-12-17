package io.pureg.cleanyourtv.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import io.pureg.cleanyourtv.BuildConfig
import io.pureg.cleanyourtv.R
import io.pureg.cleanyourtv.core.R as CoreR
import io.pureg.cleanyourtv.adb.AdbConnectionStatus
import io.pureg.cleanyourtv.bridge.CleanYourTvBridgeContract
import io.pureg.cleanyourtv.cleanyourtv.ManagedPackageItem
import io.pureg.cleanyourtv.system.LauncherCompanionLocator
import io.pureg.cleanyourtv.ui.components.PureGActionRowCard
import io.pureg.cleanyourtv.ui.components.PureGFilterChip
import io.pureg.cleanyourtv.ui.components.PureGGlassDialogSurface
import io.pureg.cleanyourtv.ui.components.PureGSectionCard
import io.pureg.cleanyourtv.ui.components.PureGStatusPill
import io.pureg.cleanyourtv.ui.components.PureGTvDialog
import io.pureg.cleanyourtv.ui.components.PureGTvTextField
import io.pureg.cleanyourtv.ui.theme.LocalPureGVisualScheme
import io.pureg.cleanyourtv.ui.theme.PureGTokens
import io.pureg.cleanyourtv.ui.theme.TvAppearanceState
import io.pureg.cleanyourtv.updater.GitHubUpdaterController
import io.pureg.cleanyourtv.updater.UpdatePhase
import java.text.DateFormat
import java.util.Date

private enum class CompanionTab(val key: String) {
    OVERVIEW(CleanYourTvBridgeContract.TAB_OVERVIEW),
    PACKAGES(CleanYourTvBridgeContract.TAB_PACKAGES),
    HOME(CleanYourTvBridgeContract.TAB_HOME),
    ADB_UPDATES(CleanYourTvBridgeContract.TAB_ADB),
}

private enum class PackageListFilter {
    RECOMMENDED,
    ALL,
    DISABLED,
}

@Composable
fun CleanYourTvAppScreen(
    controller: CleanYourTvController,
    updaterController: GitHubUpdaterController,
    initialTabKey: String = CleanYourTvBridgeContract.TAB_OVERVIEW,
    appearance: TvAppearanceState,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val state by controller.uiState.collectAsStateWithLifecycle()
    val updaterState by updaterController.uiState.collectAsStateWithLifecycle()

    var activeTab by remember(initialTabKey) {
        mutableStateOf(
            CompanionTab.entries.firstOrNull { it.key == initialTabKey } ?: CompanionTab.OVERVIEW,
        )
    }
    var packageFilter by remember { mutableStateOf(PackageListFilter.RECOMMENDED) }
    var showAdbWizardDialog by remember { mutableStateOf(false) }
    var showRestoreStockDialog by remember { mutableStateOf(false) }
    var showUpdaterDialog by remember { mutableStateOf(false) }
    var showAppearanceDialog by remember { mutableStateOf(false) }
    val stagedStates = remember { mutableStateMapOf<String, Boolean>() }
    val primaryFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { primaryFocusRequester.requestFocus() }
    }

    // Aviso discreto de atualização disponível detetada pelo auto-check do arranque (1x por sessão)
    var updateAnnounced by remember { mutableStateOf(false) }
    LaunchedEffect(updaterState.phase) {
        if (updaterState.phase == UpdatePhase.UPDATE_AVAILABLE && !updateAnnounced) {
            updateAnnounced = true
            val release = updaterState.latestRelease ?: return@LaunchedEffect
            Toast.makeText(
                context,
                context.getString(
                    CoreR.string.updater_status_available,
                    release.tagName,
                    release.apkAsset.name,
                ),
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    LaunchedEffect(controller) {
        controller.events.collect { event ->
            val msg = when (event) {
                is CleanYourTvEvent.WirelessPaired -> if (event.success) {
                    context.getString(CoreR.string.adb_wireless_pair_success)
                } else {
                    context.getString(CoreR.string.adb_wireless_pair_failed)
                }
                is CleanYourTvEvent.CatalogSynced -> if (event.success) {
                    context.getString(
                        CoreR.string.cleanyourtv_sync_status_synced,
                        state.catalog.commitSha.take(7),
                        state.catalog.profiles.size,
                    )
                } else {
                    context.getString(CoreR.string.cleanyourtv_sync_failed)
                }
                is CleanYourTvEvent.OperationCompleted -> if (event.failedCount > 0) {
                    context.getString(CoreR.string.debloat_operation_partial, event.updatedCount, event.failedCount)
                } else {
                    context.getString(CoreR.string.cleanyourtv_action_completed, event.updatedCount)
                }
                is CleanYourTvEvent.PackageToggleVerified -> {
                    val label = if (event.disabled) {
                        context.getString(CoreR.string.debloat_state_disabled)
                    } else {
                        context.getString(CoreR.string.debloat_state_active)
                    }
                    if (event.success) {
                        context.getString(CoreR.string.debloat_single_toggle_verified, label)
                    } else {
                        context.getString(CoreR.string.debloat_single_toggle_rejected, event.packageName)
                    }
                }
                CleanYourTvEvent.AdbRequired -> context.getString(CoreR.string.cleanyourtv_action_requires_adb)
                CleanYourTvEvent.StockLauncherRequiresPureGDefault ->
                    context.getString(CoreR.string.debloat_stock_launcher_blocked_msg)
                CleanYourTvEvent.TvListingsPermissionGranted ->
                    context.getString(R.string.companion_grant_tv_listings_done)
                CleanYourTvEvent.RecoveryConflictRepaired ->
                    context.getString(R.string.companion_repair_done)
                CleanYourTvEvent.RecoveryConflictNotNeeded ->
                    context.getString(R.string.companion_repair_not_needed)
                else -> null
            }
            if (msg != null) {
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(controller) {
        controller.homePinEvents.collect { event ->
            val msg = when (event) {
                is CleanYourTvEvent.HomeButtonPinned -> context.getString(CoreR.string.home_button_adb_pin_success)
                CleanYourTvEvent.HomeButtonPinRequiresAdb -> context.getString(CoreR.string.home_button_adb_required)
                is CleanYourTvEvent.HomeButtonPinFailed ->
                    context.getString(CoreR.string.home_button_adb_pin_failed, event.detail)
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
                        context.getString(CoreR.string.restore_stock_switched, event.componentName),
                        Toast.LENGTH_SHORT,
                    ).show()
                    showRestoreStockDialog = false
                }
                CleanYourTvEvent.StockRestoreRequiresAdb -> {
                    Toast.makeText(
                        context,
                        context.getString(CoreR.string.restore_stock_adb_warning),
                        Toast.LENGTH_LONG,
                    ).show()
                }
                else -> Unit
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LocalPureGVisualScheme.current.surface)
            .padding(horizontal = 42.dp, vertical = 24.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Cabeçalho do complemento PureG CleanYourTV
            CompanionHeaderBar(
                state = state,
                activeTab = activeTab,
                onSelectTab = { activeTab = it },
                onOpenAppearance = { showAppearanceDialog = true },
                onClose = onClose,
                firstFocusRequester = primaryFocusRequester,
            )

            // Barra de progresso quando existe operação ADB em lote
            state.progress?.let { progress ->
                PureGSectionCard(
                    title = stringResource(
                        CoreR.string.cleanyourtv_progress_format,
                        progress.current,
                        progress.total,
                        progress.currentPackage,
                    ),
                    description = stringResource(CoreR.string.adb_status_connecting),
                    iconRes = R.drawable.ic_shield_clean,
                    accentColor = LocalPureGVisualScheme.current.primary,
                )
            }

            // Conteúdo principal do separador ativo
            when (activeTab) {
                CompanionTab.OVERVIEW -> OverviewTabContent(
                    state = state,
                    onRunSafeAuto = { controller.runProfileDebloat(io.pureg.cleanyourtv.cleanyourtv.DebloatProfileTier.SAFE) },
                    onRunHardProfile = { controller.runProfileDebloat(io.pureg.cleanyourtv.cleanyourtv.DebloatProfileTier.HARD) },
                    onRestoreAll = { controller.restoreAllPackages() },
                    onSyncCatalog = { controller.syncCatalog() },
                    onTestAdb = { controller.testConnection() },
                    onOpenAdbWizard = { showAdbWizardDialog = true },
                    modifier = Modifier.weight(1f),
                )

                CompanionTab.PACKAGES -> PackagesTabContent(
                    state = state,
                    filter = packageFilter,
                    onFilterChange = { packageFilter = it },
                    stagedStates = stagedStates,
                    onSelectVariant = { controller.selectManualVariant(it) },
                    onMarkVariant = { variant ->
                        variant.packages.forEach { pkg ->
                            if (state.allPackages.any { it.packageName == pkg }) {
                                stagedStates[pkg] = true
                            }
                        }
                    },
                    onTogglePackage = { pkg, disable ->
                        stagedStates.remove(pkg)
                        controller.toggleSinglePackage(pkg, disable)
                    },
                    onApplyCustom = {
                        if (stagedStates.isNotEmpty()) {
                            controller.applyCustomChanges(stagedStates.toMap())
                            stagedStates.clear()
                        }
                    },
                    modifier = Modifier.weight(1f),
                )

                CompanionTab.HOME -> HomeAndLauncherTabContent(
                    state = state,
                    onPinPuregHome = { controller.pinPureGAsHomeLauncher() },
                    onRepairRecovery = { controller.repairRecoveryConflictNow() },
                    onGrantTvListings = { controller.grantReadTvListingsToLauncher() },
                    onOpenRestoreStock = { showRestoreStockDialog = true },
                    onOpenLauncher = { LauncherCompanionLocator.openLauncher(context, state.verifiedLauncherPackage) },
                    modifier = Modifier.weight(1f),
                )

                CompanionTab.ADB_UPDATES -> AdbAndUpdatesTabContent(
                    state = state,
                    onTestAdb = { controller.testConnection() },
                    onOpenAdbWizard = { showAdbWizardDialog = true },
                    onSyncCatalog = { controller.syncCatalog() },
                    onOpenUpdater = { showUpdaterDialog = true },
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
            onDismiss = { showAdbWizardDialog = false },
        )
    }

    if (showRestoreStockDialog) {
        RestoreStockDialog(
            disabledCount = state.rollbackEntries.size,
            onReenableAllAndRestore = { controller.restoreStockLauncher(reactivateAll = true) },
            onKeepOptimizationsAndRestore = { controller.restoreStockLauncher(reactivateAll = false) },
            onFallbackPicker = {
                showRestoreStockDialog = false
                LauncherCompanionLocator.openDefaultHomePicker(context)
            },
            onDismiss = { showRestoreStockDialog = false },
        )
    }

    if (showUpdaterDialog) {
        GitHubUpdaterDialog(
            controller = updaterController,
            onDismiss = { showUpdaterDialog = false },
        )
    }

    if (showAppearanceDialog) {
        AppearanceDialog(
            appearance = appearance,
            onDismiss = { showAppearanceDialog = false },
        )
    }
}

@Composable
private fun CompanionHeaderBar(
    state: CleanYourTvUiState,
    activeTab: CompanionTab,
    onSelectTab: (CompanionTab) -> Unit,
    onOpenAppearance: () -> Unit,
    onClose: () -> Unit,
    firstFocusRequester: FocusRequester,
) {
    val adbConnected = state.adbStatus == AdbConnectionStatus.CONNECTED
    val adbLabel = when (state.adbStatus) {
        AdbConnectionStatus.CONNECTED -> stringResource(
            CoreR.string.adb_status_connected,
            state.activeEndpoint ?: "127.0.0.1:5555",
        )
        AdbConnectionStatus.CONNECTING -> stringResource(CoreR.string.adb_status_connecting)
        AdbConnectionStatus.AWAITING_AUTHORIZATION -> stringResource(CoreR.string.adb_status_awaiting_auth)
        AdbConnectionStatus.DISCONNECTED -> stringResource(CoreR.string.adb_status_disconnected)
    }
    val launcherLabel = if (state.verifiedLauncherPackage != null) {
        stringResource(R.string.companion_launcher_connected, state.verifiedLauncherPackage)
    } else {
        stringResource(R.string.companion_launcher_missing)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(PureGTokens.ActionGradient, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_shield_clean),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column {
                    Text(
                        text = "${stringResource(R.string.app_name)} v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = LocalPureGVisualScheme.current.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.companion_subtitle_standalone),
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalPureGVisualScheme.current.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PureGStatusPill(
                    text = adbLabel,
                    containerColor = if (adbConnected) LocalPureGVisualScheme.current.successContainer else LocalPureGVisualScheme.current.surfaceContainerHigh,
                    contentColor = if (adbConnected) LocalPureGVisualScheme.current.success else LocalPureGVisualScheme.current.onSurfaceVariant,
                )
                PureGStatusPill(
                    text = launcherLabel,
                    containerColor = if (state.verifiedLauncherPackage != null) {
                        LocalPureGVisualScheme.current.primaryContainer
                    } else {
                        LocalPureGVisualScheme.current.surfaceContainerHigh
                    },
                    contentColor = if (state.verifiedLauncherPackage != null) {
                        LocalPureGVisualScheme.current.primary
                    } else {
                        LocalPureGVisualScheme.current.onSurfaceVariant
                    },
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompanionTab.entries.forEachIndexed { index, tab ->
                val label = when (tab) {
                    CompanionTab.OVERVIEW -> stringResource(R.string.companion_tab_overview)
                    CompanionTab.PACKAGES -> stringResource(R.string.companion_tab_packages)
                    CompanionTab.HOME -> stringResource(R.string.companion_tab_home)
                    CompanionTab.ADB_UPDATES -> stringResource(R.string.companion_tab_adb)
                }
                PureGFilterChip(
                    label = label,
                    selected = activeTab == tab,
                    onClick = { onSelectTab(tab) },
                    modifier = if (index == 0) Modifier.focusRequester(firstFocusRequester) else Modifier,
                )
            }
            PureGFilterChip(
                label = stringResource(R.string.appearance_title),
                selected = false,
                onClick = onOpenAppearance,
            )
            Spacer(modifier = Modifier.weight(1f))
            PureGFilterChip(
                label = stringResource(R.string.app_menu_close),
                selected = false,
                onClick = onClose,
            )
        }
    }
}

@Composable
private fun OverviewTabContent(
    state: CleanYourTvUiState,
    onRunSafeAuto: () -> Unit,
    onRunHardProfile: () -> Unit,
    onRestoreAll: () -> Unit,
    onSyncCatalog: () -> Unit,
    onTestAdb: () -> Unit,
    onOpenAdbWizard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val platformName = if (state.isGoogleTv) {
        stringResource(CoreR.string.cleanyourtv_auto_platform_google_tv)
    } else {
        stringResource(CoreR.string.cleanyourtv_auto_platform_android_tv)
    }
    val syncText = if (state.catalog.syncedAtMillis > 0L) {
        stringResource(
            CoreR.string.cleanyourtv_sync_status_synced,
            state.catalog.commitSha.take(7),
            state.catalog.profiles.size,
        )
    } else {
        stringResource(CoreR.string.cleanyourtv_sync_status_offline, state.catalog.profiles.size)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "device_info") {
            PureGSectionCard(
                title = stringResource(
                    CoreR.string.cleanyourtv_auto_device_summary,
                    state.brand,
                    state.model,
                    state.device,
                    platformName,
                ),
                description = syncText,
                iconRes = R.drawable.ic_tv_box,
                accentColor = LocalPureGVisualScheme.current.primary,
            )
        }
        item(key = "safe_profile") {
            PureGActionRowCard(
                title = stringResource(CoreR.string.debloat_profile_safe_title),
                subtitle = stringResource(
                    CoreR.string.cleanyourtv_auto_recommended_count,
                    state.safePendingPackages.size,
                    state.safeAlreadyDisabledCount,
                ),
                iconRes = R.drawable.ic_shield_clean,
                accentColor = LocalPureGVisualScheme.current.success,
                trailingText = stringResource(CoreR.string.cleanyourtv_auto_apply),
                onClick = onRunSafeAuto,
            )
        }
        item(key = "hard_profile") {
            PureGActionRowCard(
                title = stringResource(CoreR.string.debloat_profile_hard_title),
                subtitle = stringResource(
                    CoreR.string.cleanyourtv_auto_recommended_count,
                    state.hardPendingPackages.size,
                    state.hardAlreadyDisabledCount,
                ),
                iconRes = R.drawable.ic_shield_clean,
                accentColor = LocalPureGVisualScheme.current.tertiary,
                trailingText = stringResource(CoreR.string.debloat_profile_hard_title),
                onClick = onRunHardProfile,
            )
        }
        item(key = "restore_all") {
            PureGActionRowCard(
                title = stringResource(CoreR.string.cleanyourtv_restore_all, state.rollbackEntries.size),
                subtitle = stringResource(CoreR.string.cleanyourtv_restore_all_desc, state.rollbackEntries.size),
                iconRes = R.drawable.ic_restore,
                accentColor = LocalPureGVisualScheme.current.primary,
                onClick = onRestoreAll,
            )
        }
        item(key = "quick_adb_sync") {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PureGFilterChip(
                    label = stringResource(CoreR.string.adb_test_connection),
                    selected = state.adbStatus == AdbConnectionStatus.CONNECTED,
                    onClick = onTestAdb,
                )
                PureGFilterChip(
                    label = stringResource(CoreR.string.debloat_btn_adb_guide),
                    selected = false,
                    onClick = onOpenAdbWizard,
                )
                PureGFilterChip(
                    label = if (state.isSyncingCatalog) {
                        stringResource(CoreR.string.debloat_btn_syncing)
                    } else {
                        stringResource(CoreR.string.cleanyourtv_sync_button)
                    },
                    selected = false,
                    onClick = { if (!state.isSyncingCatalog) onSyncCatalog() },
                )
            }
        }
    }
}

@Composable
private fun PackagesTabContent(
    state: CleanYourTvUiState,
    filter: PackageListFilter,
    onFilterChange: (PackageListFilter) -> Unit,
    stagedStates: MutableMap<String, Boolean>,
    onSelectVariant: (String) -> Unit,
    onMarkVariant: (io.pureg.cleanyourtv.cleanyourtv.CleanYourTvListVariant) -> Unit,
    onTogglePackage: (String, Boolean) -> Unit,
    onApplyCustom: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val visibleItems = remember(state.allPackages, filter) {
        when (filter) {
            PackageListFilter.RECOMMENDED -> state.allPackages.filter { it.isRecommendedSafe || it.isRecommendedHard }
            PackageListFilter.ALL -> state.allPackages
            PackageListFilter.DISABLED -> state.allPackages.filter { it.isDisabled }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "pkg_filters") {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PureGFilterChip(
                    label = stringResource(CoreR.string.cleanyourtv_filter_recommended),
                    selected = filter == PackageListFilter.RECOMMENDED,
                    onClick = { onFilterChange(PackageListFilter.RECOMMENDED) },
                )
                PureGFilterChip(
                    label = stringResource(CoreR.string.cleanyourtv_filter_all),
                    selected = filter == PackageListFilter.ALL,
                    onClick = { onFilterChange(PackageListFilter.ALL) },
                )
                PureGFilterChip(
                    label = stringResource(CoreR.string.cleanyourtv_filter_disabled),
                    selected = filter == PackageListFilter.DISABLED,
                    onClick = { onFilterChange(PackageListFilter.DISABLED) },
                )
                if (stagedStates.isNotEmpty()) {
                    PureGFilterChip(
                        label = stringResource(CoreR.string.cleanyourtv_custom_apply),
                        selected = true,
                        onClick = onApplyCustom,
                    )
                }
            }
        }

        if (state.availableVariants.isNotEmpty()) {
            item(key = "variants_row") {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.availableVariants.forEach { variant ->
                        val active = variant.fileName == state.selectedManualVariantFileName
                        PureGFilterChip(
                            label = if (variant.fileName == state.safestVariantFileName) {
                                stringResource(CoreR.string.cleanyourtv_variant_chip_safest, variant.fileName, variant.packages.size)
                            } else {
                                stringResource(CoreR.string.cleanyourtv_variant_chip_format, variant.fileName, variant.packages.size)
                            },
                            selected = active,
                            onClick = {
                                onSelectVariant(variant.fileName)
                                onMarkVariant(variant)
                            },
                        )
                    }
                }
            }
        }

        if (visibleItems.isEmpty()) {
            item(key = "empty_pkg") {
                PureGSectionCard(
                    title = stringResource(CoreR.string.cleanyourtv_custom_empty),
                    description = stringResource(CoreR.string.cleanyourtv_custom_hint),
                    iconRes = R.drawable.ic_apps_grid,
                )
            }
        } else {
            items(
                items = visibleItems,
                key = { it.packageName },
            ) { item ->
                PackageToggleRow(
                    item = item,
                    onToggle = { onTogglePackage(item.packageName, !item.isDisabled) },
                )
            }
        }
    }
}

@Composable
private fun PackageToggleRow(
    item: ManagedPackageItem,
    onToggle: () -> Unit,
) {
    val roleLabel = stringResource(item.roleCategory.descriptionRes)
    val badgeText = when {
        item.isDisabled -> stringResource(CoreR.string.cleanyourtv_badge_disabled)
        item.isRecommendedSafe || item.isRecommendedHard -> stringResource(CoreR.string.cleanyourtv_badge_recommended)
        else -> stringResource(R.string.common_active)
    }
    PureGActionRowCard(
        title = item.displayName,
        subtitle = "${item.packageName} · $roleLabel",
        iconRes = R.drawable.ic_apps_grid,
        accentColor = if (item.isDisabled) LocalPureGVisualScheme.current.success else LocalPureGVisualScheme.current.primary,
        trailingText = badgeText,
        onClick = onToggle,
    )
}

@Composable
private fun HomeAndLauncherTabContent(
    state: CleanYourTvUiState,
    onPinPuregHome: () -> Unit,
    onRepairRecovery: () -> Unit,
    onGrantTvListings: () -> Unit,
    onOpenRestoreStock: () -> Unit,
    onOpenLauncher: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "home_info") {
            PureGSectionCard(
                title = stringResource(R.string.companion_home_section_title),
                description = stringResource(R.string.companion_home_section_desc),
                iconVector = Icons.Rounded.Home,
                accentColor = if (state.isPureGDefaultHome) LocalPureGVisualScheme.current.success else LocalPureGVisualScheme.current.primary,
            )
        }
        item(key = "pin_home") {
            PureGActionRowCard(
                title = stringResource(R.string.companion_pin_pureg_home),
                subtitle = if (state.isPureGDefaultHome) {
                    stringResource(CoreR.string.debloat_pureg_default_home_badge)
                } else {
                    stringResource(CoreR.string.home_button_adb_required)
                },
                iconVector = Icons.Rounded.Home,
                accentColor = if (state.isPureGDefaultHome) LocalPureGVisualScheme.current.success else LocalPureGVisualScheme.current.primary,
                onClick = onPinPuregHome,
            )
        }
        item(key = "repair_recovery") {
            PureGActionRowCard(
                title = stringResource(R.string.companion_repair_recovery),
                subtitle = "Google TV (launcherx / setupwraith)",
                iconRes = R.drawable.ic_shield_clean,
                accentColor = LocalPureGVisualScheme.current.tertiary,
                onClick = onRepairRecovery,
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
                accentColor = if (state.hasReadTvListings) LocalPureGVisualScheme.current.success else LocalPureGVisualScheme.current.primary,
                onClick = onGrantTvListings,
            )
        }
        item(key = "restore_stock") {
            PureGActionRowCard(
                title = stringResource(CoreR.string.restore_stock_dialog_title),
                subtitle = stringResource(CoreR.string.restore_stock_option_keep_optimizations_desc),
                iconRes = R.drawable.ic_restore,
                accentColor = LocalPureGVisualScheme.current.primary,
                trailingText = stringResource(R.string.settings_restore_stock_action),
                onClick = onOpenRestoreStock,
            )
        }
        if (state.verifiedLauncherPackage != null) {
            item(key = "open_launcher") {
                PureGActionRowCard(
                    title = stringResource(R.string.companion_open_launcher),
                    subtitle = state.verifiedLauncherPackage,
                    iconVector = Icons.Rounded.Home,
                    accentColor = LocalPureGVisualScheme.current.success,
                    onClick = onOpenLauncher,
                )
            }
        }
    }
}

@Composable
private fun AdbAndUpdatesTabContent(
    state: CleanYourTvUiState,
    onTestAdb: () -> Unit,
    onOpenAdbWizard: () -> Unit,
    onSyncCatalog: () -> Unit,
    onOpenUpdater: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lastSync = remember(state.catalog.syncedAtMillis) {
        if (state.catalog.syncedAtMillis > 0L) {
            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                .format(Date(state.catalog.syncedAtMillis))
        } else {
            null
        }
    }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "adb_wizard") {
            PureGActionRowCard(
                title = stringResource(CoreR.string.adb_wizard_title),
                subtitle = stringResource(CoreR.string.adb_key_fingerprint_format, state.keyFingerprint),
                iconRes = R.drawable.ic_wifi,
                accentColor = LocalPureGVisualScheme.current.primary,
                onClick = onOpenAdbWizard,
            )
        }
        item(key = "adb_test") {
            PureGActionRowCard(
                title = stringResource(CoreR.string.adb_test_connection),
                subtitle = if (state.hasWriteSecureSettings) {
                    stringResource(CoreR.string.adb_write_secure_granted)
                } else {
                    stringResource(CoreR.string.adb_write_secure_pending)
                },
                iconVector = Icons.Rounded.Refresh,
                accentColor = if (state.adbStatus == AdbConnectionStatus.CONNECTED) {
                    LocalPureGVisualScheme.current.success
                } else {
                    LocalPureGVisualScheme.current.primary
                },
                onClick = onTestAdb,
            )
        }
        item(key = "catalog_sync") {
            PureGActionRowCard(
                title = stringResource(CoreR.string.cleanyourtv_sync_button),
                subtitle = if (lastSync != null) {
                    stringResource(CoreR.string.debloat_last_sync_format, lastSync)
                } else {
                    stringResource(CoreR.string.debloat_last_sync_offline)
                },
                iconVector = Icons.Rounded.Refresh,
                accentColor = LocalPureGVisualScheme.current.primary,
                onClick = onSyncCatalog,
            )
        }
        item(key = "github_updater") {
            PureGActionRowCard(
                title = stringResource(CoreR.string.settings_updater_title),
                subtitle = stringResource(CoreR.string.settings_updater_desc),
                iconRes = R.drawable.ic_shield_clean,
                accentColor = LocalPureGVisualScheme.current.success,
                trailingText = stringResource(CoreR.string.settings_updater_badge),
                onClick = onOpenUpdater,
            )
        }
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
                Text(text = stringResource(CoreR.string.adb_wizard_step_1), style = MaterialTheme.typography.bodyMedium, color = LocalPureGVisualScheme.current.onSurfaceVariant)
                Text(text = stringResource(CoreR.string.adb_wizard_step_2), style = MaterialTheme.typography.bodyMedium, color = LocalPureGVisualScheme.current.onSurfaceVariant)
                Text(text = stringResource(CoreR.string.adb_wizard_step_3), style = MaterialTheme.typography.bodyMedium, color = LocalPureGVisualScheme.current.onSurfaceVariant)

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
                                    context.getString(CoreR.string.adb_wireless_invalid_input),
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

