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
import java.util.concurrent.atomic.AtomicLong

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

internal object LiveMonitorSamplePolicy {
    fun shouldAbortSample(adbStatus: AdbConnectionStatus, readFailed: Boolean = false): Boolean =
        adbStatus != AdbConnectionStatus.CONNECTED || readFailed

    fun shouldPublishSample(jobActive: Boolean, generationMatches: Boolean): Boolean =
        jobActive && generationMatches
}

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
    private val pollingGeneration = AtomicLong(0L)

    fun startPolling(adbEngine: LocalAdbEngine) {
        if (pollingJob?.isActive == true) return
        val generation = pollingGeneration.incrementAndGet()
        _uiState.update { it.copy(isSampling = true) }
        pollingJob = scope.launch {
            while (isActive && pollingGeneration.get() == generation) {
                val snapshot = sampleInternal(adbEngine, recordInHistory = true, readOnly = true)
                if (!LiveMonitorSamplePolicy.shouldPublishSample(
                        jobActive = isActive,
                        generationMatches = pollingGeneration.get() == generation,
                    )
                ) {
                    break
                }
                _uiState.update { current ->
                    val nextHistory = (current.history + TelemetryHistoryPoint(
                        timestampMillis = snapshot.timestampMillis,
                        cpuPercent = snapshot.cpuPercent,
                        ramPercent = snapshot.memory?.usedPercent,
                    )).takeLast(MAX_HISTORY_SAMPLES)
                    current.copy(
                        latest = snapshot,
                        history = nextHistory,
                    )
                }
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    fun stopPolling() {
        pollingGeneration.incrementAndGet()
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
        val snapshot = sampleInternal(adbEngine, recordInHistory = false, readOnly = false)
        _uiState.update { it.copy(latest = snapshot) }
        return snapshot
    }

    private suspend fun sampleInternal(
        adbEngine: LocalAdbEngine,
        recordInHistory: Boolean,
        readOnly: Boolean,
    ): SystemTelemetrySnapshot = sampleMutex.withLock {
        val now = System.currentTimeMillis()
        val storage = readLocalStorage()
        val localMemory = readLocalMemory()

        if (LiveMonitorSamplePolicy.shouldAbortSample(adbEngine.status.value)) {
            if (recordInHistory) {
                lastCpuSample = null
            }
            return@withLock localSnapshot(now, storage, localMemory)
        }

        val cpuRaw = readTelemetry(
            adbEngine = adbEngine,
            command = AdbCommandWhitelist.AllowedAdbCommand.ReadCpuStat,
            readOnly = readOnly,
        )
        if (cpuRaw == null) {
            if (recordInHistory) {
                lastCpuSample = null
            }
            return@withLock localSnapshot(now, storage, localMemory)
        }
        val currentCpu = SystemTelemetryParser.parseCpuStat(cpuRaw)
        val cpuPercent = SystemTelemetryParser.computeCpuPercent(lastCpuSample, currentCpu)
        if (currentCpu != null) {
            lastCpuSample = currentCpu
        }

        val memRaw = readTelemetry(
            adbEngine = adbEngine,
            command = AdbCommandWhitelist.AllowedAdbCommand.ReadMemoryInfo,
            readOnly = readOnly,
        )
        if (memRaw == null) {
            if (recordInHistory) {
                lastCpuSample = null
            }
            return@withLock localSnapshot(now, storage, localMemory)
        }
        val adbMemory = SystemTelemetryParser.parseMemInfo(memRaw) ?: localMemory

        val uptimeRaw = readTelemetry(
            adbEngine = adbEngine,
            command = AdbCommandWhitelist.AllowedAdbCommand.ReadUptime,
            readOnly = readOnly,
        )
        if (uptimeRaw == null) {
            if (recordInHistory) {
                lastCpuSample = null
            }
            return@withLock localSnapshot(now, storage, localMemory)
        }
        val uptimeSeconds = SystemTelemetryParser.parseUptimeSeconds(uptimeRaw)

        val psRaw = readTelemetry(
            adbEngine = adbEngine,
            command = AdbCommandWhitelist.AllowedAdbCommand.ReadRunningProcesses,
            readOnly = readOnly,
        )
        if (psRaw == null) {
            if (recordInHistory) {
                lastCpuSample = null
            }
            return@withLock localSnapshot(now, storage, localMemory)
        }
        var processes = SystemTelemetryParser.parseProcessList(psRaw)
        if (processes.isEmpty()) {
            val legacyRaw = readTelemetry(
                adbEngine = adbEngine,
                command = AdbCommandWhitelist.AllowedAdbCommand.ReadRunningProcessesLegacy,
                readOnly = readOnly,
            )
            if (legacyRaw == null) {
                if (recordInHistory) {
                    lastCpuSample = null
                }
                return@withLock localSnapshot(now, storage, localMemory)
            }
            processes = SystemTelemetryParser.parseProcessList(legacyRaw)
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

    private suspend fun readTelemetry(
        adbEngine: LocalAdbEngine,
        command: AdbCommandWhitelist.AllowedAdbCommand,
        readOnly: Boolean,
    ): String? {
        if (LiveMonitorSamplePolicy.shouldAbortSample(adbEngine.status.value)) return null
        val result = if (readOnly) {
            adbEngine.executeReadOnlyWhitelisted(command)
        } else {
            adbEngine.executeWhitelisted(command)
        }
        if (LiveMonitorSamplePolicy.shouldAbortSample(
                adbStatus = adbEngine.status.value,
                readFailed = result.isFailure,
            )
        ) {
            return null
        }
        return result.getOrNull()
    }

    private fun localSnapshot(
        now: Long,
        storage: StorageSnapshot?,
        localMemory: MemorySnapshot?,
    ): SystemTelemetrySnapshot {
        return SystemTelemetrySnapshot(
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
