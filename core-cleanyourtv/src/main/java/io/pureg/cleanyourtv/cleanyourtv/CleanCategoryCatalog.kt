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
 * Chips de pré-seleção rápida do ecrã único «Limpar».
 */
enum class CleanPresetMode {
    RECOMMENDED_SAFE,
    MAXIMUM_ADVANCED,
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
     * Filtra e agrupa os pacotes por categoria de acordo com o chip ativo:
     * - [CleanPresetMode.RECOMMENDED_SAFE] e [CleanPresetMode.MAXIMUM_ADVANCED]: mostra apps ativas (prontas a desativar);
     * - [CleanPresetMode.DISABLED]: mostra apenas apps já desativadas (prontas a reativar).
     */
    fun groupPackages(
        items: List<ManagedPackageItem>,
        preset: CleanPresetMode,
    ): List<CleanCategoryGroup> {
        val filtered = when (preset) {
            CleanPresetMode.RECOMMENDED_SAFE,
            CleanPresetMode.MAXIMUM_ADVANCED,
            -> items.filter { !it.isDisabled }
            CleanPresetMode.DISABLED -> items.filter { it.isDisabled }
        }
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
     */
    fun defaultSelection(
        items: List<ManagedPackageItem>,
        preset: CleanPresetMode,
    ): Set<String> {
        return when (preset) {
            CleanPresetMode.RECOMMENDED_SAFE -> items
                .asSequence()
                .filter { !it.isDisabled && it.isRecommendedSafe }
                .map { it.packageName }
                .toSet()
            CleanPresetMode.MAXIMUM_ADVANCED -> items
                .asSequence()
                .filter { !it.isDisabled && (it.isRecommendedSafe || it.isRecommendedHard) }
                .map { it.packageName }
                .toSet()
            CleanPresetMode.DISABLED -> items
                .asSequence()
                .filter { it.isDisabled }
                .map { it.packageName }
                .toSet()
        }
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
     * o `packageName` técnico quando o `PackageManager` devolve o próprio pacote como label.
     */
    fun resolveFriendlyName(rawLabel: String?, packageName: String): String {
        val cleaned = rawLabel?.trim().orEmpty()
        if (cleaned.isNotEmpty() && !cleaned.equals(packageName, ignoreCase = true)) {
            return cleaned
        }
        return CleanYourTvParser.friendlyFallbackLabel(packageName)
    }

    /**
     * Conta quantos pacotes estão efetivamente desativados no inventário atual.
     */
    fun countActualDisabled(items: List<ManagedPackageItem>): Int = items.count { it.isDisabled }
}
