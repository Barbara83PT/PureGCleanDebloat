package io.pureg.cleanyourtv.updater

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

/**
 * Cliente HTTP para a API de Releases do GitHub, com suporte seguro para repositórios privados,
 * diagnóstico detalhado de erros e proteção contra reenvio do `Authorization` na CDN.
 */
class GitHubReleaseClient {

    sealed interface ReleaseFetchResult {
        data class Success(
            val release: GitHubReleaseInfo,
            val etag: String? = null,
            val fromCache: Boolean = false,
            val responseBody: String? = null,
        ) : ReleaseFetchResult
        data class Failure(
            val errorKind: UpdaterErrorKind,
            val detail: String? = null,
        ) : ReleaseFetchResult
    }

    sealed interface AssetDownloadResult {
        data class Success(val file: File, val sha256Hex: String) : AssetDownloadResult
        data class Failure(
            val errorKind: UpdaterErrorKind,
            val detail: String? = null,
        ) : AssetDownloadResult
    }

    private data class JsonHttpResponse(
        val statusCode: Int,
        val rateRemaining: String?,
        val body: String,
        val etag: String? = null,
    ) {
        fun safeMessage(): String? {
            if (body.isBlank()) return null
            val raw = runCatching { JSONObject(body).optString("message").trim() }.getOrDefault("")
            if (raw.isEmpty()) return null
            return raw.take(90)
        }
    }

    suspend fun fetchLatestRelease(
        repoSlug: String,
        token: String?,
        cachedEtag: String? = null,
        cachedBody: String? = null,
    ): ReleaseFetchResult = withContext(Dispatchers.IO) {
        val cleanedRepo = GitHubVersionComparator.normalizeRepoSlug(repoSlug)
        if (!GitHubVersionComparator.isValidRepoSlug(cleanedRepo)) {
            return@withContext ReleaseFetchResult.Failure(UpdaterErrorKind.INVALID_REPO)
        }

        val cleanedToken = sanitizeOptionalToken(token)
        val latestUrl = "https://api.github.com/repos/$cleanedRepo/releases/latest"

        runCatching {
            val latestResp = executeGetJson(latestUrl, cleanedToken, etagHeader = cachedEtag)
            val status = latestResp.statusCode
            when {
                status == 304 -> {
                    val cachedParsed = cachedBody
                        ?.takeIf { it.isNotBlank() }
                        ?.let { GitHubReleaseParser.parseLatestRelease(it) }
                    if (cachedParsed != null) {
                        ReleaseFetchResult.Success(
                            release = cachedParsed,
                            etag = cachedEtag,
                            fromCache = true,
                        )
                    } else {
                        ReleaseFetchResult.Failure(
                            UpdaterErrorKind.NETWORK_OR_IO,
                            detail = "HTTP 304",
                        )
                    }
                }
                status == 401 -> ReleaseFetchResult.Failure(
                    UpdaterErrorKind.MISSING_TOKEN_OR_UNAUTHORIZED,
                    detail = formatHttpDetail(status, latestResp.safeMessage()),
                )
                status == 403 && latestResp.rateRemaining == "0" -> ReleaseFetchResult.Failure(
                    UpdaterErrorKind.RATE_LIMITED,
                    detail = formatHttpDetail(status, latestResp.safeMessage()),
                )
                status == 403 -> ReleaseFetchResult.Failure(
                    UpdaterErrorKind.MISSING_TOKEN_OR_UNAUTHORIZED,
                    detail = formatHttpDetail(status, latestResp.safeMessage()),
                )
                status == 404 -> handleReleasesNotFound(cleanedRepo, cleanedToken, latestResp)
                status !in 200..299 -> ReleaseFetchResult.Failure(
                    UpdaterErrorKind.NETWORK_OR_IO,
                    detail = formatHttpDetail(status, latestResp.safeMessage()),
                )
                else -> {
                    val parsed = GitHubReleaseParser.parseLatestRelease(latestResp.body)
                    if (parsed != null) {
                        ReleaseFetchResult.Success(
                            release = parsed,
                            etag = latestResp.etag,
                            fromCache = false,
                            responseBody = latestResp.body,
                        )
                    } else {
                        fetchReleasesFallback(cleanedRepo, cleanedToken)
                            ?: ReleaseFetchResult.Failure(
                                UpdaterErrorKind.NO_COMPATIBLE_ASSET,
                                detail = formatHttpDetail(status, null),
                            )
                    }
                }
            }
        }.getOrElse { exc ->
            ReleaseFetchResult.Failure(
                UpdaterErrorKind.NETWORK_OR_IO,
                detail = exc.javaClass.simpleName,
            )
        }
    }

    private fun handleReleasesNotFound(
        cleanedRepo: String,
        cleanedToken: String?,
        latestResp: JsonHttpResponse,
    ): ReleaseFetchResult {
        // Tentar lista de releases (caso haja release válida sem apontador /latest, inclusive em repo público)
        fetchReleasesFallback(cleanedRepo, cleanedToken)?.let { return it }

        if (cleanedToken == null) {
            return ReleaseFetchResult.Failure(
                UpdaterErrorKind.REPO_NOT_FOUND,
                detail = formatHttpDetail(latestResp.statusCode, latestResp.safeMessage()),
            )
        }

        // Verificar se o repositório privado é sequer visível para este token
        val repoProbe = runCatching {
            executeGetJson("https://api.github.com/repos/$cleanedRepo", cleanedToken)
        }.getOrNull()

        return when {
            repoProbe == null -> ReleaseFetchResult.Failure(
                UpdaterErrorKind.REPO_NOT_FOUND,
                detail = formatHttpDetail(404, latestResp.safeMessage()),
            )
            repoProbe.statusCode in setOf(401, 403, 404) -> ReleaseFetchResult.Failure(
                UpdaterErrorKind.REPO_ACCESS_DENIED,
                detail = formatHttpDetail(repoProbe.statusCode, repoProbe.safeMessage()),
            )
            else -> ReleaseFetchResult.Failure(
                UpdaterErrorKind.REPO_NOT_FOUND,
                detail = formatHttpDetail(latestResp.statusCode, latestResp.safeMessage()),
            )
        }
    }

    private fun fetchReleasesFallback(
        cleanedRepo: String,
        cleanedToken: String?,
    ): ReleaseFetchResult? {
        val listResp = runCatching {
            executeGetJson("https://api.github.com/repos/$cleanedRepo/releases?per_page=5", cleanedToken)
        }.getOrNull() ?: return null

        if (listResp.statusCode !in 200..299) return null
        val parsed = GitHubReleaseParser.parseReleasesList(listResp.body)
        return if (parsed != null) {
            ReleaseFetchResult.Success(parsed)
        } else {
            ReleaseFetchResult.Failure(
                UpdaterErrorKind.NO_COMPATIBLE_ASSET,
                detail = formatHttpDetail(listResp.statusCode, null),
            )
        }
    }

    private fun executeGetJson(
        urlString: String,
        token: String?,
        etagHeader: String? = null,
    ): JsonHttpResponse {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", GITHUB_API_VERSION)
            setRequestProperty("User-Agent", USER_AGENT)
            if (!token.isNullOrEmpty()) {
                setRequestProperty("Authorization", "Bearer $token")
            }
            if (!etagHeader.isNullOrBlank()) {
                setRequestProperty("If-None-Match", etagHeader)
            }
        }

        try {
            val status = conn.responseCode
            val rateRemaining = conn.getHeaderField("X-RateLimit-Remaining")
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val body = if (status == 304) {
                ""
            } else {
                stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            }
            return JsonHttpResponse(
                statusCode = status,
                rateRemaining = rateRemaining,
                body = body,
                etag = conn.getHeaderField("ETag"),
            )
        } finally {
            conn.disconnect()
        }
    }

    data class DownloadProgress(
        val percent: Int,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Long,
    )

    @Volatile
    private var activeDownloadConnection: HttpURLConnection? = null

    fun cancelActiveDownload() {
        runCatching { activeDownloadConnection?.disconnect() }
    }

    suspend fun downloadAsset(
        asset: GitHubReleaseAsset,
        token: String?,
        destFile: File,
        onProgress: (DownloadProgress) -> Unit,
        onVerifyingSha256: () -> Unit = {},
        partFile: File? = null,
    ): AssetDownloadResult = withContext(Dispatchers.IO) {
        if (!asset.apiUrl.startsWith("https://")) {
            return@withContext AssetDownloadResult.Failure(UpdaterErrorKind.NETWORK_OR_IO)
        }
        if (!isValidSha256Hex(asset.expectedSha256)) {
            return@withContext AssetDownloadResult.Failure(
                UpdaterErrorKind.SHA256_MISSING,
                detail = "SHA-256 em falta ou inválido",
            )
        }

        val cleanedToken = sanitizeOptionalToken(token)
        val attemptPartFile = partFile ?: createAttemptPartFile(destFile)
        attemptPartFile.parentFile?.mkdirs()

        runCatching {
            var currentUrl = asset.apiUrl
            var sendAuthHeader = cleanedToken != null &&
                URL(currentUrl).host.equals("api.github.com", ignoreCase = true)

            var activeConnection: HttpURLConnection? = null
            try {
                for (hop in 0 until MAX_REDIRECTS) {
                    val url = URL(currentUrl)
                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        instanceFollowRedirects = false
                        connectTimeout = CONNECT_TIMEOUT_MS
                        readTimeout = DOWNLOAD_READ_TIMEOUT_MS
                        setRequestProperty("User-Agent", USER_AGENT)
                        if (url.host.equals("api.github.com", ignoreCase = true)) {
                            setRequestProperty("Accept", "application/octet-stream")
                            setRequestProperty("X-GitHub-Api-Version", GITHUB_API_VERSION)
                        }
                        if (sendAuthHeader && cleanedToken != null) {
                            setRequestProperty("Authorization", "Bearer $cleanedToken")
                        }
                    }

                    val code = try {
                        conn.responseCode
                    } catch (t: Throwable) {
                        conn.disconnect()
                        throw t
                    }
                    if (code in setOf(301, 302, 303, 307, 308)) {
                        val location = try {
                            conn.getHeaderField("Location").orEmpty().trim()
                        } finally {
                            conn.disconnect()
                        }
                        if (!location.startsWith("https://")) {
                            attemptPartFile.delete()
                            return@runCatching AssetDownloadResult.Failure(
                                UpdaterErrorKind.NETWORK_OR_IO,
                                detail = "HTTP $code redirect",
                            )
                        }
                        sendAuthHeader = false
                        currentUrl = location
                        continue
                    }

                    activeConnection = conn
                    break
                }

                val conn = activeConnection
                if (conn == null) {
                    attemptPartFile.delete()
                    return@runCatching AssetDownloadResult.Failure(
                        UpdaterErrorKind.NETWORK_OR_IO,
                        detail = "TooManyRedirects",
                    )
                }

                val status = conn.responseCode
                when {
                    status == 401 || status == 403 -> {
                        attemptPartFile.delete()
                        return@runCatching AssetDownloadResult.Failure(
                            UpdaterErrorKind.MISSING_TOKEN_OR_UNAUTHORIZED,
                            detail = "HTTP $status",
                        )
                    }
                    status !in 200..299 -> {
                        attemptPartFile.delete()
                        return@runCatching AssetDownloadResult.Failure(
                            UpdaterErrorKind.NETWORK_OR_IO,
                            detail = "HTTP $status",
                        )
                    }
                }

                val httpContentLength = conn.contentLengthLong
                val contentLength = httpContentLength.takeIf { it > 0 } ?: asset.sizeBytes
                val digest = MessageDigest.getInstance("SHA-256")
                var bytesCopied = 0L
                var lastReportedPercent = -1
                var lastReportTimeNs = System.nanoTime()
                var lastSampleBytes = 0L
                var smoothedSpeedBytesPerSec = 0L
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                activeDownloadConnection = conn

                conn.inputStream.use { input ->
                    FileOutputStream(attemptPartFile).use { output ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            bytesCopied += read
                            val nowNs = System.nanoTime()
                            val elapsedNs = nowNs - lastReportTimeNs
                            val pct = if (contentLength > 0L) {
                                ((bytesCopied * 100L) / contentLength).toInt().coerceIn(0, 100)
                            } else {
                                0
                            }
                            if (pct != lastReportedPercent || elapsedNs >= PROGRESS_REPORT_INTERVAL_NS) {
                                if (elapsedNs >= SPEED_SAMPLE_MIN_NS) {
                                    val deltaBytes = (bytesCopied - lastSampleBytes).coerceAtLeast(0L)
                                    val instantSpeed = (deltaBytes * 1_000_000_000L) / elapsedNs
                                    smoothedSpeedBytesPerSec = if (smoothedSpeedBytesPerSec <= 0L) {
                                        instantSpeed
                                    } else {
                                        (smoothedSpeedBytesPerSec * 7L + instantSpeed * 3L) / 10L
                                    }
                                    lastReportTimeNs = nowNs
                                    lastSampleBytes = bytesCopied
                                }
                                lastReportedPercent = pct
                                onProgress(
                                    DownloadProgress(
                                        percent = pct,
                                        downloadedBytes = bytesCopied,
                                        totalBytes = contentLength.coerceAtLeast(0L),
                                        speedBytesPerSec = smoothedSpeedBytesPerSec,
                                    ),
                                )
                            }
                        }
                        output.flush()
                    }
                }

                currentCoroutineContext().ensureActive()
                if (bytesCopied <= 0L) {
                    attemptPartFile.delete()
                    return@runCatching AssetDownloadResult.Failure(
                        UpdaterErrorKind.NETWORK_OR_IO,
                        detail = "EmptyBody",
                    )
                }
                if (!isDownloadSizeComplete(
                        bytesCopied = bytesCopied,
                        httpContentLength = httpContentLength,
                        expectedAssetSizeBytes = asset.sizeBytes,
                    )
                ) {
                    attemptPartFile.delete()
                    return@runCatching AssetDownloadResult.Failure(
                        UpdaterErrorKind.NETWORK_OR_IO,
                        detail = "TruncatedDownload",
                    )
                }

                onVerifyingSha256()
                val actualSha256 = digest.digest().joinToString("") { "%02x".format(it) }
                val expectedSha = normalizeExpectedSha256(asset.expectedSha256)
                if (expectedSha == null) {
                    attemptPartFile.delete()
                    return@runCatching AssetDownloadResult.Failure(
                        UpdaterErrorKind.SHA256_MISSING,
                        detail = "SHA-256 em falta ou inválido",
                    )
                }
                if (actualSha256 != expectedSha) {
                    attemptPartFile.delete()
                    return@runCatching AssetDownloadResult.Failure(UpdaterErrorKind.SHA256_MISMATCH)
                }

                if (destFile.exists()) {
                    destFile.delete()
                }
                if (!attemptPartFile.renameTo(destFile)) {
                    attemptPartFile.copyTo(destFile, overwrite = true)
                    attemptPartFile.delete()
                }
                onProgress(
                    DownloadProgress(
                        percent = 100,
                        downloadedBytes = bytesCopied,
                        totalBytes = contentLength.coerceAtLeast(bytesCopied),
                        speedBytesPerSec = smoothedSpeedBytesPerSec,
                    ),
                )
                AssetDownloadResult.Success(file = destFile, sha256Hex = actualSha256)
            } finally {
                if (activeDownloadConnection === activeConnection) {
                    activeDownloadConnection = null
                }
                activeConnection?.disconnect()
            }
        }.getOrElse { exc ->
            attemptPartFile.delete()
            if (exc is CancellationException) throw exc
            AssetDownloadResult.Failure(
                UpdaterErrorKind.NETWORK_OR_IO,
                detail = exc.javaClass.simpleName,
            )
        }
    }

    private fun formatHttpDetail(status: Int, message: String?): String {
        return if (message.isNullOrBlank()) "HTTP $status" else "HTTP $status: $message"
    }

    private fun sanitizeOptionalToken(rawToken: String?): String? {
        var cleaned = rawToken?.trim().orEmpty()
            .removeSurrounding("\"")
            .removeSurrounding("'")
            .removeSurrounding("`")
            .trim()
        if (cleaned.startsWith("Bearer ", ignoreCase = true)) {
            cleaned = cleaned.substring("Bearer ".length).trim()
        } else if (cleaned.startsWith("token ", ignoreCase = true)) {
            cleaned = cleaned.substring("token ".length).trim()
        }
        return cleaned.filterNot { it.isWhitespace() }.ifEmpty { null }
    }

    companion object {
        private const val GITHUB_API_VERSION = "2022-11-28"
        private const val USER_AGENT = "PureGLauncher-Updater"
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 15_000
        private const val DOWNLOAD_READ_TIMEOUT_MS = 60_000
        private const val MAX_REDIRECTS = 4
        private const val PROGRESS_REPORT_INTERVAL_NS = 250_000_000L
        private const val SPEED_SAMPLE_MIN_NS = 200_000_000L
        private val SHA256_HEX_REGEX = Regex("^[0-9a-f]{64}$")

        internal fun normalizeExpectedSha256(raw: String?): String? {
            val normalized = raw?.trim()?.lowercase(Locale.ROOT) ?: return null
            return normalized.takeIf { SHA256_HEX_REGEX.matches(it) }
        }

        internal fun isValidSha256Hex(raw: String?): Boolean = normalizeExpectedSha256(raw) != null

        internal fun createAttemptPartFile(destFile: File): File {
            destFile.parentFile?.mkdirs()
            return File.createTempFile("${destFile.name}.", ".part", destFile.parentFile)
        }

        internal fun isDownloadSizeComplete(
            bytesCopied: Long,
            httpContentLength: Long,
            expectedAssetSizeBytes: Long,
        ): Boolean {
            if (bytesCopied <= 0L) return false
            if (httpContentLength > 0L && bytesCopied != httpContentLength) return false
            if (expectedAssetSizeBytes > 0L && bytesCopied != expectedAssetSizeBytes) return false
            return true
        }
    }
}
