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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import io.pureg.cleanyourtv.ui.components.PureGFilterChip
import io.pureg.cleanyourtv.ui.components.PureGLinearProgressBar
import io.pureg.cleanyourtv.ui.components.PureGStatusPill
import io.pureg.cleanyourtv.ui.theme.LocalPureGVisualScheme
import io.pureg.cleanyourtv.updater.GitHubUpdaterController
import io.pureg.cleanyourtv.updater.GitHubUpdaterUiState
import io.pureg.cleanyourtv.updater.GitHubVersionComparator
import io.pureg.cleanyourtv.updater.UpdatePhase
import io.pureg.cleanyourtv.updater.UpdaterErrorKind

/**
 * Diálogo simplificado de atualizações OTA públicas do **PureG Clean Debloat**
 * (`Barbara83PT/PureGCleanDebloat`), em fluxo único alinhado ao `PureG Launcher`:
 * versão instalada vs. última release, progresso linear com verificação SHA-256
 * e aviso de permissão apenas quando necessário.
 */
@Composable
fun GitHubUpdaterDialog(
    controller: GitHubUpdaterController,
    onDismiss: () -> Unit,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by controller.uiState.collectAsStateWithLifecycle()
    val scheme = LocalPureGVisualScheme.current
    val checkButtonFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        controller.refreshCapabilities()
        if (state.phase == UpdatePhase.IDLE) {
            controller.checkForUpdates()
        }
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
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            colors = SurfaceDefaults.colors(
                containerColor = scheme.surface,
                contentColor = scheme.onSurface,
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 44.dp, vertical = 28.dp),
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
                            text = stringResource(R.string.companion_updater_title),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.companion_updater_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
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
                            selected = state.phase == UpdatePhase.CHECKING,
                            onClick = controller::checkForUpdates,
                            modifier = Modifier.focusRequester(checkButtonFocusRequester),
                        )
                        PureGFilterChip(
                            label = stringResource(R.string.app_menu_close),
                            selected = false,
                            onClick = onDismiss,
                        )
                    }
                }

                UpdaterStatusBanner(state = state)

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (!state.canRequestPackageInstalls) {
                        item(key = "updater_install_permission") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                                colors = SurfaceDefaults.colors(
                                    containerColor = scheme.surfaceContainerHigh,
                                    contentColor = scheme.onSurface,
                                ),
                                border = Border(
                                    border = BorderStroke(1.dp, scheme.warning),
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
                                            fontWeight = FontWeight.SemiBold,
                                            color = scheme.warning,
                                        )
                                        Text(
                                            text = stringResource(R.string.companion_updater_permission_desc),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = scheme.onSurfaceVariant,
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
                        val canDownload = GitHubVersionComparator.canOfferDownload(
                            currentVersion = state.currentVersionName,
                            remoteTag = release.tagName,
                        )
                        val isDownloading = state.phase == UpdatePhase.DOWNLOADING
                        val isReadyToInstall = canDownload &&
                            state.downloadedApkPath != null &&
                            state.phase == UpdatePhase.READY_TO_INSTALL

                        item(key = "updater_release_card") {
                            val accent = if (canDownload) scheme.primary else scheme.success
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                                colors = SurfaceDefaults.colors(
                                    containerColor = scheme.surfaceContainerHigh,
                                    contentColor = scheme.onSurface,
                                ),
                                border = Border(
                                    border = BorderStroke(1.dp, accent.copy(alpha = 0.6f)),
                                    shape = MaterialTheme.shapes.medium,
                                ),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(20.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(
                                                text = if (canDownload) {
                                                    stringResource(
                                                        CoreR.string.updater_status_available,
                                                        release.tagName,
                                                        release.apkAsset.name,
                                                    )
                                                } else {
                                                    stringResource(
                                                        R.string.companion_updater_up_to_date,
                                                        state.currentVersionName,
                                                    )
                                                },
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = accent,
                                            )
                                            Text(
                                                text = stringResource(
                                                    R.string.companion_updater_latest_release,
                                                    release.tagName,
                                                ) + " · " + stringResource(R.string.companion_updater_sha256_verified),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = scheme.onSurfaceVariant,
                                            )
                                            if (release.notes.isNotBlank()) {
                                                Text(
                                                    text = release.notes.lines()
                                                        .filter { it.isNotBlank() }
                                                        .take(3)
                                                        .joinToString(" · "),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = scheme.onSurfaceVariant,
                                                    maxLines = 3,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }

                                        if (canDownload) {
                                            val actionLabel = when {
                                                isDownloading -> "${state.downloadProgressPercent}%"
                                                isReadyToInstall -> stringResource(CoreR.string.updater_install_ready_button)
                                                else -> stringResource(CoreR.string.updater_download_install_button)
                                            }
                                            PureGFilterChip(
                                                label = actionLabel,
                                                selected = true,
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

                                    if (isDownloading) {
                                        PureGLinearProgressBar(
                                            progress = state.downloadProgressPercent / 100f,
                                            color = scheme.primary,
                                            trackColor = scheme.surfaceContainer,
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
}

@Composable
private fun UpdaterStatusBanner(state: GitHubUpdaterUiState) {
    val scheme = LocalPureGVisualScheme.current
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
            R.string.companion_updater_up_to_date,
            state.currentVersionName,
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
        errorText != null -> scheme.errorContainer
        state.phase == UpdatePhase.UPDATE_AVAILABLE ||
            state.phase == UpdatePhase.READY_TO_INSTALL ||
            state.phase == UpdatePhase.UP_TO_DATE -> scheme.successContainer
        else -> scheme.surfaceContainerHigh
    }

    val contentColor = when {
        errorText != null -> scheme.onErrorContainer
        state.phase == UpdatePhase.UPDATE_AVAILABLE ||
            state.phase == UpdatePhase.READY_TO_INSTALL ||
            state.phase == UpdatePhase.UP_TO_DATE -> scheme.onSuccessContainer
        else -> scheme.onSurface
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
                border = BorderStroke(1.dp, contentColor.copy(alpha = 0.35f)),
                shape = MaterialTheme.shapes.medium,
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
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
            containerColor = scheme.surfaceContainerHigh,
            contentColor = scheme.onSurface,
        )
    }
}
