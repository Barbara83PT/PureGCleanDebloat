package io.pureg.cleanyourtv.cleanyourtv

import java.util.Locale

data class DeviceVitals(
    val storageTotalKb: Long = 0L,
    val storageAvailableKb: Long = 0L,
    val memTotalKb: Long = 0L,
    val memAvailableKb: Long = 0L,
    val uptimeSeconds: Long = 0L,
    val privateDnsMode: String = "opportunistic",
    val privateDnsSpecifier: String = "",
    val animationScale: String = "1",
    val sharedStorageTotalKb: Long = 0L,
    val sharedStorageAvailableKb: Long = 0L,
) {
    val storageUsedFraction: Float
        get() = if (storageTotalKb > 0L) {
            ((storageTotalKb - storageAvailableKb).toFloat() / storageTotalKb.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    val sharedStorageUsedFraction: Float
        get() = if (sharedStorageTotalKb > 0L) {
            ((sharedStorageTotalKb - sharedStorageAvailableKb).toFloat() /
                sharedStorageTotalKb.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    val memUsedFraction: Float
        get() = if (memTotalKb > 0L) {
            ((memTotalKb - memAvailableKb).toFloat() / memTotalKb.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

data class CpuLoadSnapshot(
    val totalTicks: Long = 0L,
    val idleTicks: Long = 0L,
) {
    val usagePercent: Float?
        get() = if (totalTicks > 0L) {
            ((totalTicks - idleTicks).toFloat() / totalTicks.toFloat() * 100f).coerceIn(0f, 100f)
        } else {
            null
        }
}

data class NetworkInterfaceSnapshot(
    val name: String,
    val rxBytes: Long,
    val txBytes: Long,
)

data class AudioStateSnapshot(
    val musicActive: Boolean? = null,
    val streamVolume: Int? = null,
    val muted: Boolean? = null,
)

data class HdmiStateSnapshot(
    val connected: Boolean? = null,
    val activePort: String? = null,
    val resolution: String? = null,
)

data class BluetoothDeviceInfo(
    val name: String,
    val macAddress: String,
) {
    val maskedMacAddress: String
        get() {
            val parts = macAddress.split(':')
            if (parts.size != 6) return "—"
            return "${parts[0]}:${parts[1]}:··:··:${parts[4]}:${parts[5]}"
        }
}

data class BluetoothStateSnapshot(
    val enabled: Boolean? = null,
    val bondedDevices: List<BluetoothDeviceInfo> = emptyList(),
)

data class DisplayStateSnapshot(
    val widthPx: Int? = null,
    val heightPx: Int? = null,
    val densityDpi: Int? = null,
    val refreshRateHz: Float? = null,
)

data class DisplaySize(val widthPx: Int, val heightPx: Int)

data class NetworkStateSnapshot(
    val ipAddress: String? = null,
    val wifiSsid: String? = null,
    val wifiRssi: Int? = null,
)

data class PowerStateSnapshot(
    val wakefulness: String? = null,
    val screenOn: Boolean? = null,
    val plugType: String? = null,
    val batteryLevel: Int? = null,
)

data class WindowFocusSnapshot(
    val focusPackage: String? = null,
    val focusActivity: String? = null,
)

/**
 * Parsers puros para telemetria local de vitals, diagnóstico e ajustes (Tweaks) da TV via
 * comandos whitelisted. Todos os parsers são defensivos: devolvem valores por omissão em vez de
 * lançar quando a TV responde num formato diferente ou com campos vazios.
 */
object RemoteDeviceVitalsParser {

    fun parseDfDataOutput(output: String): Pair<Long, Long> {
        val lines = output.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("Filesystem", ignoreCase = true) }
            .toList()
        val dataLine = lines.lastOrNull() ?: return 0L to 0L
        val cols = dataLine.split(Regex("\\s+"))
        // Formatos típicos Android/toybox:
        // /dev/block/... 12345678 4567890 7777788 37% /data
        val numericCols = cols.mapNotNull { it.toLongOrNull() }
        if (numericCols.size >= 3) {
            val totalKb = numericCols[0]
            val availKb = numericCols[2]
            return totalKb to availKb
        }
        return 0L to 0L
    }

    fun parseMemInfoOutput(output: String): Pair<Long, Long> {
        var totalKb = 0L
        var availableKb = 0L
        var freeKb = 0L
        var cachedKb = 0L
        for (line in output.lineSequence()) {
            val trimmed = line.trim()
            when {
                trimmed.startsWith("MemTotal:") -> totalKb = extractFirstLong(trimmed)
                trimmed.startsWith("MemAvailable:") -> availableKb = extractFirstLong(trimmed)
                trimmed.startsWith("MemFree:") -> freeKb = extractFirstLong(trimmed)
                trimmed.startsWith("Cached:") -> cachedKb = extractFirstLong(trimmed)
            }
        }
        val effectiveAvail = if (availableKb > 0L) availableKb else (freeKb + cachedKb)
        return totalKb to effectiveAvail.coerceAtMost(totalKb)
    }

    fun parseUptimeSeconds(output: String): Long {
        val firstToken = output.trim().split(Regex("\\s+")).firstOrNull() ?: return 0L
        return firstToken.toDoubleOrNull()?.toLong()?.coerceAtLeast(0L) ?: 0L
    }

    fun parseGlobalSettingValue(output: String): String {
        val cleaned = output.trim()
        if (cleaned.isEmpty() || cleaned.equals("null", ignoreCase = true)) return ""
        val lower = cleaned.lowercase(Locale.ROOT)
        if ("exception" in lower || "error:" in lower) return ""
        return cleaned.lineSequence().firstOrNull()?.trim().orEmpty()
    }

    fun parseWifiOnValue(output: String): Boolean? {
        return when (parseGlobalSettingValue(output).lowercase(Locale.ROOT)) {
            "1", "true", "on", "enabled" -> true
            "0", "false", "off", "disabled" -> false
            else -> null
        }
    }

    fun normalizeAnimationScale(raw: String): String {
        val v = raw.trim().toFloatOrNull() ?: return "1"
        return when {
            v <= 0.05f -> "0"
            v <= 0.75f -> "0.5"
            else -> "1"
        }
    }

    fun parseProcStatOutput(output: String): CpuLoadSnapshot {
        val cpuLine = output.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.startsWith("cpu ") }
            ?: return CpuLoadSnapshot()
        val values = cpuLine.removePrefix("cpu ").trim()
            .split(Regex("\\s+"))
            .mapNotNull { it.toLongOrNull() }
        if (values.size < 4) return CpuLoadSnapshot()
        val total = values.sum()
        val idle = values[3] + (values.getOrNull(4) ?: 0L)
        return CpuLoadSnapshot(totalTicks = total, idleTicks = idle)
    }

    fun parseProcNetDevOutput(output: String): List<NetworkInterfaceSnapshot> {
        val result = ArrayList<NetworkInterfaceSnapshot>()
        for (line in output.lineSequence()) {
            val trimmed = line.trim()
            val separator = trimmed.indexOf(':')
            if (separator <= 0) continue
            val name = trimmed.substring(0, separator).trim()
            if (name.isEmpty() || name == "Inter-|") continue
            val values = trimmed.substring(separator + 1).trim()
                .split(Regex("\\s+"))
                .mapNotNull { it.toLongOrNull() }
            if (values.size < 9) continue
            result.add(
                NetworkInterfaceSnapshot(
                    name = name,
                    rxBytes = values[0],
                    txBytes = values[8],
                ),
            )
        }
        return result
    }

    fun parseThermalZoneTemp(output: String): Float? {
        val raw = parseGlobalSettingValue(output).toFloatOrNull() ?: return null
        return (raw / 1000f).takeIf { it in -40f..150f }
    }

    fun parseDumpsysAudioOutput(output: String): AudioStateSnapshot {
        if (output.isBlank()) return AudioStateSnapshot()
        var musicActive: Boolean? = null
        var volume: Int? = null
        var muted: Boolean? = null
        for (line in output.lineSequence()) {
            val trimmed = line.trim()
            val lower = trimmed.lowercase(Locale.ROOT)
            if (musicActive == null && "musicactive" in lower.replace(" ", "")) {
                musicActive = when {
                    "true" in lower -> true
                    "false" in lower -> false
                    else -> null
                }
            }
            if (volume == null && "streamvolume" in lower) {
                volume = Regex("streamVolume\\s*[=:]\\s*(-?\\d+)", RegexOption.IGNORE_CASE)
                    .find(trimmed)
                    ?.groupValues
                    ?.getOrNull(1)
                    ?.toIntOrNull()
            }
            if (muted == null && "mute" in lower) {
                muted = when {
                    "muted=true" in lower || "is muted: true" in lower -> true
                    "muted=false" in lower || "is muted: false" in lower -> false
                    else -> null
                }
            }
        }
        return AudioStateSnapshot(musicActive = musicActive, streamVolume = volume, muted = muted)
    }

    fun parseDumpsysHdmiOutput(output: String): HdmiStateSnapshot {
        if (output.isBlank()) return HdmiStateSnapshot()
        var connected: Boolean? = null
        var activePort: String? = null
        var resolution: String? = null
        for (line in output.lineSequence()) {
            val trimmed = line.trim()
            val lower = trimmed.lowercase(Locale.ROOT)
            if (connected == null && "connectionstate" in lower) {
                connected = when {
                    "connected" in lower && "disconnected" !in lower -> true
                    "disconnected" in lower -> false
                    else -> null
                }
            }
            if (activePort == null && "activeportid" in lower) {
                activePort = trimmed.substringAfter('=').trim().takeIf { it.isNotEmpty() }
            }
            if (resolution == null && "resolution" in lower) {
                resolution = trimmed.substringAfter('=').trim().takeIf { it.isNotEmpty() }
            }
        }
        return HdmiStateSnapshot(connected, activePort, resolution)
    }

    fun parseDumpsysBluetoothOutput(output: String): BluetoothStateSnapshot {
        if (output.isBlank()) return BluetoothStateSnapshot()
        var enabled: Boolean? = null
        val devices = ArrayList<BluetoothDeviceInfo>()
        var inBonded = false
        for (line in output.lineSequence()) {
            val trimmed = line.trim()
            val lower = trimmed.lowercase(Locale.ROOT)
            if (enabled == null && lower.startsWith("enabled:")) {
                enabled = "enabled: true" in lower
            }
            if (lower.startsWith("bonded devices") || lower == "bonded devices:") {
                inBonded = true
                continue
            }
            if (inBonded) {
                if (trimmed.isEmpty()) continue
                val macMatch = Regex("([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}").find(trimmed)
                if (macMatch != null) {
                    val name = trimmed.substringBefore(macMatch.value).trim().trimEnd(':').trim()
                    devices.add(
                        BluetoothDeviceInfo(
                            name = name.ifEmpty { macMatch.value },
                            macAddress = macMatch.value.uppercase(Locale.ROOT),
                        ),
                    )
                }
            }
        }
        return BluetoothStateSnapshot(enabled = enabled, bondedDevices = devices.distinct())
    }

    fun parseDumpsysDisplayOutput(output: String): DisplayStateSnapshot {
        if (output.isBlank()) return DisplayStateSnapshot()
        var width: Int? = null
        var height: Int? = null
        var density: Int? = null
        var refresh: Float? = null
        for (line in output.lineSequence()) {
            val trimmed = line.trim()
            if (width == null && "real" in trimmed) {
                val match = Regex("real\\s+(\\d+)\\s*x\\s*(\\d+)").find(trimmed)
                if (match != null) {
                    width = match.groupValues[1].toIntOrNull()
                    height = match.groupValues[2].toIntOrNull()
                }
            }
            if (density == null && "density" in trimmed) {
                density = Regex("density\\s+(\\d+)", RegexOption.IGNORE_CASE)
                    .find(trimmed)
                    ?.groupValues
                    ?.getOrNull(1)
                    ?.toIntOrNull()
            }
            if (refresh == null) {
                val rateMatch = Regex("([0-9]+(?:\\.[0-9]+)?)\\s*(hz|fps)", RegexOption.IGNORE_CASE)
                    .find(trimmed)
                if (rateMatch != null) {
                    refresh = rateMatch.groupValues[1].toFloatOrNull()
                }
            }
        }
        return DisplayStateSnapshot(width, height, density, refresh)
    }

    fun parseWmSizeOutput(output: String): DisplaySize? {
        for (line in output.lineSequence()) {
            val match = Regex("(\\d+)\\s*x\\s*(\\d+)").find(line) ?: continue
            val width = match.groupValues[1].toIntOrNull() ?: continue
            val height = match.groupValues[2].toIntOrNull() ?: continue
            if (width > 0 && height > 0) return DisplaySize(width, height)
        }
        return null
    }

    fun parseWmDensityOutput(output: String): Int? {
        for (line in output.lineSequence()) {
            val value = Regex("(\\d+)").find(line)?.groupValues?.getOrNull(1)?.toIntOrNull()
            if (value != null && value > 0) return value
        }
        return null
    }

    fun parseAccessibilityEnabled(output: String): Boolean? {
        return when (parseGlobalSettingValue(output).lowercase(Locale.ROOT)) {
            "1", "true", "enabled" -> true
            "0", "false", "disabled" -> false
            else -> null
        }
    }

    fun parseAccessibilityServices(output: String): List<String> {
        val raw = parseGlobalSettingValue(output).ifEmpty { return emptyList() }
        return raw.split(':')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }

    fun parseAccessibilityCandidates(output: String): List<String> {
        if (output.isBlank()) return emptyList()
        val result = LinkedHashSet<String>()
        val componentRegex = Regex(
            "([a-zA-Z][a-zA-Z0-9_]*(?:\\.[a-zA-Z0-9_]+)+)/([a-zA-Z0-9_.$]+)",
        )
        for (line in output.lineSequence()) {
            componentRegex.findAll(line).forEach { match ->
                val pkg = match.groupValues[1]
                val className = match.groupValues[2]
                val resolvedClass = if (className.startsWith(".")) pkg + className else className
                result.add("$pkg/$resolvedClass")
            }
        }
        return result.toList()
    }

    fun parseDumpsysConnectivityOutput(output: String): NetworkStateSnapshot {
        if (output.isBlank()) return NetworkStateSnapshot()
        var ip: String? = null
        var ssid: String? = null
        var rssi: Int? = null
        val ipv4Regex = Regex("\\b(\\d{1,3}(?:\\.\\d{1,3}){3})\\b")
        for (line in output.lineSequence()) {
            val trimmed = line.trim()
            if (ip == null && ("linkaddresses" in trimmed.lowercase(Locale.ROOT) || "inet " in trimmed)) {
                val candidate = ipv4Regex.find(trimmed)?.groupValues?.getOrNull(1)
                if (candidate != null && candidate != "0.0.0.0") ip = candidate
            }
            val lower = trimmed.lowercase(Locale.ROOT)
            if (ssid == null && lower.startsWith("ssid")) {
                ssid = trimmed.substringAfter('=').trim().trim('"').ifEmpty { null }
            }
            if (rssi == null && "rssi" in lower) {
                rssi = Regex("-?\\d+").find(trimmed.substringAfter("rssi"))?.value?.toIntOrNull()
            }
        }
        return NetworkStateSnapshot(ipAddress = ip, wifiSsid = ssid, wifiRssi = rssi)
    }

    fun parseDumpsysWifiOutput(output: String): NetworkStateSnapshot {
        if (output.isBlank()) return NetworkStateSnapshot()
        var ssid: String? = null
        var rssi: Int? = null
        var ip: String? = null
        for (line in output.lineSequence()) {
            val trimmed = line.trim()
            val lower = trimmed.lowercase(Locale.ROOT)
            if (ssid == null && "ssid" in lower && "ssid=" in lower) {
                ssid = trimmed.substringAfter("SSID=", "")
                    .substringBefore(',').trim().trim('"').ifEmpty { null }
            }
            if (rssi == null && "rssi" in lower) {
                rssi = Regex("-?\\d+").find(trimmed.substringAfter("rssi"))?.value?.toIntOrNull()
            }
            if (ip == null && "ip" in lower) {
                val candidate = Regex("\\b(\\d{1,3}(?:\\.\\d{1,3}){3})\\b")
                    .find(trimmed)?.groupValues?.getOrNull(1)
                if (candidate != null && candidate != "0.0.0.0") ip = candidate
            }
        }
        return NetworkStateSnapshot(ipAddress = ip, wifiSsid = ssid, wifiRssi = rssi)
    }

    fun parseDumpsysPowerOutput(output: String): PowerStateSnapshot {
        if (output.isBlank()) return PowerStateSnapshot()
        var wakefulness: String? = null
        var screenOn: Boolean? = null
        var plugType: String? = null
        var batteryLevel: Int? = null
        for (line in output.lineSequence()) {
            val trimmed = line.trim()
            val lower = trimmed.lowercase(Locale.ROOT)
            if (wakefulness == null && "mwakefulness=" in lower) {
                wakefulness = trimmed.substringAfter('=').trim().ifEmpty { null }
            }
            if (screenOn == null && "mscreenon=" in lower) {
                screenOn = when {
                    "true" in lower -> true
                    "false" in lower -> false
                    else -> null
                }
            }
            if (plugType == null && "plugged" in lower) {
                plugType = trimmed.substringAfter('=').trim().ifEmpty { null }
            }
            if (batteryLevel == null && "level" in lower && "battery" in lower) {
                batteryLevel = Regex("level\\s*[=:]\\s*(\\d+)", RegexOption.IGNORE_CASE)
                    .find(trimmed)?.groupValues?.getOrNull(1)?.toIntOrNull()
            }
        }
        return PowerStateSnapshot(wakefulness, screenOn, plugType, batteryLevel)
    }

    fun parseDumpsysWindowOutput(output: String): WindowFocusSnapshot {
        if (output.isBlank()) return WindowFocusSnapshot()
        for (line in output.lineSequence()) {
            val trimmed = line.trim()
            if ("mcurrentfocus" in trimmed.lowercase(Locale.ROOT)) {
                val raw = trimmed.substringAfter('=').trim()
                if (raw.isEmpty() || raw == "null") return WindowFocusSnapshot()
                val match = Regex("([a-zA-Z][a-zA-Z0-9_.]+)/([a-zA-Z0-9_.$]+)").find(raw)
                if (match != null) {
                    return WindowFocusSnapshot(
                        focusPackage = match.groupValues[1],
                        focusActivity = match.groupValues[2],
                    )
                }
            }
        }
        return WindowFocusSnapshot()
    }

    private fun extractFirstLong(line: String): Long {
        return line.split(Regex("\\s+"))
            .drop(1)
            .firstNotNullOfOrNull { it.toLongOrNull() }
            ?: 0L
    }
}
