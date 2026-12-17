package io.pureg.adb

import android.os.Build
import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import org.conscrypt.Conscrypt
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.security.Principal
import java.security.PrivateKey
import java.security.Security
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPrivateKey
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.Cipher
import javax.net.ssl.KeyManager
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509KeyManager

class AdbAuthRequiredException(message: String) : IOException(message)

class AdbTransportRetryableException(
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause)

/**
 * Cliente ADB TCP/TLS nativo em Kotlin para comunicação direta com o `adbd`.
 * Suporta porta clássica `5555` (AUTH RSA) e Depuração sem Fios Android 11+ (`STLS` + TLS 1.3),
 * governado por [AdbHostPolicy] e [AdbServerTrustPolicy].
 */
class AdbConnection private constructor(
    initialSocket: Socket,
    val host: String,
    val port: Int,
) : Closeable {

    private var socket: Socket = initialSocket
    private var input: DataInputStream = DataInputStream(initialSocket.getInputStream())
    private var output: OutputStream = initialSocket.getOutputStream()
    private val nextLocalStreamId = AtomicInteger(1)

    var usesTls: Boolean = false
        private set

    var serverCertSha256: String? = null
        private set

    private data class AdbMessage(
        val command: Int,
        val arg0: Int,
        val arg1: Int,
        val data: ByteArray,
    )

    fun isAlive(): Boolean = !socket.isClosed && socket.isConnected

    private fun attachSocket(newSocket: Socket) {
        socket = newSocket
        input = DataInputStream(newSocket.getInputStream())
        output = newSocket.getOutputStream()
    }

    @Synchronized
    fun executeShell(command: String): String {
        val bytes = executeStream("shell:$command\u0000", maxBytes = 8 * 1024 * 1024)
        return bytes.toString(StandardCharsets.UTF_8)
    }

    @Synchronized
    fun executeExecBytes(command: String, maxBytes: Int = 12 * 1024 * 1024): ByteArray {
        return executeStream("exec:$command\u0000", maxBytes = maxBytes)
    }

    @Synchronized
    fun pushStream(
        remotePath: String,
        inputStream: InputStream,
        totalBytes: Long,
        mode: Int = AdbSyncProtocol.DEFAULT_FILE_MODE,
        onProgress: ((bytesSent: Long, totalBytes: Long) -> Unit)? = null,
    ) {
        val (localId, remoteId) = openSyncStream()

        try {
            writeSyncFrame(localId, remoteId, AdbSyncProtocol.buildSendFrame(remotePath, mode))
            val chunkBuf = ByteArray(AdbSyncProtocol.SYNC_DATA_MAX)
            var sent = 0L
            while (true) {
                val read = inputStream.read(chunkBuf)
                if (read <= 0) break
                writeSyncFrame(localId, remoteId, AdbSyncProtocol.buildDataFrame(chunkBuf, read))
                sent += read
                onProgress?.invoke(sent, totalBytes)
            }
            writeSyncFrame(localId, remoteId, AdbSyncProtocol.buildDoneFrame(System.currentTimeMillis() / 1000L))

            val responseBuf = ByteArrayOutputStream()
            while (responseBuf.size() < 8) {
                val msg = readPacket()
                if (msg.arg1 != localId) continue
                when (msg.command) {
                    CMD_WRTE -> {
                        responseBuf.write(msg.data)
                        sendPacket(CMD_OKAY, localId, msg.arg0, null)
                    }
                    CMD_CLSE -> break
                }
            }
            val parsed = AdbSyncProtocol.parseSyncResponse(responseBuf.toByteArray())
            if (parsed.isFailure) {
                throw IOException(parsed.exceptionOrNull()?.message ?: "Falha ADB SYNC.")
            }
            runCatching { writeSyncFrame(localId, remoteId, AdbSyncProtocol.buildQuitFrame()) }
        } finally {
            runCatching { sendPacket(CMD_CLSE, localId, remoteId, null) }
        }
    }

    @Synchronized
    fun pullStream(
        remotePath: String,
        outputStream: OutputStream,
        totalBytes: Long = 0L,
        onProgress: ((bytesReceived: Long, totalBytes: Long) -> Unit)? = null,
    ): Long {
        val (localId, remoteId) = openSyncStream()
        try {
            writeSyncFrame(localId, remoteId, AdbSyncProtocol.buildRecvFrame(remotePath))
            var received = 0L
            while (true) {
                val payload = readSyncPayload(localId)
                    ?: throw IOException("Fluxo ADB SYNC encerrado durante RECV.")
                val (id, len) = parseSyncPayloadHeader(payload)
                    ?: throw IOException("Frame ADB SYNC RECV inválido.")
                when (id) {
                    "DATA" -> {
                        if (len < 0 || len > payload.size - 8) {
                            throw IOException("Bloco DATA ADB SYNC inválido.")
                        }
                        outputStream.write(payload, 8, len)
                        received += len
                        onProgress?.invoke(received, totalBytes)
                    }
                    "DONE" -> return received
                    "FAIL" -> throw IOException(AdbSyncProtocol.parseFailMessage(payload))
                    else -> throw IOException("Frame ADB SYNC RECV desconhecido: $id")
                }
            }
        } finally {
            runCatching {
                sendPacket(CMD_WRTE, localId, remoteId, AdbSyncProtocol.buildQuitFrame())
            }
            runCatching { sendPacket(CMD_CLSE, localId, remoteId, null) }
        }
    }

    @Synchronized
    fun listDirectory(remotePath: String, useLis2: Boolean = true): List<RemoteFileEntry> {
        val (localId, remoteId) = openSyncStream()
        try {
            writeSyncFrame(localId, remoteId, AdbSyncProtocol.buildListFrame(remotePath, useLis2))
            val entries = ArrayList<RemoteFileEntry>()
            while (true) {
                val payload = readSyncPayload(localId) ?: throw IOException(
                    "Fluxo ADB SYNC encerrado durante LIST.",
                )
                val (id, _) = parseSyncPayloadHeader(payload)
                    ?: throw IOException("Frame ADB SYNC LIST inválido.")
                when (id) {
                    "DENT", "DNT2" -> {
                        val entry = AdbSyncProtocol.parseDentPayload(
                            parentPath = remotePath,
                            payload = payload.copyOfRange(8, payload.size),
                            useLis2 = id == "DNT2",
                        )
                        if (entry != null && entry.name != "." && entry.name != "..") {
                            entries.add(entry)
                        }
                    }
                    "DONE" -> return entries
                    "FAIL" -> throw IOException(AdbSyncProtocol.parseFailMessage(payload))
                    else -> throw IOException("Frame ADB SYNC LIST desconhecido: $id")
                }
            }
        } finally {
            runCatching {
                sendPacket(CMD_WRTE, localId, remoteId, AdbSyncProtocol.buildQuitFrame())
            }
            runCatching { sendPacket(CMD_CLSE, localId, remoteId, null) }
        }
    }

    @Synchronized
    fun statPath(remotePath: String, useSta2: Boolean = true): RemoteFileStat {
        val (localId, remoteId) = openSyncStream()
        try {
            writeSyncFrame(localId, remoteId, AdbSyncProtocol.buildStatFrame(remotePath, useSta2))
            val payload = readSyncPayload(localId)
                ?: throw IOException("Fluxo ADB SYNC encerrado durante STAT.")
            val (id, _) = parseSyncPayloadHeader(payload)
                ?: throw IOException("Frame ADB SYNC STAT inválido.")
            return when (id) {
                "STAT", "STA2" -> AdbSyncProtocol.parseStatPayload(
                    remotePath = remotePath,
                    payload = payload.copyOfRange(8, payload.size),
                    useSta2 = id == "STA2",
                ) ?: throw IOException("Resposta ADB SYNC STAT inválida.")

                "FAIL" -> throw IOException(AdbSyncProtocol.parseFailMessage(payload))
                else -> throw IOException("Frame ADB SYNC STAT desconhecido: $id")
            }
        } finally {
            runCatching {
                sendPacket(CMD_WRTE, localId, remoteId, AdbSyncProtocol.buildQuitFrame())
            }
            runCatching { sendPacket(CMD_CLSE, localId, remoteId, null) }
        }
    }

    private fun openSyncStream(): Pair<Int, Int> {
        val localId = nextLocalStreamId.getAndIncrement()
        sendPacket(
            command = CMD_OPEN,
            arg0 = localId,
            arg1 = 0,
            payload = "sync:\u0000".toByteArray(StandardCharsets.UTF_8),
        )
        while (true) {
            val msg = readPacket()
            if (msg.arg1 != localId) continue
            when (msg.command) {
                CMD_OKAY -> return localId to msg.arg0
                CMD_CLSE -> throw IOException("O daemon ADB recusou abrir o serviço sync:.")
                else -> throw IOException("Resposta inesperada ao abrir sync: ${msg.command}")
            }
        }
    }

    private fun writeSyncFrame(localId: Int, remoteId: Int, frame: ByteArray) {
        sendPacket(CMD_WRTE, localId, remoteId, frame)
        while (true) {
            val msg = readPacket()
            if (msg.arg1 != localId) continue
            when (msg.command) {
                CMD_OKAY -> return
                CMD_CLSE -> throw IOException("Fluxo ADB SYNC encerrado inesperadamente.")
                else -> throw IOException("Resposta ADB SYNC inesperada: ${msg.command}")
            }
        }
    }

    private fun readSyncPayload(localId: Int): ByteArray? {
        while (true) {
            val msg = readPacket()
            if (msg.arg1 != localId) continue
            when (msg.command) {
                CMD_WRTE -> {
                    sendPacket(CMD_OKAY, localId, msg.arg0, null)
                    return msg.data
                }
                CMD_CLSE -> return null
                else -> throw IOException("Resposta ADB SYNC inesperada: ${msg.command}")
            }
        }
    }

    private fun parseSyncPayloadHeader(payload: ByteArray): Pair<String, Int>? {
        if (payload.size < 8) return null
        val id = String(payload, 0, 4, StandardCharsets.US_ASCII)
        val len = ByteBuffer.wrap(payload, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
        return id to len
    }

    private fun executeStream(destination: String, maxBytes: Int): ByteArray {
        val localId = nextLocalStreamId.getAndIncrement()
        sendPacket(
            command = CMD_OPEN,
            arg0 = localId,
            arg1 = 0,
            payload = destination.toByteArray(StandardCharsets.UTF_8),
        )

        var remoteId = 0
        val result = ByteArrayOutputStream()
        while (true) {
            val msg = readPacket()
            if (msg.arg1 != localId) continue
            when (msg.command) {
                CMD_OKAY -> remoteId = msg.arg0
                CMD_WRTE -> {
                    if (result.size() + msg.data.size > maxBytes) {
                        runCatching { sendPacket(CMD_CLSE, localId, msg.arg0, null) }
                        throw IOException("Saída ADB excede o limite de $maxBytes bytes.")
                    }
                    result.write(msg.data)
                    sendPacket(CMD_OKAY, localId, msg.arg0, null)
                }
                CMD_CLSE -> {
                    if (remoteId == 0 && msg.arg0 == 0) {
                        throw IOException("O daemon ADB recusou abrir o fluxo remoto.")
                    }
                    runCatching { sendPacket(CMD_CLSE, localId, msg.arg0, null) }
                    return result.toByteArray()
                }
            }
        }
    }

    private fun upgradeToTls(
        keys: AdbKeyVault.AdbKeys,
        host: String,
        port: Int,
        hostPolicy: AdbHostPolicy,
        trustPolicy: AdbServerTrustPolicy,
    ) {
        if (!hostPolicy.isAllowed(host)) {
            throw SecurityException("TLS ADB recusado pela política de anfitrião para: $host")
        }
        sendPacket(CMD_STLS, VERSION_STLS, 0, null)
        try {
            val sslContext = runCatching {
                if (Security.getProvider("Conscrypt") == null) {
                    Security.insertProviderAt(Conscrypt.newProvider(), 1)
                }
                SSLContext.getInstance("TLSv1.3", Conscrypt.newProvider())
            }.getOrElse {
                SSLContext.getInstance("TLS")
            }
            sslContext.init(
                arrayOf<KeyManager>(ClientKeyManager(keys)),
                arrayOf<TrustManager>(
                    trustPolicy.createTrustManager { sha256 -> serverCertSha256 = sha256 },
                ),
                null,
            )
            val sslSocket = sslContext.socketFactory
                .createSocket(socket, host, port, true) as SSLSocket
            sslSocket.useClientMode = true
            val supported = sslSocket.supportedProtocols
            if ("TLSv1.3" in supported) {
                sslSocket.enabledProtocols = arrayOf("TLSv1.3")
            } else {
                throw IOException("TLSv1.3 não suportado pelo fornecedor SSL ativo.")
            }
            sslSocket.soTimeout = 10_000
            sslSocket.startHandshake()
            attachSocket(sslSocket)
            usesTls = true
        } catch (e: CertificatePinMismatchException) {
            throw e
        } catch (e: SSLException) {
            throw AdbAuthRequiredException("Chave não emparelhada na Depuração sem fios: ${e.message}")
        } catch (e: Exception) {
            throw IOException("Falha TLS 1.3 ADB: ${e.message}", e)
        }
    }

    private fun readPacket(): AdbMessage {
        val header = ByteArray(24)
        input.readFully(header)
        val buf = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val cmd = buf.getInt()
        val arg0 = buf.getInt()
        val arg1 = buf.getInt()
        val size = buf.getInt()
        buf.getInt() // checksum ignorado pelos daemons modernos
        val magic = buf.getInt()
        if ((cmd xor -1) != magic) {
            throw IOException("Cabeçalho ADB inválido.")
        }
        if (size < 0 || size > 1024 * 1024) {
            throw IOException("Tamanho de mensagem ADB inválido: $size")
        }
        val payload = ByteArray(size)
        input.readFully(payload)
        return AdbMessage(cmd, arg0, arg1, payload)
    }

    private fun sendPacket(command: Int, arg0: Int, arg1: Int, payload: ByteArray?) {
        val length = payload?.size ?: 0
        var checksum = 0
        if (payload != null) {
            for (b in payload) checksum += b.toInt() and 0xFF
        }
        val buf = ByteBuffer.allocate(24 + length).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(command)
        buf.putInt(arg0)
        buf.putInt(arg1)
        buf.putInt(length)
        buf.putInt(checksum)
        buf.putInt(command xor -1)
        if (payload != null) {
            buf.put(payload)
        }
        output.write(buf.array())
        output.flush()
    }

    override fun close() {
        runCatching { socket.close() }
    }

    private class ClientKeyManager(
        private val keys: AdbKeyVault.AdbKeys,
    ) : X509KeyManager {
        override fun chooseClientAlias(keyType: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?): String = "adb"
        override fun getClientAliases(keyType: String?, issuers: Array<out Principal>?): Array<String> = arrayOf("adb")
        override fun getCertificateChain(alias: String?): Array<X509Certificate> = arrayOf(keys.certificate)
        override fun getPrivateKey(alias: String?): PrivateKey = keys.privateKey
        override fun chooseServerAlias(keyType: String?, issuers: Array<out Principal>?, socket: Socket?): String? = null
        override fun getServerAliases(keyType: String?, issuers: Array<out Principal>?): Array<String>? = null
    }

    companion object {
        const val CMD_CNXN = 0x4E584E43
        const val CMD_AUTH = 0x48545541
        const val CMD_OPEN = 0x4E45504F
        const val CMD_OKAY = 0x59414B4F
        const val CMD_CLSE = 0x45534C43
        const val CMD_WRTE = 0x45545257
        const val CMD_STLS = 0x534C5453

        const val DEFAULT_CONNECT_TIMEOUT_MS = 3_000
        const val CNXN_FEATURES = "shell_v2,cmd,abb_exec,stat_v2,ls_v2,sendrecv_v2"
        const val CNXN_BANNER = "host::features=$CNXN_FEATURES\u0000"
        val cnxnPayloadBytes: ByteArray = CNXN_BANNER.toByteArray(StandardCharsets.US_ASCII)

        private const val POST_CNXN_VALIDATION_CMD = "echo ok"
        private const val VERSION = 0x01000001
        private const val VERSION_STLS = 0x01000000
        private const val MAX_DATA = 256 * 1024
        private const val AUTH_TOKEN = 1
        private const val AUTH_SIGNATURE = 2
        private const val AUTH_RSAPUBLICKEY = 3

        private const val TCP_KEEPIDLE = 4
        private const val TCP_KEEPINTVL = 5
        private const val TCP_KEEPCNT = 6

        private val SHA1_PKCS1_PREFIX = byteArrayOf(
            0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2B, 0x0E, 0x03, 0x02, 0x1A, 0x05, 0x00, 0x04, 0x14,
        )

        fun isRecoverableTransportError(error: Throwable?): Boolean {
            if (error == null) return false
            var current: Throwable? = error
            var depth = 0
            while (current != null && depth < 8) {
                if (current is AdbAuthRequiredException || current is CertificatePinMismatchException) {
                    return false
                }
                if (current is AdbTransportRetryableException ||
                    current is EOFException ||
                    current is SocketException ||
                    current is SocketTimeoutException
                ) {
                    return true
                }
                val msg = current.message?.lowercase(Locale.ROOT).orEmpty()
                if ("broken pipe" in msg ||
                    "connection reset" in msg ||
                    "socket closed" in msg ||
                    "eof" in msg ||
                    "epipe" in msg ||
                    "econnreset" in msg ||
                    "connection abort" in msg
                ) {
                    return true
                }
                current = current.cause
                depth++
            }
            return false
        }

        private fun configureTcpKeepAlive(socket: Socket) {
            runCatching { socket.keepAlive = true }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    ParcelFileDescriptor.fromSocket(socket)?.use { pfd ->
                        val fd = pfd.fileDescriptor
                        Os.setsockoptInt(fd, OsConstants.SOL_SOCKET, OsConstants.SO_KEEPALIVE, 1)
                        Os.setsockoptInt(fd, OsConstants.IPPROTO_TCP, TCP_KEEPIDLE, 10)
                        Os.setsockoptInt(fd, OsConstants.IPPROTO_TCP, TCP_KEEPINTVL, 3)
                        Os.setsockoptInt(fd, OsConstants.IPPROTO_TCP, TCP_KEEPCNT, 3)
                    }
                }
            }
        }

        fun connect(
            keys: AdbKeyVault.AdbKeys,
            host: String,
            port: Int,
            approvalWaitTimeoutMs: Int,
            hostPolicy: AdbHostPolicy = AdbHostPolicy.LocalOnly,
            trustPolicy: AdbServerTrustPolicy = AdbServerTrustPolicy.TrustLocalOnly,
            connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS,
            validateShellAfterConnect: Boolean = true,
            onAwaitingUserApproval: (() -> Unit)? = null,
        ): AdbConnection {
            if (!hostPolicy.isAllowed(host)) {
                throw SecurityException("Ligação ADB recusada pela política de anfitrião para: $host")
            }

            var lastError: Throwable? = null
            for (attempt in 0..1) {
                try {
                    return connectOnce(
                        keys = keys,
                        host = host,
                        port = port,
                        approvalWaitTimeoutMs = approvalWaitTimeoutMs,
                        hostPolicy = hostPolicy,
                        trustPolicy = trustPolicy,
                        connectTimeoutMs = connectTimeoutMs,
                        validateShellAfterConnect = validateShellAfterConnect,
                        onAwaitingUserApproval = onAwaitingUserApproval,
                    )
                } catch (err: Throwable) {
                    lastError = err
                    if (attempt == 0 && isRecoverableTransportError(err)) {
                        runCatching { Thread.sleep(150L) }
                        continue
                    }
                    throw err
                }
            }
            throw (lastError ?: IOException("Falha ao estabelecer ligação ADB a $host:$port"))
        }

        private fun connectOnce(
            keys: AdbKeyVault.AdbKeys,
            host: String,
            port: Int,
            approvalWaitTimeoutMs: Int,
            hostPolicy: AdbHostPolicy,
            trustPolicy: AdbServerTrustPolicy,
            connectTimeoutMs: Int,
            validateShellAfterConnect: Boolean,
            onAwaitingUserApproval: (() -> Unit)?,
        ): AdbConnection {
            val rawSocket = Socket()
            try {
                rawSocket.connect(InetSocketAddress(host, port), connectTimeoutMs)
                rawSocket.soTimeout = 8_000
                configureTcpKeepAlive(rawSocket)
            } catch (e: IOException) {
                runCatching { rawSocket.close() }
                throw IOException("Não foi possível ligar a $host:$port (${e.message})", e)
            }

            val connection = AdbConnection(rawSocket, host = host, port = port)
            try {
                connection.sendPacket(
                    command = CMD_CNXN,
                    arg0 = VERSION,
                    arg1 = MAX_DATA,
                    payload = cnxnPayloadBytes,
                )

                var signedOnce = false
                var offeredPublicKey = false

                while (true) {
                    val msg = try {
                        connection.readPacket()
                    } catch (e: EOFException) {
                        throw authExceptionForTimeoutOrClose(offeredPublicKey, signedOnce, e)
                    } catch (e: SocketTimeoutException) {
                        throw authExceptionForTimeoutOrClose(offeredPublicKey, signedOnce, e)
                    } catch (e: CertificatePinMismatchException) {
                        throw e
                    } catch (e: SSLException) {
                        throw AdbAuthRequiredException("Ligação TLS recusada: ${e.message}")
                    }

                    when (msg.command) {
                        CMD_CNXN -> {
                            connection.socket.soTimeout = 20_000
                            if (validateShellAfterConnect) {
                                val probe = try {
                                    connection.executeShell(POST_CNXN_VALIDATION_CMD).trim()
                                } catch (e: IOException) {
                                    throw AdbTransportRetryableException(
                                        "Validação pós-CNXN ('echo ok') falhou na sessão ADB.",
                                        e,
                                    )
                                }
                                if (!probe.contains("ok", ignoreCase = true)) {
                                    throw AdbTransportRetryableException(
                                        "Validação pós-CNXN ('echo ok') devolveu uma resposta inesperada.",
                                    )
                                }
                            }
                            return connection
                        }
                        CMD_STLS -> {
                            if (connection.usesTls) throw IOException("STLS repetido.")
                            connection.upgradeToTls(keys, host, port, hostPolicy, trustPolicy)
                            // Reenvia CNXN obrigatoriamente sobre a nova stream TLS 1.3
                            connection.sendPacket(
                                command = CMD_CNXN,
                                arg0 = VERSION,
                                arg1 = MAX_DATA,
                                payload = cnxnPayloadBytes,
                            )
                        }
                        CMD_AUTH -> {
                            if (msg.arg0 != AUTH_TOKEN) {
                                throw IOException("Tipo AUTH inesperado: ${msg.arg0}")
                            }
                            if (!signedOnce) {
                                connection.sendPacket(
                                    CMD_AUTH,
                                    AUTH_SIGNATURE,
                                    0,
                                    signToken(keys.privateKey, msg.data),
                                )
                                signedOnce = true
                            } else if (!offeredPublicKey && approvalWaitTimeoutMs > 0) {
                                val pubKeyBytes = AdbKeyVault.encodeAdbPublicKey(keys.publicKey, keys.label)
                                connection.sendPacket(CMD_AUTH, AUTH_RSAPUBLICKEY, 0, pubKeyBytes)
                                offeredPublicKey = true
                                onAwaitingUserApproval?.invoke()
                                connection.socket.soTimeout = approvalWaitTimeoutMs
                            } else {
                                throw AdbAuthRequiredException("Pedido de autorização RSA não aceite.")
                            }
                        }
                        else -> throw IOException("Resposta ADB inesperada: ${msg.command}")
                    }
                }
            } catch (e: Throwable) {
                connection.close()
                throw e
            }
        }

        private fun authExceptionForTimeoutOrClose(
            offeredPublicKey: Boolean,
            signedOnce: Boolean,
            cause: IOException,
        ): IOException {
            return if (offeredPublicKey || signedOnce) {
                AdbAuthRequiredException("Autorização RSA pendente ou recusada: ${cause.message}")
            } else {
                IOException("O daemon ADB não respondeu.", cause)
            }
        }

        private fun signToken(privateKey: PrivateKey, token: ByteArray): ByteArray {
            val keySizeBytes = ((privateKey as? RSAPrivateKey)?.modulus?.bitLength()?.plus(7)?.div(8)) ?: 256
            val block = ByteArray(keySizeBytes)
            block[1] = 1
            val separator = block.size - SHA1_PKCS1_PREFIX.size - token.size - 1
            for (i in 2 until separator) {
                block[i] = 0xFF.toByte()
            }
            System.arraycopy(SHA1_PKCS1_PREFIX, 0, block, separator + 1, SHA1_PKCS1_PREFIX.size)
            System.arraycopy(token, 0, block, separator + 1 + SHA1_PKCS1_PREFIX.size, token.size)

            val cipher = Cipher.getInstance("RSA/ECB/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, privateKey)
            return cipher.doFinal(block)
        }
    }
}
