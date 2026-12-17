package io.pureg.adb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

class AdbSyncProtocolTest {

    @Test
    fun `builds valid SEND, DATA and DONE little-endian frames`() {
        val send = AdbSyncProtocol.buildSendFrame("/sdcard/Download/video.mp4", 420)
        assertEquals("SEND", String(send, 0, 4, StandardCharsets.US_ASCII))
        val sendLen = ByteBuffer.wrap(send, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
        assertEquals("/sdcard/Download/video.mp4,420", String(send, 8, sendLen, StandardCharsets.UTF_8))

        val payload = byteArrayOf(1, 2, 3, 4, 5)
        val data = AdbSyncProtocol.buildDataFrame(payload, 5)
        assertEquals("DATA", String(data, 0, 4, StandardCharsets.US_ASCII))
        assertEquals(5, ByteBuffer.wrap(data, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int)

        val done = AdbSyncProtocol.buildDoneFrame(1_700_000_000L)
        assertEquals("DONE", String(done, 0, 4, StandardCharsets.US_ASCII))
        assertEquals(1_700_000_000, ByteBuffer.wrap(done, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int)
    }

    @Test
    fun `parses OKAY and FAIL sync responses`() {
        val okBytes = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            .put("OKAY".toByteArray(StandardCharsets.US_ASCII))
            .putInt(0)
            .array()
        assertTrue(AdbSyncProtocol.parseSyncResponse(okBytes).isSuccess)

        val errText = "permission denied".toByteArray(StandardCharsets.UTF_8)
        val failBytes = ByteBuffer.allocate(8 + errText.size).order(ByteOrder.LITTLE_ENDIAN)
            .put("FAIL".toByteArray(StandardCharsets.US_ASCII))
            .putInt(errText.size)
            .put(errText)
            .array()
        val failResult = AdbSyncProtocol.parseSyncResponse(failBytes)
        assertTrue(failResult.isFailure)
        assertTrue(failResult.exceptionOrNull()?.message?.contains("permission denied") == true)
    }

    @Test
    fun `sanitizes filenames and restricts remote directories against path traversal`() {
        assertEquals("my_video.mp4", AdbSyncProtocol.sanitizeRemoteFileName("../../my video.mp4"))
        assertEquals(
            "/sdcard/Download/movie_1.mkv",
            AdbSyncProtocol.buildSafeRemotePath(AdbSyncProtocol.REMOTE_DIR_DOWNLOAD, "movie;1.mkv"),
        )
        val disallowed = runCatching {
            AdbSyncProtocol.buildSafeRemotePath("/system/app", "evil.apk")
        }
        assertTrue(disallowed.isFailure)
    }

    @Test
    fun `builds STAT STA2 LIST LIS2 and RECV path frames`() {
        val sta2 = AdbSyncProtocol.buildStatFrame("/sdcard/Download", useSta2 = true)
        assertEquals("STA2", String(sta2, 0, 4, StandardCharsets.US_ASCII))
        assertEquals("/sdcard/Download", String(sta2, 8, sta2.size - 8, StandardCharsets.UTF_8))

        val stat = AdbSyncProtocol.buildStatFrame("/sdcard/Download", useSta2 = false)
        assertEquals("STAT", String(stat, 0, 4, StandardCharsets.US_ASCII))

        val lis2 = AdbSyncProtocol.buildListFrame("/sdcard", useLis2 = true)
        assertEquals("LIS2", String(lis2, 0, 4, StandardCharsets.US_ASCII))

        val list = AdbSyncProtocol.buildListFrame("/sdcard", useLis2 = false)
        assertEquals("LIST", String(list, 0, 4, StandardCharsets.US_ASCII))

        val recv = AdbSyncProtocol.buildRecvFrame("/sdcard/Download/video.mp4")
        assertEquals("RECV", String(recv, 0, 4, StandardCharsets.US_ASCII))
        assertEquals(
            "/sdcard/Download/video.mp4",
            String(recv, 8, recv.size - 8, StandardCharsets.UTF_8),
        )
    }

    @Test
    fun `parses STA2 and STAT payloads`() {
        val sta2 = AdbSyncProtocol.parseStatPayload(
            remotePath = "/sdcard/Download/file.mp4",
            payload = buildStatPayload(0x81A4, 123_456_789L, 1_700_000_000L, useSta2 = true),
            useSta2 = true,
        )!!
        assertFalse(sta2.isDirectory)
        assertFalse(sta2.isSymlink)
        assertEquals(123_456_789L, sta2.sizeBytes)
        assertEquals(1_700_000_000L, sta2.mtimeSeconds)
        assertEquals(0x81A4, sta2.mode)

        val stat = AdbSyncProtocol.parseStatPayload(
            remotePath = "/sdcard/Download",
            payload = buildStatPayload(0x41ED, 0L, 1L, useSta2 = false),
            useSta2 = false,
        )!!
        assertTrue(stat.isDirectory)

        assertNull(
            AdbSyncProtocol.parseStatPayload("x", ByteArray(4), useSta2 = true),
        )
    }

    @Test
    fun `parses DNT2 and DENT directory entries`() {
        val directory = AdbSyncProtocol.parseDentPayload(
            parentPath = "/sdcard",
            payload = buildDentPayload(0x41ED, 0L, 1_700_000_000L, "Movies", useLis2 = true),
            useLis2 = true,
        )!!
        assertEquals("Movies", directory.name)
        assertEquals("/sdcard/Movies", directory.path)
        assertTrue(directory.isDirectory)

        val file = AdbSyncProtocol.parseDentPayload(
            parentPath = "/sdcard/Download",
            payload = buildDentPayload(0x81A4, 42L, 1_700_000_000L, "file.txt", useLis2 = false),
            useLis2 = false,
        )!!
        assertEquals("/sdcard/Download/file.txt", file.path)
        assertFalse(file.isDirectory)
        assertEquals(42L, file.sizeBytes)

        assertNull(
            AdbSyncProtocol.parseDentPayload("/sdcard", ByteArray(3), useLis2 = true),
        )
    }

    @Test
    fun `parses FAIL messages and mode helpers`() {
        val text = "permission denied".toByteArray(StandardCharsets.UTF_8)
        val fail = ByteBuffer.allocate(8 + text.size)
            .order(ByteOrder.LITTLE_ENDIAN)
            .put("FAIL".toByteArray(StandardCharsets.US_ASCII))
            .putInt(text.size)
            .put(text)
            .array()
        assertEquals("permission denied", AdbSyncProtocol.parseFailMessage(fail))
        assertTrue(AdbSyncProtocol.modeIsDirectory(0x41ED))
        assertFalse(AdbSyncProtocol.modeIsDirectory(0x81A4))
        assertTrue(AdbSyncProtocol.modeIsSymlink(0xA1FF))
    }

    @Test
    fun `accepts user paths and rejects system paths for sync operations`() {
        assertEquals(
            "/sdcard/New Folder/file.mp4",
            AdbSyncProtocol.buildSafeRemotePath("/sdcard/New Folder", "file.mp4"),
        )
        assertTrue(
            runCatching {
                AdbSyncProtocol.buildSafeRemotePath("/system/app", "evil.apk")
            }.isFailure,
        )
        assertTrue(runCatching { AdbSyncProtocol.buildStatFrame("/system/app") }.isFailure)
        assertTrue(runCatching { AdbSyncProtocol.buildListFrame("/sdcard/../system") }.isFailure)
        assertTrue(runCatching { AdbSyncProtocol.buildRecvFrame("/data/local/tmp") }.isFailure)
        assertTrue(
            runCatching {
                AdbSyncProtocol.buildRecvFrame("/data/local/tmp/../system")
            }.isFailure,
        )
    }

    private fun buildStatPayload(
        mode: Int,
        size: Long,
        mtime: Long,
        useSta2: Boolean,
    ): ByteArray {
        val buffer = ByteBuffer.allocate(if (useSta2) 20 else 12).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(mode)
        if (useSta2) {
            buffer.putLong(size)
            buffer.putLong(mtime)
        } else {
            buffer.putInt(size.toInt())
            buffer.putInt(mtime.toInt())
        }
        return buffer.array()
    }

    private fun buildDentPayload(
        mode: Int,
        size: Long,
        mtime: Long,
        name: String,
        useLis2: Boolean,
    ): ByteArray {
        val nameBytes = name.toByteArray(StandardCharsets.UTF_8)
        val buffer = ByteBuffer.allocate((if (useLis2) 20 else 12) + 4 + nameBytes.size)
            .order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(mode)
        if (useLis2) {
            buffer.putLong(size)
            buffer.putLong(mtime)
        } else {
            buffer.putInt(size.toInt())
            buffer.putInt(mtime.toInt())
        }
        buffer.putInt(nameBytes.size)
        buffer.put(nameBytes)
        return buffer.array()
    }
}
