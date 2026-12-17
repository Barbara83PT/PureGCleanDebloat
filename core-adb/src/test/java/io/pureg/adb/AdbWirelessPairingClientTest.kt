package io.pureg.adb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator

class AdbWirelessPairingClientTest {

    @Test
    fun `parseServerDeviceGuid extrai GUID quando PeerInfo e ADB_DEVICE_GUID`() {
        val peerInfo = ByteArray(8192)
        peerInfo[0] = 1 // ADB_DEVICE_GUID
        val guid = "adb-123456-abcdef\u0000".toByteArray(Charsets.UTF_8)
        System.arraycopy(guid, 0, peerInfo, 1, guid.size)

        assertEquals("adb-123456-abcdef", AdbWirelessPairingClient.parseServerDeviceGuid(peerInfo))

        // Tipo diferente de 1 devolve null
        peerInfo[0] = 0
        assertNull(AdbWirelessPairingClient.parseServerDeviceGuid(peerInfo))
    }

    @Test
    fun `pair rejeita porta invalida, codigo vazio e host fora da politica`() {
        val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val dummyCert = AdbKeyVault::class.java // apenas para referência
        assertTrue(dummyCert.name.isNotEmpty())

        // Validar rejeições que ocorrem antes de aceder ao certificado
        val fakeKeys = AdbKeyVault.AdbKeys(
            privateKey = kp.private,
            publicKey = kp.public,
            certificate = object : java.security.cert.X509Certificate() {
                override fun getEncoded(): ByteArray = ByteArray(0)
                override fun checkValidity() = Unit
                override fun checkValidity(date: java.util.Date?) = Unit
                override fun getVersion(): Int = 3
                override fun getSerialNumber() = java.math.BigInteger.ONE
                override fun getIssuerDN() = java.security.Principal { "CN=Test" }
                override fun getSubjectDN() = java.security.Principal { "CN=Test" }
                override fun getNotBefore() = java.util.Date(0)
                override fun getNotAfter() = java.util.Date(Long.MAX_VALUE)
                override fun getTBSCertificate() = ByteArray(0)
                override fun getSignature() = ByteArray(0)
                override fun getSigAlgName() = "SHA256withRSA"
                override fun getSigAlgOID() = "1.2.840.113549.1.1.11"
                override fun getSigAlgParams(): ByteArray? = null
                override fun getIssuerUniqueID(): BooleanArray? = null
                override fun getSubjectUniqueID(): BooleanArray? = null
                override fun getKeyUsage(): BooleanArray? = null
                override fun getBasicConstraints() = -1
                override fun verify(key: java.security.PublicKey?) = Unit
                override fun verify(key: java.security.PublicKey?, sigProvider: String?) = Unit
                override fun toString() = "Dummy"
                override fun getPublicKey() = kp.public
                override fun hasUnsupportedCriticalExtension() = false
                override fun getCriticalExtensionOIDs() = mutableSetOf<String>()
                override fun getNonCriticalExtensionOIDs() = mutableSetOf<String>()
                override fun getExtensionValue(oid: String?): ByteArray? = null
            },
            label = "Test@mobile",
        )

        assertTrue(
            AdbWirelessPairingClient.pair(fakeKeys, "127.0.0.1", 0, "123456") is PairingResult.InvalidInput,
        )
        assertTrue(
            AdbWirelessPairingClient.pair(fakeKeys, "127.0.0.1", 37123, "   ") is PairingResult.InvalidInput,
        )
        assertTrue(
            AdbWirelessPairingClient.pair(
                keys = fakeKeys,
                host = "8.8.8.8",
                port = 37123,
                pairingCode = "123456",
                hostPolicy = AdbHostPolicy.PrivateLanOnly,
            ) is PairingResult.HostRejected,
        )
        assertTrue(
            AdbWirelessPairingClient.pair(
                keys = fakeKeys,
                host = "192.168.1.99",
                port = 37123,
                pairingCode = "123456",
                hostPolicy = AdbHostPolicy.LocalOnly,
            ) is PairingResult.HostRejected,
        )
    }
}
