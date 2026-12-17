package io.pureg.cleanyourtv.cleanyourtv

import io.pureg.adb.AdbPackageNameValidator
import io.pureg.cleanyourtv.adb.AdbCommandWhitelist
import java.util.Locale

data class InspectedPackageStates(
    val allPackages: Set<String>,
    val disabledPackages: Set<String>,
    val enabledPackages: Set<String>,
    val systemPackages: Set<String>,
    val userPackages: Set<String>,
)

data class DeviceDiagnostics(
    val cpu: CpuLoadSnapshot = CpuLoadSnapshot(),
    val networkInterfaces: List<NetworkInterfaceSnapshot> = emptyList(),
    val thermalTempCelsius: Float? = null,
    val audio: AudioStateSnapshot = AudioStateSnapshot(),
    val hdmi: HdmiStateSnapshot = HdmiStateSnapshot(),
    val bluetooth: BluetoothStateSnapshot = BluetoothStateSnapshot(),
    val display: DisplayStateSnapshot = DisplayStateSnapshot(),
    val network: NetworkStateSnapshot = NetworkStateSnapshot(),
    val power: PowerStateSnapshot = PowerStateSnapshot(),
    val windowFocus: WindowFocusSnapshot = WindowFocusSnapshot(),
)

data class AccessibilityConfig(
    val enabled: Boolean? = null,
    val services: List<String> = emptyList(),
    val candidates: List<String> = emptyList(),
)

data class RemoteDeviceSnapshot(
    val deviceSpec: TargetDeviceSpec,
    val packageStates: InspectedPackageStates,
    val defaultHomeComponent: String?,
    val defaultHomePackage: String?,
    val homeActivityComponents: List<String>,
    val activeKeyboardPackages: Set<String>,
    val uninstalledPackages: Set<String> = emptySet(),
)

/**
 * Inspetor de equipamentos Android TV / Google TV puramente sobre comandos ADB da lista branca
 * ([AdbCommandWhitelist]), sem depender de `PackageManager` nem `Settings.Secure` locais.
 */
class RemoteDeviceInspector(
    private val executeCommand: suspend (AdbCommandWhitelist.AllowedAdbCommand) -> Result<String>,
) {

    suspend fun queryPackageStates(): Result<InspectedPackageStates> = runCatching {
        val allOut = executePmListWithUser0Fallback(filterFlag = null)
        val disabledOut = executePmListWithUser0Fallback(filterFlag = "-d")
        val enabledOut = executePmListWithUser0Fallback(filterFlag = "-e")
        val systemOut = runCatching { executePmListWithUser0Fallback(filterFlag = "-s") }.getOrDefault("")
        val userOut = runCatching { executePmListWithUser0Fallback(filterFlag = "-3") }.getOrDefault("")

        val allSet = CleanYourTvParser.parsePmListPackagesOutput(allOut)
        val disabledSet = CleanYourTvParser.parsePmListPackagesOutput(disabledOut)
        val enabledSet = CleanYourTvParser.parsePmListPackagesOutput(enabledOut)
        val systemSet = CleanYourTvParser.parsePmListPackagesOutput(systemOut)
        val userSet = CleanYourTvParser.parsePmListPackagesOutput(userOut)

        InspectedPackageStates(
            allPackages = allSet + disabledSet + enabledSet,
            disabledPackages = disabledSet,
            enabledPackages = enabledSet,
            systemPackages = systemSet,
            userPackages = userSet,
        )
    }

    suspend fun inspectDeviceSpec(installedPackages: Set<String>): TargetDeviceSpec {
        suspend fun readProp(prop: AdbCommandWhitelist.AllowedDeviceProp): String {
            return sanitizePropValue(
                executeCommand(AdbCommandWhitelist.AllowedAdbCommand.GetDeviceProp(prop)).getOrDefault(""),
            )
        }
        val manufacturer = readProp(AdbCommandWhitelist.AllowedDeviceProp.MANUFACTURER)
        val brand = readProp(AdbCommandWhitelist.AllowedDeviceProp.BRAND)
        val model = readProp(AdbCommandWhitelist.AllowedDeviceProp.MODEL)
        val device = readProp(AdbCommandWhitelist.AllowedDeviceProp.DEVICE)
        val release = readProp(AdbCommandWhitelist.AllowedDeviceProp.ANDROID_RELEASE)
        val sdkInt = readProp(AdbCommandWhitelist.AllowedDeviceProp.SDK_INT).toIntOrNull() ?: 0
        val isGoogleTv = GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE in installedPackages

        return TargetDeviceSpec(
            manufacturer = manufacturer,
            brand = brand,
            model = model,
            device = device,
            androidRelease = release,
            sdkInt = sdkInt,
            isGoogleTv = isGoogleTv,
        )
    }

    suspend fun queryActiveKeyboardPackages(): Set<String> {
        val defaultIme = executeCommand(
            AdbCommandWhitelist.AllowedAdbCommand.GetSecureSetting(
                AdbCommandWhitelist.AllowedSecureSetting.DEFAULT_INPUT_METHOD,
            ),
        ).getOrNull()
        val enabledImes = executeCommand(
            AdbCommandWhitelist.AllowedAdbCommand.GetSecureSetting(
                AdbCommandWhitelist.AllowedSecureSetting.ENABLED_INPUT_METHODS,
            ),
        ).getOrNull()
        return ProtectedServicesPolicy.parseRemoteInputMethods(defaultIme, enabledImes)
    }

    suspend fun queryDefaultHomeComponent(): String? {
        val out = executeCommand(AdbCommandWhitelist.AllowedAdbCommand.ResolveDefaultHome).getOrNull()
            ?: return null
        return parseResolveActivityBrief(out)
    }

    suspend fun queryHomeActivityComponents(): List<String> {
        val out = executeCommand(AdbCommandWhitelist.AllowedAdbCommand.QueryHomeActivities).getOrNull()
            ?: return emptyList()
        return parseQueryHomeActivitiesBrief(out)
    }

    suspend fun inspectDiagnostics(): DeviceDiagnostics = runCatching {
        suspend fun read(command: AdbCommandWhitelist.AllowedAdbCommand): String =
            executeCommand(command).getOrDefault("")

        val connectivity = RemoteDeviceVitalsParser.parseDumpsysConnectivityOutput(
            read(AdbCommandWhitelist.AllowedAdbCommand.ReadConnectivityState),
        )
        val wifi = RemoteDeviceVitalsParser.parseDumpsysWifiOutput(
            read(AdbCommandWhitelist.AllowedAdbCommand.ReadWifiState),
        )
        DeviceDiagnostics(
            cpu = RemoteDeviceVitalsParser.parseProcStatOutput(read(AdbCommandWhitelist.AllowedAdbCommand.ReadCpuStat)),
            networkInterfaces = RemoteDeviceVitalsParser.parseProcNetDevOutput(
                read(AdbCommandWhitelist.AllowedAdbCommand.ReadNetworkDev),
            ),
            thermalTempCelsius = RemoteDeviceVitalsParser.parseThermalZoneTemp(
                read(AdbCommandWhitelist.AllowedAdbCommand.ReadThermalZone),
            ),
            audio = RemoteDeviceVitalsParser.parseDumpsysAudioOutput(
                read(AdbCommandWhitelist.AllowedAdbCommand.ReadAudioState),
            ),
            hdmi = RemoteDeviceVitalsParser.parseDumpsysHdmiOutput(
                read(AdbCommandWhitelist.AllowedAdbCommand.ReadHdmiState),
            ),
            bluetooth = RemoteDeviceVitalsParser.parseDumpsysBluetoothOutput(
                read(AdbCommandWhitelist.AllowedAdbCommand.ReadBluetoothState),
            ),
            display = RemoteDeviceVitalsParser.parseDumpsysDisplayOutput(
                read(AdbCommandWhitelist.AllowedAdbCommand.ReadDisplayState),
            ),
            network = NetworkStateSnapshot(
                ipAddress = connectivity.ipAddress ?: wifi.ipAddress,
                wifiSsid = connectivity.wifiSsid ?: wifi.wifiSsid,
                wifiRssi = connectivity.wifiRssi ?: wifi.wifiRssi,
            ),
            power = RemoteDeviceVitalsParser.parseDumpsysPowerOutput(
                read(AdbCommandWhitelist.AllowedAdbCommand.ReadPowerState),
            ),
            windowFocus = RemoteDeviceVitalsParser.parseDumpsysWindowOutput(
                read(AdbCommandWhitelist.AllowedAdbCommand.ReadWindowFocus),
            ),
        )
    }.getOrElse { DeviceDiagnostics() }

    suspend fun queryDisplayConfig(): Pair<DisplaySize?, Int?> {
        val sizeOut = executeCommand(AdbCommandWhitelist.AllowedAdbCommand.ReadDisplaySize)
            .getOrNull()
            .orEmpty()
        val densityOut = executeCommand(AdbCommandWhitelist.AllowedAdbCommand.ReadDisplayDensity)
            .getOrNull()
            .orEmpty()
        return RemoteDeviceVitalsParser.parseWmSizeOutput(sizeOut) to
            RemoteDeviceVitalsParser.parseWmDensityOutput(densityOut)
    }

    suspend fun queryAccessibilityConfig(): AccessibilityConfig {
        val enabledOut = executeCommand(
            AdbCommandWhitelist.AllowedAdbCommand.GetSecureSetting(
                AdbCommandWhitelist.AllowedSecureSetting.ACCESSIBILITY_ENABLED,
            ),
        ).getOrNull().orEmpty()
        val servicesOut = executeCommand(
            AdbCommandWhitelist.AllowedAdbCommand.GetSecureSetting(
                AdbCommandWhitelist.AllowedSecureSetting.ENABLED_ACCESSIBILITY_SERVICES,
            ),
        ).getOrNull().orEmpty()
        val dumpsysOut = executeCommand(
            AdbCommandWhitelist.AllowedAdbCommand.ReadAccessibilityState,
        ).getOrNull().orEmpty()
        return AccessibilityConfig(
            enabled = RemoteDeviceVitalsParser.parseAccessibilityEnabled(enabledOut),
            services = RemoteDeviceVitalsParser.parseAccessibilityServices(servicesOut),
            candidates = RemoteDeviceVitalsParser.parseAccessibilityCandidates(dumpsysOut),
        )
    }

    suspend fun queryUninstalledPackages(): Set<String> {
        val allWithUninstalled = executePmListWithUser0Fallback(filterFlag = "-u")
        val installed = executePmListWithUser0Fallback(filterFlag = null)
        val all = CleanYourTvParser.parsePmListPackagesOutput(allWithUninstalled)
        val installedSet = CleanYourTvParser.parsePmListPackagesOutput(installed)
        return all - installedSet
    }

    suspend fun isPermissionGranted(
        packageName: String,
        permission: AdbCommandWhitelist.AllowedPermission,
    ): Boolean {
        val out = executeCommand(
            AdbCommandWhitelist.AllowedAdbCommand.CheckPackagePermission(packageName, permission),
        ).getOrNull() ?: return false
        return parseDumpsysPermissionGranted(out, permission.androidName)
    }

    suspend fun inspectFullDevice(): Result<RemoteDeviceSnapshot> = runCatching {
        val packageStates = queryPackageStates().getOrThrow()
        val spec = inspectDeviceSpec(packageStates.allPackages)
        val defaultHomeComponent = queryDefaultHomeComponent()
        val defaultHomePackage = defaultHomeComponent?.substringBefore('/')?.takeIf { it.isNotBlank() }
        val homeComponents = queryHomeActivityComponents()
        val activeKeyboards = queryActiveKeyboardPackages()
        val uninstalledPackages = runCatching { queryUninstalledPackages() }.getOrDefault(emptySet())

        RemoteDeviceSnapshot(
            deviceSpec = spec,
            packageStates = packageStates,
            defaultHomeComponent = defaultHomeComponent,
            defaultHomePackage = defaultHomePackage,
            homeActivityComponents = homeComponents,
            activeKeyboardPackages = activeKeyboards,
            uninstalledPackages = uninstalledPackages,
        )
    }

    private suspend fun executePmListWithUser0Fallback(filterFlag: String?): String {
        val user0Out = executeCommand(
            AdbCommandWhitelist.AllowedAdbCommand.ListPackages(filterFlag = filterFlag, userZero = true),
        ).getOrNull()
        if (user0Out != null && !hasPmError(user0Out) && (filterFlag != null || user0Out.contains("package:"))) {
            return user0Out
        }
        return executeCommand(
            AdbCommandWhitelist.AllowedAdbCommand.ListPackages(filterFlag = filterFlag, userZero = false),
        ).getOrThrow()
    }

    private fun hasPmError(output: String): Boolean {
        val lower = output.lowercase(Locale.ROOT)
        return "exception" in lower || "error:" in lower || "unknown option" in lower || "failure" in lower
    }

    companion object {
        fun sanitizePropValue(output: String): String {
            val firstLine = output.lineSequence()
                .map { it.trim() }
                .firstOrNull { it.isNotEmpty() }
                .orEmpty()
            val lower = firstLine.lowercase(Locale.ROOT)
            if ("exception" in lower || "error:" in lower || firstLine.equals("null", ignoreCase = true)) {
                return ""
            }
            return firstLine
        }

        fun parseResolveActivityBrief(output: String): String? {
            for (line in output.lineSequence()) {
                val trimmed = line.trim()
                if (trimmed.isEmpty() || trimmed.startsWith("priority=") || trimmed.startsWith("preferredOrder=")) {
                    continue
                }
                val candidate = trimmed.substringBefore(' ').trim()
                if (AdbPackageNameValidator.isValidComponentName(candidate)) {
                    val pkg = candidate.substringBefore('/')
                    if (pkg != "android" && pkg != "com.android.internal.app") {
                        return candidate
                    }
                }
            }
            return null
        }

        fun parseQueryHomeActivitiesBrief(output: String): List<String> {
            val result = LinkedHashSet<String>()
            for (line in output.lineSequence()) {
                val candidate = line.trim().substringBefore(' ').trim()
                if (AdbPackageNameValidator.isValidComponentName(candidate)) {
                    val pkg = candidate.substringBefore('/')
                    if (pkg != "android" && pkg != "com.android.internal.app") {
                        result.add(candidate)
                    }
                }
            }
            return result.toList()
        }

        fun parseDumpsysPermissionGranted(dumpsysOutput: String, permissionName: String): Boolean {
            if (dumpsysOutput.isBlank() || permissionName.isBlank()) return false
            for (line in dumpsysOutput.lineSequence()) {
                val trimmed = line.trim()
                if (trimmed.startsWith("$permissionName:")) {
                    return trimmed.contains("granted=true", ignoreCase = true)
                }
            }
            return false
        }

        private val APP_OP_MODES = setOf("allow", "deny", "default", "ignore", "foreground")

        fun parseAppOpsMode(output: String, opName: String): String? {
            if (output.isBlank() || opName.isBlank()) return null
            for (line in output.lineSequence()) {
                val trimmed = line.trim()
                if (!trimmed.startsWith("$opName:", ignoreCase = true)) continue
                val rest = trimmed.substringAfter(':').trim()
                val modePart = rest.substringAfter("mode=", missingDelimiterValue = "").trim()
                if (modePart.isNotEmpty()) {
                    return modePart.substringBefore(';').substringBefore(' ').trim().lowercase(Locale.ROOT)
                }
                val first = rest.substringBefore(';').substringBefore(' ').trim().lowercase(Locale.ROOT)
                if (first in APP_OP_MODES) return first
            }
            return null
        }
    }
}
