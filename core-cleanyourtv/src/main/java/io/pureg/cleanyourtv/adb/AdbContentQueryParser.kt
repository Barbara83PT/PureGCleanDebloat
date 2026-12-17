package io.pureg.cleanyourtv.adb

import android.content.Context
import io.pureg.cleanyourtv.watchnext.WatchNextMapper
import io.pureg.cleanyourtv.watchnext.WatchNextOrigin
import io.pureg.cleanyourtv.watchnext.WatchNextProgramItem

data class AdbTvChannelInfo(
    val channelId: String,
    val packageName: String,
    val displayName: String,
    val isPreviewType: Boolean,
    val isContinueChannel: Boolean,
)

/**
 * Parser robusto e leve (<= 2 GB RAM) para linhas devolvidas pelo comando
 * `content query` do Android Shell / ADB.
 *
 * Mantém projeções estritamente separadas por tabela (`watch_next_program`,
 * `preview_program` e `channel`) para evitar erros `SQLiteException` de colunas
 * inexistentes como `watch_next_type` em `preview_program`.
 *
 * Utiliza regex com positive lookahead `(?=, [a-z0-9_]+=)` para suportar títulos
 * e campos com vírgulas sem truncar valores.
 */
object AdbContentQueryParser {

    /** Colunas válidas exclusivamente para `content://android.media.tv/watch_next_program`. */
    const val WATCH_NEXT_PROJECTION =
        "_id:package_name:title:episode_title:season_display_number:episode_display_number:poster_art_uri:thumbnail_uri:intent_uri:last_playback_position_millis:duration_millis:type:watch_next_type:last_engagement_time_utc_millis:browsable"

    /** Projeção reduzida de segurança para `watch_next_program` em firmwares antigos. */
    const val WATCH_NEXT_MINIMAL_PROJECTION =
        "_id:package_name:title:poster_art_uri:thumbnail_uri:intent_uri:last_playback_position_millis:duration_millis:browsable"

    /** Colunas válidas exclusivamente para `content://android.media.tv/preview_program` (sem `watch_next_type` nem `last_engagement_time_utc_millis`). */
    const val PREVIEW_PROGRAM_PROJECTION =
        "_id:channel_id:package_name:title:episode_title:season_display_number:episode_display_number:poster_art_uri:thumbnail_uri:intent_uri:last_playback_position_millis:duration_millis:type:browsable"

    /** Projeção reduzida de segurança para `preview_program` em firmwares antigos. */
    const val PREVIEW_PROGRAM_MINIMAL_PROJECTION =
        "_id:channel_id:package_name:title:poster_art_uri:thumbnail_uri:intent_uri:last_playback_position_millis:duration_millis:browsable"

    /** Colunas válidas para `content://android.media.tv/channel`. */
    const val CHANNEL_PROJECTION =
        "_id:display_name:package_name:type:browsable"

    private const val TYPE_PREVIEW = "TYPE_PREVIEW"

    private val KV_SPLIT_REGEX = Regex(", (?=[a-z0-9_]+=)")
    private val ROW_PREFIX_REGEX = Regex("^Row:\\s*\\d+\\s*")

    fun extractProviderError(rawOutput: String): String? {
        val trimmed = rawOutput.trim()
        if (trimmed.isEmpty() ||
            trimmed.startsWith("Row:") ||
            trimmed.startsWith("No result", ignoreCase = true)
        ) {
            return null
        }
        val isError = trimmed.contains("Error", ignoreCase = true) ||
            trimmed.contains("Exception", ignoreCase = true) ||
            trimmed.contains("Security", ignoreCase = true) ||
            trimmed.contains("Unknown", ignoreCase = true)
        return if (isError) trimmed.lineSequence().firstOrNull()?.take(160) else null
    }

    fun parseRows(rawOutput: String): List<Map<String, String>> {
        if (rawOutput.isBlank() ||
            rawOutput.startsWith("No result", ignoreCase = true) ||
            extractProviderError(rawOutput) != null
        ) {
            return emptyList()
        }
        val rows = ArrayList<Map<String, String>>()
        val lines = rawOutput.lines()
        var currentRowText = StringBuilder()

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            if (trimmed.startsWith("Row: ") || trimmed.startsWith("Row:\t")) {
                if (currentRowText.isNotEmpty()) {
                    parseSingleRow(currentRowText.toString())?.let { rows.add(it) }
                    currentRowText = StringBuilder()
                }
                val afterPrefix = trimmed.replaceFirst(ROW_PREFIX_REGEX, "")
                currentRowText.append(afterPrefix)
            } else if (currentRowText.isNotEmpty()) {
                currentRowText.append(" ").append(trimmed)
            }
        }
        if (currentRowText.isNotEmpty()) {
            parseSingleRow(currentRowText.toString())?.let { rows.add(it) }
        }
        return rows
    }

    fun parseSingleRow(rowContent: String): Map<String, String>? {
        if (rowContent.isBlank()) return null
        val pairs = rowContent.split(KV_SPLIT_REGEX)
        val map = HashMap<String, String>(pairs.size)
        for (pair in pairs) {
            val eqIdx = pair.indexOf('=')
            if (eqIdx > 0) {
                val key = pair.substring(0, eqIdx).trim()
                val rawValue = pair.substring(eqIdx + 1).trim()
                val value = if (rawValue.equals("NULL", ignoreCase = true)) "" else rawValue
                map[key] = value
            }
        }
        return map.takeIf { it.isNotEmpty() }
    }

    fun parseChannelMap(
        channelRows: List<Map<String, String>>,
        selfPackage: String? = null,
    ): Map<String, AdbTvChannelInfo> {
        if (channelRows.isEmpty()) return emptyMap()
        val result = HashMap<String, AdbTvChannelInfo>(channelRows.size)
        for (row in channelRows) {
            val id = row["_id"]?.trim()?.takeIf { it.isNotEmpty() } ?: continue
            val pkg = row["package_name"]?.trim().orEmpty()
            if (!selfPackage.isNullOrBlank() && pkg == selfPackage) continue
            val displayName = row["display_name"]?.trim().orEmpty()
            val type = row["type"]?.trim().orEmpty()
            val isPreview = type.isEmpty() || type == TYPE_PREVIEW
            result[id] = AdbTvChannelInfo(
                channelId = id,
                packageName = pkg,
                displayName = displayName,
                isPreviewType = isPreview,
                isContinueChannel = isPreview && WatchNextMapper.isContinueWatchingChannelName(displayName),
            )
        }
        return result
    }

    fun mapToProgramItem(
        context: Context?,
        row: Map<String, String>,
        origin: WatchNextOrigin,
        channelMap: Map<String, AdbTvChannelInfo> = emptyMap(),
    ): WatchNextProgramItem? {
        val browsable = row["browsable"]?.toIntOrNull() ?: 1
        if (browsable == 0) return null

        val title = row["title"]?.trim().orEmpty()
        if (title.isEmpty()) return null

        val durationMillis = row["duration_millis"]?.toLongOrNull() ?: 0L
        val positionMillis = row["last_playback_position_millis"]?.toLongOrNull() ?: 0L

        val watchNextType = if (origin == WatchNextOrigin.WATCH_NEXT_PROVIDER) {
            row["watch_next_type"]?.toIntOrNull()
        } else {
            null
        }
        if (origin == WatchNextOrigin.WATCH_NEXT_PROVIDER &&
            WatchNextMapper.isWatchlistWithoutProgress(watchNextType, positionMillis)
        ) {
            return null
        }

        val channelInfo = row["channel_id"]?.trim()?.let { channelMap[it] }
        val packageName = row["package_name"]?.trim().orEmpty()
            .ifEmpty { channelInfo?.packageName.orEmpty() }
        if (packageName.isEmpty()) return null

        val rowId = row["_id"] ?: System.nanoTime().toString()
        val engagementMillis = row["last_engagement_time_utc_millis"]?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L

        val artworkUri = WatchNextMapper.chooseArtworkUri(
            posterArtUri = row["poster_art_uri"],
            thumbnailUri = row["thumbnail_uri"],
        )

        val appLabel = resolveAppLabel(context, packageName)

        return WatchNextProgramItem(
            id = "adb_${origin.name}_${packageName}_$rowId",
            packageName = packageName,
            appLabel = appLabel,
            title = title,
            episodeTitle = row["episode_title"]?.trim()?.takeIf { it.isNotEmpty() },
            seasonNumber = row["season_display_number"]?.trim()?.takeIf { it.isNotEmpty() },
            episodeNumber = row["episode_display_number"]?.trim()?.takeIf { it.isNotEmpty() },
            posterUri = artworkUri,
            intentUri = row["intent_uri"]?.trim()?.takeIf { it.isNotEmpty() },
            progressFraction = WatchNextMapper.computeProgressFraction(
                positionMillis = positionMillis,
                durationMillis = durationMillis,
            ),
            lastEngagementMillis = engagementMillis,
            origin = origin,
            isPriorityWatchNext = origin == WatchNextOrigin.WATCH_NEXT_PROVIDER &&
                WatchNextMapper.isPriorityWatchNextEntry(watchNextType, positionMillis),
            isFromContinueChannel = origin == WatchNextOrigin.PREVIEW_CHANNEL &&
                (channelInfo?.isContinueChannel == true),
        )
    }

    private fun resolveAppLabel(context: Context?, packageName: String): String {
        if (packageName.isBlank()) return ""
        if (context == null) return packageName
        return runCatching {
            val pm = context.packageManager
            val appInfo = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo).toString().trim()
        }.getOrNull().orEmpty().ifEmpty { packageName }
    }
}
