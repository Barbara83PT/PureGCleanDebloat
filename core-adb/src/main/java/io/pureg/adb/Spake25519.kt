package io.pureg.adb

import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Implementação pura em Kotlin do protocolo SPAKE2 sobre Ed25519 compatível byte-a-byte
 * com o BoringSSL (`crypto/curve25519/spake25519.cc`) usado pelo `adbd` no emparelhamento
 * de Depuração sem fios do Android 11+.
 *
 * Detalhes críticos de interoperabilidade verificados com o BoringSSL:
 * 1. Escalar privado `s = 8 * r` (`left_shift_3`), aplicado igualmente em `generateMessage()`
 *    e `processMessage()` via 3 duplicações explícitas (`mulBy8()`) antes de `scalarMul(r)`,
 *    limpando o cofator de torsão 8 sem reduzir `8` módulo `ORDER_L`.
 * 2. Nomes AOSP de emparelhamento com terminador NUL (16 bytes): `"adb pair client\u0000"`
 *    e `"adb pair server\u0000"`.
 * 3. Parte 6 do transcript SHA-512 contém os 64 bytes completos de `SHA-512(password)`.
 */
class Spake25519Session(
    private val role: Role,
    private val password: ByteArray,
    private val myName: ByteArray = if (role == Role.ALICE) CLIENT_NAME else SERVER_NAME,
    private val theirName: ByteArray = if (role == Role.ALICE) SERVER_NAME else CLIENT_NAME,
    private val randomBytesProvider: () -> ByteArray = {
        ByteArray(64).also { SecureRandom().nextBytes(it) }
    },
) {
    enum class Role {
        ALICE,
        BOB,
    }

    private var myRandomScalar: BigInteger = BigInteger.ZERO
    private var passwordScalar: BigInteger = BigInteger.ZERO
    private lateinit var passwordHash: ByteArray
    private lateinit var myMessageBytes: ByteArray

    fun generateMessage(): ByteArray {
        val randomBytes = randomBytesProvider()
        require(randomBytes.size == 64) { "Fonte aleatória SPAKE2 tem de fornecer 64 bytes." }
        myRandomScalar = reduceScalarModL(randomBytes)

        passwordHash = MessageDigest.getInstance("SHA-512").digest(password)
        passwordScalar = reduceScalarModL(passwordHash)

        val maskPoint = if (role == Role.ALICE) POINT_M else POINT_N
        val xB = POINT_B.mulBy8().scalarMul(myRandomScalar)
        val pwMask = maskPoint.scalarMul(passwordScalar)
        val messagePoint = xB.add(pwMask)
        myMessageBytes = messagePoint.encode()
        return myMessageBytes.copyOf()
    }

    fun processMessage(theirMessageBytes: ByteArray): ByteArray {
        check(::myMessageBytes.isInitialized) { "generateMessage() tem de ser chamado primeiro." }
        require(theirMessageBytes.size == 32) { "Mensagem SPAKE2 inválida (${theirMessageBytes.size} bytes)." }

        val theirPoint = EdPoint.decode(theirMessageBytes)
            ?: throw IllegalArgumentException("Ponto Ed25519 inválido recebido no handshake SPAKE2.")

        val unblindPoint = if (role == Role.ALICE) POINT_N else POINT_M
        val pwUnblind = unblindPoint.scalarMul(passwordScalar)
        val diff = theirPoint.add(pwUnblind.negate())

        // 3 duplicações explícitas multiplicam por 8 (cofator) ANTES de multiplicar por r,
        // neutralizando qualquer componente de torsão de pequena ordem e igualando (8 * r) * diff.
        val sharedPointK = diff.mulBy8().scalarMul(myRandomScalar)
        if (sharedPointK.isIdentity()) {
            throw IllegalArgumentException("Ponto partilhado SPAKE2 degenerado (identidade).")
        }
        val sharedKBytes = sharedPointK.encode()

        val transcript = if (role == Role.ALICE) {
            buildTranscript(
                aliceName = myName,
                bobName = theirName,
                aliceMsg = myMessageBytes,
                bobMsg = theirMessageBytes,
                sharedK = sharedKBytes,
                passwordHash64 = passwordHash,
            )
        } else {
            buildTranscript(
                aliceName = theirName,
                bobName = myName,
                aliceMsg = theirMessageBytes,
                bobMsg = myMessageBytes,
                sharedK = sharedKBytes,
                passwordHash64 = passwordHash,
            )
        }

        return MessageDigest.getInstance("SHA-512").digest(transcript)
    }

    private fun buildTranscript(
        aliceName: ByteArray,
        bobName: ByteArray,
        aliceMsg: ByteArray,
        bobMsg: ByteArray,
        sharedK: ByteArray,
        passwordHash64: ByteArray,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        fun writePart(part: ByteArray) {
            val lenBuf = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            lenBuf.putLong(part.size.toLong())
            out.write(lenBuf.array())
            out.write(part)
        }
        writePart(aliceName)
        writePart(bobName)
        writePart(aliceMsg)
        writePart(bobMsg)
        writePart(sharedK)
        writePart(passwordHash64)
        return out.toByteArray()
    }

    private data class EdPoint(
        val x: BigInteger,
        val y: BigInteger,
        val z: BigInteger,
        val t: BigInteger,
    ) {
        fun negate(): EdPoint = EdPoint(PRIME_P.subtract(x).mod(PRIME_P), y, z, PRIME_P.subtract(t).mod(PRIME_P))

        fun add(other: EdPoint): EdPoint {
            val a = y.subtract(x).multiply(other.y.subtract(other.x)).mod(PRIME_P)
            val b = y.add(x).multiply(other.y.add(other.x)).mod(PRIME_P)
            val c = t.multiply(TWO).multiply(ED_D).multiply(other.t).mod(PRIME_P)
            val d = z.multiply(TWO).multiply(other.z).mod(PRIME_P)
            val e = b.subtract(a).mod(PRIME_P)
            val f = d.subtract(c).mod(PRIME_P)
            val g = d.add(c).mod(PRIME_P)
            val h = b.add(a).mod(PRIME_P)
            return EdPoint(
                x = e.multiply(f).mod(PRIME_P),
                y = g.multiply(h).mod(PRIME_P),
                z = f.multiply(g).mod(PRIME_P),
                t = e.multiply(h).mod(PRIME_P),
            )
        }

        fun doublePoint(): EdPoint {
            val a = x.multiply(x).mod(PRIME_P)
            val b = y.multiply(y).mod(PRIME_P)
            val c = TWO.multiply(z.multiply(z)).mod(PRIME_P)
            val h = a.add(b).mod(PRIME_P)
            val xy = x.add(y).mod(PRIME_P)
            val e = h.subtract(xy.multiply(xy)).mod(PRIME_P)
            val g = a.subtract(b).mod(PRIME_P)
            val f = c.add(g).mod(PRIME_P)
            return EdPoint(
                x = e.multiply(f).mod(PRIME_P),
                y = g.multiply(h).mod(PRIME_P),
                z = f.multiply(g).mod(PRIME_P),
                t = e.multiply(h).mod(PRIME_P),
            )
        }

        fun mulBy8(): EdPoint = doublePoint().doublePoint().doublePoint()

        fun scalarMul(scalar: BigInteger): EdPoint {
            val normalized = scalar.mod(ORDER_L)
            var acc = IDENTITY
            var cur = this
            for (bit in 0 until normalized.bitLength()) {
                if (normalized.testBit(bit)) {
                    acc = acc.add(cur)
                }
                cur = cur.doublePoint()
            }
            return acc
        }

        fun isIdentity(): Boolean {
            val zInv = z.modInverse(PRIME_P)
            val px = x.multiply(zInv).mod(PRIME_P)
            val py = y.multiply(zInv).mod(PRIME_P)
            return px == BigInteger.ZERO && py == BigInteger.ONE
        }

        fun encode(): ByteArray {
            val zInv = z.modInverse(PRIME_P)
            val px = x.multiply(zInv).mod(PRIME_P)
            val py = y.multiply(zInv).mod(PRIME_P)
            val encoded = scalarToLittleEndian32(py)
            if (px.testBit(0)) {
                encoded[31] = (encoded[31].toInt() or 0x80).toByte()
            }
            return encoded
        }

        companion object {
            val IDENTITY = EdPoint(BigInteger.ZERO, BigInteger.ONE, BigInteger.ONE, BigInteger.ZERO)

            fun fromAffine(x: BigInteger, y: BigInteger): EdPoint {
                val nx = x.mod(PRIME_P)
                val ny = y.mod(PRIME_P)
                return EdPoint(nx, ny, BigInteger.ONE, nx.multiply(ny).mod(PRIME_P))
            }

            fun decode(bytes: ByteArray): EdPoint? {
                if (bytes.size != 32) return null
                val copy = bytes.copyOf()
                val xSign = (copy[31].toInt() ushr 7) and 1
                copy[31] = (copy[31].toInt() and 0x7F).toByte()
                val y = littleEndianToPositiveBigInt(copy)
                if (y >= PRIME_P) return null

                val y2 = y.multiply(y).mod(PRIME_P)
                val u = y2.subtract(BigInteger.ONE).mod(PRIME_P)
                val v = ED_D.multiply(y2).add(BigInteger.ONE).mod(PRIME_P)
                val x2 = u.multiply(v.modInverse(PRIME_P)).mod(PRIME_P)

                var x = x2.modPow(PRIME_P.add(BigInteger.valueOf(3)).shiftRight(3), PRIME_P)
                if (x.multiply(x).mod(PRIME_P) != x2) {
                    x = x.multiply(SQRT_MINUS_ONE).mod(PRIME_P)
                }
                if (x.multiply(x).mod(PRIME_P) != x2) return null
                if (x == BigInteger.ZERO && xSign == 1) return null
                if ((if (x.testBit(0)) 1 else 0) != xSign) {
                    x = PRIME_P.subtract(x)
                }
                return fromAffine(x, y)
            }
        }
    }

    companion object {
        private val CLIENT_NAME = "adb pair client\u0000".toByteArray(Charsets.US_ASCII)
        private val SERVER_NAME = "adb pair server\u0000".toByteArray(Charsets.US_ASCII)
        private val HKDF_INFO = "adb pairing_auth aes-128-gcm key".toByteArray(Charsets.US_ASCII)

        private val TWO = BigInteger.valueOf(2)
        private val PRIME_P = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19))
        private val ORDER_L = BigInteger.ONE.shiftLeft(252)
            .add(BigInteger("27742317777372353535851937790883648493"))
        private val ED_D = BigInteger.valueOf(-121665)
            .multiply(BigInteger.valueOf(121666).modInverse(PRIME_P))
            .mod(PRIME_P)
        private val SQRT_MINUS_ONE = TWO.modPow(
            PRIME_P.subtract(BigInteger.ONE).shiftRight(2),
            PRIME_P,
        )

        private val POINT_B: EdPoint = run {
            val bytes = scalarToLittleEndian32(
                BigInteger.valueOf(4).multiply(BigInteger.valueOf(5).modInverse(PRIME_P)).mod(PRIME_P),
            )
            requireNotNull(EdPoint.decode(bytes)) { "Falha ao descodificar ponto base Ed25519 B" }
        }

        private val POINT_M: EdPoint = requireNotNull(
            EdPoint.decode(
                hexToBytes("d048032c6ea0b6d697ddc2e86bda85a33adac920f1bf18e1b0c6d166a5cecdaf"),
            ),
        ) { "Falha ao descodificar constante SPAKE2 M" }

        private val POINT_N: EdPoint = requireNotNull(
            EdPoint.decode(
                hexToBytes("d3bfb518f44f3430f29d0c92af503865a1ed3281dc69b35dd868ba85f886c4ab"),
            ),
        ) { "Falha ao descodificar constante SPAKE2 N" }

        /**
         * Deriva a chave AES-128-GCM de 16 bytes a partir do segredo SPAKE2 via HKDF-SHA256.
         */
        fun deriveAes128Key(spake2KeyMaterial: ByteArray): ByteArray {
            val prk = hmacSha256(ByteArray(32), spake2KeyMaterial)
            val t1Input = HKDF_INFO + byteArrayOf(0x01)
            val t1 = hmacSha256(prk, t1Input)
            return t1.copyOf(16)
        }

        /**
         * Soma o ponto de torsão de ordem 2 `(0, PRIME_P - 1)` a um ponto codificado (uso exclusivo em testes).
         */
        internal fun addOrder2TorsionForTest(encodedPoint: ByteArray): ByteArray {
            val pt = requireNotNull(EdPoint.decode(encodedPoint)) { "Ponto inválido." }
            val torsion2 = EdPoint.fromAffine(BigInteger.ZERO, PRIME_P.subtract(BigInteger.ONE))
            return pt.add(torsion2).encode()
        }

        private fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(key, "HmacSHA256"))
            return mac.doFinal(data)
        }

        private fun reduceScalarModL(littleEndianBytes: ByteArray): BigInteger {
            return littleEndianToPositiveBigInt(littleEndianBytes).mod(ORDER_L)
        }

        private fun littleEndianToPositiveBigInt(bytes: ByteArray): BigInteger {
            val bigEndian = bytes.reversedArray()
            return BigInteger(1, bigEndian)
        }

        private fun scalarToLittleEndian32(value: BigInteger): ByteArray {
            val big = value.toByteArray()
            val out = ByteArray(32)
            for (i in 0 until minOf(32, big.size)) {
                out[i] = big[big.size - 1 - i]
            }
            return out
        }

        private fun hexToBytes(hex: String): ByteArray {
            return ByteArray(hex.length / 2) { i ->
                hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
        }
    }
}
