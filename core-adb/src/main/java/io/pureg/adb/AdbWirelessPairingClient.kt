package io.pureg.adb

import org.conscrypt.Conscrypt
import java.io.DataInputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.Principal
import java.security.PrivateKey
import java.security.Security
import java.security.cert.X509Certificate
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.net.ssl.KeyManager
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509KeyManager

/**
 * Resultado estruturado do emparelhamento ADB sem fios Android 11+ (SPAKE2 + TLS 1.3).
 */
sealed interface PairingResult {
    data class Success(
        val deviceGuid: String?,
        val serverCertSha256: String?,
    ) : PairingResult

    data class HostRejected(val host: String) : PairingResult
    data class InvalidInput(val reason: String) : PairingResult
    data class Unreachable(val detail: String) : PairingResult
    data class WrongCodeOrAuthFailed(val detail: String) : PairingResult
    data class TlsError(val detail: String) : PairingResult
    data class ProtocolError(val detail: String) : PairingResult
}

/**
 * Cliente de emparelhamento ADB sem fios Android 11+ (TLS 1.3 via Conscrypt + SPAKE2 + AES-128-GCM).
 * Suporta tanto loopback local ([AdbHostPolicy.LocalOnly]) como LAN privada ([AdbHostPolicy.PrivateLanOnly]),
 * devolvendo o `ADB_DEVICE_GUID` e a impressão digital SHA-256 do certificado da TV para pinning TOFU.
 */
object AdbWirelessPairingClient {

    private const val PROTOCOL_VERSION: Byte = 1
    private const val TYPE_SPAKE2_MSG: Byte = 0
    private const val TYPE_PEER_INFO: Byte = 1
    private const val PEER_TYPE_RSA_PUB_KEY: Byte = 0
    private const val PEER_TYPE_DEVICE_GUID: Byte = 1
    private const val PEER_INFO_SIZE = 8192
    private const val EXPORTER_LABEL = "adb-label\u0000"
    private const val EXPORTER_LENGTH = 64

    fun pair(
        keys: AdbKeyVault.AdbKeys,
        host: String,
        port: Int,
        pairingCode: String,
        hostPolicy: AdbHostPolicy = AdbHostPolicy.LocalOnly,
        trustPolicy: AdbServerTrustPolicy = AdbServerTrustPolicy.TrustLocalOnly,
        connectTimeoutMs: Int = 4_000,
        readTimeoutMs: Int = 10_000,
    ): PairingResult {
        val cleanedCode = pairingCode.trim()
        if (port !in 1..65535) {
            return PairingResult.InvalidInput("Porta de emparelhamento inválida: $port")
        }
        if (cleanedCode.isEmpty()) {
            return PairingResult.InvalidInput("Código de emparelhamento vazio.")
        }
        if (!hostPolicy.isAllowed(host)) {
            return PairingResult.HostRejected(host)
        }

        ensureConscryptInstalled()

        var observedCertSha256: String? = null
        return try {
            val sslContext = SSLContext.getInstance("TLSv1.3", Conscrypt.newProvider())
            sslContext.init(
                arrayOf<KeyManager>(PairingKeyManager(keys)),
                arrayOf<TrustManager>(
                    trustPolicy.createTrustManager { observedCertSha256 = it },
                ),
                null,
            )

            val socket = sslContext.socketFactory.createSocket() as SSLSocket
            socket.use { tls ->
                tls.useClientMode = true
                tls.enabledProtocols = arrayOf("TLSv1.3")
                tls.connect(InetSocketAddress(host, port), connectTimeoutMs)
                tls.soTimeout = readTimeoutMs
                tls.startHandshake()

                val exportedMaterial = Conscrypt.exportKeyingMaterial(
                    tls,
                    EXPORTER_LABEL,
                    null,
                    EXPORTER_LENGTH,
                ) ?: return PairingResult.TlsError("Falha ao exportar material de chave TLS 1.3.")

                val password = cleanedCode.toByteArray(Charsets.US_ASCII) + exportedMaterial
                val spake2 = Spake25519Session(
                    role = Spake25519Session.Role.ALICE,
                    password = password,
                )

                val input = DataInputStream(tls.inputStream)
                val output = tls.outputStream

                // 1. Troca de mensagens SPAKE2
                val clientSpakeMsg = spake2.generateMessage()
                writeHeaderAndPayload(output, TYPE_SPAKE2_MSG, clientSpakeMsg)

                val (serverType, serverSpakeMsg) = readHeaderAndPayload(input)
                if (serverType != TYPE_SPAKE2_MSG) {
                    return PairingResult.ProtocolError("Tipo de pacote SPAKE2 inesperado: $serverType")
                }

                val spake2KeyMaterial = spake2.processMessage(serverSpakeMsg)
                val aesKey = SecretKeySpec(Spake25519Session.deriveAes128Key(spake2KeyMaterial), "AES")

                // 2. Envio cifrado da chave pública ADB (`PeerInfo`) e leitura do `ADB_DEVICE_GUID` do servidor
                val peerInfo = ByteArray(PEER_INFO_SIZE)
                peerInfo[0] = PEER_TYPE_RSA_PUB_KEY
                val pubKeyBytes = AdbKeyVault.encodeAdbPublicKey(
                    publicKey = keys.publicKey,
                    label = keys.label,
                    includeNullTerminator = true,
                )
                System.arraycopy(pubKeyBytes, 0, peerInfo, 1, minOf(pubKeyBytes.size, PEER_INFO_SIZE - 1))

                val encryptedPeerInfo = encryptAesGcm(aesKey, sequence = 0L, plaintext = peerInfo)
                writeHeaderAndPayload(output, TYPE_PEER_INFO, encryptedPeerInfo)

                val (peerType, encryptedServerPeer) = readHeaderAndPayload(input)
                if (peerType != TYPE_PEER_INFO) {
                    return PairingResult.ProtocolError("Tipo de pacote PeerInfo inesperado: $peerType")
                }
                val decryptedServerPeer = decryptAesGcm(aesKey, sequence = 0L, ciphertext = encryptedServerPeer)
                val deviceGuid = parseServerDeviceGuid(decryptedServerPeer)

                PairingResult.Success(
                    deviceGuid = deviceGuid,
                    serverCertSha256 = observedCertSha256,
                )
            }
        } catch (e: AEADBadTagException) {
            PairingResult.WrongCodeOrAuthFailed(
                e.message ?: "Código de emparelhamento incorreto ou autenticação SPAKE2 rejeitada.",
            )
        } catch (e: SSLException) {
            PairingResult.TlsError(e.message ?: "Falha TLS durante o emparelhamento.")
        } catch (e: IllegalArgumentException) {
            PairingResult.ProtocolError(e.message ?: "Erro de protocolo SPAKE2.")
        } catch (e: IOException) {
            PairingResult.Unreachable(e.message ?: "Não foi possível contactar $host:$port.")
        } catch (e: Exception) {
            PairingResult.ProtocolError(e.message ?: e::class.java.simpleName)
        }
    }

    /**
     * Extrai o identificador persistente `ADB_DEVICE_GUID` devolvido pelo `adbd` no `PeerInfo`.
     */
    fun parseServerDeviceGuid(peerInfo: ByteArray): String? {
        if (peerInfo.size < 2 || peerInfo[0] != PEER_TYPE_DEVICE_GUID) return null
        var end = 1
        while (end < peerInfo.size && peerInfo[end] != 0.toByte()) {
            end++
        }
        if (end <= 1) return null
        return String(peerInfo, 1, end - 1, Charsets.UTF_8).trim().takeIf { it.isNotEmpty() }
    }

    private fun writeHeaderAndPayload(output: OutputStream, type: Byte, payload: ByteArray) {
        val header = ByteBuffer.allocate(6).order(ByteOrder.BIG_ENDIAN).apply {
            put(PROTOCOL_VERSION)
            put(type)
            putInt(payload.size)
        }.array()
        output.write(header)
        output.write(payload)
        output.flush()
    }

    private fun readHeaderAndPayload(input: DataInputStream): Pair<Byte, ByteArray> {
        val header = ByteArray(6)
        input.readFully(header)
        val buf = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN)
        val version = buf.get()
        val type = buf.get()
        val size = buf.getInt()
        require(version == PROTOCOL_VERSION && size in 1..32_768) {
            "Cabeçalho de emparelhamento inválido: v=$version size=$size"
        }
        val payload = ByteArray(size)
        input.readFully(payload)
        return type to payload
    }

    private fun encryptAesGcm(key: SecretKeySpec, sequence: Long, plaintext: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, sequenceNonce(sequence)))
        return cipher.doFinal(plaintext)
    }

    private fun decryptAesGcm(key: SecretKeySpec, sequence: Long, ciphertext: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, sequenceNonce(sequence)))
        return cipher.doFinal(ciphertext)
    }

    private fun sequenceNonce(sequence: Long): ByteArray {
        val nonce = ByteArray(12)
        ByteBuffer.wrap(nonce).order(ByteOrder.LITTLE_ENDIAN).putLong(sequence)
        return nonce
    }

    private fun ensureConscryptInstalled() {
        if (Security.getProvider("Conscrypt") == null) {
            runCatching { Security.insertProviderAt(Conscrypt.newProvider(), 1) }
        }
    }

    private class PairingKeyManager(private val keys: AdbKeyVault.AdbKeys) : X509KeyManager {
        override fun chooseClientAlias(keyType: Array<out String>?, issuers: Array<out Principal>?, socket: java.net.Socket?): String = "adb"
        override fun getClientAliases(keyType: String?, issuers: Array<out Principal>?): Array<String> = arrayOf("adb")
        override fun getCertificateChain(alias: String?): Array<X509Certificate> = arrayOf(keys.certificate)
        override fun getPrivateKey(alias: String?): PrivateKey = keys.privateKey
        override fun chooseServerAlias(keyType: String?, issuers: Array<out Principal>?, socket: java.net.Socket?): String? = null
        override fun getServerAliases(keyType: String?, issuers: Array<out Principal>?): Array<String>? = null
    }
}
