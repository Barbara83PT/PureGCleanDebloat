package io.pureg.adb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.security.Principal
import java.security.PublicKey
import java.security.cert.X509Certificate
import java.util.Date

class AdbServerTrustPolicyTest {

    private class FakeCert(private val raw: ByteArray) : X509Certificate() {
        override fun getEncoded(): ByteArray = raw
        override fun checkValidity() = Unit
        override fun checkValidity(date: Date?) = Unit
        override fun getVersion(): Int = 3
        override fun getSerialNumber(): BigInteger = BigInteger.ONE
        override fun getIssuerDN(): Principal = Principal { "CN=Test" }
        override fun getSubjectDN(): Principal = Principal { "CN=Test" }
        override fun getNotBefore(): Date = Date(0)
        override fun getNotAfter(): Date = Date(Long.MAX_VALUE)
        override fun getTBSCertificate(): ByteArray = raw
        override fun getSignature(): ByteArray = ByteArray(0)
        override fun getSigAlgName(): String = "SHA256withRSA"
        override fun getSigAlgOID(): String = "1.2.840.113549.1.1.11"
        override fun getSigAlgParams(): ByteArray? = null
        override fun getIssuerUniqueID(): BooleanArray? = null
        override fun getSubjectUniqueID(): BooleanArray? = null
        override fun getKeyUsage(): BooleanArray? = null
        override fun getBasicConstraints(): Int = -1
        override fun verify(key: PublicKey?) = Unit
        override fun verify(key: PublicKey?, sigProvider: String?) = Unit
        override fun toString(): String = "FakeCert"
        override fun getPublicKey(): PublicKey = throw UnsupportedOperationException()
        override fun hasUnsupportedCriticalExtension(): Boolean = false
        override fun getCriticalExtensionOIDs(): MutableSet<String> = mutableSetOf()
        override fun getNonCriticalExtensionOIDs(): MutableSet<String> = mutableSetOf()
        override fun getExtensionValue(oid: String?): ByteArray? = null
    }

    @Test
    fun `normalizeSha256 valida e normaliza formatos`() {
        val raw = "aabbccddeeff00112233445566778899aabbccddeeff00112233445566778899"
        val normalized = AdbServerTrustPolicy.normalizeSha256(raw)
        assertEquals(
            "AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99:AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99",
            normalized,
        )
        assertNull(AdbServerTrustPolicy.normalizeSha256("curto"))
        assertNull(AdbServerTrustPolicy.normalizeSha256("zz".repeat(32)))
    }

    @Test
    fun `TofuCertificatePinning regista no primeiro contacto e valida nas ligacoes seguintes`() {
        val certA = FakeCert("tv-cert-a".toByteArray())
        val certB = FakeCert("tv-cert-b".toByteArray())
        val expectedA = AdbServerTrustPolicy.computeCertificateSha256(certA)

        var observed: String? = null
        val firstUse = AdbServerTrustPolicy.TofuCertificatePinning(
            expectedSha256 = null,
            onCertificateObserved = { observed = it },
        )
        firstUse.createTrustManager().checkServerTrusted(arrayOf(certA), "RSA")
        assertEquals(expectedA, observed)

        // Pin válido aceita
        val pinned = AdbServerTrustPolicy.TofuCertificatePinning(expectedSha256 = expectedA)
        pinned.createTrustManager().checkServerTrusted(arrayOf(certA), "RSA")

        // Pin divergente lança CertificatePinMismatchException
        val mismatchResult = runCatching {
            pinned.createTrustManager().checkServerTrusted(arrayOf(certB), "RSA")
        }
        assertTrue(mismatchResult.exceptionOrNull() is CertificatePinMismatchException)
    }
}
