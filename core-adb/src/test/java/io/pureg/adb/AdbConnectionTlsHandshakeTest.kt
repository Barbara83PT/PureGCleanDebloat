package io.pureg.adb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.DataInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import kotlin.concurrent.thread

class AdbConnectionTlsHandshakeTest {

    @Test
    fun `STLS upgrades to TLS 1_3, resends CNXN over TLS and validates echo ok`() {
        val server = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        val keyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val certificate = AdbKeyVault.createSelfSignedCertificate(keyPair, "adb-test")
        val keys = AdbKeyVault.AdbKeys(keyPair.private, keyPair.public, certificate, "adb-test")
        val serverContext = buildServerSslContext(keyPair, certificate)

        val plainCnxn = AtomicReference<String>("")
        val tlsCnxn = AtomicReference<String>("")
        val tlsShellOpen = AtomicReference<String>("")
        val tlsHandshakeDone = CountDownLatch(1)
        val exchangeDone = CountDownLatch(1)
        val serverFailure = AtomicReference<Throwable?>(null)

        val serverThread = thread {
            try {
                val plain = server.accept()
                val plainInput = DataInputStream(plain.getInputStream())
                val plainOutput = plain.getOutputStream()

                val (firstCmd, _, _, firstPayload) = readRawPacket(plainInput)
                assertEquals(AdbConnection.CMD_CNXN, firstCmd)
                plainCnxn.set(String(firstPayload, StandardCharsets.US_ASCII))

                writeRawPacket(plainOutput, AdbConnection.CMD_STLS, STLS_VERSION, 0, null)

                val (stlsCmd, _, _, _) = readRawPacket(plainInput)
                assertEquals(AdbConnection.CMD_STLS, stlsCmd)

                val tls = serverContext.socketFactory
                    .createSocket(plain, "127.0.0.1", plain.port, true) as SSLSocket
                tls.useClientMode = false
                if ("TLSv1.3" in tls.supportedProtocols) {
                    tls.enabledProtocols = arrayOf("TLSv1.3")
                }
                tls.startHandshake()
                tlsHandshakeDone.countDown()

                val tlsInput = DataInputStream(tls.getInputStream())
                val tlsOutput = tls.getOutputStream()

                val (tlsCmd, _, _, tlsPayload) = readRawPacket(tlsInput)
                assertEquals(AdbConnection.CMD_CNXN, tlsCmd)
                tlsCnxn.set(String(tlsPayload, StandardCharsets.US_ASCII))
                assertFalse("delayed_ack must not be advertised", "delayed_ack" in tlsCnxn.get())

                writeRawPacket(tlsOutput, AdbConnection.CMD_CNXN, CNXN_VERSION, 256 * 1024, "device::\u0000".toByteArray())

                val (openCmd, localId, _, openPayload) = readRawPacket(tlsInput)
                assertEquals(AdbConnection.CMD_OPEN, openCmd)
                tlsShellOpen.set(String(openPayload, StandardCharsets.UTF_8))

                writeRawPacket(tlsOutput, AdbConnection.CMD_OKAY, 77, localId, null)
                writeRawPacket(tlsOutput, AdbConnection.CMD_WRTE, 77, localId, "ok\n".toByteArray(StandardCharsets.UTF_8))
                readRawPacket(tlsInput)
                writeRawPacket(tlsOutput, AdbConnection.CMD_CLSE, 77, localId, null)

                exchangeDone.countDown()
                Thread.sleep(200L)
                runCatching { tls.close() }
            } catch (t: Throwable) {
                serverFailure.set(t)
                exchangeDone.countDown()
            } finally {
                runCatching { server.close() }
            }
        }

        val connection = AdbConnection.connect(
            keys = keys,
            host = "127.0.0.1",
            port = server.localPort,
            approvalWaitTimeoutMs = 2_000,
            hostPolicy = AdbHostPolicy.LocalOnly,
            trustPolicy = AdbServerTrustPolicy.TrustLocalOnly,
        )

        assertTrue("TLS handshake not observed", tlsHandshakeDone.await(3, TimeUnit.SECONDS))
        assertTrue("ADB exchange not completed", exchangeDone.await(3, TimeUnit.SECONDS))
        assertTrue(connection.usesTls)
        assertNotNull(connection.serverCertSha256)
        assertEquals(AdbConnection.CNXN_BANNER, plainCnxn.get())
        assertEquals(AdbConnection.CNXN_BANNER, tlsCnxn.get())
        assertEquals("shell:echo ok\u0000", tlsShellOpen.get())
        serverFailure.get()?.let { throw AssertionError("Servidor TLS falhou", it) }

        connection.close()
        serverThread.join(1_000L)
    }

    private fun buildServerSslContext(
        keyPair: java.security.KeyPair,
        certificate: java.security.cert.X509Certificate,
    ): SSLContext {
        val password = "test-only".toCharArray()
        val keyStore = KeyStore.getInstance("PKCS12").apply {
            load(null, null)
            setKeyEntry("adb-test", keyPair.private, password, arrayOf(certificate))
        }
        val keyManagerFactory = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        keyManagerFactory.init(keyStore, password)
        return SSLContext.getInstance("TLSv1.3").apply {
            init(keyManagerFactory.keyManagers, null, null)
        }
    }

    private data class RawPkt(val cmd: Int, val arg0: Int, val arg1: Int, val data: ByteArray)

    private fun readRawPacket(input: DataInputStream): RawPkt {
        val header = ByteArray(24)
        input.readFully(header)
        val buffer = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val cmd = buffer.getInt()
        val arg0 = buffer.getInt()
        val arg1 = buffer.getInt()
        val size = buffer.getInt()
        buffer.getInt()
        buffer.getInt()
        val payload = ByteArray(size)
        if (size > 0) input.readFully(payload)
        return RawPkt(cmd, arg0, arg1, payload)
    }

    private fun writeRawPacket(output: java.io.OutputStream, cmd: Int, arg0: Int, arg1: Int, payload: ByteArray?) {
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

    private companion object {
        private const val CNXN_VERSION = 0x01000001
        private const val STLS_VERSION = 0x01000000
    }
}
