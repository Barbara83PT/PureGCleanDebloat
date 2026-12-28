package io.pureg.cleanyourtv.ui

import android.app.ActivityManager
import android.content.Context
import android.os.Environment
import android.os.StatFs
import androidx.compose.runtime.Immutable
import io.pureg.cleanyourtv.adb.AdbCommandWhitelist
import io.pureg.cleanyourtv.adb.AdbConnectionStatus
import io.pureg.cleanyourtv.adb.LocalAdbEngine
import io.pureg.cleanyourtv.cleanyourtv.CpuStatSample
import io.pureg.cleanyourtv.cleanyourtv.MemorySnapshot
import io.pureg.cleanyourtv.cleanyourtv.StorageSnapshot
import io.pureg.cleanyourtv.cleanyourtv.SystemTelemetryParser
import io.pureg.cleanyourtv.cleanyourtv.SystemTelemetrySnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Immutable
data class TelemetryHistoryPoint(
    val timestampMillis: Long,
    val cpuPercent: Float?,
    val ramPercent: Float?,
)

@Immutable
data class LiveMonitorUiState(
    val latest: SystemTelemetrySnapshot? = null,
    val history: List<TelemetryHistoryPoint> = emptyList(),
    val isSampling: Boolean = false,
)

/**
 * Controlador de monitorização em tempo real com ciclo de vida seguro:
 * - Amostra a cada 2000 ms apenas quando [startPolling] está ativo (separador Monitor + RESUMED);
 * - Mantém histórico circular das últimas 30 amostras (~60 segundos);
 * - Sem ADB, mostra exclusivamente Memória e Armazenamento locais reais (nunca valores fictícios).
 */
class LiveSystemMonitorController(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sampleMutex = Mutex()

    private val _uiState = MutableStateFlow(LiveMonitorUiState())
    val uiState: StateFlow<LiveMonitorUiState> = _uiState.asStateFlow()

    private var pollingJob: Job? = null
    private var lastCpuSample: CpuStatSample? = null

    fun startPolling(adbEngine: LocalAdbEngine) {
        if (pollingJob?.isActive == true) return
        _uiState.update { it.copy(isSampling = true) }
        pollingJob = scope.launch {
            while (isActive) {
                val snapshot = sampleInternal(adbEngine, recordInHistory = true)
                _uiState.update { current ->
                    val nextHistory = (current.history + TelemetryHistoryPoint(
                        timestampMillis = snapshot.timestampMillis,
                        cpuPercent = snapshot.cpuPercent,
                        ramPercent = snapshot.memory?.usedPercent,
                    )).takeLast(MAX_HISTORY_SAMPLES)
                    current.copy(
                        latest = snapshot,
                        history = nextHistory,
                        isSampling = true,
                    )
                }
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    fun stopPolling() {
        pollingJob?.cancel()
        pollingJob = null
        _uiState.update { it.copy(isSampling = false) }
    }

    fun shutdown() {
        stopPolling()
        scope.cancel()
    }

    /**
     * Captura um snapshot pontual real (usado para o comparativo Antes → Depois no ecrã Limpar).
     */
    suspend fun captureSnapshot(adbEngine: LocalAdbEngine): SystemTelemetrySnapshot {
        val snapshot = sampleInternal(adbEngine, recordInHistory = false)
        _uiState.update { it.copy(latest = snapshot) }
        return snapshot
    }

    private suspend fun sampleInternal(
        adbEngine: LocalAdbEngine,
        recordInHistory: Boolean,
    ): SystemTelemetrySnapshot = sampleMutex.withLock {
        val now = System.currentTimeMillis()
        val storage = readLocalStorage()
        val localMemory = readLocalMemory()
        val adbConnected = adbEngine.status.value == AdbConnectionStatus.CONNECTED

        if (!adbConnected) {
            if (recordInHistory) {
                lastCpuSample = null
            }
            return@withLock SystemTelemetrySnapshot(
                timestampMillis = now,
                cpuPercent = null,
                memory = localMemory,
                storage = storage,
                uptimeSeconds = null,
                totalProcessCount = null,
                processes = emptyList(),
                packageSummaries = emptyMap(),
                isAdbConnected = false,
            )
        }

        val cpuRaw = adbEngine.executeWhitelisted(AdbCommandWhitelist.AllowedAdbCommand.ReadCpuStat)
            .getOrNull()
        val currentCpu = cpuRaw?.let { SystemTelemetryParser.parseCpuStat(it) }
        val cpuPercent = SystemTelemetryParser.computeCpuPercent(lastCpuSample, currentCpu)
        if (currentCpu != null) {
            lastCpuSample = currentCpu
        }

        val memRaw = adbEngine.executeWhitelisted(AdbCommandWhitelist.AllowedAdbCommand.ReadMemoryInfo)
            .getOrNull()
        val adbMemory = memRaw?.let { SystemTelemetryParser.parseMemInfo(it) } ?: localMemory

        val uptimeRaw = adbEngine.executeWhitelisted(AdbCommandWhitelist.AllowedAdbCommand.ReadUptime)
            .getOrNull()
        val uptimeSeconds = uptimeRaw?.let { SystemTelemetryParser.parseUptimeSeconds(it) }

        val psRaw = adbEngine.executeWhitelisted(AdbCommandWhitelist.AllowedAdbCommand.ReadRunningProcesses)
            .getOrNull()
        var processes = psRaw?.let { SystemTelemetryParser.parseProcessList(it) }.orEmpty()
        if (processes.isEmpty()) {
            val legacyRaw = adbEngine.executeWhitelisted(
                AdbCommandWhitelist.AllowedAdbCommand.ReadRunningProcessesLegacy,
            ).getOrNull()
            processes = legacyRaw?.let { SystemTelemetryParser.parseProcessList(it) }.orEmpty()
        }

        val summaries = SystemTelemetryParser.summarizePackages(processes)
        SystemTelemetrySnapshot(
            timestampMillis = now,
            cpuPercent = cpuPercent,
            memory = adbMemory,
            storage = storage,
            uptimeSeconds = uptimeSeconds,
            totalProcessCount = processes.size.takeIf { it > 0 },
            processes = processes,
            packageSummaries = summaries,
            isAdbConnected = true,
        )
    }

    private fun readLocalMemory(): MemorySnapshot? {
        return runCatching {
            val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                ?: return null
            val info = ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            SystemTelemetryParser.fromLocalMemory(
                totalBytes = info.totalMem,
                availableBytes = info.availMem,
            )
        }.getOrNull()
    }

    private fun readLocalStorage(): StorageSnapshot? {
        return runCatching {
            val statFs = StatFs(Environment.getDataDirectory().path)
            SystemTelemetryParser.fromStorageBytes(
                totalBytes = statFs.totalBytes,
                availableBytes = statFs.availableBytes,
            )
        }.getOrNull()
    }

    companion object {
        const val POLL_INTERVAL_MS = 2_000L
        const val MAX_HISTORY_SAMPLES = 30
    }
}
