package io.pureg.cleanyourtv.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import io.pureg.cleanyourtv.R
import io.pureg.cleanyourtv.bridge.CleanYourTvBridgeContract
import io.pureg.cleanyourtv.core.R as CoreR
import io.pureg.cleanyourtv.ui.components.PureGFilterChip
import io.pureg.cleanyourtv.ui.components.PureGLinearProgressBar
import io.pureg.cleanyourtv.ui.components.verticalFadingEdges
import io.pureg.cleanyourtv.ui.theme.LocalPureGVisualScheme
import io.pureg.cleanyourtv.ui.theme.LocalUltraLightMode
import io.pureg.cleanyourtv.ui.theme.TvFocusDefaults
import io.pureg.cleanyourtv.updater.GitHubReleaseClient
import io.pureg.cleanyourtv.updater.GitHubReleaseInfo
import io.pureg.cleanyourtv.updater.GitHubUpdaterController
import io.pureg.cleanyourtv.updater.GitHubUpdaterUiState
import io.pureg.cleanyourtv.updater.GitHubVersionComparator
import io.pureg.cleanyourtv.updater.UpdatePhase
import io.pureg.cleanyourtv.updater.UpdaterErrorKind
import java.util.Locale

internal enum class CompanionBackAction {
    CLOSE_INLINE_UPDATES,
    FOCUS_NAV_BAR,
    CLOSE_APP,
}

internal object CompanionUpdatesPolicy {
    fun resolveBackAction(
        activeTabKey: String,
        isInlineUpdatesOpen: Boolean,
        isContentFocused: Boolean = false,
    ): CompanionBackAction = when {
        activeTabKey == CleanYourTvBridgeContract.TAB_ADB && isInlineUpdatesOpen ->
            CompanionBackAction.CLOSE_INLINE_UPDATES
        isContentFocused -> CompanionBackAction.FOCUS_NAV_BAR
        else -> CompanionBackAction.CLOSE_APP
    }

    fun canOfferUpdateAction(state: GitHubUpdaterUiState): Boolean {
        val release = state.latestRelease ?: return false
        return GitHubVersionComparator.canOfferDownload(
            currentVersion = state.currentVersionName,
            remoteTag = release.tagName,
        )
    }

    fun hasPublishedSha256(release: GitHubReleaseInfo?): Boolean =
        GitHubReleaseClient.isValidSha256Hex(release?.apkAsset?.expectedSha256)

    fun formatVersionTag(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return if (trimmed.startsWith("v", ignoreCase = true)) {
            "v${trimmed.substring(1)}"
        } else {
            "v$trimmed"
        }
    }

    fun formatSizeMb(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f MB", mb)
    }

    fun formatDownloadSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return ""
        return if (bytesPerSec >= 1024L * 1024L) {
            String.format(Locale.US, "%.1f MB/s", bytesPerSec / (1024.0 * 1024.0))
        } else {
            val kb = (bytesPerSec / 1024.0).coerceAtLeast(1.0)
            String.format(Locale.US, "%.0f KB/s", kb)
        }
    }

    fun formatReleaseDate(isoTimestamp: String): String {
        val clean = isoTimestamp.trim()
        if (clean.length < 10) return ""
        return clean.substring(0, 10)
    }

    fun shortRepositoryName(slug: String): String {
        val clean = slug.trim()
        if (clean.isEmpty()) return ""
        return clean.substringAfterLast('/').ifBlank { clean }
    }

    fun extractReadableNotes(rawNotes: String): List<String> {
        if (rawNotes.isBlank()) return emptyList()
        val shaRegex = Regex("^[a-fA-F0-9]{64}\\b")
        return rawNotes.lines()
            .map { it.trim().trimStart('#', '-', '*', '•', ' ') }
            .filter { line ->
                line.isNotBlank() &&
                    !shaRegex.containsMatchIn(line) &&
                    !line.startsWith("SHA-256", ignoreCase = true) &&
                    !line.startsWith("Checksum", ignoreCase = true)
            }
            .take(5)
    }
}

/**
 * Painel inline de **Atualizações (GitHub)** dentro de `Sistema & ADB`, alinhado
 * à anatomia visual do `PureG Launcher` nos 3 temas (Material, Glass e Nothing, Dia e Noite).
 */
@Composable
internal fun GitHubUpdaterInlinePane(
    controller: GitHubUpdaterController,
    onBack: () -> Unit,
    activeSidebarFocusRequester: FocusRequester,
    entryFocusRequester: FocusRequester = remember { FocusRequester() },
    modifier: Modifier = Modifier,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by controller.uiState.collectAsStateWithLifecycle()
    val scheme = LocalPureGVisualScheme.current
    val ultraLight = LocalUltraLightMode.current
    val isTopTabs = LocalCompanionIsTopTabsLayout.current
    val isInlineLocked = LocalCompanionInlineUpdatesLocked.current
    val listState = rememberLazyListState()

    val backButtonFocusRequester = remember { FocusRequester() }
    val cancelActionFocusRequester = remember { FocusRequester() }

    val canOfferDownload = remember(state.currentVersionName, state.latestRelease?.tagName) {
        CompanionUpdatesPolicy.canOfferUpdateAction(state)
    }
    val isTransferActive = state.phase == UpdatePhase.DOWNLOADING ||
        state.phase == UpdatePhase.VERIFYING_SHA256
    val readableNotes = remember(state.latestRelease?.notes) {
        CompanionUpdatesPolicy.extractReadableNotes(state.latestRelease?.notes.orEmpty())
    }
    val shortRepoName = remember(state.repositorySlug) {
        CompanionUpdatesPolicy.shortRepositoryName(state.repositorySlug)
    }

    LaunchedEffect(Unit) {
        controller.refreshCapabilities()
        if (state.phase == UpdatePhase.IDLE) {
            controller.checkForUpdates()
        }
        listState.scrollToItem(0)
        withFrameNanos { }
        val target = if (isTransferActive) cancelActionFocusRequester else entryFocusRequester
        runCatching { target.requestFocus() }
        withFrameNanos { }
        listState.scrollToItem(0)
    }

    // Mantém o foco D-Pad estável quando entra em transferência (o botão principal dá lugar ao Cancelar)
    LaunchedEffect(isTransferActive) {
        withFrameNanos { }
        if (isTransferActive) {
            runCatching { cancelActionFocusRequester.requestFocus() }
        } else {
            runCatching { entryFocusRequester.requestFocus() }
        }
        withFrameNanos { }
        listState.scrollToItem(0)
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

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Cabeçalho inline com botão de regresso a Sistema & ADB + versão instalada vs. repositório público
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PureGFilterChip(
                label = stringResource(R.string.companion_updater_back_to_system),
                selected = false,
                leadingIcon = Icons.AutoMirrored.Rounded.ArrowBack,
                onClick = onBack,
                compact = true,
                modifier = Modifier
                    .focusRequester(backButtonFocusRequester)
                    .focusProperties {
                        if (isInlineLocked || isTopTabs) {
                            up = FocusRequester.Cancel
                            left = FocusRequester.Cancel
                        } else {
                            left = activeSidebarFocusRequester
                        }
                    },
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = if (scheme.profile.isNothing) {
                        stringResource(R.string.companion_updater_title).uppercase()
                    } else {
                        stringResource(R.string.companion_updater_title)
                    },
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = scheme.headlineFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                    ),
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(
                        R.string.companion_updater_installed_vs_latest,
                        state.currentVersionName,
                        shortRepoName,
                    ),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = scheme.labelFont,
                        fontFeatureSettings = "tnum",
                    ),
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalFadingEdges(
                    topHeight = if (listState.canScrollBackward) 12.dp else 0.dp,
                    bottomHeight = if (listState.canScrollForward) 16.dp else 0.dp,
                    enabled = !ultraLight,
                ),
            contentPadding = PaddingValues(top = 4.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            state.latestRelease?.let { release ->
                item(key = "inline_updater_version_comparison") {
                    InlineUpdaterVersionHeader(
                        currentVersion = state.currentVersionName,
                        release = release,
                        canOfferDownload = canOfferDownload,
                    )
                }
            }

            item(key = "inline_updater_unified_card") {
                InlineUpdaterUnifiedActionCard(
                    state = state,
                    canOfferDownload = canOfferDownload,
                    ultraLight = ultraLight,
                    primaryFocusRequester = entryFocusRequester,
                    cancelFocusRequester = cancelActionFocusRequester,
                    backButtonFocusRequester = backButtonFocusRequester,
                    onPrimaryAction = {
                        when {
                            canOfferDownload &&
                                state.phase == UpdatePhase.READY_TO_INSTALL &&
                                state.downloadedApkPath != null -> controller.installDownloadedApk()

                            canOfferDownload && state.phase == UpdatePhase.UPDATE_AVAILABLE ->
                                controller.downloadAndInstall()

                            canOfferDownload &&
                                state.phase == UpdatePhase.ERROR &&
                                state.downloadedApkPath != null -> controller.installDownloadedApk()

                            canOfferDownload &&
                                state.phase == UpdatePhase.ERROR &&
                                state.errorKind == UpdaterErrorKind.SHA256_MISMATCH ->
                                controller.downloadAndInstall()

                            else -> controller.checkForUpdates()
                        }
                    },
                    onCancelDownload = controller::cancelDownload,
                    onBack = onBack,
                )
            }

            if (!state.canRequestPackageInstalls) {
                item(key = "inline_updater_permission_card") {
                    InlineUpdaterPermissionCard(
                        onClick = controller::openUnknownSourcesPermission,
                        activeSidebarFocusRequester = activeSidebarFocusRequester,
                    )
                }
            }

            if (readableNotes.isNotEmpty()) {
                item(key = "inline_updater_notes_card") {
                    InlineUpdaterNotesCard(notes = readableNotes)
                }
            }
        }
    }
}

@Composable
private fun InlineUpdaterVersionHeader(
    currentVersion: String,
    release: GitHubReleaseInfo,
    canOfferDownload: Boolean,
) {
    val scheme = LocalPureGVisualScheme.current
    val isNothing = scheme.profile.isNothing
    val containerShape = RoundedCornerShape(if (scheme.profile.isMaterial) 18.dp else scheme.cardRadius)
    val pillShape = RoundedCornerShape(if (isNothing) scheme.chipRadius else 999.dp)

    val currentFormatted = CompanionUpdatesPolicy.formatVersionTag(currentVersion)
    val targetFormatted = CompanionUpdatesPolicy.formatVersionTag(release.tagName)
    val sizeLabel = CompanionUpdatesPolicy.formatSizeMb(release.apkAsset.sizeBytes)
    val dateLabel = CompanionUpdatesPolicy.formatReleaseDate(release.publishedAt)

    val versionLabel = if (canOfferDownload) {
        "$currentFormatted → $targetFormatted"
    } else {
        "$currentFormatted · $targetFormatted"
    }

    val cardBg = if (scheme.profile.isMaterial) scheme.surfaceContainerHigh else scheme.cardSurface
    val cardBorder = if (scheme.profile.isMaterial) Color.Transparent else scheme.sheetBorder

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(containerShape)
            .background(cardBg, containerShape)
            .border(BorderStroke(1.dp, cardBorder), containerShape)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier
                    .clip(pillShape)
                    .background(
                        color = if (canOfferDownload) {
                            if (isNothing) scheme.surfaceContainerHigh else scheme.primaryContainer
                        } else {
                            scheme.surfaceContainer
                        },
                        shape = pillShape,
                    )
                    .then(
                        if (isNothing && canOfferDownload) {
                            Modifier.border(1.dp, scheme.primary, pillShape)
                        } else {
                            Modifier
                        },
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (isNothing && canOfferDownload) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .background(scheme.primary, CircleShape),
                    )
                }
                Text(
                    text = versionLabel,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = if (isNothing) scheme.labelFont else scheme.headlineFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        fontFeatureSettings = "tnum",
                        letterSpacing = if (isNothing) 0.5.sp else 0.sp,
                    ),
                    color = if (canOfferDownload && !isNothing) {
                        scheme.onPrimaryContainer
                    } else {
                        scheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            val hasSha256 = CompanionUpdatesPolicy.hasPublishedSha256(release)
            val shaBadgeBg = if (hasSha256) scheme.successContainer else scheme.surfaceContainerHigh
            val shaBadgeFg = if (hasSha256) scheme.onSuccessContainer else scheme.onSurfaceVariant
            val shaBadgeLabel = stringResource(
                if (hasSha256) {
                    R.string.companion_updater_sha256_verified
                } else {
                    R.string.companion_updater_sha256_unavailable
                },
            )
            Row(
                modifier = Modifier
                    .clip(pillShape)
                    .background(shaBadgeBg, pillShape)
                    .then(
                        if (!hasSha256) {
                            Modifier.border(1.dp, scheme.outlineVariant.copy(alpha = 0.6f), pillShape)
                        } else {
                            Modifier
                        },
                    )
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (hasSha256) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = shaBadgeFg,
                        modifier = Modifier.size(13.dp),
                    )
                }
                Text(
                    text = if (isNothing) shaBadgeLabel.uppercase() else shaBadgeLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = scheme.labelFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                    ),
                    color = shaBadgeFg,
                    maxLines = 1,
                )
            }
        }

        val metadataParts = buildList {
            if (!canOfferDownload) {
                add(stringResource(R.string.companion_updater_up_to_date, currentFormatted))
            } else {
                add(release.apkAsset.name)
            }
            if (sizeLabel.isNotBlank()) add(sizeLabel)
            if (dateLabel.isNotBlank()) add(dateLabel)
        }
        Text(
            text = metadataParts.joinToString(" · "),
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = scheme.labelFont,
                fontSize = 12.sp,
                fontFeatureSettings = "tnum",
            ),
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun InlineUpdaterUnifiedActionCard(
    state: GitHubUpdaterUiState,
    canOfferDownload: Boolean,
    ultraLight: Boolean,
    primaryFocusRequester: FocusRequester,
    cancelFocusRequester: FocusRequester,
    backButtonFocusRequester: FocusRequester,
    onPrimaryAction: () -> Unit,
    onCancelDownload: () -> Unit,
    onBack: () -> Unit,
) {
    val scheme = LocalPureGVisualScheme.current
    val isNothing = scheme.profile.isNothing
    val containerShape = RoundedCornerShape(if (scheme.profile.isMaterial) 18.dp else scheme.cardRadius)
    val cardBg = if (scheme.profile.isMaterial) scheme.surfaceContainer else scheme.cardSurface
    val cardBorder = if (scheme.profile.isMaterial) Color.Transparent else scheme.sheetBorder

    val activeStepIndex = when (state.phase) {
        UpdatePhase.IDLE -> -1
        UpdatePhase.CHECKING -> 0
        UpdatePhase.UP_TO_DATE, UpdatePhase.UPDATE_AVAILABLE -> 1
        UpdatePhase.DOWNLOADING -> 1
        UpdatePhase.VERIFYING_SHA256 -> 2
        UpdatePhase.READY_TO_INSTALL -> 3
        UpdatePhase.ERROR -> when (state.errorKind) {
            UpdaterErrorKind.SHA256_MISMATCH,
            UpdaterErrorKind.SHA256_MISSING,
            -> 2
            UpdaterErrorKind.INSTALLER_ERROR,
            UpdaterErrorKind.UNKNOWN_SOURCES_SETTINGS_UNAVAILABLE,
            -> 3
            else -> if (state.latestRelease != null) 1 else 0
        }
    }
    val completedUpTo = when (state.phase) {
        UpdatePhase.UP_TO_DATE -> 3
        UpdatePhase.UPDATE_AVAILABLE -> 0
        UpdatePhase.DOWNLOADING -> 0
        UpdatePhase.VERIFYING_SHA256 -> 1
        UpdatePhase.READY_TO_INSTALL -> 2
        else -> -1
    }
    val hasError = state.phase == UpdatePhase.ERROR

    val stepLabels = listOf(
        stringResource(R.string.companion_updater_step_check),
        stringResource(R.string.companion_updater_step_download),
        stringResource(R.string.companion_updater_step_verify),
        stringResource(R.string.companion_updater_step_install),
    )

    val errorText = when (state.errorKind) {
        UpdaterErrorKind.MISSING_TOKEN_OR_UNAUTHORIZED -> stringResource(CoreR.string.updater_error_auth)
        UpdaterErrorKind.RATE_LIMITED -> stringResource(CoreR.string.updater_error_rate_limit)
        UpdaterErrorKind.REPO_NOT_FOUND -> stringResource(CoreR.string.updater_error_not_found)
        UpdaterErrorKind.REPO_ACCESS_DENIED -> stringResource(CoreR.string.updater_error_repo_access)
        UpdaterErrorKind.INVALID_REPO -> stringResource(CoreR.string.updater_error_invalid_repo)
        UpdaterErrorKind.NO_COMPATIBLE_ASSET -> stringResource(CoreR.string.updater_error_no_asset)
        UpdaterErrorKind.SHA256_MISMATCH,
        UpdaterErrorKind.SHA256_MISSING,
        -> stringResource(CoreR.string.updater_error_sha256)
        UpdaterErrorKind.NETWORK_OR_IO -> stringResource(CoreR.string.updater_error_network)
        UpdaterErrorKind.INSTALLER_ERROR -> stringResource(CoreR.string.updater_error_installer)
        UpdaterErrorKind.UNKNOWN_SOURCES_SETTINGS_UNAVAILABLE ->
            stringResource(CoreR.string.updater_error_unknown_sources)
        null -> null
    }

    val statusText = when {
        errorText != null -> errorText
        state.phase == UpdatePhase.CHECKING -> stringResource(CoreR.string.updater_status_checking)
        state.phase == UpdatePhase.VERIFYING_SHA256 -> stringResource(R.string.companion_updater_status_verifying)
        state.phase == UpdatePhase.DOWNLOADING -> stringResource(
            CoreR.string.updater_status_downloading,
            state.downloadProgressPercent.coerceIn(0, 100),
        )
        state.phase == UpdatePhase.READY_TO_INSTALL && canOfferDownload -> stringResource(
            CoreR.string.updater_status_ready_install,
            state.latestRelease?.apkAsset?.name.orEmpty(),
        )
        state.phase == UpdatePhase.UPDATE_AVAILABLE && canOfferDownload -> stringResource(
            CoreR.string.updater_status_available,
            state.latestRelease?.tagName.orEmpty(),
            state.latestRelease?.apkAsset?.name.orEmpty(),
        )
        state.phase == UpdatePhase.UP_TO_DATE || (state.latestRelease != null && !canOfferDownload) ->
            stringResource(
                R.string.companion_updater_up_to_date,
                CompanionUpdatesPolicy.formatVersionTag(state.currentVersionName),
            )
        else -> stringResource(CoreR.string.updater_status_idle)
    }

    val isTransferActive = state.phase == UpdatePhase.DOWNLOADING ||
        state.phase == UpdatePhase.VERIFYING_SHA256

    val primaryActionLabel = when {
        canOfferDownload &&
            state.phase == UpdatePhase.READY_TO_INSTALL &&
            state.downloadedApkPath != null -> stringResource(CoreR.string.updater_install_ready_button)
        canOfferDownload && state.phase == UpdatePhase.UPDATE_AVAILABLE ->
            stringResource(CoreR.string.updater_download_install_button)
        canOfferDownload &&
            state.phase == UpdatePhase.ERROR &&
            state.downloadedApkPath != null -> stringResource(CoreR.string.updater_install_ready_button)
        canOfferDownload &&
            state.phase == UpdatePhase.ERROR &&
            state.errorKind == UpdaterErrorKind.SHA256_MISMATCH ->
            stringResource(CoreR.string.updater_download_install_button)
        else -> stringResource(CoreR.string.updater_check_button)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(containerShape)
            .background(cardBg, containerShape)
            .border(BorderStroke(1.dp, cardBorder), containerShape)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        // Indicador de 4 etapas (Verificar -> Transferir -> Validar SHA-256 -> Instalar)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            stepLabels.forEachIndexed { index, label ->
                val isDone = !hasError && index <= completedUpTo
                val isCurrent = index == activeStepIndex && !isDone
                val isFailed = hasError && index == activeStepIndex

                val dotBg = when {
                    isFailed -> scheme.error
                    isDone -> scheme.success
                    isCurrent -> scheme.primary
                    else -> scheme.surfaceContainerHighest
                }
                val dotFg = when {
                    isFailed -> scheme.onError
                    isDone -> scheme.onSuccess
                    isCurrent -> scheme.onPrimary
                    else -> scheme.onSurfaceVariant
                }
                val labelColor = when {
                    isFailed -> scheme.readableErrorText
                    isCurrent || isDone -> scheme.onSurface
                    else -> scheme.onSurfaceVariant
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(dotBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            isDone -> Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = dotFg,
                                modifier = Modifier.size(12.dp),
                            )
                            isFailed -> Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = null,
                                tint = dotFg,
                                modifier = Modifier.size(12.dp),
                            )
                            else -> Text(
                                text = "${index + 1}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = scheme.labelFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = dotFg,
                            )
                        }
                    }
                    Text(
                        text = if (isNothing) label.uppercase() else label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = if (isNothing) scheme.labelFont else scheme.bodyFont,
                            fontWeight = if (isCurrent || isDone || isFailed) FontWeight.SemiBold else FontWeight.Normal,
                            fontSize = 11.sp,
                        ),
                        color = labelColor,
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Progresso linear + métricas (MB, velocidade e %) ou indeterminado em CHECKING / VERIFYING_SHA256
        when (state.phase) {
            UpdatePhase.DOWNLOADING -> {
                val totalBytes = state.totalBytes.takeIf { it > 0L }
                    ?: (state.latestRelease?.apkAsset?.sizeBytes ?: 0L)
                val pct = state.downloadProgressPercent.coerceIn(0, 100)
                val downloadedBytes = state.downloadedBytes.takeIf { it > 0L }
                    ?: if (totalBytes > 0L) (totalBytes * pct) / 100L else 0L
                val speedLabel = CompanionUpdatesPolicy.formatDownloadSpeed(state.downloadSpeedBytesPerSec)
                val metricsParts = buildList {
                    if (totalBytes > 0L) {
                        add(
                            "${CompanionUpdatesPolicy.formatSizeMb(downloadedBytes)} / " +
                                CompanionUpdatesPolicy.formatSizeMb(totalBytes),
                        )
                    } else if (downloadedBytes > 0L) {
                        add(CompanionUpdatesPolicy.formatSizeMb(downloadedBytes))
                    }
                    if (speedLabel.isNotBlank()) add(speedLabel)
                    add("$pct%")
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = scheme.bodyFont,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = metricsParts.joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = scheme.labelFont,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = scheme.primary,
                            maxLines = 1,
                        )
                    }
                    PureGLinearProgressBar(
                        progress = pct / 100f,
                        color = scheme.primary,
                        trackColor = scheme.surfaceContainerHighest,
                    )
                }
            }

            UpdatePhase.CHECKING, UpdatePhase.VERIFYING_SHA256 -> {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = scheme.bodyFont,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = scheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    InlineIndeterminateProgressBar(
                        color = scheme.primary,
                        trackColor = scheme.surfaceContainerHighest,
                        ultraLight = ultraLight,
                    )
                }
            }

            else -> {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = scheme.bodyFont,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = if (hasError) scheme.readableErrorText else scheme.onSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val detail = state.errorDetail
                    if (hasError && !detail.isNullOrBlank()) {
                        Text(
                            text = stringResource(CoreR.string.updater_error_detail_format, detail),
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // Linha única de ações D-Pad estável (Ação principal + Cancelar / Voltar)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isTransferActive) {
                PureGFilterChip(
                    label = stringResource(R.string.companion_updater_cancel),
                    selected = true,
                    onClick = onCancelDownload,
                    modifier = Modifier
                        .focusRequester(cancelFocusRequester)
                        .focusProperties {
                            left = backButtonFocusRequester
                            up = backButtonFocusRequester
                            down = FocusRequester.Cancel
                        },
                )
            } else {
                PureGFilterChip(
                    label = primaryActionLabel,
                    selected = canOfferDownload || state.phase == UpdatePhase.CHECKING,
                    onClick = onPrimaryAction,
                    modifier = Modifier
                        .focusRequester(primaryFocusRequester)
                        .focusProperties {
                            left = backButtonFocusRequester
                            up = backButtonFocusRequester
                        },
                )
                PureGFilterChip(
                    label = stringResource(R.string.app_menu_close),
                    selected = false,
                    onClick = onBack,
                    modifier = Modifier.focusProperties {
                        up = backButtonFocusRequester
                    },
                )
            }
        }
    }
}

@Composable
private fun InlineIndeterminateProgressBar(
    color: Color,
    trackColor: Color,
    ultraLight: Boolean,
) {
    if (ultraLight) {
        PureGLinearProgressBar(
            progress = 1f,
            color = color.copy(alpha = 0.65f),
            trackColor = trackColor,
        )
        return
    }
    val transition = rememberInfiniteTransition(label = "inline_updater_indeterminate")
    val fraction by transition.animateFloat(
        initialValue = 0.2f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "inline_updater_indeterminate_bar",
    )
    PureGLinearProgressBar(
        progress = fraction,
        color = color,
        trackColor = trackColor,
    )
}

@Composable
private fun InlineUpdaterPermissionCard(
    onClick: () -> Unit,
    activeSidebarFocusRequester: FocusRequester,
) {
    val scheme = LocalPureGVisualScheme.current
    val isTopTabs = LocalCompanionIsTopTabsLayout.current
    val isInlineLocked = LocalCompanionInlineUpdatesLocked.current
    val isNothing = scheme.profile.isNothing
    val cardShape = RoundedCornerShape(if (scheme.profile.isMaterial) 18.dp else scheme.cardRadius)
    val pillShape = RoundedCornerShape(if (isNothing) scheme.chipRadius else 999.dp)
    var isFocused by remember { mutableStateOf(false) }

    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused }
            .focusProperties {
                left = if (isTopTabs || isInlineLocked) FocusRequester.Cancel else activeSidebarFocusRequester
            },
        shape = ClickableSurfaceDefaults.shape(shape = cardShape),
        colors = TvFocusDefaults.cardColors(
            containerColor = if (scheme.profile.isMaterial) scheme.surfaceContainerHigh else scheme.cardSurface,
            contentColor = scheme.onSurface,
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, scheme.warning.copy(alpha = 0.7f)), shape = cardShape),
            focusedBorder = Border(
                BorderStroke(
                    scheme.focusBorderWidth,
                    if (scheme.profile.isGlass) scheme.focusRingColor else scheme.itemFocusedBorder,
                ),
                shape = cardShape,
            ),
        ),
        scale = TvFocusDefaults.cardScale(isListRow = true),
        glow = TvFocusDefaults.cardGlow(),
    ) {
        val titleColor = if (isFocused) scheme.itemFocusedText else scheme.onSurface
        val bodyColor = if (isFocused) scheme.focusSubtext else scheme.onSurfaceVariant

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(scheme.controlRadius))
                    .background(
                        if (isFocused) {
                            scheme.itemFocusedText.copy(alpha = 0.16f)
                        } else {
                            scheme.warning.copy(alpha = 0.18f)
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_shield_clean),
                    contentDescription = null,
                    tint = if (isFocused) scheme.itemFocusedText else scheme.warning,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(CoreR.string.updater_permission_needed_title),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = scheme.headlineFont,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = titleColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.companion_updater_permission_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = bodyColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .clip(pillShape)
                    .background(
                        if (isFocused) scheme.itemFocusedText.copy(alpha = 0.16f) else scheme.surfaceContainerHighest,
                        pillShape,
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = if (isNothing) {
                        stringResource(CoreR.string.updater_permission_open_settings).uppercase()
                    } else {
                        stringResource(CoreR.string.updater_permission_open_settings)
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = scheme.labelFont,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = if (isFocused) {
                        scheme.itemFocusedText
                    } else if (isNothing) {
                        scheme.onSurface
                    } else {
                        scheme.primary
                    },
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun InlineUpdaterNotesCard(
    notes: List<String>,
) {
    val scheme = LocalPureGVisualScheme.current
    val shape = RoundedCornerShape(if (scheme.profile.isMaterial) 18.dp else scheme.cardRadius)
    val cardBg = if (scheme.profile.isMaterial) scheme.surfaceContainer else scheme.cardSurface
    val cardBorder = if (scheme.profile.isMaterial) Color.Transparent else scheme.sheetBorder

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cardBg, shape)
            .border(BorderStroke(1.dp, cardBorder), shape)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = if (scheme.profile.isNothing) {
                stringResource(R.string.companion_updater_release_notes_title).uppercase()
            } else {
                stringResource(R.string.companion_updater_release_notes_title)
            },
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = scheme.labelFont,
                fontWeight = FontWeight.SemiBold,
            ),
            color = scheme.onSurfaceVariant,
            maxLines = 1,
        )
        notes.forEach { line ->
            Text(
                text = "• $line",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
