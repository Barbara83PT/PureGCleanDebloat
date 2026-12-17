package io.pureg.cleanyourtv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import io.pureg.cleanyourtv.R
import io.pureg.cleanyourtv.core.R as CoreR
import io.pureg.cleanyourtv.updater.GitHubUpdaterController
import io.pureg.cleanyourtv.updater.GitHubUpdaterUiState
import io.pureg.cleanyourtv.updater.LocalTokenBridgeServer
import io.pureg.cleanyourtv.updater.UpdatePhase
import io.pureg.cleanyourtv.updater.UpdaterErrorKind
import io.pureg.cleanyourtv.ui.components.PureGFilterChip
import io.pureg.cleanyourtv.ui.components.PureGStatusPill
import io.pureg.cleanyourtv.ui.components.PureGTvTextField
import io.pureg.cleanyourtv.ui.theme.LocalPureGVisualScheme

/**
 * Diálogo TV D-Pad para configurar o token cifrado do GitHub (incluindo envio rápido via telemóvel)
 * e procurar/instalar novas versões `debloat` diretamente na box.
 */
@Composable
fun GitHubUpdaterDialog(
    controller: GitHubUpdaterController,
    onDismiss: () -> Unit,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by controller.uiState.collectAsStateWithLifecycle()

    var tokenInput by remember { mutableStateOf("") }
    var showTokenPlaintext by remember { mutableStateOf(false) }
    var repoInput by remember(state.repositorySlug) { mutableStateOf(state.repositorySlug) }
    val checkButtonFocusRequester = remember { FocusRequester() }
    val saveTokenFocusRequester = remember { FocusRequester() }

    val bridgeCopy = LocalTokenBridgeServer.BridgeUiCopy(
        pageTitle = stringResource(CoreR.string.updater_bridge_page_title),
        pageSubtitle = stringResource(CoreR.string.updater_bridge_page_subtitle),
        pinLabel = stringResource(CoreR.string.updater_bridge_pin_label),
        tokenLabel = stringResource(CoreR.string.updater_bridge_token_label),
        submitLabel = stringResource(CoreR.string.updater_bridge_submit),
        successMessage = stringResource(CoreR.string.updater_bridge_success),
        invalidPinMessage = stringResource(CoreR.string.updater_bridge_invalid_pin),
        emptyTokenMessage = stringResource(CoreR.string.updater_bridge_empty_token),
        saveFailedMessageFormat = stringResource(CoreR.string.updater_bridge_save_failed),
    )

    LaunchedEffect(Unit) {
        controller.refreshCapabilities()
        runCatching { checkButtonFocusRequester.requestFocus() }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                controller.refreshCapabilities()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            controller.stopPhoneTokenBridge()
        }
    }

    Dialog(
        onDismissRequest = {
            controller.stopPhoneTokenBridge()
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            colors = SurfaceDefaults.colors(
                containerColor = LocalPureGVisualScheme.current.surface,
                contentColor = LocalPureGVisualScheme.current.onSurface,
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 44.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(CoreR.string.updater_dialog_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = LocalPureGVisualScheme.current.onSurface,
                        )
                        Text(
                            text = stringResource(CoreR.string.updater_dialog_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = LocalPureGVisualScheme.current.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PureGFilterChip(
                            label = stringResource(CoreR.string.updater_check_button),
                            selected = state.phase == UpdatePhase.UPDATE_AVAILABLE,
                            onClick = controller::checkForUpdates,
                            modifier = Modifier.focusRequester(checkButtonFocusRequester),
                        )
                        PureGFilterChip(
                            label = stringResource(R.string.app_menu_close),
                            selected = false,
                            onClick = {
                                controller.stopPhoneTokenBridge()
                                onDismiss()
                            },
                        )
                    }
                }

                UpdaterStatusBanner(state = state)

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (!state.canRequestPackageInstalls) {
                        item(key = "updater_install_permission") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                                colors = SurfaceDefaults.colors(
                                    containerColor = LocalPureGVisualScheme.current.surfaceContainerHigh,
                                    contentColor = LocalPureGVisualScheme.current.onSurface,
                                ),
                                border = Border(
                                    border = BorderStroke(1.dp, LocalPureGVisualScheme.current.tertiary),
                                    shape = MaterialTheme.shapes.medium,
                                ),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(18.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = stringResource(CoreR.string.updater_permission_needed_title),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = LocalPureGVisualScheme.current.tertiary,
                                        )
                                        Text(
                                            text = stringResource(CoreR.string.updater_permission_needed_desc),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = LocalPureGVisualScheme.current.onSurfaceVariant,
                                        )
                                    }
                                    PureGFilterChip(
                                        label = stringResource(CoreR.string.updater_permission_open_settings),
                                        selected = true,
                                        onClick = controller::openUnknownSourcesPermission,
                                    )
                                }
                            }
                        }
                    }

                    state.latestRelease?.let { release ->
                        val showActionCard = release.isNewerThanCurrent ||
                            state.downloadedApkPath != null ||
                            state.phase == UpdatePhase.UP_TO_DATE
                        if (showActionCard) {
                            item(key = "updater_release_action") {
                                val accent = if (release.isNewerThanCurrent) {
                                    LocalPureGVisualScheme.current.success
                                } else {
                                    LocalPureGVisualScheme.current.primary
                                }
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.medium,
                                    colors = SurfaceDefaults.colors(
                                        containerColor = LocalPureGVisualScheme.current.surfaceContainerHigh,
                                        contentColor = LocalPureGVisualScheme.current.onSurface,
                                    ),
                                    border = Border(
                                        border = BorderStroke(1.dp, accent),
                                        shape = MaterialTheme.shapes.medium,
                                    ),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(18.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(
                                                text = if (release.isNewerThanCurrent) {
                                                    stringResource(
                                                        CoreR.string.updater_status_available,
                                                        release.tagName,
                                                        release.apkAsset.name,
                                                    )
                                                } else {
                                                    stringResource(
                                                        CoreR.string.updater_status_up_to_date,
                                                        release.tagName,
                                                    )
                                                },
                                                style = MaterialTheme.typography.titleMedium,
                                                color = accent,
                                            )
                                            if (release.notes.isNotBlank()) {
                                                Text(
                                                    text = release.notes.lines().take(3).joinToString(" · "),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = LocalPureGVisualScheme.current.onSurfaceVariant,
                                                )
                                            }
                                        }

                                        val isReadyToInstall = state.downloadedApkPath != null &&
                                            state.phase == UpdatePhase.READY_TO_INSTALL
                                        val isDownloading = state.phase == UpdatePhase.DOWNLOADING
                                        val actionLabel = when {
                                            isDownloading -> "${state.downloadProgressPercent}%"
                                            isReadyToInstall -> stringResource(CoreR.string.updater_install_ready_button)
                                            release.isNewerThanCurrent ->
                                                stringResource(CoreR.string.updater_download_install_button)
                                            else -> stringResource(CoreR.string.updater_reinstall_button)
                                        }
                                        PureGFilterChip(
                                            label = actionLabel,
                                            selected = isReadyToInstall || release.isNewerThanCurrent || isDownloading,
                                            onClick = {
                                                when {
                                                    isDownloading -> Unit
                                                    isReadyToInstall -> controller.installDownloadedApk()
                                                    else -> controller.downloadAndInstall()
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item(key = "updater_token_section") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            colors = SurfaceDefaults.colors(
                                containerColor = LocalPureGVisualScheme.current.surfaceContainerHigh,
                                contentColor = LocalPureGVisualScheme.current.onSurface,
                            ),
                            border = Border(
                                border = BorderStroke(1.dp, LocalPureGVisualScheme.current.sheetBorder),
                                shape = MaterialTheme.shapes.medium,
                            ),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = stringResource(CoreR.string.updater_token_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = LocalPureGVisualScheme.current.onSurface,
                                )
                                Text(
                                    text = if (state.hasSavedToken) {
                                        stringResource(CoreR.string.updater_token_status_saved, state.maskedToken)
                                    } else {
                                        stringResource(CoreR.string.updater_token_status_missing)
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (state.hasSavedToken) LocalPureGVisualScheme.current.success else LocalPureGVisualScheme.current.onSurfaceVariant,
                                )
                                Text(
                                    text = stringResource(CoreR.string.updater_token_help),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LocalPureGVisualScheme.current.onSurfaceVariant,
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    PureGTvTextField(
                                        value = tokenInput,
                                        onValueChange = { tokenInput = it },
                                        placeholder = stringResource(CoreR.string.updater_token_placeholder),
                                        isSecret = !showTokenPlaintext,
                                        keyboardType = KeyboardType.Password,
                                        onImeDone = {
                                            if (tokenInput.isNotBlank()) {
                                                controller.saveToken(tokenInput)
                                                tokenInput = ""
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                    PureGFilterChip(
                                        label = if (showTokenPlaintext) {
                                            stringResource(CoreR.string.updater_token_hide)
                                        } else {
                                            stringResource(CoreR.string.updater_token_show)
                                        },
                                        selected = showTokenPlaintext,
                                        onClick = { showTokenPlaintext = !showTokenPlaintext },
                                    )
                                    PureGFilterChip(
                                        label = stringResource(CoreR.string.updater_token_save),
                                        selected = true,
                                        onClick = {
                                            if (tokenInput.isNotBlank()) {
                                                controller.saveToken(tokenInput)
                                                tokenInput = ""
                                            }
                                        },
                                        modifier = Modifier.focusRequester(saveTokenFocusRequester),
                                    )
                                    if (state.hasSavedToken) {
                                        PureGFilterChip(
                                            label = stringResource(CoreR.string.updater_token_clear),
                                            selected = false,
                                            onClick = {
                                                runCatching { saveTokenFocusRequester.requestFocus() }
                                                controller.clearToken()
                                            },
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    val bridgeRunning = state.bridgeState.isRunning
                                    PureGFilterChip(
                                        label = stringResource(
                                            if (bridgeRunning) {
                                                CoreR.string.updater_bridge_stop
                                            } else {
                                                CoreR.string.updater_bridge_start
                                            },
                                        ),
                                        selected = bridgeRunning,
                                        onClick = {
                                            if (bridgeRunning) {
                                                controller.stopPhoneTokenBridge()
                                            } else {
                                                controller.startPhoneTokenBridge(bridgeCopy)
                                            }
                                        },
                                    )

                                    if (state.bridgeState.receivedFromPhone) {
                                        Text(
                                            text = stringResource(CoreR.string.updater_bridge_received),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = LocalPureGVisualScheme.current.success,
                                        )
                                    }
                                }

                                if (state.bridgeState.isRunning) {
                                    val urls = state.bridgeState.accessUrls.joinToString("\n")
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = MaterialTheme.shapes.medium,
                                        colors = SurfaceDefaults.colors(
                                            containerColor = LocalPureGVisualScheme.current.surfaceContainerLow,
                                            contentColor = LocalPureGVisualScheme.current.onSurface,
                                        ),
                                        border = Border(
                                            border = BorderStroke(1.dp, LocalPureGVisualScheme.current.primary),
                                            shape = MaterialTheme.shapes.medium,
                                        ),
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(
                                                text = stringResource(CoreR.string.updater_bridge_title),
                                                style = MaterialTheme.typography.titleMedium,
                                                color = LocalPureGVisualScheme.current.primary,
                                            )
                                            Text(
                                                text = if (urls.isNotEmpty()) {
                                                    stringResource(
                                                        CoreR.string.updater_bridge_instructions,
                                                        urls,
                                                        state.bridgeState.pinCode,
                                                    )
                                                } else {
                                                    stringResource(CoreR.string.updater_bridge_no_lan_ip)
                                                },
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = LocalPureGVisualScheme.current.onSurface,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "updater_repo_section") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            colors = SurfaceDefaults.colors(
                                containerColor = LocalPureGVisualScheme.current.surfaceContainerHigh,
                                contentColor = LocalPureGVisualScheme.current.onSurface,
                            ),
                            border = Border(
                                border = BorderStroke(1.dp, LocalPureGVisualScheme.current.sheetBorder),
                                shape = MaterialTheme.shapes.medium,
                            ),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = stringResource(CoreR.string.updater_repo_label),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = LocalPureGVisualScheme.current.onSurface,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    PureGTvTextField(
                                        value = repoInput,
                                        onValueChange = { repoInput = it },
                                        placeholder = stringResource(CoreR.string.updater_repo_placeholder),
                                        keyboardType = KeyboardType.Uri,
                                        onImeDone = { controller.saveRepositorySlug(repoInput) },
                                        modifier = Modifier.weight(1f),
                                    )
                                    PureGFilterChip(
                                        label = stringResource(CoreR.string.updater_repo_save),
                                        selected = false,
                                        onClick = { controller.saveRepositorySlug(repoInput) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdaterStatusBanner(state: GitHubUpdaterUiState) {
    val errorText = when (state.errorKind) {
        UpdaterErrorKind.MISSING_TOKEN_OR_UNAUTHORIZED -> stringResource(CoreR.string.updater_error_auth)
        UpdaterErrorKind.RATE_LIMITED -> stringResource(CoreR.string.updater_error_rate_limit)
        UpdaterErrorKind.REPO_NOT_FOUND -> stringResource(CoreR.string.updater_error_not_found)
        UpdaterErrorKind.REPO_ACCESS_DENIED -> stringResource(CoreR.string.updater_error_repo_access)
        UpdaterErrorKind.INVALID_REPO -> stringResource(CoreR.string.updater_error_invalid_repo)
        UpdaterErrorKind.NO_COMPATIBLE_ASSET -> stringResource(CoreR.string.updater_error_no_asset)
        UpdaterErrorKind.SHA256_MISMATCH -> stringResource(CoreR.string.updater_error_sha256)
        UpdaterErrorKind.TOKEN_SAVE_FAILED -> stringResource(CoreR.string.updater_error_token_save)
        UpdaterErrorKind.NETWORK_OR_IO -> stringResource(CoreR.string.updater_error_network)
        UpdaterErrorKind.INSTALLER_ERROR -> stringResource(CoreR.string.updater_error_installer)
        UpdaterErrorKind.UNKNOWN_SOURCES_SETTINGS_UNAVAILABLE ->
            stringResource(CoreR.string.updater_error_unknown_sources)
        null -> null
    }

    val statusText = when {
        errorText != null -> errorText
        state.phase == UpdatePhase.CHECKING -> stringResource(CoreR.string.updater_status_checking)
        state.phase == UpdatePhase.UP_TO_DATE -> stringResource(
            CoreR.string.updater_status_up_to_date,
            state.latestRelease?.tagName ?: state.currentVersionName,
        )
        state.phase == UpdatePhase.UPDATE_AVAILABLE -> stringResource(
            CoreR.string.updater_status_available,
            state.latestRelease?.tagName.orEmpty(),
            state.latestRelease?.apkAsset?.name.orEmpty(),
        )
        state.phase == UpdatePhase.DOWNLOADING -> stringResource(
            CoreR.string.updater_status_downloading,
            state.downloadProgressPercent,
        )
        state.phase == UpdatePhase.READY_TO_INSTALL -> stringResource(
            CoreR.string.updater_status_ready_install,
            state.latestRelease?.apkAsset?.name.orEmpty(),
        )
        else -> stringResource(CoreR.string.updater_status_idle)
    }

    val containerColor = when {
        errorText != null -> LocalPureGVisualScheme.current.errorContainer
        state.phase == UpdatePhase.UPDATE_AVAILABLE ||
            state.phase == UpdatePhase.READY_TO_INSTALL ||
            state.phase == UpdatePhase.UP_TO_DATE -> LocalPureGVisualScheme.current.successContainer
        else -> LocalPureGVisualScheme.current.surfaceContainerHigh
    }

    val contentColor = when {
        errorText != null -> LocalPureGVisualScheme.current.onErrorContainer
        state.phase == UpdatePhase.UPDATE_AVAILABLE ||
            state.phase == UpdatePhase.READY_TO_INSTALL ||
            state.phase == UpdatePhase.UP_TO_DATE -> LocalPureGVisualScheme.current.success
        else -> LocalPureGVisualScheme.current.primary
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.weight(1f),
            shape = MaterialTheme.shapes.medium,
            colors = SurfaceDefaults.colors(
                containerColor = containerColor,
                contentColor = contentColor,
            ),
            border = Border(
                border = BorderStroke(1.dp, contentColor.copy(alpha = 0.45f)),
                shape = MaterialTheme.shapes.medium,
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = contentColor,
                    maxLines = 3,
                )
                val detail = state.errorDetail
                if (errorText != null && !detail.isNullOrBlank()) {
                    Text(
                        text = stringResource(CoreR.string.updater_error_detail_format, detail),
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor.copy(alpha = 0.85f),
                        maxLines = 2,
                    )
                }
            }
        }
        PureGStatusPill(
            text = stringResource(CoreR.string.updater_current_version_format, state.currentVersionName),
            containerColor = LocalPureGVisualScheme.current.surfaceContainerHigh,
            contentColor = LocalPureGVisualScheme.current.onSurface,
        )
    }
}
