package io.pureg.cleanyourtv.ui.theme

import android.content.Context
import androidx.compose.runtime.Immutable
import org.json.JSONObject
import java.io.File

/** Preferências de Aparência persistidas localmente (painel de Aparência do `:app-tv`). */
@Immutable
data class TvAppearanceState(
    val profile: TvPureGProfile,
    val dayNightMode: TvDayNightMode,
    val onProfileSelected: (TvPureGProfile) -> Unit,
    val onDayNightModeSelected: (TvDayNightMode) -> Unit,
)

/**
 * Persistência local de Aparência num ficheiro JSON privado
 * (`context.filesDir/appearance_prefs.json`), no padrão de ficheiros privados do projeto.
 */
object AppearancePreferenceStore {
    private const val FILE_NAME = "appearance_prefs.json"
    private const val KEY_PROFILE = "profile"
    private const val KEY_DAY_NIGHT = "dayNight"

    fun load(context: Context): Pair<TvPureGProfile, TvDayNightMode> {
        val profile = runCatching {
            val raw = readJson(context).optString(KEY_PROFILE)
            if (raw.isNotEmpty()) TvPureGProfile.valueOf(raw) else null
        }.getOrNull()
        val dayNight = runCatching {
            val raw = readJson(context).optString(KEY_DAY_NIGHT)
            if (raw.isNotEmpty()) TvDayNightMode.valueOf(raw) else null
        }.getOrNull()
        return Pair(profile ?: TvPureGProfile.MATERIAL, dayNight ?: TvDayNightMode.AUTO)
    }

    fun save(context: Context, profile: TvPureGProfile, dayNightMode: TvDayNightMode) {
        runCatching {
            val file = File(context.filesDir, FILE_NAME)
            val json = JSONObject()
            json.put(KEY_PROFILE, profile.name)
            json.put(KEY_DAY_NIGHT, dayNightMode.name)
            file.writeText(json.toString())
        }
    }

    private fun readJson(context: Context): JSONObject {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) return JSONObject()
        val text = file.readText()
        if (text.isBlank()) return JSONObject()
        return JSONObject(text)
    }
}
