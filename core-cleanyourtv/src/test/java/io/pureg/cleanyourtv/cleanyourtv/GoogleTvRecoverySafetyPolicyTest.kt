package io.pureg.cleanyourtv.cleanyourtv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleTvRecoverySafetyPolicyTest {

    @Test
    fun `mergeCompetingHomePackages inclui setupwraith antes do launcherx`() {
        val merged = GoogleTvRecoverySafetyPolicy.mergeCompetingHomePackages(
            activeSystemHomePackages = listOf(GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE),
            installedActiveRecoveryPackages = listOf(GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE),
            knownStockLauncherPackages = DeviceSnapshotStore.DEFAULT_STOCK_LAUNCHERS,
        )

        assertEquals(
            listOf(
                GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE,
                GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE,
            ),
            merged,
        )
    }

    @Test
    fun `desativar launcherx em modo personalizado desativa setupwraith primeiro`() {
        val currentStates = mapOf(
            GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE to false,
            GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE to false,
            "com.google.android.feedback" to false,
        )
        val desiredStates = mapOf(
            GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE to true,
            GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE to false,
            "com.google.android.feedback" to true,
        )

        val plan = GoogleTvRecoverySafetyPolicy.planSafeCustomOperations(currentStates, desiredStates)

        assertEquals(
            listOf(GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE),
            plan.autoDisabledCompanionPackages,
        )
        assertTrue(plan.skippedUnsafeEnablePackages.isEmpty())
        assertEquals(
            listOf(
                GoogleTvRecoverySafetyPolicy.CustomOperation(
                    GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE,
                    shouldDisable = true,
                ),
                GoogleTvRecoverySafetyPolicy.CustomOperation(
                    GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE,
                    shouldDisable = true,
                ),
                GoogleTvRecoverySafetyPolicy.CustomOperation(
                    "com.google.android.feedback",
                    shouldDisable = true,
                ),
            ),
            plan.operations,
        )
    }

    @Test
    fun `reativar setupwraith com launcherx desativado e bloqueado no modo personalizado`() {
        val currentStates = mapOf(
            GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE to true,
            GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE to true,
            "com.google.android.feedback" to true,
        )
        val desiredStates = mapOf(
            GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE to true,
            GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE to false,
            "com.google.android.feedback" to false,
        )

        val plan = GoogleTvRecoverySafetyPolicy.planSafeCustomOperations(currentStates, desiredStates)

        assertEquals(
            listOf(GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE),
            plan.skippedUnsafeEnablePackages,
        )
        assertEquals(
            listOf(
                GoogleTvRecoverySafetyPolicy.CustomOperation(
                    "com.google.android.feedback",
                    shouldDisable = false,
                ),
            ),
            plan.operations,
        )
    }

    @Test
    fun `reativar launcherx e setupwraith em simultaneo ativa launcherx antes`() {
        val currentStates = mapOf(
            GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE to true,
            GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE to true,
        )
        val desiredStates = mapOf(
            GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE to false,
            GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE to false,
        )

        val plan = GoogleTvRecoverySafetyPolicy.planSafeCustomOperations(currentStates, desiredStates)

        assertEquals(
            listOf(
                GoogleTvRecoverySafetyPolicy.CustomOperation(
                    GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE,
                    shouldDisable = false,
                ),
                GoogleTvRecoverySafetyPolicy.CustomOperation(
                    GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE,
                    shouldDisable = false,
                ),
            ),
            plan.operations,
        )
    }

    @Test
    fun `restaurar pacotes exclui setupwraith quando launcherx continua desativado`() {
        val restored = GoogleTvRecoverySafetyPolicy.planSafeRestorePackages(
            candidates = listOf(
                GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE,
                "com.google.android.feedback",
            ),
            isLauncherXInstalled = true,
            isLauncherXDisabled = true,
            knownStockLauncherPackages = DeviceSnapshotStore.DEFAULT_STOCK_LAUNCHERS,
        )

        assertEquals(listOf("com.google.android.feedback"), restored)
    }

    @Test
    fun `restaurar pacotes ordena launcherx antes de setupwraith quando ambos sao restaurados`() {
        val restored = GoogleTvRecoverySafetyPolicy.planSafeRestorePackages(
            candidates = listOf(
                GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE,
                "com.google.android.feedback",
                GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE,
            ),
            isLauncherXInstalled = true,
            isLauncherXDisabled = true,
            knownStockLauncherPackages = DeviceSnapshotStore.DEFAULT_STOCK_LAUNCHERS,
        )

        assertEquals(
            listOf(
                GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE,
                "com.google.android.feedback",
                GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE,
            ),
            restored,
        )
    }

    @Test
    fun `shouldSkipSetupWraithEnable protege apenas quando launcherx esta instalado e desativado`() {
        assertTrue(
            GoogleTvRecoverySafetyPolicy.shouldSkipSetupWraithEnable(
                packageName = GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE,
                isLauncherXInstalled = true,
                isLauncherXCurrentlyDisabled = true,
            ),
        )
        assertFalse(
            GoogleTvRecoverySafetyPolicy.shouldSkipSetupWraithEnable(
                packageName = GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE,
                isLauncherXInstalled = true,
                isLauncherXCurrentlyDisabled = false,
            ),
        )
        assertFalse(
            GoogleTvRecoverySafetyPolicy.shouldSkipSetupWraithEnable(
                packageName = "com.google.android.feedback",
                isLauncherXInstalled = true,
                isLauncherXCurrentlyDisabled = true,
            ),
        )
    }

    @Test
    fun `canDisableStockLauncher bloqueia desativacao se PureG nao for Home padrao`() {
        assertFalse(
            GoogleTvRecoverySafetyPolicy.canDisableStockLauncher(
                packageName = GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE,
                isPureGDefaultHome = false,
            ),
        )
        assertFalse(
            GoogleTvRecoverySafetyPolicy.canDisableStockLauncher(
                packageName = "com.google.android.tvlauncher",
                isPureGDefaultHome = false,
            ),
        )
        assertTrue(
            GoogleTvRecoverySafetyPolicy.canDisableStockLauncher(
                packageName = GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE,
                isPureGDefaultHome = true,
            ),
        )
        assertTrue(
            GoogleTvRecoverySafetyPolicy.canDisableStockLauncher(
                packageName = "com.google.android.feedback",
                isPureGDefaultHome = false,
            ),
        )
    }
}
