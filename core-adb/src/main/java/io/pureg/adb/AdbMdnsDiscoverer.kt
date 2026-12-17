package io.pureg.adb

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.io.DataInputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

enum class AdbMdnsServiceKind(val serviceType: String) {
    TLS_CONNECT("_adb-tls-connect._tcp."),
    TCP_CONNECT("_adb._tcp."),
    TLS_PAIRING("_adb-tls-pairing._tcp."),
}

/**
 * Descobre serviços de Depuração sem fios Android 11+ via mDNS (`NsdManager`):
 * - `_adb-tls-connect._tcp.` para ligação TLS autenticada
 * - `_adb-tls-pairing._tcp.` para emparelhamento por código de 6 dígitos
 *
 * Suporta modo pontual (*oneshot*) para a versão TV ([AdbHostPolicy.LocalOnly]) e fluxo contínuo
 * reativo ([observeDevices]) para a versão telemóvel ([AdbHostPolicy.PrivateLanOnly]), usando
 * `registerServiceInfoCallback` em API 34+ com fallback sequencial para `resolveService` em API 26–33.
 */
class AdbMdnsDiscoverer(context: Context) {
    private val appContext = context.applicationContext

    data class DiscoveredEndpoint(
        val host: String,
        val port: Int,
        val serviceName: String = "",
        val serviceKind: AdbMdnsServiceKind = AdbMdnsServiceKind.TLS_CONNECT,
    )

    data class DiscoveredWirelessPorts(
        val connectPorts: List<Int>,
        val pairingPorts: List<Int>,
        val connectEndpoints: List<DiscoveredEndpoint> = emptyList(),
        val pairingEndpoints: List<DiscoveredEndpoint> = emptyList(),
    )

    fun discoverWirelessPorts(
        timeoutMs: Long = 2_500L,
        hostPolicy: AdbHostPolicy = AdbHostPolicy.LocalOnly,
    ): DiscoveredWirelessPorts {
        val connectEndpoints = discoverMdnsEndpoints(
            serviceKind = AdbMdnsServiceKind.TLS_CONNECT,
            timeoutMs = timeoutMs / 2,
            hostPolicy = hostPolicy,
        )
        val pairingEndpoints = discoverMdnsEndpoints(
            serviceKind = AdbMdnsServiceKind.TLS_PAIRING,
            timeoutMs = timeoutMs / 2,
            hostPolicy = hostPolicy,
        )
        return DiscoveredWirelessPorts(
            connectPorts = connectEndpoints.map { it.port }.distinct(),
            pairingPorts = pairingEndpoints.map { it.port }.distinct(),
            connectEndpoints = connectEndpoints,
            pairingEndpoints = pairingEndpoints,
        )
    }

    fun discoverTlsConnectEndpointsForHost(
        host: String? = null,
        timeoutMs: Long = 3_500L,
        hostPolicy: AdbHostPolicy = AdbHostPolicy.PrivateLanOnly,
    ): List<DiscoveredEndpoint> {
        val mdnsEndpoints = discoverMdnsEndpoints(
            serviceKind = AdbMdnsServiceKind.TLS_CONNECT,
            timeoutMs = timeoutMs,
            stopOnFirstMatch = !host.isNullOrBlank(),
            hostPolicy = hostPolicy,
        )
        return if (host.isNullOrBlank()) {
            mdnsEndpoints
        } else {
            mdnsEndpoints.filter { it.host == host }
        }
    }

    fun probeConnectEndpoints(
        timeoutMs: Long = 2_500L,
        hostPolicy: AdbHostPolicy = AdbHostPolicy.LocalOnly,
    ): List<DiscoveredEndpoint> {
        val mdnsEndpoints = discoverMdnsEndpoints(
            serviceKind = AdbMdnsServiceKind.TLS_CONNECT,
            timeoutMs = timeoutMs,
            stopOnFirstMatch = hostPolicy is AdbHostPolicy.LocalOnly,
            hostPolicy = hostPolicy,
        )
        val responding = ArrayList<DiscoveredEndpoint>(mdnsEndpoints.size * 2)
        for (ep in mdnsEndpoints) {
            if (hostPolicy is AdbHostPolicy.LocalOnly && isTlsConnectPortResponding(LOCALHOST, ep.port)) {
                responding.add(ep.copy(host = LOCALHOST))
            }
            if (ep.host != LOCALHOST && isTlsConnectPortResponding(ep.host, ep.port)) {
                responding.add(ep)
            }
        }
        return responding.distinctBy { "${it.host}:${it.port}" }
    }

    fun probeConnectPort(timeoutMs: Long = 2_500L): Int {
        return probeConnectEndpoints(timeoutMs, AdbHostPolicy.LocalOnly).firstOrNull()?.port ?: 0
    }

    /**
     * Observa continuamente serviços ADB anunciados por mDNS na rede local.
     */
    fun observeDevices(
        serviceKinds: Set<AdbMdnsServiceKind> = setOf(
            AdbMdnsServiceKind.TLS_CONNECT,
            AdbMdnsServiceKind.TCP_CONNECT,
            AdbMdnsServiceKind.TLS_PAIRING,
        ),
        hostPolicy: AdbHostPolicy = AdbHostPolicy.PrivateLanOnly,
    ): Flow<List<DiscoveredEndpoint>> = callbackFlow {
        val nsd = appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
        if (nsd == null || serviceKinds.isEmpty()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }

        val wifi = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val multicastLock = runCatching {
            wifi?.createMulticastLock("PureG-ADB-mDNS-Flow")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }.getOrNull()

        val localAddresses = collectLocalAddresses()
        val endpointsByKey = ConcurrentHashMap<String, DiscoveredEndpoint>()
        val discoveryListeners = ArrayList<NsdManager.DiscoveryListener>()
        val activeApi34Callbacks = ConcurrentHashMap<String, NsdManager.ServiceInfoCallback>()
        val resolveExecutor = NsdSafeExecutor()
        val discoveryClosed = AtomicBoolean(false)

        fun emitSnapshot() {
            val sorted = endpointsByKey.values.sortedWith(
                compareBy<DiscoveredEndpoint> { it.serviceKind.ordinal }
                    .thenBy { it.serviceName }
                    .thenBy { it.host }
                    .thenBy { it.port },
            )
            trySend(sorted)
        }

        for (kind in serviceKinds) {
            val listener = object : NsdManager.DiscoveryListener {
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
                override fun onDiscoveryStarted(serviceType: String) = Unit
                override fun onDiscoveryStopped(serviceType: String) = Unit

                override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                    if (discoveryClosed.get()) return
                    val key = "${kind.name}|${serviceInfo.serviceName}"
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        val cb = object : NsdManager.ServiceInfoCallback {
                            override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) = Unit
                            override fun onServiceUpdated(updated: NsdServiceInfo) {
                                if (discoveryClosed.get()) return
                                val resolved = pickAllowedEndpoint(
                                    addresses = updated.hostAddresses,
                                    port = updated.port,
                                    serviceName = updated.serviceName.orEmpty(),
                                    serviceKind = kind,
                                    hostPolicy = hostPolicy,
                                    localAddresses = localAddresses,
                                )
                                if (resolved != null) {
                                    endpointsByKey[key] = resolved
                                    emitSnapshot()
                                }
                            }

                            override fun onServiceLost() {
                                if (discoveryClosed.get()) return
                                endpointsByKey.remove(key)
                                emitSnapshot()
                            }

                            override fun onServiceInfoCallbackUnregistered() = Unit
                        }
                        activeApi34Callbacks.put(key, cb)?.let { previous ->
                            runCatching { nsd.unregisterServiceInfoCallback(previous) }
                        }
                        runCatching {
                            nsd.registerServiceInfoCallback(serviceInfo, resolveExecutor, cb)
                        }
                    } else {
                        resolveExecutor.execute {
                            if (discoveryClosed.get()) return@execute
                            val resolved = resolveServiceLegacy(
                                nsd = nsd,
                                serviceInfo = serviceInfo,
                                serviceKind = kind,
                                hostPolicy = hostPolicy,
                                localAddresses = localAddresses,
                                timeoutMs = 1_500L,
                            )
                            if (resolved != null) {
                                endpointsByKey[key] = resolved
                                emitSnapshot()
                            }
                        }
                    }
                }

                override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                    if (discoveryClosed.get()) return
                    val key = "${kind.name}|${serviceInfo.serviceName}"
                    endpointsByKey.remove(key)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        activeApi34Callbacks.remove(key)?.let { cb ->
                            runCatching { nsd.unregisterServiceInfoCallback(cb) }
                        }
                    }
                    emitSnapshot()
                }
            }
            discoveryListeners.add(listener)
            runCatching {
                nsd.discoverServices(kind.serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
            }
        }

        trySend(emptyList())

        awaitClose {
            if (!discoveryClosed.compareAndSet(false, true)) return@awaitClose
            resolveExecutor.shutdown()
            discoveryListeners.forEach { listener ->
                runCatching { nsd.stopServiceDiscovery(listener) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                activeApi34Callbacks.values.forEach { cb ->
                    runCatching { nsd.unregisterServiceInfoCallback(cb) }
                }
                activeApi34Callbacks.clear()
            }
            if (multicastLock?.isHeld == true) {
                runCatching { multicastLock.release() }
            }
        }
    }

    private fun discoverMdnsEndpoints(
        serviceKind: AdbMdnsServiceKind,
        timeoutMs: Long,
        stopOnFirstMatch: Boolean = false,
        hostPolicy: AdbHostPolicy = AdbHostPolicy.LocalOnly,
    ): List<DiscoveredEndpoint> {
        val nsd = appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return emptyList()
        val wifi = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val localAddresses = collectLocalAddresses()
        val multicastLock = runCatching {
            wifi?.createMulticastLock("PureGLauncher-ADB-mDNS")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }.getOrNull()

        val candidates = LinkedBlockingQueue<NsdServiceInfo>()
        val discoveredEndpoints = LinkedHashSet<DiscoveredEndpoint>()
        val discoveryStopped = AtomicBoolean(false)
        val listener = object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                discoveryStopped.set(true)
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                discoveryStopped.set(true)
            }
            override fun onDiscoveryStarted(serviceType: String) = Unit
            override fun onDiscoveryStopped(serviceType: String) {
                discoveryStopped.set(true)
            }
            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                candidates.offer(serviceInfo)
            }
            override fun onServiceLost(serviceInfo: NsdServiceInfo) = Unit
        }

        try {
            nsd.discoverServices(serviceKind.serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
            var deadline = System.currentTimeMillis() + timeoutMs.coerceAtLeast(800L)
            while (!discoveryStopped.get() && System.currentTimeMillis() < deadline) {
                val remaining = deadline - System.currentTimeMillis()
                if (remaining <= 0) break
                val info = candidates.poll(minOf(remaining, 250L), TimeUnit.MILLISECONDS) ?: continue
                val resolved = resolveServiceLegacy(
                    nsd = nsd,
                    serviceInfo = info,
                    serviceKind = serviceKind,
                    hostPolicy = hostPolicy,
                    localAddresses = localAddresses,
                    timeoutMs = minOf(1_200L, remaining),
                )
                if (resolved != null) {
                    discoveredEndpoints.add(resolved)
                    if (stopOnFirstMatch) break
                    deadline = minOf(deadline, System.currentTimeMillis() + 350L)
                }
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
        } finally {
            runCatching { nsd.stopServiceDiscovery(listener) }
            if (multicastLock?.isHeld == true) {
                runCatching { multicastLock.release() }
            }
        }
        return discoveredEndpoints.toList()
    }

    @Suppress("DEPRECATION")
    private fun resolveServiceLegacy(
        nsd: NsdManager,
        serviceInfo: NsdServiceInfo,
        serviceKind: AdbMdnsServiceKind,
        hostPolicy: AdbHostPolicy,
        localAddresses: Set<InetAddress>,
        timeoutMs: Long,
    ): DiscoveredEndpoint? {
        if (timeoutMs <= 0L) return null
        val resolvedRef = AtomicReference<DiscoveredEndpoint?>(null)
        val latch = CountDownLatch(1)
        runCatching {
            nsd.resolveService(
                serviceInfo,
                object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                        latch.countDown()
                    }
                    override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                        val host = serviceInfo.host
                        val endpoint = if (host != null) {
                            pickAllowedEndpoint(
                                addresses = listOf(host),
                                port = serviceInfo.port,
                                serviceName = serviceInfo.serviceName.orEmpty(),
                                serviceKind = serviceKind,
                                hostPolicy = hostPolicy,
                                localAddresses = localAddresses,
                            )
                        } else {
                            null
                        }
                        if (endpoint != null) {
                            resolvedRef.set(endpoint)
                        }
                        latch.countDown()
                    }
                },
            )
            latch.await(timeoutMs, TimeUnit.MILLISECONDS)
        }
        return resolvedRef.get()
    }

    private fun pickAllowedEndpoint(
        addresses: List<InetAddress>,
        port: Int,
        serviceName: String,
        serviceKind: AdbMdnsServiceKind,
        hostPolicy: AdbHostPolicy,
        localAddresses: Set<InetAddress>,
    ): DiscoveredEndpoint? {
        if (port !in 1..65535 || addresses.isEmpty()) return null
        val allowed = addresses.filter { addr ->
            hostPolicy.isAllowedAddress(addr, localAddresses)
        }
        if (allowed.isEmpty()) return null
        val chosen = allowed.firstOrNull { it is Inet4Address } ?: allowed.first()
        val hostStr = if (chosen.isLoopbackAddress) {
            LOCALHOST
        } else {
            chosen.hostAddress?.substringBefore('%') ?: LOCALHOST
        }
        return DiscoveredEndpoint(
            host = hostStr,
            port = port,
            serviceName = serviceName,
            serviceKind = serviceKind,
        )
    }

    private fun collectLocalAddresses(): Set<InetAddress> {
        return runCatching {
            NetworkInterface.getNetworkInterfaces()
                ?.toList()
                .orEmpty()
                .filter { it.isUp }
                .flatMap { it.inetAddresses.toList() }
                .toSet()
        }.getOrDefault(emptySet())
    }

    fun isTlsConnectPortResponding(host: String, port: Int): Boolean {
        val socket = Socket()
        return try {
            socket.connect(InetSocketAddress(host, port), 500)
            socket.soTimeout = 600
            val payload = AdbConnection.cnxnPayloadBytes
            var sum = 0
            for (b in payload) sum += b.toInt() and 0xFF
            val packet = ByteBuffer.allocate(24 + payload.size).order(ByteOrder.LITTLE_ENDIAN).apply {
                putInt(AdbConnection.CMD_CNXN)
                putInt(0x01000001)
                putInt(256 * 1024)
                putInt(payload.size)
                putInt(sum)
                putInt(AdbConnection.CMD_CNXN xor -1)
                put(payload)
            }
            socket.getOutputStream().write(packet.array())
            socket.getOutputStream().flush()

            val header = ByteArray(24)
            DataInputStream(socket.getInputStream()).readFully(header)
            val resp = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
            val cmd = resp.getInt()
            resp.getInt(); resp.getInt(); resp.getInt(); resp.getInt()
            val magic = resp.getInt()
            (cmd xor -1) == magic && cmd == AdbConnection.CMD_STLS
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            false
        } finally {
            runCatching { socket.close() }
        }
    }

    companion object {
        const val LOCALHOST = "127.0.0.1"
        const val DEFAULT_ADB_PORT = 5555

        /**
         * Extrai o identificador persistente `adb-...` a partir do nome de serviço mDNS.
         */
        fun extractDeviceGuidFromServiceName(serviceName: String): String? {
            val trimmed = serviceName.trim()
            if (trimmed.isEmpty()) return null
            return trimmed.substringBefore("._adb").takeIf { it.isNotBlank() }
        }
    }
}
