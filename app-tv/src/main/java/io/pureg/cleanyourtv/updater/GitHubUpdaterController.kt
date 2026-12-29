package io.pureg.cleanyourtv.updater

import android.content.Context
import io.pureg.cleanyourtv.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Controla a verificação de releases públicas no GitHub, transferência com verificação SHA-256
 * e autoinstalação do APK TV do PureG Clean Debloat.
 */
class GitHubUpdaterController(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = GitHubReleaseClient()
    private val updatesCacheDir = File(appContext.cacheDir, "updates")

    @Volatile
    private var checkJob: Job? = null

    @Volatile
    private var downloadJob: Job? = null

    private val _uiState = MutableStateFlow(
        GitHubUpdaterUiState(
            currentVersionName = BuildConfig.VERSION_NAME,
            repositorySlug = BuildConfig.GITHUB_UPDATE_REPO,
            canRequestPackageInstalls = false,
        ),
    )
    val uiState: StateFlow<GitHubUpdaterUiState> = _uiState.asStateFlow()

    init {
        scope.launch {
            val canInstall = ApkSelfInstaller.canRequestPackageInstalls(appContext)
            _uiState.update {
                it.copy(
                    repositorySlug = BuildConfig.GITHUB_UPDATE_REPO,
                    canRequestPackageInstalls = canInstall,
                )
            }
            cleanupStaleCache()
            autoCheckIfDue()
        }
    }

    /**
     * Auto-check discreto no arranque do processo: respeita o throttle de `12 h`, usa ETag/304
     * com corpo em cache e mantém as falhas silenciosas (a UI só mostra erros do check manual).
     */
    private fun autoCheckIfDue() {
        val state = UpdateCheckThrottle.load(appContext)
        val now = System.currentTimeMillis()
        if (!UpdateCheckThrottle.shouldCheck(now, state.lastCheckEpochMs)) return
        checkJob = scope.launch {
            checkForUpdatesInternal(
                cachedEtag = state.etag.takeIf { it.isNotBlank() },
                cachedBody = state.cachedBody.takeIf { it.isNotBlank() },
                silentOnFailure = true,
            )
        }
    }

    fun refreshCapabilities() {
        _uiState.update {
            it.copy(
                canRequestPackageInstalls = ApkSelfInstaller.canRequestPackageInstalls(appContext),
            )
        }
    }

    fun checkForUpdates() {
        if (downloadJob?.isActive == true) return
        checkJob?.cancel()
        checkJob = scope.launch {
            checkForUpdatesInternal()
        }
    }

    private suspend fun checkForUpdatesInternal(
        cachedEtag: String? = null,
        cachedBody: String? = null,
        silentOnFailure: Boolean = false,
    ): GitHubReleaseClient.ReleaseFetchResult {
        val repo = _uiState.value.repositorySlug
        _uiState.update {
            it.copy(
                phase = UpdatePhase.CHECKING,
                errorKind = null,
                errorDetail = null,
                canRequestPackageInstalls = ApkSelfInstaller.canRequestPackageInstalls(appContext),
            )
        }

        val result = client.fetchLatestRelease(
            repoSlug = repo,
            token = null,
            cachedEtag = cachedEtag,
            cachedBody = cachedBody,
        )
        when (result) {
            is GitHubReleaseClient.ReleaseFetchResult.Failure -> {
                if (silentOnFailure) {
                    _uiState.update { state ->
                        state.copy(
                            phase = if (state.phase == UpdatePhase.CHECKING) UpdatePhase.IDLE else state.phase,
                            errorKind = null,
                            errorDetail = null,
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            phase = UpdatePhase.ERROR,
                            errorKind = result.errorKind,
                            errorDetail = result.detail,
                        )
                    }
                }
            }
            is GitHubReleaseClient.ReleaseFetchResult.Success -> {
                if (silentOnFailure) {
                    UpdateCheckThrottle.markChecked(
                        appContext,
                        System.currentTimeMillis(),
                        result.etag,
                        result.responseBody,
                        result.release.tagName,
                    )
                }
                val isNewer = GitHubVersionComparator.isRemoteNewer(
                    currentVersion = BuildConfig.VERSION_NAME,
                    remoteTag = result.release.tagName,
                )
                val info = result.release.copy(isNewerThanCurrent = isNewer)
                _uiState.update {
                    val keepDownloaded = it.latestRelease?.tagName == info.tagName &&
                        it.latestRelease.apkAsset.name == info.apkAsset.name &&
                        !it.downloadedApkPath.isNullOrBlank() &&
                        File(it.downloadedApkPath).isFile
                    it.copy(
                        phase = if (isNewer) UpdatePhase.UPDATE_AVAILABLE else UpdatePhase.UP_TO_DATE,
                        latestRelease = info,
                        downloadedApkPath = if (keepDownloaded) it.downloadedApkPath else null,
                        errorKind = null,
                        errorDetail = null,
                    )
                }
            }
        }
        return result
    }

    fun downloadAndInstall() {
        if (downloadJob?.isActive == true ||
            _uiState.value.phase == UpdatePhase.DOWNLOADING ||
            _uiState.value.phase == UpdatePhase.VERIFYING_SHA256
        ) {
            return
        }
        val release = _uiState.value.latestRelease ?: return
        if (!GitHubVersionComparator.canOfferDownload(BuildConfig.VERSION_NAME, release.tagName)) {
            _uiState.update {
                it.copy(
                    phase = UpdatePhase.UP_TO_DATE,
                    errorKind = null,
                    errorDetail = null,
                )
            }
            return
        }
        downloadJob = scope.launch {
            _uiState.update {
                it.copy(
                    phase = UpdatePhase.DOWNLOADING,
                    downloadProgressPercent = 0,
                    downloadedBytes = 0L,
                    totalBytes = release.apkAsset.sizeBytes.coerceAtLeast(0L),
                    downloadSpeedBytesPerSec = 0L,
                    downloadedApkPath = null,
                    errorKind = null,
                    errorDetail = null,
                )
            }

            val destFile = File(updatesCacheDir, "pureg-update-${release.apkAsset.name.substringAfterLast('/')}")
            when (
                val res = client.downloadAsset(
                    asset = release.apkAsset,
                    token = null,
                    destFile = destFile,
                    onProgress = { progress ->
                        _uiState.update {
                            it.copy(
                                downloadProgressPercent = progress.percent,
                                downloadedBytes = progress.downloadedBytes,
                                totalBytes = progress.totalBytes,
                                downloadSpeedBytesPerSec = progress.speedBytesPerSec,
                            )
                        }
                    },
                    onVerifyingSha256 = {
                        _uiState.update {
                            it.copy(
                                phase = UpdatePhase.VERIFYING_SHA256,
                                downloadProgressPercent = 100,
                                downloadSpeedBytesPerSec = 0L,
                            )
                        }
                    },
                )
            ) {
                is GitHubReleaseClient.AssetDownloadResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            phase = UpdatePhase.ERROR,
                            downloadSpeedBytesPerSec = 0L,
                            errorKind = res.errorKind,
                            errorDetail = res.detail,
                        )
                    }
                }
                is GitHubReleaseClient.AssetDownloadResult.Success -> {
                    val canInstall = ApkSelfInstaller.canRequestPackageInstalls(appContext)
                    _uiState.update {
                        it.copy(
                            phase = UpdatePhase.READY_TO_INSTALL,
                            downloadProgressPercent = 100,
                            downloadSpeedBytesPerSec = 0L,
                            downloadedApkPath = res.file.absolutePath,
                            canRequestPackageInstalls = canInstall,
                            errorKind = null,
                            errorDetail = null,
                        )
                    }
                    if (canInstall) {
                        launchInstallerInternal(res.file)
                    }
                }
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _uiState.update { state ->
            val canUpdate = state.latestRelease?.let {
                GitHubVersionComparator.canOfferDownload(state.currentVersionName, it.tagName)
            } == true
            val nextPhase = when {
                canUpdate -> UpdatePhase.UPDATE_AVAILABLE
                state.latestRelease != null -> UpdatePhase.UP_TO_DATE
                else -> UpdatePhase.IDLE
            }
            state.copy(
                phase = nextPhase,
                downloadProgressPercent = 0,
                downloadedBytes = 0L,
                downloadSpeedBytesPerSec = 0L,
                errorKind = null,
                errorDetail = null,
            )
        }
        cleanupStaleCache()
    }

    fun installDownloadedApk() {
        val path = _uiState.value.downloadedApkPath ?: return
        val file = File(path)
        scope.launch {
            val canInstall = ApkSelfInstaller.canRequestPackageInstalls(appContext)
            _uiState.update { it.copy(canRequestPackageInstalls = canInstall) }
            if (!canInstall) {
                openUnknownSourcesPermission()
                return@launch
            }
            launchInstallerInternal(file)
        }
    }

    fun openUnknownSourcesPermission() {
        scope.launch {
            val opened = withContext(Dispatchers.Main) {
                ApkSelfInstaller.openUnknownSourcesSettings(appContext)
            }
            if (!opened) {
                _uiState.update {
                    it.copy(
                        phase = UpdatePhase.ERROR,
                        errorKind = UpdaterErrorKind.UNKNOWN_SOURCES_SETTINGS_UNAVAILABLE,
                        errorDetail = null,
                    )
                }
            }
        }
    }

    private suspend fun launchInstallerInternal(apkFile: File) {
        val validPackage = ApkSelfInstaller.verifyApkPackageMatches(appContext, apkFile)
        val launched = if (validPackage) {
            withContext(Dispatchers.Main) {
                ApkSelfInstaller.launchApkInstaller(appContext, apkFile)
            }
        } else {
            runCatching { apkFile.delete() }
            false
        }
        if (!launched) {
            _uiState.update {
                it.copy(
                    phase = UpdatePhase.ERROR,
                    downloadedApkPath = if (validPackage) it.downloadedApkPath else null,
                    errorKind = UpdaterErrorKind.INSTALLER_ERROR,
                    errorDetail = null,
                )
            }
        }
    }

    private fun cleanupStaleCache() {
        scope.launch {
            runCatching {
                updatesCacheDir.listFiles()?.forEach { file ->
                    if (file.isFile && (file.name.endsWith(".apk") || file.name.endsWith(".part"))) {
                        file.delete()
                    }
                }
            }
        }
    }
}
