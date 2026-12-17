package io.pureg.cleanyourtv.watchnext

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class WatchNextOrigin {
    WATCH_NEXT_PROVIDER,
    PREVIEW_CHANNEL,
}

data class WatchNextProgramItem(
    val id: String,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val episodeTitle: String?,
    val seasonNumber: String?,
    val episodeNumber: String?,
    val posterUri: String?,
    val intentUri: String?,
    val progressFraction: Float?,
    val lastEngagementMillis: Long,
    val origin: WatchNextOrigin,
    val isPriorityWatchNext: Boolean = false,
    val isFromContinueChannel: Boolean = false,
)

object WatchNextMapper {

    private const val WATCH_NEXT_TYPE_CONTINUE = 0
    private const val WATCH_NEXT_TYPE_WATCHLIST = 3
    private val ALLOWED_ARTWORK_SCHEMES = setOf("https", "http", "content", "android.resource")

    private val CONTINUE_CHANNEL_NAMES = setOf(
        "continue watching",
        "continuar a ver",
        "continuar assistindo",
        "continue assistindo",
        "seguir viendo",
        "seguir mirando",
        "continuar viendo",
        "assistir a seguir",
        "reprendre la lecture",
        "weitersehen",
        "continua a guardare",
        "verder kijken",
        "fortsätt titta",
        "продолжить просмотр",
        "watch next",
        "up next",
        "in progress",
        "em curso",
        "em andamento",
        "my stuff",
        "os meus programas",
        "meus programas",
        "os meus conteúdos",
    )

    private val CONTINUE_CHANNEL_SUBSTRINGS = listOf(
        "continue watching",
        "continuar",
        "watch next",
        "my stuff",
        "os meus programas",
        "meus programas",
        "seguir viendo",
        "up next",
        "reprendre la lecture",
        "weitersehen",
        "continua a guardare",
        "verder kijken",
    )

    fun isContinueWatchingChannelName(displayName: String?): Boolean {
        val normalized = displayName?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (normalized.isEmpty()) return false
        if (normalized in CONTINUE_CHANNEL_NAMES) return true
        return CONTINUE_CHANNEL_SUBSTRINGS.any { token -> normalized.contains(token) }
    }

    fun isWatchlistWithoutProgress(watchNextType: Int?, positionMillis: Long): Boolean {
        return watchNextType == WATCH_NEXT_TYPE_WATCHLIST && positionMillis < 1_000L
    }

    fun chooseArtworkUri(posterArtUri: String?, thumbnailUri: String?): String? {
        return sanitizeArtworkUri(thumbnailUri) ?: sanitizeArtworkUri(posterArtUri)
    }

    fun sanitizeArtworkUri(rawUri: String?): String? {
        val trimmed = rawUri?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val colonIdx = trimmed.indexOf(':')
        if (colonIdx <= 0) return null
        val scheme = trimmed.substring(0, colonIdx).lowercase(Locale.ROOT)
        return if (scheme in ALLOWED_ARTWORK_SCHEMES) trimmed else null
    }

    fun computeProgressFraction(positionMillis: Long, durationMillis: Long): Float? {
        if (durationMillis <= 0L || positionMillis <= 0L) return null
        return (positionMillis.toFloat() / durationMillis.toFloat()).coerceIn(0.02f, 0.99f)
    }

    fun isPriorityWatchNextEntry(watchNextType: Int?, positionMillis: Long): Boolean {
        return positionMillis > 0L || watchNextType == WATCH_NEXT_TYPE_CONTINUE
    }

    fun serializeItemsToJson(items: List<WatchNextProgramItem>): String {
        val array = JSONArray()
        for (item in items) {
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("packageName", item.packageName)
                    put("appLabel", item.appLabel)
                    put("title", item.title)
                    put("episodeTitle", item.episodeTitle ?: JSONObject.NULL)
                    put("seasonNumber", item.seasonNumber ?: JSONObject.NULL)
                    put("episodeNumber", item.episodeNumber ?: JSONObject.NULL)
                    put("posterUri", item.posterUri ?: JSONObject.NULL)
                    put("intentUri", item.intentUri ?: JSONObject.NULL)
                    put("progressFraction", item.progressFraction?.toDouble() ?: JSONObject.NULL)
                    put("lastEngagementMillis", item.lastEngagementMillis)
                    put("origin", item.origin.name)
                    put("isPriorityWatchNext", item.isPriorityWatchNext)
                    put("isFromContinueChannel", item.isFromContinueChannel)
                },
            )
        }
        return array.toString()
    }
}
