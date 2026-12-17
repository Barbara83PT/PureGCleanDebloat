package io.pureg.cleanyourtv.cleanyourtv

import androidx.annotation.StringRes
import io.pureg.cleanyourtv.core.R

/**
 * As 4 categorias legíveis apresentadas na Gestão Individual (Controlo Fino).
 */
enum class PackageRoleCategory(
    @StringRes val titleRes: Int,
    @StringRes val descriptionRes: Int,
) {
    STOCK_LAUNCHER(
        titleRes = R.string.debloat_cat_stock_launcher_title,
        descriptionRes = R.string.pkg_role_stock_launcher,
    ),
    ADS_TELEMETRY(
        titleRes = R.string.debloat_cat_ads_telemetry_title,
        descriptionRes = R.string.pkg_role_ads_telemetry,
    ),
    OEM_BLOATWARE(
        titleRes = R.string.debloat_cat_oem_bloat_title,
        descriptionRes = R.string.pkg_role_oem_bloat,
    ),
    VOICE_AND_OPTIONAL(
        titleRes = R.string.debloat_cat_voice_optional_title,
        descriptionRes = R.string.pkg_role_voice_optional,
    ),
}

enum class DebloatProfileTier {
    SAFE,
    HARD,
}

data class CleanYourTvListVariant(
    val fileName: String,
    val packages: List<String>,
)

data class CleanYourTvDeviceProfile(
    val slug: String,
    val tvName: String,
    val brand: String,
    val os: String,
    val notes: String,
    val packages: List<String>,
    val variants: List<CleanYourTvListVariant> = emptyList(),
) {
    fun resolvedVariants(): List<CleanYourTvListVariant> {
        return variants.ifEmpty {
            listOf(CleanYourTvListVariant(fileName = DEFAULT_LIST_FILE_NAME, packages = packages))
        }
    }

    companion object {
        const val DEFAULT_LIST_FILE_NAME = "debloat.txt"
        const val KEEP_CAST_FILE_NAME = "debloat-keep-cast.txt"
    }
}

data class CleanYourTvCatalog(
    val commitSha: String,
    val etag: String?,
    val syncedAtMillis: Long,
    val profiles: List<CleanYourTvDeviceProfile>,
    val universalSafePackages: List<String>,
    val universalHardPackages: List<String> = emptyList(),
)

data class DebloatHistoryEntry(
    val packageName: String,
    val disabledAtMillis: Long,
    val previousState: String,
    val mode: String,
)

data class DeviceDebloatSnapshot(
    val deviceId: String,
    val deviceLabel: String,
    val manufacturer: String,
    val model: String,
    val device: String,
    val defaultHomeBefore: String?,
    val initiallyDisabledPackages: Set<String>,
    val disabledByPureG: List<DebloatHistoryEntry>,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

data class ManagedPackageItem(
    val packageName: String,
    val displayName: String,
    val activityName: String = "",
    val roleCategory: PackageRoleCategory,
    @StringRes val impactDescriptionRes: Int,
    val hasMicWarning: Boolean = false,
    val isDisabled: Boolean,
    val isRecommendedSafe: Boolean = false,
    val isRecommendedHard: Boolean = false,
    val isRecommendedByCleanYourTv: Boolean = false,
    val isDisabledByPureG: Boolean = false,
    val isSystemApp: Boolean = true,
)

enum class CleanYourTvFilter {
    ALL,
    RECOMMENDED,
    DISABLED,
}
