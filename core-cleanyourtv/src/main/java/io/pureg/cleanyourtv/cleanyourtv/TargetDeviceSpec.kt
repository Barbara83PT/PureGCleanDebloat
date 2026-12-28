package io.pureg.cleanyourtv.cleanyourtv

import android.os.Build
import java.util.Locale

/**
 * Metadados do equipamento TV alvo (obtidos via `Build.*` na versão TV local
 * ou via `getprop` ADB na versão telemóvel).
 */
data class TargetDeviceSpec(
    val manufacturer: String,
    val brand: String,
    val model: String,
    val device: String,
    val androidRelease: String,
    val sdkInt: Int,
    val isGoogleTv: Boolean,
) {
    fun displayName(): String = formatDisplayName(
        brand = brand,
        manufacturer = manufacturer,
        model = model,
        device = device,
    )

    companion object {
        /**
         * Formata o nome visível do dispositivo sem duplicar marca/fabricante quando o modelo
         * já começa por essa palavra (ex.: brand="google", model="Google TV Streamer" -> "Google TV Streamer").
         */
        fun formatDisplayName(
            brand: String,
            manufacturer: String = "",
            model: String,
            device: String = "",
        ): String {
            val rawVendor = brand.trim().ifEmpty { manufacturer.trim() }
            val cleanModel = model.trim()
            if (cleanModel.isNotEmpty()) {
                if (rawVendor.isEmpty()) return cleanModel
                val modelLower = cleanModel.lowercase(Locale.ROOT)
                val vendorLower = rawVendor.lowercase(Locale.ROOT)
                val modelStartsWithVendor = modelLower == vendorLower ||
                    modelLower.startsWith("$vendorLower ") ||
                    modelLower.startsWith("$vendorLower-") ||
                    modelLower.startsWith("${vendorLower}_")
                if (modelStartsWithVendor) {
                    return cleanModel
                }
                val formattedVendor = if (rawVendor == vendorLower) {
                    rawVendor.replaceFirstChar { it.titlecase(Locale.ROOT) }
                } else {
                    rawVendor
                }
                return "$formattedVendor $cleanModel"
            }
            if (rawVendor.isNotEmpty()) {
                val vendorLower = rawVendor.lowercase(Locale.ROOT)
                return if (rawVendor == vendorLower) {
                    rawVendor.replaceFirstChar { it.titlecase(Locale.ROOT) }
                } else {
                    rawVendor
                }
            }
            return device.trim().ifEmpty { "Android TV" }
        }

        fun fromLocalBuild(isGoogleTv: Boolean): TargetDeviceSpec = TargetDeviceSpec(
            manufacturer = Build.MANUFACTURER.orEmpty(),
            brand = Build.BRAND.orEmpty(),
            model = Build.MODEL.orEmpty(),
            device = Build.DEVICE.orEmpty(),
            androidRelease = Build.VERSION.RELEASE.orEmpty(),
            sdkInt = Build.VERSION.SDK_INT,
            isGoogleTv = isGoogleTv,
        )
    }
}
