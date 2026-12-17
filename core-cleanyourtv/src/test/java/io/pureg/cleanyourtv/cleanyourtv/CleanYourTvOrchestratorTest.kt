package io.pureg.cleanyourtv.cleanyourtv

import io.pureg.cleanyourtv.adb.AdbCommandWhitelist
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CleanYourTvOrchestratorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `applyPackageBatch bloqueia pacotes protegidos, verifica estado real e grava snapshot`() = runTest {
        val disabledSet = mutableSetOf<String>()
        val enabledSet = mutableSetOf(
            "com.google.android.feedback",
            "com.android.vending",
            "io.pureg.launcher",
        )
        val executedDisableTargets = mutableListOf<String>()
        val store = DeviceSnapshotStore(tempFolder.newFolder("orch_snapshots"))

        val orchestrator = CleanYourTvOrchestrator(
            selfPackageName = "io.pureg.tvcompanion",
            executeCommand = { cmd ->
                when (cmd) {
                    is AdbCommandWhitelist.AllowedAdbCommand.DisablePackageForUser0 -> {
                        executedDisableTargets.add(cmd.packageName)
                        enabledSet.remove(cmd.packageName)
                        disabledSet.add(cmd.packageName)
                        Result.success("Package ${cmd.packageName} new state: disabled-user")
                    }
                    is AdbCommandWhitelist.AllowedAdbCommand.ListPackages -> when (cmd.filterFlag) {
                        "-d" -> Result.success(disabledSet.joinToString("\n") { "package:$it" })
                        "-e" -> Result.success(enabledSet.joinToString("\n") { "package:$it" })
                        else -> Result.success((disabledSet + enabledSet).joinToString("\n") { "package:$it" })
                    }
                    else -> Result.success("")
                }
            },
            snapshotStore = store,
        )

        val summary = orchestrator.applyPackageBatch(
            deviceId = "tv-sala",
            targets = listOf("com.android.vending", "io.pureg.launcher", "com.google.android.feedback"),
            shouldDisable = true,
            historyMode = "SAFE",
        )

        assertEquals(1, summary.confirmedCount)
        assertEquals(0, summary.failedCount)
        assertEquals(2, summary.skippedProtectedCount)
        assertEquals(listOf("com.google.android.feedback"), executedDisableTargets)
        assertTrue("com.google.android.feedback" in disabledSet)
        assertFalse("com.android.vending" in disabledSet)

        val snap = store.loadSnapshot("tv-sala")!!
        assertEquals(listOf("com.google.android.feedback"), snap.disabledByPureG.map { it.packageName })
    }
}
