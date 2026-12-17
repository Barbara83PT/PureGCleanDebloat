package io.pureg.adb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.security.KeyPairGenerator
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

class AdbConnectionSyncTest {

    @Test
    fun `downloads lists and stats through the sync protocol`() {
        val server = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        val failure = AtomicReference<Throwable?>(null)

        val serverThread = thread {
            try {
                val socket = server.accept()
                socket.soTimeout = 5_000
                val input = DataInputStream(socket.getInputStream())
                val output = socket.getOutputStream()

                val cnxn = readRawPacket(input)
                assertEquals(AdbConnection.CMD_CNXN, cnxn.cmd)
                writeRawPacket(
                    output,
                    AdbConnection.CMD_CNXN,
                    CNXN_VERSION,
                    256 * 1024,
                    "device::\u0000".toByteArray(StandardCharsets.US_ASCII),
                )

                handleSyncStream(input, output, expectedId = "RECV", streamIndex = 0) { remoteId, localId ->
                    writeRawPacket(
                        output,
                        AdbConnection.CMD_WRTE,
                        remoteId,
                        localId,
                        buildSyncFrame("DATA", "hello ".toByteArray(StandardCharsets.UTF_8)),
                    )
                    writeRawPacket(
                        output,
                        AdbConnection.CMD_WRTE,
                        remoteId,
                        localId,
                        buildSyncFrame("DATA", "world".toByteArray(StandardCharsets.UTF_8)),
                    )
                    writeRawPacket(
                        output,
                        AdbConnection.CMD_WRTE,
                        remoteId,
                        localId,
                        buildSyncFrame("DONE", ByteArray(0)),
                    )
                }

                handleSyncStream(input, output, expectedId = "LIS2", streamIndex = 1) { remoteId, localId ->
                    writeRawPacket(
                        output,
                        AdbConnection.CMD_WRTE,
                        remoteId,
                        localId,
                        buildDnt2Frame("Movies", 0x41ED, 0L, 1_700_000_000L),
                    )
                    writeRawPacket(
                        output,
                        AdbConnection.CMD_WRTE,
                        remoteId,
                        localId,
                        buildDnt2Frame("file.txt", 0x81A4, 42L, 1_700_000_000L),
                    )
                    writeRawPacket(
                        output,
                        AdbConnection.CMD_WRTE,
                        remoteId,
                        localId,
                        buildSyncFrame("DONE", ByteArray(0)),
                    )
                }

                handleSyncStream(input, output, expectedId = "STA2", streamIndex = 2) { remoteId, localId ->
                    writeRawPacket(
                        output,
                        AdbConnection.CMD_WRTE,
                        remoteId,
                        localId,
                        buildSta2Frame(0x81A4, 1234L, 1_700_000_000L),
                    )
                }

                runCatching { socket.close() }
            } catch (t: Throwable) {
                failure.set(t)
            } finally {
                runCatching { server.close() }
            }
        }

        val keyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val certificate = AdbKeyVault.createSelfSignedCertificate(keyPair, "adb-test")
        val keys = AdbKeyVault.AdbKeys(keyPair.private, keyPair.public, certificate, "adb-test")
        val connection = AdbConnection.connect(
            keys = keys,
            host = "127.0.0.1",
            port = server.localPort,
            approvalWaitTimeoutMs = 2_000,
            hostPolicy = AdbHostPolicy.LocalOnly,
            trustPolicy = AdbServerTrustPolicy.TrustLocalOnly,
            validateShellAfterConnect = false,
        )

        try {
            val output = ByteArrayOutputStream()
            val received = connection.pullStream("/sdcard/Download/video.mp4", output)
            assertEquals("hello world", output.toString(StandardCharsets.UTF_8.name()))
            assertEquals(11L, received)

            val entries = connection.listDirectory("/sdcard")
            assertEquals(2, entries.size)
            assertTrue(entries[0].isDirectory)
            assertEquals("Movies", entries[0].name)
            assertEquals("/sdcard/Movies", entries[0].path)
            assertFalse(entries[1].isDirectory)
            assertEquals(42L, entries[1].sizeBytes)
            assertEquals("/sdcard/file.txt", entries[1].path)

            val stat = connection.statPath("/sdcard/Download/file.txt")
            assertFalse(stat.isDirectory)
            assertEquals(1234L, stat.sizeBytes)
            assertEquals(1_700_000_000L, stat.mtimeSeconds)
        } finally {
            connection.close()
        }

        serverThread.join(2_000)
        failure.get()?.let { throw AssertionError("Servidor ADB sync falhou", it) }
    }

    private fun handleSyncStream(
        input: DataInputStream,
        output: OutputStream,
        expectedId: String,
        streamIndex: Int,
        writeResponses: (remoteId: Int, localId: Int) -> Unit,
    ) {
        var open = readRawPacket(input)
        while (open.cmd != AdbConnection.CMD_OPEN) {
            open = readRawPacket(input)
        }
        assertEquals("sync:\u0000", String(open.data, StandardCharsets.UTF_8))
        val localId = open.arg0
        val remoteId = 100 + streamIndex
        writeRawPacket(output, AdbConnection.CMD_OKAY, remoteId, localId, null)

        val request = readRawPacket(input)
        assertEquals(AdbConnection.CMD_WRTE, request.cmd)
        assertEquals(expectedId, String(request.data, 0, 4, StandardCharsets.US_ASCII))
        writeRawPacket(output, AdbConnection.CMD_OKAY, remoteId, localId, null)

        writeResponses(remoteId, localId)
        writeRawPacket(output, AdbConnection.CMD_CLSE, remoteId, localId, null)
    }

    private data class RawPkt(
        val cmd: Int,
        val arg0: Int,
        val arg1: Int,
        val data: ByteArray,
    )

    private fun readRawPacket(input: DataInputStream): RawPkt {
        val header = ByteArray(24)
        input.readFully(header)
        val buffer = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val cmd = buffer.int
        val arg0 = buffer.int
        val arg1 = buffer.int
        val size = buffer.int
        buffer.int
        buffer.int
        val payload = ByteArray(size)
        if (size > 0) input.readFully(payload)
        return RawPkt(cmd, arg0, arg1, payload)
    }

    private fun writeRawPacket(
        output: OutputStream,
        cmd: Int,
        arg0: Int,
        arg1: Int,
        payload: ByteArray?,
    ) {
        val length = payload?.size ?: 0
        var checksum = 0
        if (payload != null) {
            for (byte in payload) checksum += byte.toInt() and 0xFF
        }
        val buffer = ByteBuffer.allocate(24 + length).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(cmd)
            .putInt(arg0)
            .putInt(arg1)
            .putInt(length)
            .putInt(checksum)
            .putInt(cmd xor -1)
        if (payload != null) buffer.put(payload)
        output.write(buffer.array())
        output.flush()
    }

    private fun buildSyncFrame(id: String, body: ByteArray): ByteArray {
        return ByteBuffer.allocate(8 + body.size).order(ByteOrder.LITTLE_ENDIAN)
            .put(id.toByteArray(StandardCharsets.US_ASCII))
            .putInt(body.size)
            .put(body)
            .array()
    }

    private fun buildDnt2Frame(name: String, mode: Int, size: Long, mtime: Long): ByteArray {
        val nameBytes = name.toByteArray(StandardCharsets.UTF_8)
        val body = ByteBuffer.allocate(20 + 4 + nameBytes.size).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(mode)
            .putLong(size)
            .putLong(mtime)
            .putInt(nameBytes.size)
            .put(nameBytes)
            .array()
        return buildSyncFrame("DNT2", body)
    }

    private fun buildSta2Frame(mode: Int, size: Long, mtime: Long): ByteArray {
        val body = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(mode)
            .putLong(size)
            .putLong(mtime)
            .array()
        return buildSyncFrame("STA2", body)
    }

    private companion object {
        private const val CNXN_VERSION = 0x01000001
    }
}
