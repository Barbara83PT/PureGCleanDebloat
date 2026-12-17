package io.pureg.cleanyourtv.cleanyourtv

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Repositório híbrido offline-first do catálogo CleanYourTV:
 * - Arranca sempre com o catálogo completo embutido ([CleanYourTvCatalogDefaults.baselineCatalog])
 *   e cache JSON local persistente (zero pedidos HTTP no arranque ou em segundo plano).
 * - Sincronização HTTPS apenas por disparo manual (com `ETag`/`If-None-Match`, limite estrito
 *   de tamanho do payload, validação de `packageId` e precedência absoluta de [ProtectedServicesPolicy]).
 */
class CleanYourTvSyncRepository(context: Context) {
    private val appContext = context.applicationContext
    private val cacheFile = File(appContext.filesDir, CACHE_FILE_NAME)

    private val _catalog = MutableStateFlow(CleanYourTvCatalogDefaults.baselineCatalog())
    val catalog: StateFlow<CleanYourTvCatalog> = _catalog.asStateFlow()

    @Volatile
    private var cacheLoadedFromDisk = false

    @Volatile
    private var lastTreeFilesBySlug: Map<String, List<String>> = emptyMap()

    @Volatile
    private var lastSyncedRef: String = "main"

    suspend fun ensureCacheLoaded() = withContext(Dispatchers.IO) {
        if (cacheLoadedFromDisk) return@withContext
        val hasCacheFile = cacheFile.isFile
        val loaded = if (hasCacheFile) loadCachedOrBaseline() else null
        synchronized(this@CleanYourTvSyncRepository) {
            if (cacheLoadedFromDisk) return@synchronized
            cacheLoadedFromDisk = true
            if (loaded != null && _catalog.value.syncedAtMillis <= 0L && loaded.syncedAtMillis > 0L) {
                _catalog.value = loaded
            }
        }
    }

    /**
     * Sincroniza manualmente listas de pacotes do repositório `Gathin23/cleanyourtv` para o
     * equipamento alvo [targetDevice] (ou equipamento local se omitido).
     */
    suspend fun syncFromGithub(
        targetDevice: TargetDeviceSpec? = null,
    ): Result<CleanYourTvCatalog> = withContext(Dispatchers.IO) {
        runCatching {
            ensureCacheLoaded()
            val current = _catalog.value
            val commitResponse = fetchCommitMetadata(current.etag)

            if (commitResponse.notModified ||
                (commitResponse.commitSha != null &&
                    commitResponse.commitSha == current.commitSha &&
                    current.profiles.isNotEmpty() &&
                    current.syncedAtMillis > 0L)
            ) {
                val refreshed = current.copy(
                    etag = commitResponse.etag ?: current.etag,
                    syncedAtMillis = System.currentTimeMillis(),
                )
                saveCatalogToCache(refreshed)
                _catalog.value = refreshed
                return@runCatching refreshed
            }

            val targetRef = commitResponse.commitSha ?: "main"
            val treeJson = fetchUrlText(GITHUB_TREE_API_URL, maxBytes = MAX_TREE_RESPONSE_BYTES)
            val listFilesBySlug = CleanYourTvRemoteTree.parseFilesBySlug(treeJson)
            lastTreeFilesBySlug = listFilesBySlug
            lastSyncedRef = targetRef

            val effectiveSpec = targetDevice ?: TargetDeviceSpec.fromLocalBuild(isGoogleTv = false)
            val mfgLower = effectiveSpec.manufacturer.lowercase(Locale.ROOT).trim()
            val brandLower = effectiveSpec.brand.lowercase(Locale.ROOT).trim()
            val modelLower = effectiveSpec.model.lowercase(Locale.ROOT).trim()
            val deviceLower = effectiveSpec.device.lowercase(Locale.ROOT).trim()

            val prioritizedSlugs = listFilesBySlug.keys
                .sortedByDescending { slug ->
                    scoreSlugPriority(slug, mfgLower, brandLower, modelLower, deviceLower)
                }
                .take(MAX_PROFILES_TO_SYNC)

            val selfPackage = appContext.packageName
            val downloadErrors = ConcurrentLinkedQueue<String>()
            val downloadedProfiles = fetchProfilesConcurrently(
                slugs = prioritizedSlugs,
                listFilesBySlug = listFilesBySlug,
                selfPackage = selfPackage,
                errors = downloadErrors,
            )
            if (downloadedProfiles.isEmpty() && prioritizedSlugs.isNotEmpty()) {
                val firstError = downloadErrors.peek()
                error(
                    if (firstError != null) {
                        "Nenhum perfil remoto foi descarregado: $firstError"
                    } else {
                        "Nenhum perfil remoto foi descarregado."
                    },
                )
            }

            val baseline = CleanYourTvCatalogDefaults.baselineCatalog()
            val finalProfiles = if (downloadedProfiles.isNotEmpty()) {
                val downloadedSlugs = downloadedProfiles.mapTo(HashSet()) { it.slug }
                val preservedBaseline = baseline.profiles.filterNot { it.slug in downloadedSlugs }
                downloadedProfiles + preservedBaseline
            } else {
                current.profiles
            }

            val updated = CleanYourTvCatalog(
                commitSha = targetRef,
                etag = commitResponse.etag,
                syncedAtMillis = System.currentTimeMillis(),
                profiles = finalProfiles,
                universalSafePackages = baseline.universalSafePackages,
                universalHardPackages = baseline.universalHardPackages,
            )
            saveCatalogToCache(updated)
            _catalog.value = updated
            updated
        }
    }

    /**
     * Sincronização manual por HTTPS de um catálogo JSON declarativo (zero comandos shell,
     * limite estrito de tamanho, `ETag`/`If-None-Match` e filtragem obrigatória por
     * [ProtectedServicesPolicy]).
     */
    suspend fun syncFromDeclarativeJsonUrl(httpsUrl: String): Result<CleanYourTvCatalog> = withContext(Dispatchers.IO) {
        runCatching {
            require(httpsUrl.startsWith("https://")) {
                "A sincronização do catálogo exige ligação HTTPS."
            }
            ensureCacheLoaded()
            val current = _catalog.value
            val conn = (URL(httpsUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = HTTP_TIMEOUT_MS
                readTimeout = HTTP_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "PureG-CleanYourTV/2.0")
                if (!current.etag.isNullOrBlank()) {
                    setRequestProperty("If-None-Match", current.etag)
                }
            }
            try {
                val status = conn.responseCode
                val nextEtag = conn.getHeaderField("ETag")
                if (status == HttpURLConnection.HTTP_NOT_MODIFIED) {
                    val refreshed = current.copy(
                        etag = nextEtag ?: current.etag,
                        syncedAtMillis = System.currentTimeMillis(),
                    )
                    saveCatalogToCache(refreshed)
                    _catalog.value = refreshed
                    return@runCatching refreshed
                }
                if (status !in 200..299) {
                    throw IllegalStateException(httpErrorMessage(status, conn, httpsUrl))
                }
                val rawJson = CleanYourTvBoundedReader.readUtf8(
                    conn.inputStream,
                    MAX_JSON_RESPONSE_BYTES,
                    httpsUrl,
                )
                val parsed = CleanYourTvParser.parseDeclarativeCatalogJson(
                    rawJson = rawJson,
                    selfPackageName = appContext.packageName,
                    maxBytes = MAX_JSON_RESPONSE_BYTES,
                ).getOrThrow().copy(
                    etag = nextEtag ?: current.etag,
                    syncedAtMillis = System.currentTimeMillis(),
                )
                saveCatalogToCache(parsed)
                _catalog.value = parsed
                parsed
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun syncProfileOnDemand(slug: String): Result<CleanYourTvDeviceProfile?> = withContext(Dispatchers.IO) {
        runCatching {
            ensureCacheLoaded()
            val treeMap = lastTreeFilesBySlug.ifEmpty {
                val parsed = CleanYourTvRemoteTree.parseFilesBySlug(
                    fetchUrlText(GITHUB_TREE_API_URL, maxBytes = MAX_TREE_RESPONSE_BYTES),
                )
                lastTreeFilesBySlug = parsed
                parsed
            }
            val fileNames = treeMap[slug].orEmpty()
            if (fileNames.isEmpty()) return@runCatching null

            val downloaded = downloadSingleProfile(
                slug = slug,
                fileNames = fileNames,
                selfPackage = appContext.packageName,
            ) ?: return@runCatching null

            val current = _catalog.value
            val updatedProfiles = current.profiles.filterNot { it.slug == downloaded.slug } + downloaded
            val updatedCatalog = current.copy(
                commitSha = if (current.commitSha == "offline-baseline") lastSyncedRef else current.commitSha,
                syncedAtMillis = System.currentTimeMillis(),
                profiles = updatedProfiles,
            )
            saveCatalogToCache(updatedCatalog)
            _catalog.value = updatedCatalog
            downloaded
        }
    }

    private suspend fun fetchProfilesConcurrently(
        slugs: List<String>,
        listFilesBySlug: Map<String, List<String>>,
        selfPackage: String,
        errors: ConcurrentLinkedQueue<String>,
    ): List<CleanYourTvDeviceProfile> = coroutineScope {
        val semaphore = Semaphore(MAX_CONCURRENT_DOWNLOADS)
        slugs.map { slug ->
            async {
                semaphore.withPermit {
                    downloadSingleProfile(
                        slug = slug,
                        fileNames = listFilesBySlug[slug].orEmpty(),
                        selfPackage = selfPackage,
                        onError = { message -> errors.add(message) },
                    )
                }
            }
        }.awaitAll().filterNotNull()
    }

    private fun downloadSingleProfile(
        slug: String,
        fileNames: List<String>,
        selfPackage: String,
        onError: (String) -> Unit = {},
    ): CleanYourTvDeviceProfile? {
        if (fileNames.isEmpty()) return null

        val tvJson = runCatching {
            fetchUrlText("$RAW_BASE_URL/examples/$slug/tv.json", maxBytes = MAX_TXT_RESPONSE_BYTES)
        }.onFailure {
            onError("$slug/tv.json: ${it.message ?: it.javaClass.simpleName}")
        }.getOrNull()

        val parsedVariants = ArrayList<CleanYourTvListVariant>(fileNames.size)
        for (fileName in fileNames) {
            val txt = runCatching {
                fetchUrlText("$RAW_BASE_URL/examples/$slug/$fileName", maxBytes = MAX_TXT_RESPONSE_BYTES)
            }.onFailure {
                onError("$slug/$fileName: ${it.message ?: it.javaClass.simpleName}")
            }.getOrNull() ?: continue
            val pkgs = CleanYourTvParser.parseDebloatTxt(txt, selfPackage)
            if (pkgs.isNotEmpty()) {
                parsedVariants.add(
                    CleanYourTvListVariant(
                        fileName = fileName,
                        packages = pkgs,
                    ),
                )
            }
        }
        if (parsedVariants.isEmpty()) return null

        val sortedVariants = CleanYourTvParser.sortVariantsForDisplay(parsedVariants)
        val safestVariant = CleanYourTvParser.selectSafestVariant(sortedVariants)
        val meta = tvJson?.let { CleanYourTvParser.parseTvJson(it, slug) }

        return CleanYourTvDeviceProfile(
            slug = slug,
            tvName = meta?.tvName ?: slug,
            brand = meta?.brand ?: slug.substringBefore('-'),
            os = meta?.os.orEmpty(),
            notes = meta?.notes.orEmpty(),
            packages = safestVariant?.packages ?: sortedVariants.first().packages,
            variants = sortedVariants,
        )
    }

    private fun scoreSlugPriority(
        slug: String,
        mfgLower: String,
        brandLower: String,
        modelLower: String,
        deviceLower: String,
    ): Int {
        val sLower = slug.lowercase(Locale.ROOT)
        var score = 0
        if (deviceLower.length >= 3 && sLower.contains(deviceLower)) score += 200
        if (mfgLower.isNotEmpty() && sLower.startsWith("$mfgLower-")) score += 120
        if (brandLower.isNotEmpty() && sLower.startsWith("$brandLower-")) score += 120
        if (modelLower.length >= 3) {
            val tokens = modelLower.split(Regex("[^a-z0-9]+")).filter {
                it.length >= 3 && it !in setOf("google", "android", "smart", "tv", "box")
            }
            score += tokens.count { sLower.contains(it) } * 50
        }
        if (sLower.startsWith("google-") || sLower.startsWith("onn-") || sLower.startsWith("nvidia-")) {
            score += 10
        }
        return score
    }

    private fun fetchCommitMetadata(etag: String?): CommitCheckResult {
        val conn = try {
            (URL(GITHUB_COMMIT_API_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = HTTP_TIMEOUT_MS
                readTimeout = HTTP_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "PureG-CleanYourTV/2.0")
                if (!etag.isNullOrBlank()) {
                    setRequestProperty("If-None-Match", etag)
                }
            }
        } catch (error: Exception) {
            throw IOException(
                "Não foi possível abrir ligação à API do GitHub ($GITHUB_COMMIT_API_URL): " +
                    "${error.javaClass.simpleName}: ${error.message}",
                error,
            )
        }
        return try {
            val status = conn.responseCode
            val nextEtag = conn.getHeaderField("ETag")
            if (status == HttpURLConnection.HTTP_NOT_MODIFIED) {
                return CommitCheckResult(notModified = true, commitSha = null, etag = nextEtag ?: etag)
            }
            if (status !in 200..299) {
                throw IllegalStateException(httpErrorMessage(status, conn, GITHUB_COMMIT_API_URL))
            }
            val body = CleanYourTvBoundedReader.readUtf8(
                conn.inputStream,
                MAX_TXT_RESPONSE_BYTES,
                GITHUB_COMMIT_API_URL,
            )
            val root = try {
                JSONObject(body)
            } catch (error: Exception) {
                throw IllegalStateException(
                    "Resposta da API do GitHub não é um JSON válido " +
                        "(${body.length} caracteres): ${error.message}",
                    error,
                )
            }
            val sha = root.optString("sha").trim().takeIf { it.isNotEmpty() }
            CommitCheckResult(notModified = false, commitSha = sha, etag = nextEtag)
        } catch (error: SecurityException) {
            throw error
        } catch (error: IllegalStateException) {
            throw error
        } catch (error: IOException) {
            throw IOException(
                "Falha de rede ao contactar a API do GitHub ($GITHUB_COMMIT_API_URL): " +
                    "${error.javaClass.simpleName}: ${error.message}",
                error,
            )
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchUrlText(urlString: String, maxBytes: Int): String {
        val conn = try {
            (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = HTTP_TIMEOUT_MS
                readTimeout = HTTP_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", "PureG-CleanYourTV/2.0")
            }
        } catch (error: Exception) {
            throw IOException(
                "Não foi possível abrir ligação a $urlString: " +
                    "${error.javaClass.simpleName}: ${error.message}",
                error,
            )
        }
        return try {
            val status = conn.responseCode
            if (status !in 200..299) {
                throw IllegalStateException(httpErrorMessage(status, conn, urlString))
            }
            CleanYourTvBoundedReader.readUtf8(conn.inputStream, maxBytes, urlString)
        } catch (error: SecurityException) {
            throw error
        } catch (error: IllegalStateException) {
            throw error
        } catch (error: IOException) {
            throw IOException(
                "Falha de rede ao obter $urlString: " +
                    "${error.javaClass.simpleName}: ${error.message}",
                error,
            )
        } finally {
            conn.disconnect()
        }
    }

    private fun httpErrorMessage(
        status: Int,
        conn: HttpURLConnection,
        url: String,
    ): String {
        val remaining = conn.getHeaderField("X-RateLimit-Remaining")
        val reset = conn.getHeaderField("X-RateLimit-Reset")
        val rateInfo = if (remaining != null || reset != null) {
            " (X-RateLimit-Remaining=${remaining ?: "?"}, X-RateLimit-Reset=${reset ?: "?"})"
        } else {
            ""
        }
        val hint = when (status) {
            401, 403, 429 ->
                " O GitHub pode estar a limitar ou a recusar os pedidos; tenta novamente mais tarde."
            else -> ""
        }
        return "HTTP $status ao obter $url$rateInfo.$hint"
    }

    private fun loadCachedOrBaseline(): CleanYourTvCatalog {
        val baseline = CleanYourTvCatalogDefaults.baselineCatalog()
        if (!cacheFile.isFile) {
            return baseline
        }
        val selfPkg = appContext.packageName
        return runCatching {
            val root = JSONObject(cacheFile.readText(Charsets.UTF_8))
            if (root.optInt("schemaVersion", 1) < CATALOG_SCHEMA_VERSION) {
                return@runCatching baseline
            }

            val profilesArray = root.optJSONArray("profiles") ?: JSONArray()
            val profiles = ArrayList<CleanYourTvDeviceProfile>(profilesArray.length())
            for (i in 0 until profilesArray.length()) {
                val pObj = profilesArray.optJSONObject(i) ?: continue
                val pkgsJson = pObj.optJSONArray("packages") ?: JSONArray()
                val pkgs = ProtectedServicesPolicy.filterProtectedPackages(
                    candidates = List(pkgsJson.length()) { idx -> pkgsJson.optString(idx) }
                        .filter { it.isNotBlank() },
                    selfPackageName = selfPkg,
                )

                val variantsArray = pObj.optJSONArray("variants") ?: JSONArray()
                val variants = ArrayList<CleanYourTvListVariant>(variantsArray.length())
                for (vIdx in 0 until variantsArray.length()) {
                    val vObj = variantsArray.optJSONObject(vIdx) ?: continue
                    val vName = vObj.optString("fileName").trim()
                    val vPkgsJson = vObj.optJSONArray("packages") ?: JSONArray()
                    val vPkgs = ProtectedServicesPolicy.filterProtectedPackages(
                        candidates = List(vPkgsJson.length()) { idx -> vPkgsJson.optString(idx) }
                            .filter { it.isNotBlank() },
                        selfPackageName = selfPkg,
                    )
                    if (vName.isNotEmpty() && vPkgs.isNotEmpty()) {
                        variants.add(CleanYourTvListVariant(fileName = vName, packages = vPkgs))
                    }
                }

                profiles.add(
                    CleanYourTvDeviceProfile(
                        slug = pObj.optString("slug"),
                        tvName = pObj.optString("tvName"),
                        brand = pObj.optString("brand"),
                        os = pObj.optString("os"),
                        notes = pObj.optString("notes"),
                        packages = pkgs,
                        variants = variants,
                    ),
                )
            }
            val univSafeJson = root.optJSONArray("universalSafePackages") ?: JSONArray()
            val universalSafe = ProtectedServicesPolicy.filterProtectedPackages(
                candidates = List(univSafeJson.length()) { idx -> univSafeJson.optString(idx) }
                    .filter { it.isNotBlank() },
                selfPackageName = selfPkg,
            )
            val univHardJson = root.optJSONArray("universalHardPackages") ?: JSONArray()
            val universalHard = ProtectedServicesPolicy.filterProtectedPackages(
                candidates = List(univHardJson.length()) { idx -> univHardJson.optString(idx) }
                    .filter { it.isNotBlank() },
                selfPackageName = selfPkg,
            )

            CleanYourTvCatalog(
                commitSha = root.optString("commitSha", "offline-baseline"),
                etag = root.optString("etag").takeIf { it.isNotBlank() },
                syncedAtMillis = root.optLong("syncedAtMillis", 0L),
                profiles = profiles.ifEmpty { baseline.profiles },
                universalSafePackages = universalSafe.ifEmpty { baseline.universalSafePackages },
                universalHardPackages = universalHard.ifEmpty { baseline.universalHardPackages },
            )
        }.getOrElse { baseline }
    }

    private fun saveCatalogToCache(catalog: CleanYourTvCatalog) {
        val root = JSONObject().apply {
            put("schemaVersion", CATALOG_SCHEMA_VERSION)
            put("commitSha", catalog.commitSha)
            put("etag", catalog.etag ?: "")
            put("syncedAtMillis", catalog.syncedAtMillis)
            put(
                "profiles",
                JSONArray().apply {
                    catalog.profiles.forEach { profile ->
                        put(
                            JSONObject().apply {
                                put("slug", profile.slug)
                                put("tvName", profile.tvName)
                                put("brand", profile.brand)
                                put("os", profile.os)
                                put("notes", profile.notes)
                                put("packages", JSONArray(profile.packages))
                                put(
                                    "variants",
                                    JSONArray().apply {
                                        profile.resolvedVariants().forEach { v ->
                                            put(
                                                JSONObject().apply {
                                                    put("fileName", v.fileName)
                                                    put("packages", JSONArray(v.packages))
                                                },
                                            )
                                        }
                                    },
                                )
                            },
                        )
                    }
                },
            )
            put("universalSafePackages", JSONArray(catalog.universalSafePackages))
            put("universalHardPackages", JSONArray(catalog.universalHardPackages))
        }

        cacheFile.parentFile?.mkdirs()
        val tmp = File("${cacheFile.path}.tmp")
        FileOutputStream(tmp).use { out ->
            out.write(root.toString().toByteArray(Charsets.UTF_8))
            out.fd.sync()
        }
        if (cacheFile.exists()) {
            cacheFile.delete()
        }
        if (!tmp.renameTo(cacheFile)) {
            tmp.copyTo(cacheFile, overwrite = true)
            tmp.delete()
        }
    }

    private data class CommitCheckResult(
        val notModified: Boolean,
        val commitSha: String?,
        val etag: String?,
    )

    companion object {
        private const val CATALOG_SCHEMA_VERSION = 3
        private const val CACHE_FILE_NAME = "cleanyourtv_cache.json"
        private const val GITHUB_COMMIT_API_URL =
            "https://api.github.com/repos/Gathin23/cleanyourtv/commits/main"
        private const val GITHUB_TREE_API_URL =
            "https://api.github.com/repos/Gathin23/cleanyourtv/git/trees/main?recursive=1"
        private const val RAW_BASE_URL =
            "https://raw.githubusercontent.com/Gathin23/cleanyourtv/main"
        private const val HTTP_TIMEOUT_MS = 8_000
        internal const val MAX_TREE_RESPONSE_BYTES = 8 * 1024 * 1024
        private const val MAX_JSON_RESPONSE_BYTES = 512 * 1024
        private const val MAX_TXT_RESPONSE_BYTES = 64 * 1024
        private const val MAX_PROFILES_TO_SYNC = 8
        private const val MAX_CONCURRENT_DOWNLOADS = 4
    }
}
