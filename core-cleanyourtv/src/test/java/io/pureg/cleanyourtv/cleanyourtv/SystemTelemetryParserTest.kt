package io.pureg.cleanyourtv.cleanyourtv

import io.pureg.cleanyourtv.adb.AdbCommandWhitelist
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemTelemetryParserTest {

    @Test
    fun `calcula percentagem real de CPU por delta de proc stat e protege contra divisao por zero ou delta negativo`() {
        val sample1Raw = """
            cpu  1000 100 400 8000 500 0 0 0 0 0
            cpu0 500 50 200 4000 250 0 0 0 0 0
        """.trimIndent()
        val sample2Raw = """
            cpu  1300 100 500 8500 600 0 0 0 0 0
            cpu0 650 50 250 4250 300 0 0 0 0 0
        """.trimIndent()

        val s1 = SystemTelemetryParser.parseCpuStat(sample1Raw)
        val s2 = SystemTelemetryParser.parseCpuStat(sample2Raw)
        assertNotNull(s1)
        assertNotNull(s2)

        // s1: total=10000, idle+iowait=8500; s2: total=11000, idle+iowait=9100
        // deltaTotal=1000, deltaIdle=600 -> deltaBusy=400 -> 40.0%
        val pct = SystemTelemetryParser.computeCpuPercent(s1, s2)
        assertNotNull(pct)
        assertEquals(40.0f, pct!!, 0.01f)

        // Protecao contra deltaTotal == 0 e delta negativo (contadores fora de ordem)
        assertNull(SystemTelemetryParser.computeCpuPercent(s1, s1))
        assertNull(SystemTelemetryParser.computeCpuPercent(s2, s1))
        assertNull(SystemTelemetryParser.computeCpuPercent(null, s2))
    }

    @Test
    fun `faz parse real de proc meminfo e uptime`() {
        val memInfoRaw = """
            MemTotal:        2097152 kB
            MemFree:          262144 kB
            MemAvailable:    1048576 kB
            Buffers:           32768 kB
            Cached:           524288 kB
        """.trimIndent()

        val mem = SystemTelemetryParser.parseMemInfo(memInfoRaw)
        assertNotNull(mem)
        assertEquals(2097152L * 1024L, mem!!.totalBytes)
        assertEquals(1048576L * 1024L, mem.availableBytes)
        assertEquals(1048576L * 1024L, mem.usedBytes)
        assertEquals(524288L * 1024L, mem.cachedBytes)
        assertEquals(50.0f, mem.usedPercent, 0.01f)
        assertTrue(mem.isFromAdb)

        val uptime = SystemTelemetryParser.parseUptimeSeconds("93725.42 184500.10")
        assertEquals(93725L, uptime)
        assertEquals("1d 2h 2m", SystemTelemetryParser.formatUptime(uptime!!))
    }

    @Test
    fun `faz parse de ps moderno e legado agrupando RSS por packageName`() {
        val modernPs = """
              PID   RSS NAME
             1024 45056 com.google.android.tvrecommendations
             1025 10240 com.google.android.tvrecommendations:remote
             2048 81920 com.netflix.ninja
             3000  4096 system_server
        """.trimIndent()

        val processes = SystemTelemetryParser.parseProcessList(modernPs)
        assertEquals(4, processes.size)

        val summaries = SystemTelemetryParser.summarizePackages(processes)
        assertEquals(2, summaries.size)
        val rec = summaries["com.google.android.tvrecommendations"]
        assertNotNull(rec)
        assertEquals(2, rec!!.processCount)
        assertEquals(55296L, rec.totalRssKb)
        assertEquals(54.0f, rec.totalRssMb, 0.01f)

        val legacyPs = """
            USER     PID   PPID  VSIZE  RSS     WCHAN    PC         NAME
            u0_a55   4100  500   120000 32768   ffffffff 00000000 S com.google.android.feedback
        """.trimIndent()
        val legacyProcs = SystemTelemetryParser.parseProcessList(legacyPs)
        assertEquals(1, legacyProcs.size)
        assertEquals(4100, legacyProcs.first().pid)
        assertEquals(32768L, legacyProcs.first().rssKb)
        assertEquals("com.google.android.feedback", legacyProcs.first().packageName)
    }

    @Test
    fun `relatorio Antes para Depois e honesto com apps ativas, inativas e delta negativo de RAM`() {
        val beforeProcs = listOf(
            RunningProcessInfo(101, 51200L, "com.google.android.tvrecommendations", "com.google.android.tvrecommendations"),
            RunningProcessInfo(102, 20480L, "com.android.systemui", "com.android.systemui"),
        )
        val afterProcs = listOf(
            RunningProcessInfo(102, 20480L, "com.android.systemui", "com.android.systemui"),
        )

        val before = SystemTelemetrySnapshot(
            timestampMillis = 1_000L,
            memory = SystemTelemetryParser.fromLocalMemory(
                totalBytes = 2L * 1024 * 1024 * 1024,
                availableBytes = 1000L * 1024 * 1024,
            ),
            totalProcessCount = 80,
            processes = beforeProcs,
            packageSummaries = SystemTelemetryParser.summarizePackages(beforeProcs),
            isAdbConnected = true,
        )
        // Simula RAM global ligeiramente menor depois (ex.: outro processo alocou RAM) — nunca falsificar
        val after = SystemTelemetrySnapshot(
            timestampMillis = 3_000L,
            memory = SystemTelemetryParser.fromLocalMemory(
                totalBytes = 2L * 1024 * 1024 * 1024,
                availableBytes = 985L * 1024 * 1024,
            ),
            totalProcessCount = 79,
            processes = afterProcs,
            packageSummaries = SystemTelemetryParser.summarizePackages(afterProcs),
            isAdbConnected = true,
        )

        val report = SystemTelemetryParser.buildDebloatImpactReport(
            before = before,
            after = after,
            targetPackages = listOf(
                "com.google.android.tvrecommendations",
                "com.google.android.feedback", // ja inativa antes
            ),
            isRestoreOperation = false,
            timestampMillis = 3_000L,
        )

        assertEquals(1, report.stoppedTargetCount)
        assertEquals(1, report.alreadyInactiveTargetCount)
        assertEquals(51200L, report.targetFreedRssKb)
        assertEquals(50.0f, report.targetFreedRssMb, 0.01f)
        assertEquals(-15L * 1024 * 1024, report.ramAvailableDeltaBytes)
        assertEquals(-15.0f, report.ramAvailableDeltaMb!!, 0.01f)
        assertEquals(80, report.totalProcessesBefore)
        assertEquals(79, report.totalProcessesAfter)

        val inactiveImpact = report.targetImpacts.first { it.packageName == "com.google.android.feedback" }
        assertFalse(inactiveImpact.wasRunningBefore)
        assertEquals(0L, inactiveImpact.freedRssKb)
    }

    @Test
    fun `whitelist permite apenas comandos read-only de telemetria e bloqueia shell arbitrario`() {
        val selfPkg = "io.pureg.cleandebloat"
        assertEquals(
            "cat /proc/stat",
            AdbCommandWhitelist.validateAndBuildShellCommand(
                AdbCommandWhitelist.AllowedAdbCommand.ReadCpuStat,
                selfPkg,
            ),
        )
        assertEquals(
            "cat /proc/meminfo",
            AdbCommandWhitelist.validateAndBuildShellCommand(
                AdbCommandWhitelist.AllowedAdbCommand.ReadMemoryInfo,
                selfPkg,
            ),
        )
        assertEquals(
            "cat /proc/uptime",
            AdbCommandWhitelist.validateAndBuildShellCommand(
                AdbCommandWhitelist.AllowedAdbCommand.ReadUptime,
                selfPkg,
            ),
        )
        assertEquals(
            "ps -A -o PID,RSS,NAME",
            AdbCommandWhitelist.validateAndBuildShellCommand(
                AdbCommandWhitelist.AllowedAdbCommand.ReadRunningProcesses,
                selfPkg,
            ),
        )
        assertEquals(
            "ps",
            AdbCommandWhitelist.validateAndBuildShellCommand(
                AdbCommandWhitelist.AllowedAdbCommand.ReadRunningProcessesLegacy,
                selfPkg,
            ),
        )

        assertTrue(AdbCommandWhitelist.isValidRawShellCommand("cat /proc/stat", selfPkg))
        assertTrue(AdbCommandWhitelist.isValidRawShellCommand("cat /proc/meminfo", selfPkg))
        assertTrue(AdbCommandWhitelist.isValidRawShellCommand("cat /proc/uptime", selfPkg))
        assertTrue(AdbCommandWhitelist.isValidRawShellCommand("ps -A -o PID,RSS,NAME", selfPkg))
        assertTrue(AdbCommandWhitelist.isValidRawShellCommand("ps", selfPkg))

        // Comandos arbitrários ou injeções continuam bloqueados
        assertFalse(AdbCommandWhitelist.isValidRawShellCommand("ps -A -o PID,RSS,NAME; id", selfPkg))
        assertFalse(AdbCommandWhitelist.isValidRawShellCommand("cat /etc/passwd", selfPkg))
        assertFalse(AdbCommandWhitelist.isValidRawShellCommand("sh -c 'ps'", selfPkg))
        assertFalse(AdbCommandWhitelist.isValidRawShellCommand("top -n 1", selfPkg))
    }
}
