package io.pureg.adb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.security.KeyPairGenerator
import java.security.cert.X509Certificate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

class AdbConnectionHandshakeTest {

    @Test
    fun `CNXN banner advertises standard features without delayed_ack`() {
        val banner = AdbConnection.CNXN_BANNER
        assertTrue(banner.startsWith("host::features="))
        assertTrue(banner.endsWith("\u0000"))
        for (feature in listOf("shell_v2", "cmd", "abb_exec", "stat_v2", "ls_v2", "sendrecv_v2")) {
            assertTrue("Missing $feature", feature in banner)
        }
        assertFalse("delayed_ack must not be enabled", "delayed_ack" in banner)
    }

    @Test
    fun `detects recoverable transport errors while excluding auth and pin errors`() {
        assertTrue(AdbConnection.isRecoverableTransportError(EOFException("eof")))
        assertTrue(AdbConnection.isRecoverableTransportError(SocketException("Connection reset")))
        assertTrue(AdbConnection.isRecoverableTransportError(SocketTimeoutException("timeout")))
        assertTrue(AdbConnection.isRecoverableTransportError(IOException("Broken pipe")))
        assertTrue(AdbConnection.isRecoverableTransportError(IOException("wrap", IOException("Socket closed"))))
        assertTrue(AdbConnection.isRecoverableTransportError(AdbTransportRetryableException("probe failed")))
        assertFalse(AdbConnection.isRecoverableTransportError(AdbAuthRequiredException("RSA denied")))
        assertFalse(AdbConnection.isRecoverableTransportError(CertificatePinMismatchException("AA", "BB")))
        assertFalse(AdbConnection.isRecoverableTransportError(IllegalArgumentException("bad arg")))
    }

    @Test
    fun `buildCandidateTargets orders manual port, mDNS, saved ports and 5555 fallback`() {
        val targets = AdbSessionManager.buildCandidateTargets(
            host = "192.168.1.50",
            preferredPorts = listOf(45001, 46763),
            liveMdnsPorts = listOf(46763, 39821),
            savedConnectPort = 39123,
            savedTlsPort = 41234,
            expectedServerCertSha256 = "AA:BB",
            includeDefault5555Fallback = true,
        )
        assertEquals(listOf(45001, 46763, 39821, 39123, 41234, 5555), targets.map { it.port })
        assertTrue(targets.all { it.host == "192.168.1.50" && it.expectedServerCertSha256 == "AA:BB" })

        val withoutFallback = AdbSessionManager.buildCandidateTargets(
            host = "192.168.1.50",
            preferredPorts = emptyList(),
            liveMdnsPorts = listOf(46763),
            savedConnectPort = 39123,
            includeDefault5555Fallback = false,
        )
        assertEquals(listOf(46763, 39123), withoutFallback.map { it.port })
    }

    @Test
    fun `connect retries transient transport EOF and validates post-CNXN shell echo ok`() {
        val server = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        val observedCnxnPayload = AtomicReference<String>("")
        val openedShellCmd = AtomicReference<String>("")
        val doneLatch = CountDownLatch(1)

        val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val dummyCert = object : X509Certificate() {
            override fun getEncoded() = ByteArray(0)
            override fun verify(key: java.security.PublicKey?) = Unit
            override fun verify(key: java.security.PublicKey?, sigProvider: String?) = Unit
            override fun toString() = "dummy"
            override fun getPublicKey() = kp.public
            override fun hasUnsupportedCriticalExtension() = false
            override fun getCriticalExtensionOIDs() = emptySet<String>()
            override fun getNonCriticalExtensionOIDs() = emptySet<String>()
            override fun getExtensionValue(oid: String?) = null
            override fun checkValidity() = Unit
            override fun checkValidity(date: java.util.Date?) = Unit
            override fun getVersion() = 3
            override fun getSerialNumber() = java.math.BigInteger.ONE
            override fun getIssuerDN() = javax.security.auth.x500.X500Principal("CN=test")
            override fun getSubjectDN() = javax.security.auth.x500.X500Principal("CN=test")
            override fun getNotBefore() = java.util.Date(0)
            override fun getNotAfter() = java.util.Date(Long.MAX_VALUE)
            override fun getTBSCertificate() = ByteArray(0)
            override fun getSignature() = ByteArray(0)
            override fun getSigAlgName() = "SHA256withRSA"
            override fun getSigAlgOID() = "1.2.840.113549.1.1.11"
            override fun getSigAlgParams() = null
            override fun getIssuerUniqueID() = null
            override fun getSubjectUniqueID() = null
            override fun getKeyUsage() = null
            override fun getBasicConstraints() = -1
        }
        val keys = AdbKeyVault.AdbKeys(kp.private, kp.public, dummyCert, "test")

        val serverThread = thread {
            try {
                // Attempt 1: simulate immediate broken EOF before auth
                val s1 = server.accept()
                s1.close()

                // Attempt 2: accept, read CNXN, reply CNXN, answer OPEN shell:echo ok with ok\n
                val s2 = server.accept()
                val inp = DataInputStream(s2.getInputStream())
                val out = s2.getOutputStream()
                val (_, _, _, cnxnData) = readRawPacket(inp)
                observedCnxnPayload.set(String(cnxnData, StandardCharsets.US_ASCII))
                writeRawPacket(out, AdbConnection.CMD_CNXN, 0x01000001, 256 * 1024, "device::\u0000".toByteArray())

                val (openCmd, localId, _, openPayload) = readRawPacket(inp)
                assertEquals(AdbConnection.CMD_OPEN, openCmd)
                openedShellCmd.set(String(openPayload, StandardCharsets.UTF_8))

                writeRawPacket(out, AdbConnection.CMD_OKAY, 77, localId, null)
                writeRawPacket(out, AdbConnection.CMD_WRTE, 77, localId, "ok\n".toByteArray(StandardCharsets.UTF_8))
                readRawPacket(inp) // OKAY ack
                writeRawPacket(out, AdbConnection.CMD_CLSE, 77, localId, null)
                doneLatch.countDown()
                Thread.sleep(200L)
                s2.close()
            } finally {
                runCatching { server.close() }
            }
        }

        val conn = AdbConnection.connect(
            keys = keys,
            host = "127.0.0.1",
            port = server.localPort,
            approvalWaitTimeoutMs = 2_000,
            hostPolicy = AdbHostPolicy.LocalOnly,
            trustPolicy = AdbServerTrustPolicy.TrustLocalOnly,
        )
        assertTrue(doneLatch.await(3, TimeUnit.SECONDS))
        assertEquals(AdbConnection.CNXN_BANNER, observedCnxnPayload.get())
        assertEquals("shell:echo ok\u0000", openedShellCmd.get())
        conn.close()
        serverThread.join(1_000L)
    }

    private data class RawPkt(val cmd: Int, val arg0: Int, val arg1: Int, val data: ByteArray)

    private fun readRawPacket(inp: DataInputStream): RawPkt {
        val header = ByteArray(24)
        inp.readFully(header)
        val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val cmd = bb.getInt()
        val arg0 = bb.getInt()
        val arg1 = bb.getInt()
        val size = bb.getInt()
        bb.getInt()
        bb.getInt()
        val payload = ByteArray(size)
        if (size > 0) inp.readFully(payload)
        return RawPkt(cmd, arg0, arg1, payload)
    }

    private fun writeRawPacket(out: java.io.OutputStream, cmd: Int, arg0: Int, arg1: Int, payload: ByteArray?) {
        val len = payload?.size ?: 0
        var sum = 0
        if (payload != null) for (b in payload) sum += b.toInt() and 0xFF
        val bb = ByteBuffer.allocate(24 + len).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(cmd)
            .putInt(arg0)
            .putInt(arg1)
            .putInt(len)
            .putInt(sum)
            .putInt(cmd xor -1)
        if (payload != null) bb.put(payload)
        out.write(bb.array())
        out.flush()
    }
}
