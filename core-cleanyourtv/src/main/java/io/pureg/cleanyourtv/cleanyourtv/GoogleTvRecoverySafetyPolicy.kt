package io.pureg.cleanyourtv.cleanyourtv

/**
 * Política pura de segurança para impedir que a Google TV fique em ecrã preto
 * quando `com.google.android.apps.tv.launcherx` está desativado enquanto
 * `com.google.android.tungsten.setupwraith` (`RecoveryActivity`, priority=1) permanece ativo.
 */
object GoogleTvRecoverySafetyPolicy {

    const val LAUNCHERX_PACKAGE = "com.google.android.apps.tv.launcherx"
    const val SETUPWRAITH_PACKAGE = "com.google.android.tungsten.setupwraith"

    data class CustomOperation(
        val packageName: String,
        val shouldDisable: Boolean,
    )

    data class CustomPlanResult(
        val operations: List<CustomOperation>,
        val autoDisabledCompanionPackages: List<String>,
        val skippedUnsafeEnablePackages: List<String>,
    )

    fun mergeCompetingHomePackages(
        activeSystemHomePackages: List<String>,
        installedActiveRecoveryPackages: List<String>,
        knownStockLauncherPackages: List<String>,
    ): List<String> {
        val recoveryFirst = installedActiveRecoveryPackages.distinct()
        val stockOrdered = knownStockLauncherPackages.filter { it in activeSystemHomePackages }
        return (recoveryFirst + stockOrdered + activeSystemHomePackages).distinct()
    }

    /**
     * Garante no Modo Personalizado do CleanYourTV que:
     * 1. Desativar `launcherx` desativa também `setupwraith` (antes de `launcherx`);
     * 2. Reativar `setupwraith` com `launcherx` desativado é bloqueado;
     * 3. Ao reativar ambos em simultâneo, `launcherx` é reativado antes de `setupwraith`.
     */
    fun planSafeCustomOperations(
        currentDisabledStates: Map<String, Boolean>,
        desiredDisabledMap: Map<String, Boolean>,
    ): CustomPlanResult {
        val requested = ArrayList<CustomOperation>()
        for ((pkg, isCurrentlyDisabled) in currentDisabledStates) {
            val desiredDisabled = desiredDisabledMap[pkg] ?: continue
            if (desiredDisabled != isCurrentlyDisabled) {
                requested.add(CustomOperation(packageName = pkg, shouldDisable = desiredDisabled))
            }
        }

        val hasLauncherX = LAUNCHERX_PACKAGE in currentDisabledStates
        val hasSetupWraith = SETUPWRAITH_PACKAGE in currentDisabledStates
        val finalLauncherXDisabled = if (hasLauncherX) {
            desiredDisabledMap[LAUNCHERX_PACKAGE] ?: currentDisabledStates[LAUNCHERX_PACKAGE] ?: false
        } else {
            false
        }

        val autoDisabled = ArrayList<String>()
        val skippedUnsafeEnable = ArrayList<String>()

        if (hasLauncherX && hasSetupWraith && finalLauncherXDisabled) {
            val setupWraithCurrentlyDisabled = currentDisabledStates[SETUPWRAITH_PACKAGE] == true
            val existingOpIdx = requested.indexOfFirst { it.packageName == SETUPWRAITH_PACKAGE }

            if (existingOpIdx >= 0 && !requested[existingOpIdx].shouldDisable) {
                requested.removeAt(existingOpIdx)
                skippedUnsafeEnable.add(SETUPWRAITH_PACKAGE)
            } else if (!setupWraithCurrentlyDisabled && existingOpIdx < 0) {
                requested.add(CustomOperation(packageName = SETUPWRAITH_PACKAGE, shouldDisable = true))
                autoDisabled.add(SETUPWRAITH_PACKAGE)
            }
        }

        val ordered = orderCustomOperations(requested)
        return CustomPlanResult(
            operations = ordered,
            autoDisabledCompanionPackages = autoDisabled,
            skippedUnsafeEnablePackages = skippedUnsafeEnable,
        )
    }

    /**
     * Ordena pacotes a restaurar no CleanYourTV para reativar `launcherx` antes de `setupwraith`,
     * e exclui `setupwraith` caso `launcherx` esteja desativado e não conste na lista a reativar.
     */
    fun planSafeRestorePackages(
        candidates: Collection<String>,
        isLauncherXInstalled: Boolean,
        isLauncherXDisabled: Boolean,
        knownStockLauncherPackages: List<String>,
    ): List<String> {
        val distinct = candidates.distinct()
        val canRestoreSetupWraith = !isLauncherXInstalled ||
            !isLauncherXDisabled ||
            LAUNCHERX_PACKAGE in distinct

        val filtered = if (canRestoreSetupWraith) {
            distinct
        } else {
            distinct.filterNot { it == SETUPWRAITH_PACKAGE }
        }

        val stockFirst = filtered.filter { it in knownStockLauncherPackages }
        val middle = filtered.filterNot { it in knownStockLauncherPackages || it == SETUPWRAITH_PACKAGE }
        val setupWraithLast = filtered.filter { it == SETUPWRAITH_PACKAGE }
        return stockFirst + middle + setupWraithLast
    }

    fun shouldSkipSetupWraithEnable(
        packageName: String,
        isLauncherXInstalled: Boolean,
        isLauncherXCurrentlyDisabled: Boolean,
    ): Boolean {
        return packageName == SETUPWRAITH_PACKAGE &&
            isLauncherXInstalled &&
            isLauncherXCurrentlyDisabled
    }

    /**
     * Só permite desativar a launcher original da TV se a PureG Launcher já estiver definida
     * como ecrã inicial (Home) predefinida no sistema.
     */
    fun canDisableStockLauncher(
        packageName: String,
        isPureGDefaultHome: Boolean,
    ): Boolean {
        if (!CleanYourTvParser.isStockLauncherPackage(packageName)) return true
        return isPureGDefaultHome
    }

    fun currentStatesIncludingActualRecoveryPackages(
        inventoryStates: Map<String, Boolean>,
        launcherXInstalled: Boolean,
        launcherXDisabled: Boolean,
        setupWraithInstalled: Boolean,
        setupWraithDisabled: Boolean,
    ): Map<String, Boolean> {
        val merged = inventoryStates.toMutableMap()
        if (launcherXInstalled) {
            merged[LAUNCHERX_PACKAGE] = launcherXDisabled
        }
        if (setupWraithInstalled) {
            merged[SETUPWRAITH_PACKAGE] = setupWraithDisabled
        }
        return merged
    }

    fun shouldSkipLauncherXDisableAfterSetupWraithFailure(
        setupWraithDisableFailed: Boolean,
        operation: CustomOperation,
    ): Boolean = setupWraithDisableFailed &&
        operation.shouldDisable &&
        operation.packageName == LAUNCHERX_PACKAGE

    private fun orderCustomOperations(operations: List<CustomOperation>): List<CustomOperation> {
        val disableSetupWraith = operations.filter {
            it.packageName == SETUPWRAITH_PACKAGE && it.shouldDisable
        }
        val enableSetupWraith = operations.filter {
            it.packageName == SETUPWRAITH_PACKAGE && !it.shouldDisable
        }
        val remaining = operations.filterNot { it.packageName == SETUPWRAITH_PACKAGE }
        return disableSetupWraith + remaining + enableSetupWraith
    }
}
