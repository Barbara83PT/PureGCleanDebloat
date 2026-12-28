package io.pureg.cleanyourtv.cleanyourtv

import java.util.Locale

/**
 * Categorias humanas e legíveis para o ecrã único «Limpar» do PureG Clean Debloat.
 */
enum class CleanCategory {
    TELEMETRY_ADS,
    PREINSTALLED_APPS,
    RECOMMENDATIONS_GOOGLE_TV,
    OEM_SYSTEM_SERVICES,
    OTHER,
}

/**
 * Chips de pré-seleção rápida do ecrã único «Limpar» (5 abas mutuamente disjuntas).
 */
enum class CleanPresetMode {
    RECOMMENDED_SAFE,
    MAXIMUM_ADVANCED,
    STREAMING,
    UNLISTED_DANGER,
    DISABLED,
}

/**
 * Grupo de pacotes pertencentes à mesma categoria na vista em árvore.
 */
data class CleanCategoryGroup(
    val category: CleanCategory,
    val items: List<ManagedPackageItem>,
)

/**
 * Regras puras e testáveis de classificação por categorias, pré-seleção por perfil,
 * seleção em árvore (categoria / item) e nomes amigáveis sem repetição de `packageName`.
 */
object CleanCategoryCatalog {

    /**
     * Lista curada de aplicações conhecidas de streaming, música e parceiros pré-instalados
     * em Android TV / Google TV. Estas apps têm aba dedicada [CleanPresetMode.STREAMING]
     * e nunca são misturadas em Seguro, Avançado ou Outras.
     */
    val CURATED_STREAMING_PACKAGES: Set<String> = setOf(
        "com.netflix.ninja",
        "com.netflix.partner.activation",
        "com.google.android.youtube.tv",
        "com.google.android.youtube.tvmusic",
        "com.google.android.youtube.tvkids",
        "com.google.android.videos",
        "com.amazon.amazonvideo.livingroom",
        "com.amazon.avod.thirdpartyclient",
        "com.disney.disneyplus",
        "com.apple.atve.androidtv.appletv",
        "com.spotify.tv.android",
        "tv.pluto.android",
        "com.tubitv",
        "com.hbo.hbonow",
        "com.hbo.android.app",
        "com.wbd.stream",
        "com.skyshowtime.skyshowtime.google",
        "com.rakuten.tv",
        "com.dazn",
        "tv.twitch.android.app",
        "com.plexapp.android",
        "com.deezer.android.tv",
        "com.aspiro.tidal",
        "com.cbs.ott",
        "com.paramount.plus",
        "com.peacocktv.peacockandroid",
        "com.hulu.livingroomplus",
        "com.crunchyroll.crunchyroid",
        "pt.meo.meogo.tv",
        "pt.nos.nostv",
        "pt.vodafone.tv",
        "pt.opt.optotv",
        "com.rtp.rtpplay.tv",
    )

    private val PREINSTALLED_APP_MARKERS = listOf(
        "netflix",
        "amazon",
        "primevideo",
        "disney",
        "spotify",
        "youtube",
        "play.games",
        "google.android.videos",
        "apple.atve",
        "hulu",
        "hbo",
        "max.",
        "peacock",
        "paramount",
        "rakuten",
        "pluto",
        "tubi",
        "plex",
        "tiktok",
        "facebook",
        "instagram",
        "twitch",
        "espn",
        "dazn",
        "deezer",
        "tidal",
        "shop",
        "market",
        "store",
        "browser",
        "music",
        "movies",
        "games",
        "demo",
        "partner.activation",
    )

    private val TELEMETRY_AND_ADS_MARKERS = listOf(
        "ads",
        "adservices",
        "analytics",
        "telemetry",
        "feedback",
        "bugreport",
        "logging",
        "metrics",
        "stats",
        "netoscope",
        "federatedcompute",
        "ondevicepersonalization",
        "samba.ssm",
        "acr",
        "promo",
        "sponsor",
        "spotlight",
    )

    private val RECOMMENDATIONS_AND_GTV_MARKERS = listOf(
        "recommend",
        "launcherx",
        "tvlauncher",
        "leanbacklauncher",
        "dreamx",
        "backdrop",
        "ambient",
        "katniss",
        "tv.home",
        "tvhome",
        "homelauncher",
        "setupwraith",
        "googletv",
    )

    private val OEM_SYSTEM_PREFIXES = listOf(
        "com.tcl.",
        "com.sony.",
        "com.xiaomi.",
        "com.miui.",
        "com.hisense.",
        "org.droidtv.",
        "com.nvidia.",
        "com.philips.",
        "com.samsung.",
        "com.lg.",
        "com.mediatek.",
        "com.amlogic.",
        "com.realtek.",
        "com.android.printspooler",
        "com.google.android.marvin.talkback",
        "com.google.android.tts",
        "com.google.android.partnersetup",
    )

    fun classifyCategory(item: ManagedPackageItem): CleanCategory {
        return classifyCategory(item.packageName, item.roleCategory)
    }

    fun classifyCategory(packageName: String, role: PackageRoleCategory): CleanCategory {
        val lower = packageName.trim().lowercase(Locale.ROOT)
        if (lower.isEmpty()) return CleanCategory.OTHER

        // 1. Recomendações e Google TV (inclui launcher stock, ambient mode, assistente e recomendações)
        if (role == PackageRoleCategory.STOCK_LAUNCHER ||
            RECOMMENDATIONS_AND_GTV_MARKERS.any { it in lower }
        ) {
            return CleanCategory.RECOMMENDATIONS_GOOGLE_TV
        }

        // 2. Telemetria, feedback e anúncios
        if (role == PackageRoleCategory.ADS_TELEMETRY ||
            TELEMETRY_AND_ADS_MARKERS.any { it in lower }
        ) {
            return CleanCategory.TELEMETRY_ADS
        }

        // 3. Apps pré-instaladas (streaming, lojas, parceiros, jogos, multimédia opcional)
        if (PREINSTALLED_APP_MARKERS.any { it in lower }) {
            return CleanCategory.PREINSTALLED_APPS
        }

        // 4. Serviços OEM / Sistema
        if (role == PackageRoleCategory.VOICE_AND_OPTIONAL ||
            OEM_SYSTEM_PREFIXES.any { lower.startsWith(it) || it in lower } ||
            lower.startsWith("com.android.") ||
            lower.startsWith("com.google.android.")
        ) {
            return CleanCategory.OEM_SYSTEM_SERVICES
        }

        return CleanCategory.OTHER
    }

    /**
     * Indica se o pacote pertence à lista curada de apps de streaming / parceiros pré-instaladas.
     */
    fun isStreamingApp(packageName: String): Boolean {
        val normalized = packageName.trim().lowercase(Locale.ROOT)
        return normalized.isNotEmpty() && normalized in CURATED_STREAMING_PACKAGES
    }

    /**
     * Indica se o item pertence à aba dedicada [CleanPresetMode.STREAMING].
     */
    fun isStreamingItem(item: ManagedPackageItem): Boolean {
        return isStreamingApp(item.packageName)
    }

    /**
     * Indica se o pacote pertence ao catálogo validado do CleanYourTV (perfil Seguro ou Avançado).
     */
    fun isInCleanYourTvCatalog(item: ManagedPackageItem): Boolean {
        return item.isRecommendedSafe || item.isRecommendedHard
    }

    /**
     * Indica se o pacote é exclusivo do perfil Avançado (não incluído no perfil Seguro nem em Streaming).
     */
    fun isMaximumOnly(item: ManagedPackageItem): Boolean {
        return !isStreamingItem(item) && !item.isRecommendedSafe && item.isRecommendedHard
    }

    /**
     * Indica se o pacote está fora de qualquer lista validada do CleanYourTV e fora de Streaming
     * (ou seja, pertence ao âmbito de risco [CleanPresetMode.UNLISTED_DANGER]).
     */
    fun isUnlistedOutsideCleanYourTv(item: ManagedPackageItem): Boolean {
        return !isStreamingItem(item) && !isInCleanYourTvCatalog(item)
    }

    /**
     * Verifica defensivamente se o pacote é protegido pela [ProtectedServicesPolicy].
     */
    private fun isProtectedItem(item: ManagedPackageItem): Boolean {
        return ProtectedServicesPolicy.isProtected(
            packageName = item.packageName,
            isSystemPackage = item.isSystemApp,
        )
    }

    /**
     * Filtra estritamente os pacotes elegíveis para a aba ativa, garantindo 5 abas 100% disjuntas:
     * - [CleanPresetMode.RECOMMENDED_SAFE]: exclusivamente pacotes ativos do perfil seguro CleanYourTV (sem Streaming);
     * - [CleanPresetMode.MAXIMUM_ADVANCED]: exclusivamente os extras do perfil máximo CleanYourTV (`máximo - seguro`, sem Streaming);
     * - [CleanPresetMode.STREAMING]: exclusivamente apps curadas de streaming/música/parceiros ativas na box;
     * - [CleanPresetMode.UNLISTED_DANGER]: exclusivamente pacotes ativos fora de Seguro, Avançado e Streaming (excluindo protegidos);
     * - [CleanPresetMode.DISABLED]: exclusivamente pacotes já desativados.
     */
    fun filterPackagesForPreset(
        items: List<ManagedPackageItem>,
        preset: CleanPresetMode,
    ): List<ManagedPackageItem> {
        return when (preset) {
            CleanPresetMode.RECOMMENDED_SAFE -> items.filter { item ->
                !item.isDisabled && !isStreamingItem(item) && item.isRecommendedSafe && !isProtectedItem(item)
            }
            CleanPresetMode.MAXIMUM_ADVANCED -> items.filter { item ->
                !item.isDisabled && isMaximumOnly(item) && !isProtectedItem(item)
            }
            CleanPresetMode.STREAMING -> items.filter { item ->
                !item.isDisabled && isStreamingItem(item) && !isProtectedItem(item)
            }
            CleanPresetMode.UNLISTED_DANGER -> items.filter { item ->
                !item.isDisabled && isUnlistedOutsideCleanYourTv(item) && !isProtectedItem(item)
            }
            CleanPresetMode.DISABLED -> items.filter { it.isDisabled }
        }
    }

    /**
     * Filtra e agrupa os pacotes por categoria de acordo com o chip ativo.
     */
    fun groupPackages(
        items: List<ManagedPackageItem>,
        preset: CleanPresetMode,
    ): List<CleanCategoryGroup> {
        val filtered = filterPackagesForPreset(items, preset)
        if (filtered.isEmpty()) return emptyList()

        val grouped = filtered.groupBy { classifyCategory(it) }
        return CleanCategory.entries.mapNotNull { category ->
            val groupItems = grouped[category]?.sortedWith(
                compareByDescending<ManagedPackageItem> { it.isRecommendedSafe }
                    .thenByDescending { it.isRecommendedHard }
                    .thenBy { it.displayName.lowercase(Locale.ROOT) },
            ).orEmpty()
            if (groupItems.isEmpty()) null else CleanCategoryGroup(category = category, items = groupItems)
        }
    }

    /**
     * Calcula o conjunto inicial de pacotes pré-selecionados para o chip escolhido.
     * Em [CleanPresetMode.MAXIMUM_ADVANCED], [CleanPresetMode.STREAMING] e
     * [CleanPresetMode.UNLISTED_DANGER], devolve sempre um conjunto vazio (`0` selecionados)
     * por opt-in explícito e segurança.
     */
    fun defaultSelection(
        items: List<ManagedPackageItem>,
        preset: CleanPresetMode,
    ): Set<String> {
        if (preset == CleanPresetMode.MAXIMUM_ADVANCED ||
            preset == CleanPresetMode.STREAMING ||
            preset == CleanPresetMode.UNLISTED_DANGER
        ) {
            return emptySet()
        }
        return filterPackagesForPreset(items, preset)
            .asSequence()
            .map { it.packageName }
            .toSet()
    }

    /**
     * Devolve os pacotes selecionados que estão fora do catálogo CleanYourTV.
     */
    fun selectedUnlistedPackages(
        items: List<ManagedPackageItem>,
        selectedPackages: Set<String>,
    ): List<ManagedPackageItem> {
        if (selectedPackages.isEmpty()) return emptyList()
        return items.filter { item ->
            item.packageName in selectedPackages &&
                !item.isDisabled &&
                isUnlistedOutsideCleanYourTv(item) &&
                !isProtectedItem(item)
        }
    }

    /**
     * Indica se a operação de desativação exige diálogo explícito de confirmação de risco
     * (pelo menos 1 pacote fora do catálogo CleanYourTV selecionado para desativar).
     */
    fun requiresDangerConfirmation(
        preset: CleanPresetMode,
        items: List<ManagedPackageItem>,
        selectedPackages: Set<String>,
    ): Boolean {
        if (preset == CleanPresetMode.DISABLED) return false
        return selectedUnlistedPackages(items, selectedPackages).isNotEmpty()
    }

    /**
     * Conta quantos pacotes ativos estão fora do catálogo CleanYourTV (excluindo protegidos).
     */
    fun countUnlistedActive(items: List<ManagedPackageItem>): Int {
        return filterPackagesForPreset(items, CleanPresetMode.UNLISTED_DANGER).size
    }

    /**
     * Alterna toda uma categoria: se todos os itens da categoria já estiverem selecionados,
     * desseleciona-os todos; caso contrário, seleciona todos os itens da categoria.
     */
    fun toggleCategory(
        currentSelection: Set<String>,
        group: CleanCategoryGroup,
    ): Set<String> {
        val groupPackages = group.items.map { it.packageName }
        if (groupPackages.isEmpty()) return currentSelection
        val allSelected = groupPackages.all { it in currentSelection }
        return if (allSelected) {
            currentSelection - groupPackages.toSet()
        } else {
            currentSelection + groupPackages
        }
    }

    /**
     * Alterna a seleção de um pacote individual.
     */
    fun togglePackage(
        currentSelection: Set<String>,
        packageName: String,
    ): Set<String> {
        return if (packageName in currentSelection) {
            currentSelection - packageName
        } else {
            currentSelection + packageName
        }
    }

    /**
     * Garante um nome amigável e legível para o título da app, evitando repetir
     * o `packageName` técnico ou exibir nomes crus de classes Java (ex.: `com.android...Application`)
     * quando o `PackageManager` não fornece uma etiqueta humana.
     */
    fun resolveFriendlyName(rawLabel: String?, packageName: String): String {
        val cleaned = rawLabel?.trim().orEmpty()
        if (cleaned.isNotEmpty() && !isRawTechnicalLabel(cleaned, packageName)) {
            return cleaned
        }
        return CleanYourTvParser.friendlyFallbackLabel(packageName)
    }

    private fun isRawTechnicalLabel(label: String, packageName: String): Boolean {
        if (label.equals(packageName, ignoreCase = true)) return true
        if (packageName.isNotBlank() && label.startsWith("$packageName.", ignoreCase = true)) return true
        // Nome qualificado de classe Java/Android sem espaços (ex.: com.android.foo.BarApplication)
        if (!label.contains(' ') && label.count { it == '.' } >= 2) return true
        return false
    }

    /**
     * Conta quantos pacotes estão efetivamente desativados no inventário atual.
     */
    fun countActualDisabled(items: List<ManagedPackageItem>): Int = items.count { it.isDisabled }
}
