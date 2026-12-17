package io.pureg.cleanyourtv.cleanyourtv

import android.os.Build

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
    fun displayName(): String {
        val parts = listOf(brand.ifBlank { manufacturer }, model)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        return parts.joinToString(" ").ifBlank { device.ifBlank { "Android TV" } }
    }

    companion object {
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
