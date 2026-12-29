package io.pureg.cleanyourtv.ui

import io.pureg.cleanyourtv.adb.AdbConnectionStatus
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LiveMonitorSamplePolicyTest {

    @Test
    fun `amostra aborta quando ADB nao esta ligado ou a leitura falha`() {
        assertTrue(LiveMonitorSamplePolicy.shouldAbortSample(AdbConnectionStatus.DISCONNECTED))
        assertTrue(LiveMonitorSamplePolicy.shouldAbortSample(AdbConnectionStatus.CONNECTING))
        assertTrue(LiveMonitorSamplePolicy.shouldAbortSample(AdbConnectionStatus.AWAITING_AUTHORIZATION))
        assertFalse(LiveMonitorSamplePolicy.shouldAbortSample(AdbConnectionStatus.CONNECTED))
        assertTrue(
            LiveMonitorSamplePolicy.shouldAbortSample(
                adbStatus = AdbConnectionStatus.CONNECTED,
                readFailed = true,
            ),
        )
        assertFalse(
            LiveMonitorSamplePolicy.shouldAbortSample(
                adbStatus = AdbConnectionStatus.CONNECTED,
                readFailed = false,
            ),
        )
    }

    @Test
    fun `resultado so e publicado se o job e a geracao de polling continuam ativos`() {
        assertTrue(LiveMonitorSamplePolicy.shouldPublishSample(jobActive = true, generationMatches = true))
        assertFalse(LiveMonitorSamplePolicy.shouldPublishSample(jobActive = false, generationMatches = true))
        assertFalse(LiveMonitorSamplePolicy.shouldPublishSample(jobActive = true, generationMatches = false))
    }

    @Test
    fun `poller usa caminho read-only passivo e verificacao de geracao`() {
        val sourceFile = listOf(
            File("src/main/java/io/pureg/cleanyourtv/ui/LiveSystemMonitorController.kt"),
            File("app-tv/src/main/java/io/pureg/cleanyourtv/ui/LiveSystemMonitorController.kt"),
        ).first { it.exists() }
        val source = sourceFile.readText()
        assertTrue(source.contains("executeReadOnlyWhitelisted"))
        assertTrue(source.contains("readOnly = true"))
        assertTrue(source.contains("pollingGeneration"))
        assertTrue(source.contains("shouldPublishSample"))
    }
}
