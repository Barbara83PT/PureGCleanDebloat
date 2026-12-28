package io.pureg.cleanyourtv.cleanyourtv

import io.pureg.adb.AdbPackageNameValidator
import io.pureg.cleanyourtv.core.R
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Parser puro para ficheiros de `Gathin23/cleanyourtv` (`debloat*.txt`, `tv.json`),
 * catálogos JSON declarativos do modelo híbrido offline-first, saída de `pm list packages`,
 * correspondência por marca/modelo/dispositivo/SDK, seleção de perfis Seguro vs. Hard e
 * aplicação inviolável de [ProtectedServicesPolicy].
 */
object CleanYourTvParser {

    const val MAX_DECLARATIVE_CATALOG_JSON_BYTES = 512 * 1024

    private val RISK_LINE_MARKERS = listOf(
        "[RISK]",
        "[KEEP]",
        "[DANGER]",
        "DO NOT DISABLE",
        "CRITICAL",
    )

    private val GENERIC_MODEL_STOP_WORDS = setOf(
        "tv", "android", "google", "smart", "box", "4k", "2k", "hd", "fhd", "uhd",
        "pro", "plus", "mini", "stick", "ultra", "oled", "qled", "led", "gtv",
    )

    private val KNOWN_STOCK_LAUNCHER_PACKAGES: Set<String> = setOf(
        GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE,
        "com.google.android.tvlauncher",
        "com.google.android.leanbacklauncher",
        "com.mitv.tvhome",
        "com.tcl.tv.launcher",
        "com.sony.dtv.homelauncher",
        "com.amazon.tv.launcher",
        "com.jamdeo.tv.home",
    )

    private val VOICE_ASSISTANT_PACKAGES: Set<String> = setOf(
        "com.google.android.katniss",
        "com.google.android.tts",
        "com.amazon.vizzini",
    )

    private val HARD_ONLY_OPTIONAL_PACKAGES: Set<String> = setOf(
        "com.google.android.play.games",
        "com.google.android.videos",
        "com.google.android.apps.tv.dreamx",
        "com.google.android.backdrop",
        "com.google.android.marvin.talkback",
        "com.android.printspooler",
        "com.google.android.katniss",
        "com.google.android.tts",
        "com.google.android.youtube.tvkids",
        "com.google.android.youtube.tvmusic",
        "com.netflix.partner.activation",
    )

    data class TvMetadata(
        val slug: String,
        val tvName: String,
        val brand: String,
        val os: String,
        val notes: String,
    )

    data class DeviceMatchResult(
        val profile: CleanYourTvDeviceProfile?,
        val safestVariant: CleanYourTvListVariant?,
        val availableVariants: List<CleanYourTvListVariant>,
    )

    data class SafeHardTargets(
        val safePackages: List<String>,
        val hardPackages: List<String>,
    )

    fun isCriticalProtectedPackage(
        packageName: String,
        selfPackageName: String,
        extraProtectedPackages: Set<String> = emptySet(),
        isSystemPackage: Boolean = true,
    ): Boolean {
        return ProtectedServicesPolicy.isProtected(
            packageName = packageName,
            selfPackageName = selfPackageName,
            extraProtectedPackages = extraProtectedPackages,
            isSystemPackage = isSystemPackage,
        )
    }

    fun isStockLauncherPackage(packageName: String): Boolean {
        val lower = packageName.trim().lowercase(Locale.ROOT)
        if (lower in KNOWN_STOCK_LAUNCHER_PACKAGES) return true
        if ("recommendation" in lower || "pureg" in lower) return false
        return lower.contains("tvlauncher") ||
            lower.contains("leanbacklauncher") ||
            lower.contains("homelauncher") ||
            lower.endsWith(".tvhome")
    }

    fun isVoiceAssistantPackage(packageName: String): Boolean {
        val lower = packageName.trim().lowercase(Locale.ROOT)
        if (lower in VOICE_ASSISTANT_PACKAGES) return true
        return "katniss" in lower ||
            "assistant" in lower ||
            "voice" in lower ||
            "vizzini" in lower ||
            lower.endsWith(".tts")
    }

    /**
     * Valida estritamente um `packageId` num catálogo JSON declarativo:
     * proíbe espaços, comandos shell (`pm `, `adb `, `sh `) e quaisquer caracteres fora
     * do padrão de pacote Android.
     */
    fun isStrictDeclarativePackageId(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed != raw) return false
        if (' ' in trimmed || '\t' in trimmed) return false
        if (AdbPackageNameValidator.containsForbiddenShellChars(trimmed)) return false
        return AdbPackageNameValidator.isValidPackageName(trimmed)
    }

    /**
     * Analisa um catálogo JSON declarativo (modelo híbrido offline-first):
     * - Impõe limite de tamanho em bytes ([maxBytes]);
     * - Rejeita imediatamente qualquer entrada com comandos shell ou formato inválido de `packageId`;
     * - Aplica filtragem obrigatória pela [ProtectedServicesPolicy] local (precedência absoluta).
     */
    fun parseDeclarativeCatalogJson(
        rawJson: String,
        selfPackageName: String,
        extraProtectedPackages: Set<String> = emptySet(),
        maxBytes: Int = MAX_DECLARATIVE_CATALOG_JSON_BYTES,
    ): Result<CleanYourTvCatalog> = runCatching {
        val bytes = rawJson.toByteArray(Charsets.UTF_8)
        require(bytes.isNotEmpty()) { "Catálogo JSON vazio." }
        require(bytes.size <= maxBytes) {
            "Catálogo JSON excede o limite máximo de $maxBytes bytes."
        }

        val root = JSONObject(rawJson)

        fun parseStrictPackageArray(array: JSONArray?, fieldName: String): List<String> {
            if (array == null) return emptyList()
            val valid = LinkedHashSet<String>()
            for (i in 0 until array.length()) {
                val entry = array.optString(i, "")
                if (entry.isBlank()) continue
                if (!isStrictDeclarativePackageId(entry)) {
                    throw SecurityException(
                        "Entrada inválida ou comando shell detetado em '$fieldName': rejeitado.",
                    )
                }
                if (!ProtectedServicesPolicy.isProtected(
                        packageName = entry,
                        selfPackageName = selfPackageName,
                        extraProtectedPackages = extraProtectedPackages,
                    )
                ) {
                    valid.add(entry)
                }
            }
            return valid.toList()
        }

        val profilesArray = root.optJSONArray("profiles") ?: JSONArray()
        val profiles = ArrayList<CleanYourTvDeviceProfile>(profilesArray.length())
        for (i in 0 until profilesArray.length()) {
            val pObj = profilesArray.optJSONObject(i) ?: continue
            val slug = pObj.optString("slug").trim()
            if (slug.isEmpty() || AdbPackageNameValidator.containsForbiddenShellChars(slug)) {
                throw SecurityException("Slug de perfil inválido no catálogo JSON.")
            }
            val pkgs = parseStrictPackageArray(pObj.optJSONArray("packages"), "profiles[$slug].packages")
            val variantsArray = pObj.optJSONArray("variants") ?: JSONArray()
            val variants = ArrayList<CleanYourTvListVariant>(variantsArray.length())
            for (vIdx in 0 until variantsArray.length()) {
                val vObj = variantsArray.optJSONObject(vIdx) ?: continue
                val vName = vObj.optString("fileName").trim()
                if (vName.isEmpty() || AdbPackageNameValidator.containsForbiddenShellChars(vName)) {
                    throw SecurityException("Nome de variante inválido no catálogo JSON.")
                }
                val vPkgs = parseStrictPackageArray(
                    vObj.optJSONArray("packages"),
                    "profiles[$slug].variants[$vName].packages",
                )
                if (vPkgs.isNotEmpty()) {
                    variants.add(CleanYourTvListVariant(fileName = vName, packages = vPkgs))
                }
            }
            if (pkgs.isNotEmpty() || variants.isNotEmpty()) {
                profiles.add(
                    CleanYourTvDeviceProfile(
                        slug = slug,
                        tvName = pObj.optString("tvName").trim().ifEmpty { slug },
                        brand = pObj.optString("brand").trim().ifEmpty { slug.substringBefore('-') },
                        os = pObj.optString("os").trim(),
                        notes = pObj.optString("notes").trim(),
                        packages = pkgs.ifEmpty { variants.first().packages },
                        variants = variants,
                    ),
                )
            }
        }

        val universalSafe = parseStrictPackageArray(
            root.optJSONArray("universalSafePackages"),
            "universalSafePackages",
        )
        val universalHard = parseStrictPackageArray(
            root.optJSONArray("universalHardPackages"),
            "universalHardPackages",
        )

        val baseline = CleanYourTvCatalogDefaults.baselineCatalog()
        CleanYourTvCatalog(
            commitSha = root.optString("commitSha", "declarative-json").trim().ifEmpty { "declarative-json" },
            etag = root.optString("etag").trim().takeIf { it.isNotEmpty() },
            syncedAtMillis = root.optLong("syncedAtMillis", System.currentTimeMillis()),
            profiles = profiles.ifEmpty { baseline.profiles },
            universalSafePackages = universalSafe.ifEmpty { baseline.universalSafePackages },
            universalHardPackages = universalHard.ifEmpty { baseline.universalHardPackages },
        )
    }

    fun parseDebloatTxt(
        content: String,
        selfPackageName: String,
        extraProtectedPackages: Set<String> = emptySet(),
    ): List<String> {
        val packages = LinkedHashSet<String>()

        for (rawLine in content.lineSequence()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("//")) {
                continue
            }

            val upper = trimmed.uppercase(Locale.ROOT)
            if (RISK_LINE_MARKERS.any { marker -> upper.contains(marker) }) {
                continue
            }

            val withoutInlineComment = trimmed.substringBefore('#').substringBefore("//").trim()
            val lineWithoutShell = withoutInlineComment.removePrefix("adb shell ").trim()
            val candidate = when {
                lineWithoutShell.startsWith("pm disable-user --user 0 ") ->
                    lineWithoutShell.removePrefix("pm disable-user --user 0 ").trim()
                lineWithoutShell.startsWith("pm disable-user ") ->
                    lineWithoutShell.removePrefix("pm disable-user ").trim()
                lineWithoutShell.startsWith("pm disable ") ->
                    lineWithoutShell.removePrefix("pm disable ").trim()
                !lineWithoutShell.contains(' ') -> lineWithoutShell
                else -> ""
            }

            if (candidate.isNotEmpty() &&
                AdbPackageNameValidator.isValidPackageName(candidate) &&
                !isCriticalProtectedPackage(
                    packageName = candidate,
                    selfPackageName = selfPackageName,
                    extraProtectedPackages = extraProtectedPackages,
                )
            ) {
                packages.add(candidate)
            }
        }

        return packages.toList()
    }

    fun parseTvJson(json: String, slug: String): TvMetadata? {
        return runCatching {
            val obj = JSONObject(json)
            val tvName = obj.optString("tv").trim()
            val brand = obj.optString("brand").trim()
            val os = obj.optString("os").trim()
            val notes = obj.optString("notes").trim()
            if (tvName.isEmpty() && brand.isEmpty()) return null
            TvMetadata(
                slug = slug,
                tvName = tvName.ifEmpty { slug },
                brand = brand.ifEmpty { slug.substringBefore('-') },
                os = os,
                notes = notes,
            )
        }.getOrNull()
    }

    fun parsePmListPackagesOutput(output: String): Set<String> {
        val result = LinkedHashSet<String>()
        for (line in output.lineSequence()) {
            val trimmed = line.trim()
            if (!trimmed.startsWith("package:")) continue
            val pkg = trimmed.removePrefix("package:")
                .substringBefore(' ')
                .substringAfterLast('=')
                .trim()
            if (AdbPackageNameValidator.isValidPackageName(pkg)) {
                result.add(pkg)
            }
        }
        return result
    }

    fun classifyPackageRole(packageName: String): PackageRoleCategory {
        val lower = packageName.lowercase(Locale.ROOT)
        return when {
            isStockLauncherPackage(lower) -> PackageRoleCategory.STOCK_LAUNCHER
            isVoiceAssistantPackage(lower) ||
                "talkback" in lower ||
                "printspooler" in lower -> PackageRoleCategory.VOICE_AND_OPTIONAL
            "ads" in lower ||
                "promo" in lower ||
                "recommend" in lower ||
                "sponsor" in lower ||
                "spotlight" in lower ||
                "analytics" in lower ||
                "telemetry" in lower ||
                "feedback" in lower ||
                "remotecontrol.logging" in lower ||
                "bugreport" in lower ||
                "metrics" in lower ||
                "stats" in lower ||
                "netoscope" in lower ||
                "federatedcompute" in lower ||
                "ondevicepersonalization" in lower ||
                "samba.ssm" in lower ||
                "acr" in lower -> PackageRoleCategory.ADS_TELEMETRY
            else -> PackageRoleCategory.OEM_BLOATWARE
        }
    }

    fun friendlyImpactDescriptionRes(packageName: String, role: PackageRoleCategory): Int {
        val lower = packageName.lowercase(Locale.ROOT)
        return when {
            isStockLauncherPackage(lower) -> R.string.pkg_impact_stock_launcher
            isVoiceAssistantPackage(lower) -> R.string.pkg_impact_voice_mic_warning
            "talkback" in lower -> R.string.pkg_impact_talkback
            "dreamx" in lower || "backdrop" in lower -> R.string.pkg_impact_ambient
            "play.games" in lower -> R.string.pkg_impact_play_games
            "videos" in lower -> R.string.pkg_impact_google_videos
            role == PackageRoleCategory.ADS_TELEMETRY -> R.string.pkg_impact_ads_telemetry
            role == PackageRoleCategory.OEM_BLOATWARE -> R.string.pkg_impact_oem_bloat
            else -> R.string.pkg_impact_optional_service
        }
    }

    fun friendlyFallbackLabel(packageName: String): String {
        val known = mapOf(
            "com.google.android.apps.tv.launcherx" to "Google TV Home",
            "com.google.android.tvlauncher" to "Android TV Home",
            "com.google.android.leanbacklauncher" to "Android TV Launcher",
            "com.mitv.tvhome" to "Xiaomi PatchWall Home",
            "com.tcl.tv.launcher" to "TCL TV Launcher",
            "com.sony.dtv.homelauncher" to "Sony BRAVIA Home",
            "com.google.android.katniss" to "Google Assistant",
            "com.google.android.tvrecommendations" to "Android TV Recommendations",
            "com.google.android.leanbacklauncher.recommendations" to "Leanback Recommendations",
            "com.google.android.feedback" to "Google Feedback",
            "com.android.tv.feedbackconsent" to "TV Feedback Consent",
            "com.google.android.apps.tv.netoscope" to "Google TV Netoscope",
            "com.google.android.federatedcompute" to "Google Federated Compute",
            "com.google.android.ondevicepersonalization.services" to "Personalização no dispositivo",
            "com.android.ondevicepersonalization.services" to "Personalização no dispositivo",
            "com.google.android.adservices.api" to "Privacy Sandbox Ad Services",
            "com.google.android.ext.adservices.api" to "Ad Services Extensions",
            "com.google.android.play.games" to "Google Play Games",
            "com.google.android.videos" to "Google TV / Play Movies",
            "com.google.android.apps.tv.dreamx" to "Google TV Ambient Mode",
            "com.google.android.backdrop" to "Backdrop Screensaver",
            "com.google.android.marvin.talkback" to "Android TalkBack",
            "com.android.printspooler" to "Print Spooler",
            "tv.samba.ssm" to "Samba Interactive TV",
        )
        known[packageName]?.let { return it }
        val parts = packageName.split('.').filter { it.isNotBlank() }
        val rawSegment = when {
            parts.size >= 2 && parts.last().lowercase(Locale.ROOT) in setOf("api", "app", "service", "services", "tv", "android") ->
                "${parts[parts.size - 2]} ${parts.last()}"
            parts.isNotEmpty() -> parts.last()
            else -> packageName
        }
        return rawSegment
            .replace('_', ' ')
            .replace('-', ' ')
            .split(' ')
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
            }
    }

    fun selectSafestVariant(variants: List<CleanYourTvListVariant>): CleanYourTvListVariant? {
        if (variants.isEmpty()) return null
        variants.firstOrNull {
            it.fileName.equals(CleanYourTvDeviceProfile.KEEP_CAST_FILE_NAME, ignoreCase = true)
        }?.let { return it }

        val nonAggressive = variants.filterNot { variant ->
            val lower = variant.fileName.lowercase(Locale.ROOT)
            "display-only" in lower || "extra" in lower
        }
        val pool = nonAggressive.ifEmpty { variants }

        return pool.minWithOrNull(
            compareBy<CleanYourTvListVariant> { it.packages.size }
                .thenBy { if (it.fileName == CleanYourTvDeviceProfile.DEFAULT_LIST_FILE_NAME) 0 else 1 }
                .thenBy { it.fileName },
        )
    }

    fun sortVariantsForDisplay(variants: List<CleanYourTvListVariant>): List<CleanYourTvListVariant> {
        val safestName = selectSafestVariant(variants)?.fileName
        return variants.sortedWith(
            compareBy<CleanYourTvListVariant> { if (it.fileName == safestName) 0 else 1 }
                .thenBy { if (it.fileName == CleanYourTvDeviceProfile.DEFAULT_LIST_FILE_NAME) 0 else 1 }
                .thenBy { it.packages.size }
                .thenBy { it.fileName },
        )
    }

    fun scoreProfileForDevice(
        profile: CleanYourTvDeviceProfile,
        manufacturer: String,
        model: String,
        device: String,
        isGoogleTv: Boolean,
        brand: String = "",
        sdkInt: Int = 0,
    ): Int {
        val mfgLower = manufacturer.lowercase(Locale.ROOT).trim()
        val brandInputLower = brand.lowercase(Locale.ROOT).trim()
        val modelLower = model.lowercase(Locale.ROOT).trim()
        val deviceLower = device.lowercase(Locale.ROOT).trim()

        val brandLower = profile.brand.lowercase(Locale.ROOT).trim()
        val tvLower = profile.tvName.lowercase(Locale.ROOT)
        val slugLower = profile.slug.lowercase(Locale.ROOT)
        val osLower = profile.os.lowercase(Locale.ROOT)

        val haystack = "$tvLower $slugLower"
        val haystackTokens = tokenizeAlphaNum(haystack)

        val deviceMatched = deviceLower.length >= 3 &&
            deviceLower !in GENERIC_MODEL_STOP_WORDS &&
            (deviceLower in haystackTokens || (deviceLower.length >= 5 && haystack.contains(deviceLower)))

        val modelTokens = tokenizeAlphaNum(modelLower)
            .filter { it.length >= 3 && it !in GENERIC_MODEL_STOP_WORDS }
        val matchedModelTokens = modelTokens.count { token ->
            token in haystackTokens || (token.length >= 5 && haystack.contains(token))
        }

        val brandMatched = listOf(mfgLower, brandInputLower)
            .filter { it.isNotEmpty() }
            .any { candidate ->
                brandLower == candidate || slugLower.startsWith("$candidate-")
            }

        if (!deviceMatched && matchedModelTokens == 0 && !brandMatched) {
            return 0
        }

        var score = 0
        if (deviceMatched) score += 1000
        score += matchedModelTokens * 250
        if (brandMatched) score += 100

        val platformMatches = if (isGoogleTv) {
            osLower.contains("google tv")
        } else {
            osLower.contains("android tv")
        }
        if (platformMatches) score += 40

        if (sdkInt > 0) {
            val androidVersion = androidVersionFromSdk(sdkInt)
            if (androidVersion != null &&
                (osLower.contains(androidVersion) || slugLower.contains("android$androidVersion"))
            ) {
                score += 25
            }
        }

        if (profile.resolvedVariants().any {
                it.fileName.equals(CleanYourTvDeviceProfile.KEEP_CAST_FILE_NAME, ignoreCase = true)
            }
        ) {
            score += 5
        }
        return score
    }

    fun matchDeviceProfile(
        catalog: CleanYourTvCatalog,
        manufacturer: String,
        model: String,
        device: String,
        isGoogleTv: Boolean,
        brand: String = "",
        sdkInt: Int = 0,
    ): DeviceMatchResult {
        var bestProfile: CleanYourTvDeviceProfile? = null
        var bestScore = 0

        for (profile in catalog.profiles) {
            val score = scoreProfileForDevice(
                profile = profile,
                manufacturer = manufacturer,
                model = model,
                device = device,
                isGoogleTv = isGoogleTv,
                brand = brand,
                sdkInt = sdkInt,
            )
            if (score > bestScore) {
                bestScore = score
                bestProfile = profile
            }
        }

        if (bestProfile == null || bestScore <= 0) {
            return DeviceMatchResult(
                profile = null,
                safestVariant = null,
                availableVariants = emptyList(),
            )
        }

        val sortedVariants = sortVariantsForDisplay(bestProfile.resolvedVariants())
        val safest = selectSafestVariant(sortedVariants)
        return DeviceMatchResult(
            profile = bestProfile,
            safestVariant = safest,
            availableVariants = sortedVariants,
        )
    }

    fun filterRecommendedPackages(
        variantPackages: List<String>?,
        universalFallbackPackages: List<String>,
        hasMatchedProfile: Boolean,
        installedPackages: Set<String>,
        selfPackageName: String,
        extraProtectedPackages: Set<String> = emptySet(),
        systemPackages: Set<String>? = null,
    ): List<String> {
        val rawCandidates = if (hasMatchedProfile) {
            variantPackages.orEmpty()
        } else {
            universalFallbackPackages
        }
        return rawCandidates
            .distinct()
            .filter { pkg ->
                val isSys = systemPackages?.let { pkg in it } ?: true
                pkg in installedPackages &&
                    !isCriticalProtectedPackage(
                        packageName = pkg,
                        selfPackageName = selfPackageName,
                        extraProtectedPackages = extraProtectedPackages,
                        isSystemPackage = isSys,
                    )
            }
    }

    fun resolveSafeAndHardTargets(
        catalog: CleanYourTvCatalog,
        manufacturer: String,
        brand: String,
        model: String,
        device: String,
        sdkInt: Int,
        isGoogleTv: Boolean,
        installedPackages: Set<String>,
        selfPackageName: String,
        extraProtectedPackages: Set<String> = emptySet(),
        systemPackages: Set<String>? = null,
    ): SafeHardTargets {
        val match = matchDeviceProfile(
            catalog = catalog,
            manufacturer = manufacturer,
            model = model,
            device = device,
            isGoogleTv = isGoogleTv,
            brand = brand,
            sdkInt = sdkInt,
        )

        val safeBase = if (match.profile != null) {
            (match.safestVariant?.packages.orEmpty() + catalog.universalSafePackages)
        } else {
            catalog.universalSafePackages
        }

        val safePackages = safeBase
            .distinct()
            .filter { pkg ->
                pkg in installedPackages &&
                    !isStockLauncherPackage(pkg) &&
                    pkg != GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE &&
                    !isVoiceAssistantPackage(pkg) &&
                    pkg !in HARD_ONLY_OPTIONAL_PACKAGES &&
                    !isCriticalProtectedPackage(
                        packageName = pkg,
                        selfPackageName = selfPackageName,
                        extraProtectedPackages = extraProtectedPackages,
                        isSystemPackage = systemPackages?.let { pkg in it } ?: true,
                    )
            }

        val allProfileVariantPackages = match.availableVariants
            .flatMap { it.packages }
        val hardBase = if (match.profile != null) {
            safePackages + allProfileVariantPackages + catalog.universalHardPackages
        } else {
            safePackages + catalog.universalHardPackages
        }

        val hardPackages = hardBase
            .distinct()
            .filter { pkg ->
                pkg in installedPackages &&
                    !isStockLauncherPackage(pkg) &&
                    pkg != GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE &&
                    !isCriticalProtectedPackage(
                        packageName = pkg,
                        selfPackageName = selfPackageName,
                        extraProtectedPackages = extraProtectedPackages,
                        isSystemPackage = systemPackages?.let { pkg in it } ?: true,
                    )
            }

        return SafeHardTargets(
            safePackages = safePackages,
            hardPackages = hardPackages,
        )
    }

    fun matchRecommendedPackagesForDevice(
        catalog: CleanYourTvCatalog,
        manufacturer: String,
        model: String,
        device: String,
        isGoogleTv: Boolean,
        installedPackages: Set<String>,
        selfPackageName: String,
        brand: String = "",
        sdkInt: Int = 0,
    ): List<String> {
        val match = matchDeviceProfile(
            catalog = catalog,
            manufacturer = manufacturer,
            model = model,
            device = device,
            isGoogleTv = isGoogleTv,
            brand = brand,
            sdkInt = sdkInt,
        )
        return filterRecommendedPackages(
            variantPackages = match.safestVariant?.packages,
            universalFallbackPackages = catalog.universalSafePackages,
            hasMatchedProfile = match.profile != null,
            installedPackages = installedPackages,
            selfPackageName = selfPackageName,
        )
    }

    private fun androidVersionFromSdk(sdkInt: Int): String? = when (sdkInt) {
        26, 27 -> "8"
        28 -> "9"
        29 -> "10"
        30 -> "11"
        31, 32 -> "12"
        33 -> "13"
        34 -> "14"
        35 -> "15"
        36 -> "16"
        else -> null
    }

    private fun tokenizeAlphaNum(input: String): Set<String> {
        return input.lowercase(Locale.ROOT)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.isNotEmpty() }
            .toSet()
    }
}
