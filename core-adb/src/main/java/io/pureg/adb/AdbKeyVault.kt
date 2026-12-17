package io.pureg.adb

import android.content.Context
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Cofre privado de chaves RSA-2048 ADB armazenado exclusivamente em `context.noBackupFilesDir`.
 * Migra com segurança chaves legadas de `context.filesDir`, gera o certificado X.509 v3
 * autoassinado para ligações TLS 1.3 (Android 11+) e o bloco `RSAPublicKey` compatível com o `adbd`.
 */
class AdbKeyVault(
    context: Context,
    private val keyLabel: String = DEFAULT_TV_KEY_LABEL,
) {
    private val appContext = context.applicationContext
    private val keyDir: File = appContext.noBackupFilesDir
    private val legacyFilesDir: File = appContext.filesDir

    data class AdbKeys(
        val privateKey: PrivateKey,
        val publicKey: PublicKey,
        val certificate: X509Certificate,
        val label: String,
    )

    @Synchronized
    fun getOrCreateKeys(): AdbKeys {
        keyDir.mkdirs()
        val privFile = File(keyDir, PRIVATE_KEY_FILE)
        val pubFile = File(keyDir, PUBLIC_KEY_FILE)
        migrateLegacyKeysIfNeeded(privFile, pubFile)

        val keyFactory = KeyFactory.getInstance("RSA")

        var keyPair: KeyPair? = null
        if (privFile.isFile && pubFile.isFile) {
            keyPair = runCatching {
                val priv = keyFactory.generatePrivate(PKCS8EncodedKeySpec(privFile.readBytes()))
                val pub = keyFactory.generatePublic(X509EncodedKeySpec(pubFile.readBytes()))
                KeyPair(pub, priv)
            }.getOrNull()
        }

        if (keyPair == null) {
            val generator = KeyPairGenerator.getInstance("RSA")
            generator.initialize(2048)
            keyPair = generator.generateKeyPair()
            writeAtomic(privFile, keyPair.private.encoded)
            writeAtomic(pubFile, keyPair.public.encoded)
        }

        val certificate = createSelfSignedCertificate(keyPair, keyLabel)
        return AdbKeys(
            privateKey = keyPair.private,
            publicKey = keyPair.public,
            certificate = certificate,
            label = keyLabel,
        )
    }

    /**
     * Devolve a impressão digital SHA-256 curta apenas se já existir chave gravada em disco,
     * evitando gerar um par RSA-2048 de forma síncrona na thread principal.
     */
    fun shortSha256Fingerprint(): String {
        val pubFile = File(keyDir, PUBLIC_KEY_FILE)
        val legacyPubFile = File(legacyFilesDir, PUBLIC_KEY_FILE)
        val encoded = when {
            pubFile.isFile -> runCatching { pubFile.readBytes() }.getOrNull()
            legacyPubFile.isFile -> runCatching {
                migrateLegacyKeysIfNeeded(File(keyDir, PRIVATE_KEY_FILE), pubFile)
                if (pubFile.isFile) pubFile.readBytes() else legacyPubFile.readBytes()
            }.getOrNull()
            else -> null
        } ?: return "-"

        val digest = MessageDigest.getInstance("SHA-256").digest(encoded)
        return digest.take(8).joinToString(":") { b ->
            String.format(Locale.US, "%02X", b.toInt() and 0xFF)
        }
    }

    /**
     * Garante em I/O a existência da chave RSA-2048 ADB e devolve a respetiva impressão digital curta.
     */
    fun getOrCreateSha256Fingerprint(): String {
        val existing = shortSha256Fingerprint()
        if (existing != "-") return existing
        return runCatching {
            val encoded = getOrCreateKeys().publicKey.encoded
            val digest = MessageDigest.getInstance("SHA-256").digest(encoded)
            digest.take(8).joinToString(":") { b ->
                String.format(Locale.US, "%02X", b.toInt() and 0xFF)
            }
        }.getOrDefault("-")
    }

    @Synchronized
    private fun migrateLegacyKeysIfNeeded(privTarget: File, pubTarget: File) {
        if (privTarget.isFile && pubTarget.isFile) return
        val legacyPriv = File(legacyFilesDir, PRIVATE_KEY_FILE)
        val legacyPub = File(legacyFilesDir, PUBLIC_KEY_FILE)
        if (!legacyPriv.isFile || !legacyPub.isFile) return

        val moved = runCatching {
            keyDir.mkdirs()
            val privBytes = legacyPriv.readBytes()
            val pubBytes = legacyPub.readBytes()
            check(privBytes.isNotEmpty() && pubBytes.isNotEmpty())
            val keyFactory = KeyFactory.getInstance("RSA")
            keyFactory.generatePrivate(PKCS8EncodedKeySpec(privBytes))
            keyFactory.generatePublic(X509EncodedKeySpec(pubBytes))
            writeAtomic(privTarget, privBytes)
            writeAtomic(pubTarget, pubBytes)
            true
        }.getOrDefault(false)

        if (moved && privTarget.isFile && pubTarget.isFile) {
            runCatching { legacyPriv.delete() }
            runCatching { legacyPub.delete() }
            runCatching { File("${legacyPriv.path}.tmp").delete() }
            runCatching { File("${legacyPub.path}.tmp").delete() }
        }
    }

    private fun writeAtomic(target: File, data: ByteArray) {
        target.parentFile?.mkdirs()
        val tmp = File("${target.path}.tmp")
        FileOutputStream(tmp).use { out ->
            out.write(data)
            out.fd.sync()
        }
        if (target.exists()) {
            target.delete()
        }
        check(tmp.renameTo(target)) {
            tmp.delete()
            "Falha ao guardar ${target.name}"
        }
        runCatching {
            target.setReadable(false, false)
            target.setWritable(false, false)
            target.setReadable(true, true)
            target.setWritable(true, true)
        }
    }

    companion object {
        const val DEFAULT_TV_KEY_LABEL = "PureGLauncher@tv"
        const val DEFAULT_MOBILE_KEY_LABEL = "PureGTvCompanion@mobile"

        private const val PRIVATE_KEY_FILE = "pureg_adbkey"
        private const val PUBLIC_KEY_FILE = "pureg_adbkey.pub"

        private val OID_SHA256_RSA = byteArrayOf(
            0x06, 0x09, 0x2A, 0x86.toByte(), 0x48, 0x86.toByte(), 0xF7.toByte(), 0x0D, 0x01, 0x01, 0x0B,
        )
        private val OID_COMMON_NAME = byteArrayOf(0x06, 0x03, 0x55, 0x04, 0x03)
        private val DER_NULL = byteArrayOf(0x05, 0x00)

        /**
         * Formata a chave pública RSA-2048 na estrutura binária esperada pelo `adbd`.
         */
        fun encodeAdbPublicKey(publicKey: PublicKey, label: String, includeNullTerminator: Boolean = true): ByteArray {
            val rsa = publicKey as RSAPublicKey
            val modulus = rsa.modulus
            val r32 = BigInteger.ONE.shiftLeft(32)
            val n0inv = r32.subtract(modulus.mod(r32).modInverse(r32))
            val rr = BigInteger.ONE.shiftLeft(4096).mod(modulus)

            val buffer = ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN)
            buffer.putInt(64)
            buffer.putInt(n0inv.toInt())
            buffer.put(toLittleEndianUnsigned(modulus, 256))
            buffer.put(toLittleEndianUnsigned(rr, 256))
            buffer.putInt(rsa.publicExponent.toInt())

            val base64 = Base64.getEncoder().encodeToString(buffer.array())
            val suffix = if (includeNullTerminator) "\u0000" else ""
            return "$base64 $label$suffix".toByteArray(StandardCharsets.US_ASCII)
        }

        private fun toLittleEndianUnsigned(value: BigInteger, size: Int): ByteArray {
            val big = value.toByteArray()
            val little = ByteArray(size)
            for (i in 0 until minOf(size, big.size)) {
                little[i] = big[big.size - 1 - i]
            }
            return little
        }

        internal fun createSelfSignedCertificate(keyPair: KeyPair, commonName: String): X509Certificate {
            val algId = derSequence(OID_SHA256_RSA, DER_NULL)
            val nameDer = derSequence(
                derSet(
                    derSequence(
                        OID_COMMON_NAME,
                        derTlv(0x0C, commonName.toByteArray(StandardCharsets.UTF_8)),
                    ),
                ),
            )
            val validity = derSequence(
                derUtcTime(Date(System.currentTimeMillis() - 24L * 3600L * 1000L)),
                derTlv(0x17, "491231235959Z".toByteArray(StandardCharsets.US_ASCII)),
            )
            val tbs = derSequence(
                derTlv(0xA0, derInteger(BigInteger.valueOf(2))),
                derInteger(BigInteger(62, SecureRandom()).add(BigInteger.ONE)),
                algId,
                nameDer,
                validity,
                nameDer,
                keyPair.public.encoded,
            )

            val signer = Signature.getInstance("SHA256withRSA")
            signer.initSign(keyPair.private)
            signer.update(tbs)
            val sigBytes = signer.sign()
            val bitString = ByteArray(sigBytes.size + 1)
            System.arraycopy(sigBytes, 0, bitString, 1, sigBytes.size)
            val certDer = derSequence(tbs, algId, derTlv(0x03, bitString))

            return CertificateFactory.getInstance("X.509")
                .generateCertificate(ByteArrayInputStream(certDer)) as X509Certificate
        }

        private fun derUtcTime(date: Date): ByteArray {
            val fmt = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.ROOT).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            return derTlv(0x17, fmt.format(date).toByteArray(StandardCharsets.US_ASCII))
        }

        private fun derInteger(v: BigInteger): ByteArray = derTlv(0x02, v.toByteArray())
        private fun derSequence(vararg parts: ByteArray): ByteArray = derTlv(0x30, concat(parts))
        private fun derSet(vararg parts: ByteArray): ByteArray = derTlv(0x31, concat(parts))

        private fun concat(parts: Array<out ByteArray>): ByteArray {
            val out = ByteArrayOutputStream()
            for (part in parts) out.write(part)
            return out.toByteArray()
        }

        private fun derTlv(tag: Int, content: ByteArray): ByteArray {
            val out = ByteArrayOutputStream()
            out.write(tag)
            val len = content.size
            if (len < 0x80) {
                out.write(len)
            } else {
                val count = when {
                    len > 0xFFFFFF -> 4
                    len > 0xFFFF -> 3
                    len > 0xFF -> 2
                    else -> 1
                }
                out.write(0x80 or count)
                for (i in count - 1 downTo 0) {
                    out.write((len ushr (8 * i)) and 0xFF)
                }
            }
            out.write(content)
            return out.toByteArray()
        }
    }
}
