package io.pureg.adb

import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.util.Locale
import javax.net.ssl.SSLException
import javax.net.ssl.X509TrustManager

/**
 * Exceção lançada quando o certificado TLS apresentado por uma TV na LAN não corresponde
 * à impressão digital SHA-256 previamente registada (TOFU).
 */
class CertificatePinMismatchException(
    val expectedSha256: String,
    val actualSha256: String,
) : SSLException(
    "Certificado TLS da TV alterado (esperado: $expectedSha256, recebido: $actualSha256).",
)

/**
 * Política de confiança para o certificado TLS apresentado pelo `adbd`:
 * - [TrustLocalOnly]: aceita o daemon local em loopback (versão TV).
 * - [TofuCertificatePinning]: implementa *Trust On First Use* com verificação SHA-256 em tempo
 *   constante nas ligações subsequentes (versão telemóvel em LAN).
 */
sealed interface AdbServerTrustPolicy {

    data object TrustLocalOnly : AdbServerTrustPolicy

    data class TofuCertificatePinning(
        val expectedSha256: String? = null,
        val onCertificateObserved: ((String) -> Unit)? = null,
    ) : AdbServerTrustPolicy

    fun createTrustManager(onObserved: ((String) -> Unit)? = null): X509TrustManager {
        return object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit

            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                val leaf = chain?.firstOrNull()
                val actualSha256 = leaf?.let(::computeCertificateSha256)
                if (actualSha256 != null) {
                    onObserved?.invoke(actualSha256)
                }

                when (val policy = this@AdbServerTrustPolicy) {
                    TrustLocalOnly -> Unit
                    is TofuCertificatePinning -> {
                        if (actualSha256 == null) {
                            throw SSLException("O servidor ADB não apresentou certificado TLS.")
                        }
                        val expected = normalizeSha256(policy.expectedSha256)
                        if (expected != null) {
                            val matches = MessageDigest.isEqual(
                                expected.toByteArray(Charsets.US_ASCII),
                                actualSha256.toByteArray(Charsets.US_ASCII),
                            )
                            if (!matches) {
                                throw CertificatePinMismatchException(
                                    expectedSha256 = expected,
                                    actualSha256 = actualSha256,
                                )
                            }
                        } else {
                            policy.onCertificateObserved?.invoke(actualSha256)
                        }
                    }
                }
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
    }

    companion object {
        fun computeCertificateSha256(cert: X509Certificate): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
            return digest.joinToString(":") { byte ->
                String.format(Locale.US, "%02X", byte.toInt() and 0xFF)
            }
        }

        fun normalizeSha256(raw: String?): String? {
            if (raw.isNullOrBlank()) return null
            val hex = raw.trim()
                .replace(":", "")
                .replace(" ", "")
                .uppercase(Locale.US)
            if (hex.length != 64 || !hex.all { it in '0'..'9' || it in 'A'..'F' }) {
                return null
            }
            return hex.chunked(2).joinToString(":")
        }
    }
}
