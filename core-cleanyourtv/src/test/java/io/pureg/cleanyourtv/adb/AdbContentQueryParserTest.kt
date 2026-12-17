package io.pureg.cleanyourtv.adb

import io.pureg.cleanyourtv.watchnext.WatchNextOrigin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdbContentQueryParserTest {

    @Test
    fun `projeções de preview_program e channel nunca pedem watch_next_type`() {
        assertTrue(AdbContentQueryParser.WATCH_NEXT_PROJECTION.contains("watch_next_type"))
        assertFalse(AdbContentQueryParser.PREVIEW_PROGRAM_PROJECTION.contains("watch_next_type"))
        assertFalse(AdbContentQueryParser.PREVIEW_PROGRAM_PROJECTION.contains("last_engagement_time_utc_millis"))
        assertFalse(AdbContentQueryParser.PREVIEW_PROGRAM_MINIMAL_PROJECTION.contains("watch_next_type"))
        assertFalse(AdbContentQueryParser.CHANNEL_PROJECTION.contains("watch_next_type"))
        assertTrue(AdbContentQueryParser.PREVIEW_PROGRAM_PROJECTION.contains("channel_id"))
    }

    @Test
    fun `extractProviderError deteta SQLiteException em vez de silenciar zero linhas`() {
        val sqlErr = "Error while accessing provider: android.database.sqlite.SQLiteException: no such column: watch_next_type"
        assertNotNull(AdbContentQueryParser.extractProviderError(sqlErr))
        assertTrue(AdbContentQueryParser.parseRows(sqlErr).isEmpty())

        assertNull(AdbContentQueryParser.extractProviderError("No result found."))
        assertNull(AdbContentQueryParser.extractProviderError("Row: 0 _id=1, title=Teste"))
    }

    @Test
    fun `parseRows analisa campos com virgula no titulo sem partir valores`() {
        val sample = """
            Row: 0 _id=1, package_name=com.stremio.one, title=Spider-Man: Into the Spider-Verse, Part 1, poster_art_uri=https://example.com/poster.jpg, duration_millis=7200000, last_playback_position_millis=3600000, browsable=1
            Row: 1 _id=2, package_name=com.amazon.amazonvideo.livingroom, title=The Lord of the Rings: The Rings of Power, S1, poster_art_uri=NULL, browsable=1
        """.trimIndent()

        val rows = AdbContentQueryParser.parseRows(sample)
        assertEquals(2, rows.size)

        val first = rows[0]
        assertEquals("1", first["_id"])
        assertEquals("com.stremio.one", first["package_name"])
        assertEquals("Spider-Man: Into the Spider-Verse, Part 1", first["title"])
        assertEquals("https://example.com/poster.jpg", first["poster_art_uri"])
        assertEquals("7200000", first["duration_millis"])
        assertEquals("3600000", first["last_playback_position_millis"])
        assertEquals("1", first["browsable"])

        val second = rows[1]
        assertEquals("2", second["_id"])
        assertEquals("com.amazon.amazonvideo.livingroom", second["package_name"])
        assertEquals("The Lord of the Rings: The Rings of Power, S1", second["title"])
        assertEquals("", second["poster_art_uri"])
    }

    @Test
    fun `mapToProgramItem descobre canais dinamicamente sem whitelists e assinala canal prioritario`() {
        val channelRows = listOf(
            mapOf("_id" to "10", "package_name" to "com.future.newapp", "display_name" to "My Stuff", "type" to "TYPE_PREVIEW"),
            mapOf("_id" to "20", "package_name" to "com.future.newapp", "display_name" to "Originals", "type" to "TYPE_PREVIEW"),
        )
        val channelMap = AdbContentQueryParser.parseChannelMap(channelRows)

        val priorityItem = AdbContentQueryParser.mapToProgramItem(
            context = null,
            row = mapOf(
                "_id" to "101",
                "channel_id" to "10",
                "package_name" to "com.future.newapp",
                "title" to "Severance",
                "thumbnail_uri" to "https://example.com/thumb.jpg",
                "poster_art_uri" to "https://example.com/poster.jpg",
                "intent_uri" to "futureapp://detail/1",
                "browsable" to "1",
            ),
            origin = WatchNextOrigin.PREVIEW_CHANNEL,
            channelMap = channelMap,
        )
        assertNotNull(priorityItem)
        assertTrue(priorityItem!!.isFromContinueChannel)
        assertEquals("https://example.com/thumb.jpg", priorityItem.posterUri)

        val fallbackChannelItem = AdbContentQueryParser.mapToProgramItem(
            context = null,
            row = mapOf(
                "_id" to "201",
                "channel_id" to "20",
                "package_name" to "com.future.newapp",
                "title" to "Catalog Film",
                "poster_art_uri" to "",
                "browsable" to "1",
            ),
            origin = WatchNextOrigin.PREVIEW_CHANNEL,
            channelMap = channelMap,
        )
        assertNotNull(fallbackChannelItem)
        assertFalse(fallbackChannelItem!!.isFromContinueChannel)
        assertNull(fallbackChannelItem.posterUri)
    }

    @Test
    fun `mapToProgramItem mantem watch_next com last_engagement_time zero ou nulo`() {
        val row = mapOf(
            "_id" to "42",
            "package_name" to "com.amazon.amazonvideo.livingroom",
            "title" to "Dune: Part Two",
            "poster_art_uri" to "https://example.com/dune.jpg",
            "intent_uri" to "intent:#Intent;package=com.amazon.amazonvideo.livingroom;end",
            "duration_millis" to "10000000",
            "last_playback_position_millis" to "5000000",
            "last_engagement_time_utc_millis" to "0",
            "watch_next_type" to "0",
            "browsable" to "1",
        )

        val item = AdbContentQueryParser.mapToProgramItem(
            context = null,
            row = row,
            origin = WatchNextOrigin.WATCH_NEXT_PROVIDER,
        )

        assertNotNull(item)
        assertEquals("adb_WATCH_NEXT_PROVIDER_com.amazon.amazonvideo.livingroom_42", item?.id)
        assertEquals("com.amazon.amazonvideo.livingroom", item?.packageName)
        assertEquals("Dune: Part Two", item?.title)
        assertEquals(0L, item?.lastEngagementMillis)
        assertTrue(item?.isPriorityWatchNext == true)
        assertEquals(0.5f, item?.progressFraction ?: 0f, 0.01f)
    }

    @Test
    fun `mapToProgramItem descarta itens com browsable zero ou sem titulo`() {
        val notBrowsable = mapOf(
            "_id" to "1",
            "package_name" to "com.example.app",
            "title" to "Teste",
            "browsable" to "0",
        )
        assertNull(
            AdbContentQueryParser.mapToProgramItem(
                context = null,
                row = notBrowsable,
                origin = WatchNextOrigin.WATCH_NEXT_PROVIDER,
            ),
        )

        val emptyTitle = mapOf(
            "_id" to "2",
            "package_name" to "com.example.app",
            "title" to "",
            "browsable" to "1",
        )
        assertNull(
            AdbContentQueryParser.mapToProgramItem(
                context = null,
                row = emptyTitle,
                origin = WatchNextOrigin.WATCH_NEXT_PROVIDER,
            ),
        )
    }
}
