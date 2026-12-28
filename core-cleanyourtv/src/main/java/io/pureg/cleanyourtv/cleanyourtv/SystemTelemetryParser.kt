package io.pureg.cleanyourtv.cleanyourtv

import java.util.Locale

data class CpuStatSample(
    val totalTicks: Long,
    val idleTicks: Long,
)

data class MemorySnapshot(
    val totalBytes: Long,
    val availableBytes: Long,
    val usedBytes: Long,
    val cachedBytes: Long,
    val usedPercent: Float,
    val isFromAdb: Boolean,
)

data class StorageSnapshot(
    val totalBytes: Long,
    val availableBytes: Long,
    val usedBytes: Long,
    val usedPercent: Float,
)

data class RunningProcessInfo(
    val pid: Int,
    val rssKb: Long,
    val processName: String,
    val packageName: String,
) {
    val rssMb: Float
        get() = rssKb / 1024f
}

data class PackageProcessSummary(
    val packageName: String,
    val processCount: Int,
    val totalRssKb: Long,
) {
    val totalRssMb: Float
        get() = totalRssKb / 1024f
}

data class SystemTelemetrySnapshot(
    val timestampMillis: Long,
    val cpuPercent: Float? = null,
    val memory: MemorySnapshot? = null,
    val storage: StorageSnapshot? = null,
    val uptimeSeconds: Long? = null,
    val totalProcessCount: Int? = null,
    val processes: List<RunningProcessInfo> = emptyList(),
    val packageSummaries: Map<String, PackageProcessSummary> = emptyMap(),
    val isAdbConnected: Boolean = false,
)

data class TargetPackageImpact(
    val packageName: String,
    val wasRunningBefore: Boolean,
    val isRunningAfter: Boolean,
    val rssKbBefore: Long,
    val rssKbAfter: Long,
    val freedRssKb: Long,
) {
    val freedRssMb: Float
        get() = freedRssKb / 1024f
}

data class DebloatImpactReport(
    val timestampMillis: Long,
    val isRestoreOperation: Boolean,
    val targetImpacts: List<TargetPackageImpact>,
    val stoppedTargetCount: Int,
    val alreadyInactiveTargetCount: Int,
    val targetFreedRssKb: Long,
    val ramAvailableBeforeBytes: Long?,
    val ramAvailableAfterBytes: Long?,
    val ramAvailableDeltaBytes: Long?,
    val totalProcessesBefore: Int?,
    val totalProcessesAfter: Int?,
    val isMeasuredViaAdb: Boolean,
) {
    val targetFreedRssMb: Float
        get() = targetFreedRssKb / 1024f

    val ramAvailableDeltaMb: Float?
        get() = ramAvailableDeltaBytes?.let { it / (1024f * 1024f) }
}

/**
 * Parser puro e testável para telemetria real do kernel (`/proc/stat`, `/proc/meminfo`,
 * `/proc/uptime`, `ps`) e cálculo transparente de impacto «Antes → Depois».
 */
object SystemTelemetryParser {

    private val WHITESPACE_REGEX = Regex("\\s+")
    private val MEMINFO_LINE_REGEX = Regex("^([A-Za-z0-9_()]+):\\s+(\\d+)\\s*(kB)?", RegexOption.IGNORE_CASE)

    /**
     * Lê a linha agregada `cpu ` de `/proc/stat`.
     * Campos Linux: user nice system idle iowait irq softirq steal [guest guest_nice]
     */
    fun parseCpuStat(raw: String): CpuStatSample? {
        if (raw.isBlank()) return null
        val cpuLine = raw.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.startsWith("cpu ") || it.startsWith("cpu\t") }
            ?: return null

        val tokens = cpuLine.split(WHITESPACE_REGEX).drop(1)
        if (tokens.size < 4) return null
        val values = tokens.take(8).mapNotNull { it.toLongOrNull() }
        if (values.size < 4) return null

        val idle = values[3]
        val iowait = values.getOrElse(4) { 0L }
        val total = values.sum()
        if (total <= 0L) return null
        return CpuStatSample(
            totalTicks = total,
            idleTicks = idle + iowait,
        )
    }

    /**
     * Calcula a percentagem real de utilização de CPU (`0f..100f`) pelo delta entre duas amostras.
     * Protegido contra divisão por zero ou contadores fora de ordem.
     */
    fun computeCpuPercent(
        previous: CpuStatSample?,
        current: CpuStatSample?,
    ): Float? {
        if (previous == null || current == null) return null
        val deltaTotal = current.totalTicks - previous.totalTicks
        if (deltaTotal <= 0L) return null
        val deltaIdle = (current.idleTicks - previous.idleTicks).coerceAtLeast(0L)
        val deltaBusy = (deltaTotal - deltaIdle).coerceAtLeast(0L)
        val pct = (deltaBusy.toDouble() / deltaTotal.toDouble()) * 100.0
        return pct.toFloat().coerceIn(0f, 100f)
    }

    /**
     * Faz parse de `/proc/meminfo` extraindo `MemTotal`, `MemAvailable` e `Cached`.
     */
    fun parseMemInfo(raw: String): MemorySnapshot? {
        if (raw.isBlank()) return null
        var memTotalKb: Long? = null
        var memAvailableKb: Long? = null
        var memFreeKb: Long? = null
        var buffersKb = 0L
        var cachedKb = 0L

        for (line in raw.lineSequence()) {
            val match = MEMINFO_LINE_REGEX.find(line.trim()) ?: continue
            val key = match.groupValues[1]
            val valueKb = match.groupValues[2].toLongOrNull() ?: continue
            when (key) {
                "MemTotal" -> memTotalKb = valueKb
                "MemAvailable" -> memAvailableKb = valueKb
                "MemFree" -> memFreeKb = valueKb
                "Buffers" -> buffersKb = valueKb
                "Cached" -> cachedKb = valueKb
            }
        }

        val totalKb = memTotalKb?.takeIf { it > 0L } ?: return null
        val availKb = (memAvailableKb ?: ((memFreeKb ?: 0L) + buffersKb + cachedKb))
            .coerceIn(0L, totalKb)
        val totalBytes = totalKb * 1024L
        val availableBytes = availKb * 1024L
        val usedBytes = (totalBytes - availableBytes).coerceAtLeast(0L)
        val usedPercent = ((usedBytes.toDouble() / totalBytes.toDouble()) * 100.0)
            .toFloat()
            .coerceIn(0f, 100f)

        return MemorySnapshot(
            totalBytes = totalBytes,
            availableBytes = availableBytes,
            usedBytes = usedBytes,
            cachedBytes = cachedKb * 1024L,
            usedPercent = usedPercent,
            isFromAdb = true,
        )
    }

    /**
     * Constrói um [MemorySnapshot] a partir de valores locais (`ActivityManager.MemoryInfo`).
     */
    fun fromLocalMemory(totalBytes: Long, availableBytes: Long): MemorySnapshot? {
        if (totalBytes <= 0L) return null
        val safeAvail = availableBytes.coerceIn(0L, totalBytes)
        val usedBytes = (totalBytes - safeAvail).coerceAtLeast(0L)
        val usedPercent = ((usedBytes.toDouble() / totalBytes.toDouble()) * 100.0)
            .toFloat()
            .coerceIn(0f, 100f)
        return MemorySnapshot(
            totalBytes = totalBytes,
            availableBytes = safeAvail,
            usedBytes = usedBytes,
            cachedBytes = 0L,
            usedPercent = usedPercent,
            isFromAdb = false,
        )
    }

    /**
     * Constrói um [StorageSnapshot] a partir de bytes locais (`StatFs`).
     */
    fun fromStorageBytes(totalBytes: Long, availableBytes: Long): StorageSnapshot? {
        if (totalBytes <= 0L) return null
        val safeAvail = availableBytes.coerceIn(0L, totalBytes)
        val usedBytes = (totalBytes - safeAvail).coerceAtLeast(0L)
        val usedPercent = ((usedBytes.toDouble() / totalBytes.toDouble()) * 100.0)
            .toFloat()
            .coerceIn(0f, 100f)
        return StorageSnapshot(
            totalBytes = totalBytes,
            availableBytes = safeAvail,
            usedBytes = usedBytes,
            usedPercent = usedPercent,
        )
    }

    /**
     * Faz parse de `/proc/uptime` devolvendo o tempo de atividade em segundos inteiros.
     */
    fun parseUptimeSeconds(raw: String): Long? {
        val firstToken = raw.trim().split(WHITESPACE_REGEX).firstOrNull() ?: return null
        val seconds = firstToken.toDoubleOrNull() ?: return null
        if (seconds < 0.0) return null
        return seconds.toLong()
    }

    /**
     * Faz parse da saída de `ps -A -o PID,RSS,NAME` (e fallback para formato clássico `ps`).
     */
    fun parseProcessList(raw: String): List<RunningProcessInfo> {
        if (raw.isBlank()) return emptyList()
        val lines = raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
        if (lines.isEmpty()) return emptyList()

        val headerTokens = lines.first().split(WHITESPACE_REGEX).map { it.uppercase(Locale.ROOT) }
        val hasHeader = "PID" in headerTokens && ("RSS" in headerTokens || "NAME" in headerTokens || "ARGS" in headerTokens)

        val pidIndex = if (hasHeader) headerTokens.indexOf("PID").takeIf { it >= 0 } ?: 0 else 0
        val rssIndex = if (hasHeader) headerTokens.indexOf("RSS").takeIf { it >= 0 } ?: 1 else 1
        val nameIndex = if (hasHeader) {
            headerTokens.indexOfFirst { it == "NAME" || it == "ARGS" || it == "CMD" || it == "COMMAND" }
                .takeIf { it >= 0 }
                ?: (headerTokens.lastIndex)
        } else {
            2
        }

        val nameIsLastColumn = !hasHeader || nameIndex == headerTokens.lastIndex
        val dataLines = if (hasHeader) lines.drop(1) else lines
        val result = ArrayList<RunningProcessInfo>(dataLines.size)

        for (line in dataLines) {
            val cols = line.split(WHITESPACE_REGEX)
            val minCols = maxOf(pidIndex, rssIndex, nameIndex) + 1
            if (cols.size < minCols) continue
            val pid = cols[pidIndex].toIntOrNull() ?: continue
            val rssKb = cols[rssIndex].toLongOrNull() ?: continue
            val processName = (if (nameIsLastColumn) cols.last() else cols[nameIndex]).trim()
            if (processName.isEmpty()) continue
            val packageName = extractPackageName(processName)
            result.add(
                RunningProcessInfo(
                    pid = pid,
                    rssKb = rssKb.coerceAtLeast(0L),
                    processName = processName,
                    packageName = packageName,
                ),
            )
        }
        return result
    }

    /**
     * Agrupa processos em execução por `packageName`, somando RSS e contagem de processos.
     */
    fun summarizePackages(processes: List<RunningProcessInfo>): Map<String, PackageProcessSummary> {
        if (processes.isEmpty()) return emptyMap()
        val grouped = LinkedHashMap<String, MutableList<RunningProcessInfo>>()
        for (proc in processes) {
            if ('.' !in proc.packageName) continue
            grouped.getOrPut(proc.packageName) { mutableListOf() }.add(proc)
        }
        return grouped.mapValues { (pkg, list) ->
            PackageProcessSummary(
                packageName = pkg,
                processCount = list.size,
                totalRssKb = list.sumOf { it.rssKb },
            )
        }
    }

    /**
     * Produz o relatório transparente «Antes → Depois» sem falsificar ganhos:
     * - Apps que já estavam inativas antes registam `wasRunningBefore = false` e `freedRssKb = 0`;
     * - Apps ativas encerradas registam os MB RSS realmente libertados;
     * - A variação de RAM disponível global (`ramAvailableDeltaBytes`) é preservada com sinal real (+ ou -).
     */
    fun buildDebloatImpactReport(
        before: SystemTelemetrySnapshot?,
        after: SystemTelemetrySnapshot?,
        targetPackages: Collection<String>,
        isRestoreOperation: Boolean,
        timestampMillis: Long = System.currentTimeMillis(),
    ): DebloatImpactReport {
        val uniqueTargets = targetPackages
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

        val impacts = uniqueTargets.map { pkg ->
            val beforeSummary = before?.packageSummaries?.get(pkg)
            val afterSummary = after?.packageSummaries?.get(pkg)
            val wasRunning = (beforeSummary?.processCount ?: 0) > 0
            val isRunningAfter = (afterSummary?.processCount ?: 0) > 0
            val rssBefore = beforeSummary?.totalRssKb ?: 0L
            val rssAfter = afterSummary?.totalRssKb ?: 0L
            val freed = if (!isRestoreOperation && wasRunning) {
                (rssBefore - rssAfter).coerceAtLeast(0L)
            } else {
                0L
            }
            TargetPackageImpact(
                packageName = pkg,
                wasRunningBefore = wasRunning,
                isRunningAfter = isRunningAfter,
                rssKbBefore = rssBefore,
                rssKbAfter = rssAfter,
                freedRssKb = freed,
            )
        }

        val stoppedCount = impacts.count { it.wasRunningBefore && !it.isRunningAfter }
        val inactiveCount = impacts.count { !it.wasRunningBefore }
        val freedTotalKb = impacts.sumOf { it.freedRssKb }

        val ramBefore = before?.memory?.availableBytes
        val ramAfter = after?.memory?.availableBytes
        val ramDelta = if (ramBefore != null && ramAfter != null) {
            ramAfter - ramBefore
        } else {
            null
        }

        return DebloatImpactReport(
            timestampMillis = timestampMillis,
            isRestoreOperation = isRestoreOperation,
            targetImpacts = impacts,
            stoppedTargetCount = stoppedCount,
            alreadyInactiveTargetCount = inactiveCount,
            targetFreedRssKb = freedTotalKb,
            ramAvailableBeforeBytes = ramBefore,
            ramAvailableAfterBytes = ramAfter,
            ramAvailableDeltaBytes = ramDelta,
            totalProcessesBefore = before?.totalProcessCount,
            totalProcessesAfter = after?.totalProcessCount,
            isMeasuredViaAdb = before?.isAdbConnected == true && after?.isAdbConnected == true,
        )
    }

    /**
     * Formata tempo de atividade em texto curto legível (ex.: `2d 4h 15m`, `3h 12m`, `18m`).
     */
    fun formatUptime(seconds: Long): String {
        val safe = seconds.coerceAtLeast(0L)
        val days = safe / 86_400L
        val hours = (safe % 86_400L) / 3_600L
        val minutes = (safe % 3_600L) / 60L
        return when {
            days > 0L -> "${days}d ${hours}h ${minutes}m"
            hours > 0L -> "${hours}h ${minutes}m"
            else -> "${minutes}m"
        }
    }

    private fun extractPackageName(processName: String): String {
        val cleaned = processName.trim()
            .removePrefix("[")
            .removeSuffix("]")
        return cleaned.substringBefore(':')
    }
}
