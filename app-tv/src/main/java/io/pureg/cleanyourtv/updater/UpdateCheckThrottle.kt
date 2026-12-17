package io.pureg.cleanyourtv.updater

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * Estado persistido da verificação automática de atualizações (auto-check discreto):
 * throttle de `12 h` entre verificações, mais `ETag` e corpo da última resposta em cache
 * (HTTP 304 reutiliza o corpo guardado, sem payload de rede). Ficheiro JSON privado no
 * padrão de ficheiros do projeto: `context.filesDir/updater_check_state.json`.
 */
object UpdateCheckThrottle {

    const val MIN_CHECK_INTERVAL_MS: Long = 12L * 60L * 60L * 1000L

    private const val FILE_NAME = "updater_check_state.json"
    private const val KEY_LAST_CHECK = "lastCheckEpochMs"
    private const val KEY_ETAG = "etag"
    private const val KEY_BODY = "cachedBody"
    private const val KEY_BODY_TAG = "cachedBodyTag"

    data class State(
        val lastCheckEpochMs: Long = 0L,
        val etag: String = "",
        val cachedBody: String = "",
        val cachedBodyTag: String = "",
    )

    /** Decide se corre um auto-check: nunca verificado, relógio em retrocesso, ou intervalo cumprido. */
    fun shouldCheck(nowEpochMs: Long, lastCheckEpochMs: Long): Boolean {
        if (lastCheckEpochMs <= 0L) return true
        if (nowEpochMs < lastCheckEpochMs) return true
        return (nowEpochMs - lastCheckEpochMs) >= MIN_CHECK_INTERVAL_MS
    }

    fun load(context: Context): State = runCatching {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) return State()
        parseState(file.readText())
    }.getOrDefault(State())

    fun save(context: Context, state: State) {
        runCatching {
            File(context.filesDir, FILE_NAME).writeText(toJson(state))
        }
    }

    fun markChecked(context: Context, nowEpochMs: Long, etag: String?, body: String?, tagName: String) {
        val previous = load(context)
        save(
            context,
            State(
                lastCheckEpochMs = nowEpochMs,
                etag = etag.orEmpty(),
                cachedBody = body ?: previous.cachedBody,
                cachedBodyTag = tagName.ifEmpty { previous.cachedBodyTag },
            ),
        )
    }

    fun parseState(jsonText: String): State = runCatching {
        val json = JSONObject(jsonText)
        State(
            lastCheckEpochMs = json.optLong(KEY_LAST_CHECK, 0L),
            etag = json.optString(KEY_ETAG),
            cachedBody = json.optString(KEY_BODY),
            cachedBodyTag = json.optString(KEY_BODY_TAG),
        )
    }.getOrDefault(State())

    fun toJson(state: State): String {
        val json = JSONObject()
        json.put(KEY_LAST_CHECK, state.lastCheckEpochMs)
        json.put(KEY_ETAG, state.etag)
        json.put(KEY_BODY, state.cachedBody)
        json.put(KEY_BODY_TAG, state.cachedBodyTag)
        return json.toString()
    }
}
