package io.pureg.cleanyourtv.ui.theme

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File
import java.util.Locale

/**
 * Persistência local de Aparência num ficheiro JSON privado
 * (`context.filesDir/appearance_prefs.json`), no padrão de ficheiros privados do projeto.
 * O tema e o modo Dia/Noite são sincronizados exclusivamente pela PureG Launcher via ponte AIDL
 * ou extras de arranque (com fallback seguro para Material / Automático).
 */
object AppearancePreferenceStore {
    private const val FILE_NAME = "appearance_prefs.json"
    private const val KEY_PROFILE = "profile"
    private const val KEY_DAY_NIGHT = "dayNight"

    private val _updatesFlow = MutableStateFlow<Pair<TvPureGProfile, TvDayNightMode>?>(null)
    val updatesFlow: StateFlow<Pair<TvPureGProfile, TvDayNightMode>?> = _updatesFlow.asStateFlow()

    /**
     * Aceita tanto os nomes internos (`MATERIAL`/`GLASS`/`NOTHING`) como os valores
     * armazenados da PureG Launcher (`GOOGLE_TV`/`LIQUID_GLASS`/`NOTHING_OS`).
     */
    fun parseProfile(raw: String?): TvPureGProfile? = when (raw?.trim()?.uppercase(Locale.ROOT)) {
        "MATERIAL", "GOOGLE_TV", "MATERIAL_TONAL" -> TvPureGProfile.MATERIAL
        "GLASS", "LIQUID_GLASS", "GLASS_CRISTAL" -> TvPureGProfile.GLASS
        "NOTHING", "NOTHING_OS", "NOTHING_DOT" -> TvPureGProfile.NOTHING
        else -> null
    }

    fun parseDayNight(raw: String?): TvDayNightMode? = when (raw?.trim()?.uppercase(Locale.ROOT)) {
        "AUTO", "SYSTEM" -> TvDayNightMode.AUTO
        "DAY", "LIGHT" -> TvDayNightMode.DAY
        "NIGHT", "DARK" -> TvDayNightMode.NIGHT
        else -> null
    }

    fun normalizeLauncherDayNightRaw(raw: String?): String? = when (raw?.trim()?.lowercase(Locale.ROOT)) {
        "day" -> "day"
        "night" -> "night"
        else -> null
    }

    fun load(context: Context): Pair<TvPureGProfile, TvDayNightMode> {
        val json = runCatching { readJson(context) }.getOrElse { JSONObject() }
        val profile = parseProfile(json.optString(KEY_PROFILE)) ?: TvPureGProfile.MATERIAL
        val dayNight = parseDayNight(json.optString(KEY_DAY_NIGHT)) ?: TvDayNightMode.AUTO
        return Pair(profile, dayNight)
    }

    fun save(context: Context, profile: TvPureGProfile, dayNightMode: TvDayNightMode) {
        runCatching {
            val file = File(context.filesDir, FILE_NAME)
            val json = JSONObject()
            json.put(KEY_PROFILE, profile.name)
            json.put(KEY_DAY_NIGHT, dayNightMode.name)
            file.writeText(json.toString())
        }
        _updatesFlow.value = Pair(profile, dayNightMode)
    }

    private fun readJson(context: Context): JSONObject {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) return JSONObject()
        val text = file.readText()
        if (text.isBlank()) return JSONObject()
        return JSONObject(text)
    }
}
