package io.pureg.cleanyourtv.cleanyourtv

import io.pureg.adb.AdbInputTextEncoder
import io.pureg.cleanyourtv.adb.AdbCommandWhitelist
import java.util.Locale

data class BatchOperationSummary(
    val confirmedCount: Int,
    val failedCount: Int,
    val skippedProtectedCount: Int,
    val verifiedStates: InspectedPackageStates?,
)

/**
 * Orquestrador partilhado de operações verificadas CleanYourTV sobre um executor ADB
 * (usado tanto na TV local como no controlo remoto via Wi-Fi LAN no telemóvel).
 */
class CleanYourTvOrchestrator(
    private val selfPackageName: String,
    private val executeCommand: suspend (AdbCommandWhitelist.AllowedAdbCommand) -> Result<String>,
    private val snapshotStore: DeviceSnapshotStore? = null,
) {
    private val inspector = RemoteDeviceInspector(executeCommand)

    suspend fun applyPackageBatch(
        deviceId: String?,
        targets: List<String>,
        shouldDisable: Boolean,
        historyMode: String,
        extraProtectedPackages: Set<String> = emptySet(),
        systemPackages: Set<String>? = null,
        onProgress: ((current: Int, total: Int, packageName: String) -> Unit)? = null,
    ): BatchOperationSummary {
        val filteredTargets = if (shouldDisable) {
            ProtectedServicesPolicy.filterProtectedPackages(
                candidates = targets,
                selfPackageName = selfPackageName,
                extraProtectedPackages = extraProtectedPackages,
                systemPackages = systemPackages,
            )
        } else {
            targets.distinct()
        }
        val skippedProtected = targets.distinct().size - filteredTargets.size
        if (filteredTargets.isEmpty()) {
            return BatchOperationSummary(
                confirmedCount = 0,
                failedCount = 0,
                skippedProtectedCount = skippedProtected,
                verifiedStates = null,
            )
        }

        val attempted = HashSet<String>(filteredTargets.size)
        filteredTargets.forEachIndexed { index, pkg ->
            onProgress?.invoke(index + 1, filteredTargets.size, pkg)
            val cmd = if (shouldDisable) {
                AdbCommandWhitelist.AllowedAdbCommand.DisablePackageForUser0(pkg)
            } else {
                AdbCommandWhitelist.AllowedAdbCommand.EnablePackage(pkg)
            }
            val res = executeCommand(cmd)
            val expectedWord = if (shouldDisable) "disabled" else "enabled"
            if (isShellOperationSucceeded(res, expectedStateKeyword = expectedWord)) {
                attempted.add(pkg)
            }
        }

        // Validação real obrigatória após lote via pm list packages -d / -e
        val verifiedStates = inspector.queryPackageStates().getOrNull()
        var confirmedCount = 0
        var failedCount = 0

        for (pkg in filteredTargets) {
            val isConfirmed = if (verifiedStates != null) {
                if (shouldDisable) {
                    pkg in verifiedStates.disabledPackages && pkg !in verifiedStates.enabledPackages
                } else {
                    pkg in verifiedStates.enabledPackages && pkg !in verifiedStates.disabledPackages
                }
            } else {
                pkg in attempted
            }

            if (isConfirmed) {
                confirmedCount++
                if (deviceId != null && snapshotStore != null) {
                    if (shouldDisable) {
                        snapshotStore.recordDisabled(deviceId, pkg, mode = historyMode)
                    } else {
                        snapshotStore.recordRestored(deviceId, pkg)
                    }
                }
            } else {
                failedCount++
            }
        }

        return BatchOperationSummary(
            confirmedCount = confirmedCount,
            failedCount = failedCount,
            skippedProtectedCount = skippedProtected,
            verifiedStates = verifiedStates,
        )
    }

    suspend fun executeSafeRestore(
        deviceId: String?,
        candidates: Collection<String>,
        isLauncherXInstalled: Boolean,
        isLauncherXCurrentlyDisabled: Boolean,
        knownStockLauncherPackages: List<String> = DeviceSnapshotStore.DEFAULT_STOCK_LAUNCHERS,
        onProgress: ((current: Int, total: Int, packageName: String) -> Unit)? = null,
    ): BatchOperationSummary {
        val ordered = GoogleTvRecoverySafetyPolicy.planSafeRestorePackages(
            candidates = candidates,
            isLauncherXInstalled = isLauncherXInstalled,
            isLauncherXDisabled = isLauncherXCurrentlyDisabled,
            knownStockLauncherPackages = knownStockLauncherPackages,
        )
        return applyPackageBatch(
            deviceId = deviceId,
            targets = ordered,
            shouldDisable = false,
            historyMode = "RESTORE",
            onProgress = onProgress,
        )
    }

    suspend fun pinHomeActivity(targetHomeComponent: String): Boolean {
        val res = executeCommand(AdbCommandWhitelist.AllowedAdbCommand.SetHomeActivity(targetHomeComponent))
        return isShellOperationSucceeded(res, expectedStateKeyword = null)
    }

    suspend fun grantReadTvListings(launcherPackage: String): Boolean {
        val res = executeCommand(AdbCommandWhitelist.AllowedAdbCommand.GrantReadTvListings(launcherPackage))
        return isShellOperationSucceeded(res, expectedStateKeyword = null)
    }

    suspend fun grantWriteSecureSettings(launcherPackage: String): Boolean {
        val res = executeCommand(AdbCommandWhitelist.AllowedAdbCommand.GrantWriteSecureSettings(launcherPackage))
        return isShellOperationSucceeded(res, expectedStateKeyword = null)
    }

    suspend fun revokeReadTvListings(launcherPackage: String): Boolean {
        val res = executeCommand(AdbCommandWhitelist.AllowedAdbCommand.RevokeReadTvListings(launcherPackage))
        return isShellOperationSucceeded(res, expectedStateKeyword = null)
    }

    suspend fun revokeWriteSecureSettings(launcherPackage: String): Boolean {
        val res = executeCommand(AdbCommandWhitelist.AllowedAdbCommand.RevokeWriteSecureSettings(launcherPackage))
        return isShellOperationSucceeded(res, expectedStateKeyword = null)
    }

    suspend fun sendTextToTv(rawText: String): Result<String> {
        return executeCommand(AdbCommandWhitelist.AllowedAdbCommand.SendText(rawText))
    }

    suspend fun sendKeyEventToTv(event: AdbInputTextEncoder.AdbKeyEvent): Result<String> {
        return executeCommand(AdbCommandWhitelist.AllowedAdbCommand.SendKeyEvent(event))
    }

    companion object {
        fun isShellOperationSucceeded(
            result: Result<String>,
            expectedStateKeyword: String?,
        ): Boolean {
            val output = result.getOrNull() ?: return false
            val lower = output.lowercase(Locale.ROOT)
            if ("exception" in lower ||
                "error:" in lower ||
                "failure" in lower ||
                "unknown package" in lower ||
                "cannot change component state" in lower ||
                "securityexception" in lower ||
                "killed" in lower
            ) {
                return false
            }
            if (expectedStateKeyword != null && lower.isNotBlank() && expectedStateKeyword !in lower) {
                if ("new state" !in lower) {
                    return false
                }
            }
            return true
        }
    }
}
