package io.pureg.adb

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

enum class AdbConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    AWAITING_AUTHORIZATION,
    CONNECTED,
}

data class AdbTarget(
    val host: String,
    val port: Int,
    val expectedServerCertSha256: String? = null,
)

/**
 * Gestor reutilizável de sessões ADB TCP/TLS com pool de socket, libertação por inatividade,
 * descoberta ativa de portas candidatas, retry em erros recuperáveis de transporte,
 * políticas de host ([AdbHostPolicy]) e confiança TLS ([AdbServerTrustPolicy]).
 */
class AdbSessionManager(
    context: Context,
    private val hostPolicy: AdbHostPolicy,
    keyLabel: String = AdbKeyVault.DEFAULT_TV_KEY_LABEL,
    private val idleSocketTimeoutMs: Long = DEFAULT_IDLE_SOCKET_TIMEOUT_MS,
) : Closeable {

    private val appContext = context.applicationContext
    val keyVault = AdbKeyVault(appContext, keyLabel = keyLabel)
    val discoverer = AdbMdnsDiscoverer(appContext)

    private val idleScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val connectionMutex = Mutex()

    private val _status = MutableStateFlow(AdbConnectionStatus.DISCONNECTED)
    val status: StateFlow<AdbConnectionStatus> = _status.asStateFlow()

    private val _activeEndpoint = MutableStateFlow<String?>(null)
    val activeEndpoint: StateFlow<String?> = _activeEndpoint.asStateFlow()

    private val _activeTarget = MutableStateFlow<AdbTarget?>(null)
    val activeTarget: StateFlow<AdbTarget?> = _activeTarget.asStateFlow()

    private val _probedTlsPort = MutableStateFlow<Int?>(null)
    val probedTlsPort: StateFlow<Int?> = _probedTlsPort.asStateFlow()

    @Volatile
    var lastConnectionError: String? = null
        private set

    private var pooledConnection: AdbConnection? = null
    private var idleReleaseJob: Job? = null

    fun keyFingerprint(): String = keyVault.shortSha256Fingerprint()

    suspend fun loadOrCreateKeyFingerprint(): String = withContext(Dispatchers.IO) {
        keyVault.getOrCreateSha256Fingerprint()
    }

    suspend fun discoverWirelessPorts(timeoutMs: Long = 2_500L): AdbMdnsDiscoverer.DiscoveredWirelessPorts {
        return withContext(Dispatchers.IO) {
            discoverer.discoverWirelessPorts(timeoutMs = timeoutMs, hostPolicy = hostPolicy)
        }
    }

    suspend fun discoverTlsConnectEndpointsForHost(
        host: String? = null,
        timeoutMs: Long = 3_500L,
    ): List<AdbMdnsDiscoverer.DiscoveredEndpoint> = withContext(Dispatchers.IO) {
        discoverer.discoverTlsConnectEndpointsForHost(
            host = host,
            timeoutMs = timeoutMs,
            hostPolicy = hostPolicy,
        )
    }

    suspend fun pairWireless(
        host: String,
        port: Int,
        pairingCode: String,
        trustPolicy: AdbServerTrustPolicy = defaultTrustPolicy(expectedSha256 = null),
    ): PairingResult = withContext(Dispatchers.IO) {
        val keys = keyVault.getOrCreateKeys()
        AdbWirelessPairingClient.pair(
            keys = keys,
            host = host,
            port = port,
            pairingCode = pairingCode,
            hostPolicy = hostPolicy,
            trustPolicy = trustPolicy,
        )
    }

    suspend fun connect(
        target: AdbTarget,
        approvalWaitTimeoutMs: Int = DEFAULT_APPROVAL_WAIT_TIMEOUT_MS,
        onConnected: (suspend (AdbConnection) -> Unit)? = null,
    ): AdbConnectionStatus = connectCandidates(
        candidates = listOf(target),
        approvalWaitTimeoutMs = approvalWaitTimeoutMs,
        fallbackMdnsDiscovery = false,
        onConnected = onConnected,
    )

    suspend fun connectCandidates(
        candidates: List<AdbTarget>,
        approvalWaitTimeoutMs: Int = DEFAULT_APPROVAL_WAIT_TIMEOUT_MS,
        fallbackMdnsDiscovery: Boolean = false,
        onConnected: (suspend (AdbConnection) -> Unit)? = null,
    ): AdbConnectionStatus = withContext(Dispatchers.IO) {
        connectionMutex.withLock {
            connectCandidatesLocked(
                candidates = candidates,
                approvalWaitTimeoutMs = approvalWaitTimeoutMs,
                fallbackMdnsDiscovery = fallbackMdnsDiscovery,
                onConnected = onConnected,
            )
        }
    }

    suspend fun executeShell(
        shellCommand: String,
        reconnectCandidates: List<AdbTarget>? = null,
        fallbackMdnsDiscovery: Boolean = false,
        approvalWaitTimeoutMs: Int = DEFAULT_APPROVAL_WAIT_TIMEOUT_MS,
        onConnected: (suspend (AdbConnection) -> Unit)? = null,
        allowReconnect: Boolean = true,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = shellCommand.trim()
            require(trimmed.isNotEmpty() && '\u0000' !in trimmed && '\n' !in trimmed && '\r' !in trimmed) {
                "Comando shell inválido."
            }
            require(isAllowedShellCommand(trimmed)) {
                "Comandos pm uninstall são bloqueados exceto na forma reversível pm uninstall -k --user 0 <pkg>."
            }

            connectionMutex.withLock {
                executeWithTransportRetryLocked(
                    reconnectCandidates = reconnectCandidates,
                    fallbackMdnsDiscovery = fallbackMdnsDiscovery,
                    approvalWaitTimeoutMs = approvalWaitTimeoutMs,
                    onConnected = onConnected,
                    allowReconnect = allowReconnect,
                ) { conn ->
                    conn.executeShell(trimmed)
                }
            }
        }
    }

    suspend fun executeExecBytes(
        command: String,
        maxBytes: Int = 12 * 1024 * 1024,
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = command.trim()
            if (trimmed.isEmpty()) throw IllegalArgumentException("Comando ADB vazio.")
            connectionMutex.withLock {
                executeWithTransportRetryLocked(
                    reconnectCandidates = null,
                    fallbackMdnsDiscovery = false,
                    approvalWaitTimeoutMs = DEFAULT_APPROVAL_WAIT_TIMEOUT_MS,
                    onConnected = null,
                ) { conn ->
                    conn.executeExecBytes(trimmed, maxBytes = maxBytes)
                }
            }
        }
    }

    suspend fun pushFile(
        remotePath: String,
        inputStream: InputStream,
        totalBytes: Long,
        mode: Int = AdbSyncProtocol.DEFAULT_FILE_MODE,
        onProgress: ((bytesSent: Long, totalBytes: Long) -> Unit)? = null,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            connectionMutex.withLock {
                val keys = keyVault.getOrCreateKeys()
                val conn = ensurePooledConnectionLocked(
                    keys = keys,
                    reconnectCandidates = null,
                    fallbackMdnsDiscovery = false,
                    approvalWaitTimeoutMs = DEFAULT_APPROVAL_WAIT_TIMEOUT_MS,
                    onConnected = null,
                )
                try {
                    conn.pushStream(
                        remotePath = remotePath,
                        inputStream = inputStream,
                        totalBytes = totalBytes,
                        mode = mode,
                        onProgress = onProgress,
                    )
                    scheduleIdleReleaseLocked()
                } catch (pinErr: CertificatePinMismatchException) {
                    closePooledConnectionLocked()
                    _status.value = AdbConnectionStatus.DISCONNECTED
                    throw pinErr
                } catch (e: IOException) {
                    closePooledConnectionLocked()
                    _status.value = AdbConnectionStatus.DISCONNECTED
                    lastConnectionError = e.message
                    throw e
                }
            }
        }
    }

    suspend fun listDirectory(remotePath: String): Result<List<RemoteFileEntry>> =
        withContext(Dispatchers.IO) {
            runCatching {
                connectionMutex.withLock {
                    executeWithTransportRetryLocked(
                        reconnectCandidates = null,
                        fallbackMdnsDiscovery = false,
                        approvalWaitTimeoutMs = DEFAULT_APPROVAL_WAIT_TIMEOUT_MS,
                        onConnected = null,
                    ) { conn ->
                        try {
                            conn.listDirectory(remotePath, useLis2 = true)
                        } catch (first: IOException) {
                            conn.listDirectory(remotePath, useLis2 = false)
                        }
                    }
                }
            }
        }

    suspend fun statPath(remotePath: String): Result<RemoteFileStat> =
        withContext(Dispatchers.IO) {
            runCatching {
                connectionMutex.withLock {
                    executeWithTransportRetryLocked(
                        reconnectCandidates = null,
                        fallbackMdnsDiscovery = false,
                        approvalWaitTimeoutMs = DEFAULT_APPROVAL_WAIT_TIMEOUT_MS,
                        onConnected = null,
                    ) { conn ->
                        try {
                            conn.statPath(remotePath, useSta2 = true)
                        } catch (first: IOException) {
                            conn.statPath(remotePath, useSta2 = false)
                        }
                    }
                }
            }
        }

    suspend fun pullFile(
        remotePath: String,
        outputStream: OutputStream,
        totalBytes: Long = 0L,
        onProgress: ((bytesReceived: Long, totalBytes: Long) -> Unit)? = null,
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            connectionMutex.withLock {
                val keys = keyVault.getOrCreateKeys()
                val conn = ensurePooledConnectionLocked(
                    keys = keys,
                    reconnectCandidates = null,
                    fallbackMdnsDiscovery = false,
                    approvalWaitTimeoutMs = DEFAULT_APPROVAL_WAIT_TIMEOUT_MS,
                    onConnected = null,
                )
                try {
                    val received = conn.pullStream(
                        remotePath = remotePath,
                        outputStream = outputStream,
                        totalBytes = totalBytes,
                        onProgress = onProgress,
                    )
                    scheduleIdleReleaseLocked()
                    received
                } catch (pinErr: CertificatePinMismatchException) {
                    closePooledConnectionLocked()
                    _status.value = AdbConnectionStatus.DISCONNECTED
                    throw pinErr
                } catch (e: IOException) {
                    closePooledConnectionLocked()
                    _status.value = AdbConnectionStatus.DISCONNECTED
                    lastConnectionError = e.message
                    throw e
                }
            }
        }
    }

    suspend fun releaseConnection() {
        withContext(Dispatchers.IO) {
            connectionMutex.withLock {
                closePooledConnectionLocked()
                _activeEndpoint.value = null
                _status.value = AdbConnectionStatus.DISCONNECTED
            }
        }
    }

    override fun close() {
        idleReleaseJob?.cancel()
        idleReleaseJob = null
        runCatching { pooledConnection?.close() }
        pooledConnection = null
        idleScope.cancel()
    }

    private suspend fun <T> executeWithTransportRetryLocked(
        reconnectCandidates: List<AdbTarget>?,
        fallbackMdnsDiscovery: Boolean,
        approvalWaitTimeoutMs: Int,
        onConnected: (suspend (AdbConnection) -> Unit)?,
        allowReconnect: Boolean = true,
        operation: (AdbConnection) -> T,
    ): T {
        val keys = keyVault.getOrCreateKeys()
        val conn = ensurePooledConnectionLocked(
            keys = keys,
            reconnectCandidates = reconnectCandidates,
            fallbackMdnsDiscovery = fallbackMdnsDiscovery,
            approvalWaitTimeoutMs = approvalWaitTimeoutMs,
            onConnected = onConnected,
            allowReconnect = allowReconnect,
        )
        return try {
            val out = operation(conn)
            scheduleIdleReleaseLocked()
            out
        } catch (authErr: AdbAuthRequiredException) {
            closePooledConnectionLocked()
            _status.value = AdbConnectionStatus.AWAITING_AUTHORIZATION
            throw authErr
        } catch (pinErr: CertificatePinMismatchException) {
            closePooledConnectionLocked()
            _status.value = AdbConnectionStatus.DISCONNECTED
            throw pinErr
        } catch (ioErr: IOException) {
            closePooledConnectionLocked()
            if (!allowReconnect) {
                lastConnectionError = ioErr.message
                _status.value = AdbConnectionStatus.DISCONNECTED
                throw IOException(lastConnectionError ?: "Ligação ADB perdida em modo passivo.", ioErr)
            }
            if (!AdbConnection.isRecoverableTransportError(ioErr)) {
                lastConnectionError = ioErr.message
            }
            val retryTargets = buildList {
                val active = _activeTarget.value
                if (active != null) add(active)
                val tlsPort = _probedTlsPort.value
                if (active != null && tlsPort != null && tlsPort != active.port) {
                    add(active.copy(port = tlsPort))
                }
                reconnectCandidates?.forEach { if (it !in this) add(it) }
            }
            val reconnectedStatus = if (retryTargets.isNotEmpty() || fallbackMdnsDiscovery) {
                connectCandidatesLocked(
                    candidates = retryTargets,
                    approvalWaitTimeoutMs = approvalWaitTimeoutMs,
                    fallbackMdnsDiscovery = fallbackMdnsDiscovery,
                    onConnected = onConnected,
                )
            } else {
                AdbConnectionStatus.DISCONNECTED
            }
            if (reconnectedStatus != AdbConnectionStatus.CONNECTED) {
                _activeTarget.value = null
                _activeEndpoint.value = null
                _status.value = reconnectedStatus
                throw IOException(lastConnectionError ?: "Motor ADB desligado.", ioErr)
            }
            val retryConn = pooledConnection ?: throw IOException("Ligação ADB indisponível.", ioErr)
            val out = operation(retryConn)
            scheduleIdleReleaseLocked()
            out
        }
    }

    private suspend fun connectCandidatesLocked(
        candidates: List<AdbTarget>,
        approvalWaitTimeoutMs: Int,
        fallbackMdnsDiscovery: Boolean,
        onConnected: (suspend (AdbConnection) -> Unit)? = null,
    ): AdbConnectionStatus {
        _status.value = AdbConnectionStatus.CONNECTING
        val keys = keyVault.getOrCreateKeys()

        val uniqueCandidates = LinkedHashSet<AdbTarget>(candidates)
        var sawAwaitingAuth = false

        for (target in uniqueCandidates) {
            val result = tryConnectAndProbeLocked(keys, target, approvalWaitTimeoutMs, onConnected)
            if (result == AdbConnectionStatus.CONNECTED) return AdbConnectionStatus.CONNECTED
            if (result == AdbConnectionStatus.AWAITING_AUTHORIZATION) sawAwaitingAuth = true
        }

        if (fallbackMdnsDiscovery) {
            val mdnsEndpoints = discoverer.probeConnectEndpoints(hostPolicy = hostPolicy)
            for (ep in mdnsEndpoints) {
                val target = AdbTarget(host = ep.host, port = ep.port)
                if (target in uniqueCandidates) continue
                val result = tryConnectAndProbeLocked(keys, target, approvalWaitTimeoutMs, onConnected)
                if (result == AdbConnectionStatus.CONNECTED) return AdbConnectionStatus.CONNECTED
                if (result == AdbConnectionStatus.AWAITING_AUTHORIZATION) sawAwaitingAuth = true
            }
        }

        closePooledConnectionLocked()
        val finalStatus = if (sawAwaitingAuth) {
            AdbConnectionStatus.AWAITING_AUTHORIZATION
        } else {
            AdbConnectionStatus.DISCONNECTED
        }
        _activeTarget.value = null
        _activeEndpoint.value = null
        _status.value = finalStatus
        return finalStatus
    }

    private suspend fun ensurePooledConnectionLocked(
        keys: AdbKeyVault.AdbKeys,
        reconnectCandidates: List<AdbTarget>?,
        fallbackMdnsDiscovery: Boolean,
        approvalWaitTimeoutMs: Int,
        onConnected: (suspend (AdbConnection) -> Unit)?,
        allowReconnect: Boolean = true,
    ): AdbConnection {
        val existing = pooledConnection
        if (existing != null && existing.isAlive()) {
            return existing
        }
        closePooledConnectionLocked()
        if (!allowReconnect) {
            _status.value = AdbConnectionStatus.DISCONNECTED
            throw IOException(lastConnectionError ?: "Ligação ADB indisponível em modo passivo.")
        }
        val target = _activeTarget.value
        if (target != null) {
            val reconnected = try {
                AdbConnection.connect(
                    keys = keys,
                    host = target.host,
                    port = target.port,
                    approvalWaitTimeoutMs = 0,
                    hostPolicy = hostPolicy,
                    trustPolicy = defaultTrustPolicy(target.expectedServerCertSha256),
                )
            } catch (pinErr: CertificatePinMismatchException) {
                throw pinErr
            } catch (_: Throwable) {
                null
            }
            if (reconnected != null) {
                pooledConnection = reconnected
                _status.value = AdbConnectionStatus.CONNECTED
                _activeEndpoint.value = "${target.host}:${target.port}"
                probeTlsPortFromSessionLocked(reconnected)
                return reconnected
            }
        }
        val candidates = reconnectCandidates ?: buildList {
            if (target != null) add(target)
            val tlsPort = _probedTlsPort.value
            if (target != null && tlsPort != null && tlsPort != target.port) {
                add(target.copy(port = tlsPort))
            }
        }
        val status = if (candidates.isNotEmpty() || fallbackMdnsDiscovery) {
            connectCandidatesLocked(
                candidates = candidates,
                approvalWaitTimeoutMs = approvalWaitTimeoutMs,
                fallbackMdnsDiscovery = fallbackMdnsDiscovery,
                onConnected = onConnected,
            )
        } else {
            AdbConnectionStatus.DISCONNECTED
        }
        if (status != AdbConnectionStatus.CONNECTED) {
            throw IOException(lastConnectionError ?: "Motor ADB desligado.")
        }
        return pooledConnection ?: throw IOException("Motor ADB desligado.")
    }

    private suspend fun tryConnectAndProbeLocked(
        keys: AdbKeyVault.AdbKeys,
        target: AdbTarget,
        approvalWaitTimeoutMs: Int,
        onConnected: (suspend (AdbConnection) -> Unit)?,
    ): AdbConnectionStatus {
        return try {
            val conn = AdbConnection.connect(
                keys = keys,
                host = target.host,
                port = target.port,
                approvalWaitTimeoutMs = approvalWaitTimeoutMs,
                hostPolicy = hostPolicy,
                trustPolicy = defaultTrustPolicy(target.expectedServerCertSha256),
                onAwaitingUserApproval = {
                    _status.value = AdbConnectionStatus.AWAITING_AUTHORIZATION
                },
            )
            try {
                onConnected?.invoke(conn)
            } catch (e: Throwable) {
                conn.close()
                throw e
            }
            closePooledConnectionLocked()
            pooledConnection = conn
            probeTlsPortFromSessionLocked(conn)
            val resolvedTarget = target.copy(
                expectedServerCertSha256 = target.expectedServerCertSha256 ?: conn.serverCertSha256,
            )
            _activeTarget.value = resolvedTarget
            _activeEndpoint.value = "${resolvedTarget.host}:${resolvedTarget.port}"
            _status.value = AdbConnectionStatus.CONNECTED
            lastConnectionError = null
            scheduleIdleReleaseLocked()
            AdbConnectionStatus.CONNECTED
        } catch (pinErr: CertificatePinMismatchException) {
            closePooledConnectionLocked()
            _status.value = AdbConnectionStatus.DISCONNECTED
            lastConnectionError = pinErr.message
            throw pinErr
        } catch (authErr: AdbAuthRequiredException) {
            lastConnectionError = authErr.message
            AdbConnectionStatus.AWAITING_AUTHORIZATION
        } catch (ioErr: IOException) {
            lastConnectionError = ioErr.message
            AdbConnectionStatus.DISCONNECTED
        } catch (secErr: SecurityException) {
            lastConnectionError = secErr.message
            AdbConnectionStatus.DISCONNECTED
        }
    }

    private fun probeTlsPortFromSessionLocked(conn: AdbConnection) {
        val raw = runCatching { conn.executeShell("getprop $PROP_SERVICE_ADB_TLS_PORT") }.getOrNull()
        val parsed = raw?.trim()?.toIntOrNull()?.takeIf { it in 1..65535 }
        if (parsed != null) {
            _probedTlsPort.value = parsed
        }
    }

    private fun closePooledConnectionLocked() {
        idleReleaseJob?.cancel()
        idleReleaseJob = null
        runCatching { pooledConnection?.close() }
        pooledConnection = null
    }

    private fun scheduleIdleReleaseLocked() {
        idleReleaseJob?.cancel()
        idleReleaseJob = idleScope.launch {
            delay(idleSocketTimeoutMs)
            connectionMutex.withLock {
                closePooledConnectionLocked()
            }
        }
    }

    private fun defaultTrustPolicy(expectedSha256: String?): AdbServerTrustPolicy {
        return when (hostPolicy) {
            AdbHostPolicy.LocalOnly -> AdbServerTrustPolicy.TrustLocalOnly
            AdbHostPolicy.PrivateLanOnly -> AdbServerTrustPolicy.TofuCertificatePinning(
                expectedSha256 = expectedSha256,
            )
        }
    }

    companion object {
        const val PROP_SERVICE_ADB_TLS_PORT = "service.adb.tls.port"
        const val DEFAULT_APPROVAL_WAIT_TIMEOUT_MS = 15_000
        const val DEFAULT_IDLE_SOCKET_TIMEOUT_MS = 25_000L

        private val ALLOWED_UNINSTALL_USER0_REGEX = Regex(
            "^pm uninstall -k --user 0 [a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$",
        )

        fun isAllowedShellCommand(command: String): Boolean {
            val trimmed = command.trim()
            if (trimmed.isEmpty() || '\u0000' in trimmed || '\n' in trimmed || '\r' in trimmed) {
                return false
            }
            if (!trimmed.startsWith("pm uninstall", ignoreCase = true)) return true
            return ALLOWED_UNINSTALL_USER0_REGEX.matches(trimmed)
        }

        /**
         * Constrói a lista ordenada e deduplicada de portas candidatas para ligar a um equipamento:
         * 1. Porta manual inserida pelo utilizador (`preferredPorts`), se especificada
         * 2. Endpoints mDNS ao vivo (`_adb-tls-connect._tcp` / `_adb._tcp`)
         * 3. Porta real guardada (`lastConnectPort`)
         * 4. Última porta TLS lida via `lastTlsPort` / `service.adb.tls.port`
         * 5. Fallback clássico `5555` (apenas como candidato de ligação, nunca persistido sem confirmar).
         */
        fun buildCandidateTargets(
            host: String,
            preferredPorts: List<Int> = emptyList(),
            liveMdnsPorts: List<Int> = emptyList(),
            savedConnectPort: Int? = null,
            savedTlsPort: Int? = null,
            expectedServerCertSha256: String? = null,
            includeDefault5555Fallback: Boolean = true,
        ): List<AdbTarget> {
            val ports = LinkedHashSet<Int>()
            preferredPorts.filter { it in 1..65535 }.forEach(ports::add)
            liveMdnsPorts.filter { it in 1..65535 }.forEach(ports::add)
            savedConnectPort?.takeIf { it in 1..65535 }?.let(ports::add)
            savedTlsPort?.takeIf { it in 1..65535 }?.let(ports::add)
            if (includeDefault5555Fallback) {
                ports.add(AdbMdnsDiscoverer.DEFAULT_ADB_PORT)
            }
            return ports.map { p ->
                AdbTarget(
                    host = host,
                    port = p,
                    expectedServerCertSha256 = expectedServerCertSha256,
                )
            }
        }
    }
}
