package io.pureg.cleanyourtv.bridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CleanYourTvBridgeServerPolicyTest {

    @Test
    fun `timeouts da ponte usam 15s interativo e 0s silencioso`() {
        assertEquals(15_000, CleanYourTvBridgeServerPolicy.INTERACTIVE_APPROVAL_WAIT_TIMEOUT_MS)
        assertEquals(0, CleanYourTvBridgeServerPolicy.SILENT_APPROVAL_WAIT_TIMEOUT_MS)
    }

    @Test
    fun `libertacao ADB so acontece com operacoes refresh reparacao monitor e chamadas ociosos`() {
        assertTrue(
            CleanYourTvBridgeServerPolicy.shouldReleaseAdbConnection(
                operationLocked = false,
                refreshLocked = false,
                repairLocked = false,
                monitorSampling = false,
                activeBridgeCalls = 0,
            ),
        )
        assertFalse(
            CleanYourTvBridgeServerPolicy.shouldReleaseAdbConnection(
                operationLocked = true,
                refreshLocked = false,
                repairLocked = false,
                monitorSampling = false,
                activeBridgeCalls = 0,
            ),
        )
        assertFalse(
            CleanYourTvBridgeServerPolicy.shouldReleaseAdbConnection(
                operationLocked = false,
                refreshLocked = true,
                repairLocked = false,
                monitorSampling = false,
                activeBridgeCalls = 0,
            ),
        )
        assertFalse(
            CleanYourTvBridgeServerPolicy.shouldReleaseAdbConnection(
                operationLocked = false,
                refreshLocked = false,
                repairLocked = true,
                monitorSampling = false,
                activeBridgeCalls = 0,
            ),
        )
        assertFalse(
            CleanYourTvBridgeServerPolicy.shouldReleaseAdbConnection(
                operationLocked = false,
                refreshLocked = false,
                repairLocked = false,
                monitorSampling = true,
                activeBridgeCalls = 0,
            ),
        )
        assertFalse(
            CleanYourTvBridgeServerPolicy.shouldReleaseAdbConnection(
                operationLocked = false,
                refreshLocked = false,
                repairLocked = false,
                monitorSampling = false,
                activeBridgeCalls = 1,
            ),
        )
    }

    @Test
    fun `orcamento de queryWatchNext valida janela de 4s e relogios em retrocesso`() {
        val budgetNanos = CleanYourTvBridgeServerPolicy.WATCH_NEXT_QUERY_BUDGET_MS * 1_000_000L
        assertTrue(CleanYourTvBridgeServerPolicy.hasWatchNextBudget(1_000L, 1_000L))
        assertTrue(CleanYourTvBridgeServerPolicy.hasWatchNextBudget(0L, budgetNanos - 1L))
        assertFalse(CleanYourTvBridgeServerPolicy.hasWatchNextBudget(0L, budgetNanos))
        assertTrue(CleanYourTvBridgeServerPolicy.hasWatchNextBudget(2_000L, 1_000L))
    }

    @Test
    fun `servico aplica timeout interativo read-only e libertacao ociosa`() {
        val sourceFile = listOf(
            File("src/main/java/io/pureg/cleanyourtv/bridge/CleanYourTvBridgeService.kt"),
            File("app-tv/src/main/java/io/pureg/cleanyourtv/bridge/CleanYourTvBridgeService.kt"),
        ).first { it.exists() }
        val source = sourceFile.readText()
        assertTrue(source.contains("CleanYourTvBridgeServerPolicy.INTERACTIVE_APPROVAL_WAIT_TIMEOUT_MS"))
        assertTrue(source.contains("releaseAdbConnectionIfIdle"))
        assertTrue(source.contains("executeReadOnlyWhitelisted"))
        assertTrue(source.contains("hasWatchNextBudget"))
    }
}
