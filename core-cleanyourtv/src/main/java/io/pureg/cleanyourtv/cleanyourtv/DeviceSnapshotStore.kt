package io.pureg.cleanyourtv.cleanyourtv

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * Armazenamento persistente de snapshots por dispositivo (`deviceGuid` / `deviceId`)
 * para permitir reversão total com 1 toque ao estado pré-otimização na versão telemóvel
 * e na versão TV.
 */
class DeviceSnapshotStore(filesDir: File) {

    constructor(context: Context) : this(context.applicationContext.filesDir)

    private val snapshotsDir = File(filesDir, SNAPSHOTS_DIR_NAME)

    data class RollbackPlan(
        val deviceId: String,
        val packagesToReenable: List<String>,
        val defaultHomeToRestore: String?,
    )

    suspend fun loadSnapshot(deviceId: String): DeviceDebloatSnapshot? = withContext(Dispatchers.IO) {
        synchronized(this@DeviceSnapshotStore) {
            readSnapshotFile(snapshotFileFor(deviceId))
        }
    }

    suspend fun listSnapshots(): List<DeviceDebloatSnapshot> = withContext(Dispatchers.IO) {
        synchronized(this@DeviceSnapshotStore) {
            snapshotsDir.listFiles()
                ?.filter { it.isFile && it.name.endsWith(".json") }
                ?.mapNotNull(::readSnapshotFile)
                ?.sortedByDescending { it.updatedAtMillis }
                .orEmpty()
        }
    }

    /**
     * Regista o estado inicial pré-otimização do dispositivo se ainda não existir snapshot.
     * Caso já exista, preserva intacto o estado baseline original (`defaultHomeBefore` e
     * `initiallyDisabledPackages`).
     */
    suspend fun captureBaselineIfAbsent(
        deviceId: String,
        deviceSpec: TargetDeviceSpec,
        defaultHomeBefore: String?,
        initiallyDisabledPackages: Set<String>,
        timestampMillis: Long = System.currentTimeMillis(),
    ): DeviceDebloatSnapshot = withContext(Dispatchers.IO) {
        synchronized(this@DeviceSnapshotStore) {
            val file = snapshotFileFor(deviceId)
            val existing = readSnapshotFile(file)
            if (existing != null) {
                return@synchronized existing
            }
            val created = DeviceDebloatSnapshot(
                deviceId = deviceId,
                deviceLabel = deviceSpec.displayName(),
                manufacturer = deviceSpec.manufacturer,
                model = deviceSpec.model,
                device = deviceSpec.device,
                defaultHomeBefore = defaultHomeBefore?.takeIf { it.isNotBlank() },
                initiallyDisabledPackages = initiallyDisabledPackages.toSet(),
                disabledByPureG = emptyList(),
                createdAtMillis = timestampMillis,
                updatedAtMillis = timestampMillis,
            )
            writeSnapshotFile(file, created)
            created
        }
    }

    suspend fun recordDisabled(
        deviceId: String,
        packageName: String,
        mode: String,
        timestampMillis: Long = System.currentTimeMillis(),
    ): DeviceDebloatSnapshot = withContext(Dispatchers.IO) {
        synchronized(this@DeviceSnapshotStore) {
            val file = snapshotFileFor(deviceId)
            val current = readSnapshotFile(file) ?: DeviceDebloatSnapshot(
                deviceId = deviceId,
                deviceLabel = deviceId,
                manufacturer = "",
                model = "",
                device = "",
                defaultHomeBefore = null,
                initiallyDisabledPackages = emptySet(),
                disabledByPureG = emptyList(),
                createdAtMillis = timestampMillis,
                updatedAtMillis = timestampMillis,
            )
            val updatedEntries = current.disabledByPureG.filterNot { it.packageName == packageName } +
                DebloatHistoryEntry(
                    packageName = packageName,
                    disabledAtMillis = timestampMillis,
                    previousState = "ENABLED",
                    mode = mode,
                )
            val updated = current.copy(
                disabledByPureG = updatedEntries,
                updatedAtMillis = timestampMillis,
            )
            writeSnapshotFile(file, updated)
            updated
        }
    }

    suspend fun recordRestored(
        deviceId: String,
        packageName: String,
        timestampMillis: Long = System.currentTimeMillis(),
    ): DeviceDebloatSnapshot? = withContext(Dispatchers.IO) {
        synchronized(this@DeviceSnapshotStore) {
            val file = snapshotFileFor(deviceId)
            val current = readSnapshotFile(file) ?: return@synchronized null
            val updated = current.copy(
                disabledByPureG = current.disabledByPureG.filterNot { it.packageName == packageName },
                updatedAtMillis = timestampMillis,
            )
            writeSnapshotFile(file, updated)
            updated
        }
    }

    /**
     * Constrói um plano seguro de reversão total com 1 toque para o dispositivo,
     * respeitando a ordem obrigatória de [GoogleTvRecoverySafetyPolicy] (`launcherx` antes de `setupwraith`).
     */
    suspend fun buildFullRollbackPlan(
        deviceId: String,
        currentDisabledPackages: Set<String>,
        isLauncherXInstalled: Boolean,
        knownStockLauncherPackages: List<String> = DEFAULT_STOCK_LAUNCHERS,
    ): RollbackPlan = withContext(Dispatchers.IO) {
        val snapshot = loadSnapshot(deviceId)
        val recorded = snapshot?.disabledByPureG?.map { it.packageName }.orEmpty()
        val candidates = recorded.distinct()
        val isLauncherXDisabled = GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE in currentDisabledPackages

        val ordered = GoogleTvRecoverySafetyPolicy.planSafeRestorePackages(
            candidates = candidates,
            isLauncherXInstalled = isLauncherXInstalled,
            isLauncherXDisabled = isLauncherXDisabled,
            knownStockLauncherPackages = knownStockLauncherPackages,
        )
        RollbackPlan(
            deviceId = deviceId,
            packagesToReenable = ordered,
            defaultHomeToRestore = snapshot?.defaultHomeBefore,
        )
    }

    suspend fun clearDisabledEntries(
        deviceId: String,
        timestampMillis: Long = System.currentTimeMillis(),
    ) = withContext(Dispatchers.IO) {
        synchronized(this@DeviceSnapshotStore) {
            val file = snapshotFileFor(deviceId)
            val current = readSnapshotFile(file) ?: return@synchronized
            writeSnapshotFile(
                file,
                current.copy(disabledByPureG = emptyList(), updatedAtMillis = timestampMillis),
            )
        }
    }

    suspend fun deleteSnapshot(deviceId: String) = withContext(Dispatchers.IO) {
        synchronized(this@DeviceSnapshotStore) {
            runCatching { snapshotFileFor(deviceId).delete() }
        }
    }

    private fun snapshotFileFor(deviceId: String): File {
        val safeId = deviceId.trim()
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .take(80)
            .ifEmpty { "default_tv" }
        return File(snapshotsDir, "$safeId.json")
    }

    private fun readSnapshotFile(file: File): DeviceDebloatSnapshot? {
        if (!file.isFile) return null
        return runCatching {
            val obj = JSONObject(file.readText(Charsets.UTF_8))
            val initDisabledArr = obj.optJSONArray("initiallyDisabledPackages") ?: JSONArray()
            val initDisabled = LinkedHashSet<String>(initDisabledArr.length())
            for (i in 0 until initDisabledArr.length()) {
                val pkg = initDisabledArr.optString(i).trim()
                if (pkg.isNotEmpty()) initDisabled.add(pkg)
            }
            val entriesArr = obj.optJSONArray("disabledByPureG") ?: JSONArray()
            val entries = ArrayList<DebloatHistoryEntry>(entriesArr.length())
            for (i in 0 until entriesArr.length()) {
                val eObj = entriesArr.optJSONObject(i) ?: continue
                val pkg = eObj.optString("packageName").trim()
                if (pkg.isEmpty()) continue
                entries.add(
                    DebloatHistoryEntry(
                        packageName = pkg,
                        disabledAtMillis = eObj.optLong("disabledAtMillis", 0L),
                        previousState = eObj.optString("previousState", "ENABLED"),
                        mode = eObj.optString("mode", "SAFE"),
                    ),
                )
            }
            DeviceDebloatSnapshot(
                deviceId = obj.optString("deviceId"),
                deviceLabel = obj.optString("deviceLabel"),
                manufacturer = obj.optString("manufacturer"),
                model = obj.optString("model"),
                device = obj.optString("device"),
                defaultHomeBefore = obj.optString("defaultHomeBefore").takeIf { it.isNotBlank() },
                initiallyDisabledPackages = initDisabled,
                disabledByPureG = entries,
                createdAtMillis = obj.optLong("createdAtMillis", 0L),
                updatedAtMillis = obj.optLong("updatedAtMillis", 0L),
            )
        }.getOrNull()
    }

    private fun writeSnapshotFile(file: File, snapshot: DeviceDebloatSnapshot) {
        val root = JSONObject().apply {
            put("schemaVersion", SCHEMA_VERSION)
            put("deviceId", snapshot.deviceId)
            put("deviceLabel", snapshot.deviceLabel)
            put("manufacturer", snapshot.manufacturer)
            put("model", snapshot.model)
            put("device", snapshot.device)
            put("defaultHomeBefore", snapshot.defaultHomeBefore ?: "")
            put("initiallyDisabledPackages", JSONArray(snapshot.initiallyDisabledPackages.toList()))
            put(
                "disabledByPureG",
                JSONArray().apply {
                    snapshot.disabledByPureG.forEach { entry ->
                        put(
                            JSONObject().apply {
                                put("packageName", entry.packageName)
                                put("disabledAtMillis", entry.disabledAtMillis)
                                put("previousState", entry.previousState)
                                put("mode", entry.mode)
                            },
                        )
                    }
                },
            )
            put("createdAtMillis", snapshot.createdAtMillis)
            put("updatedAtMillis", snapshot.updatedAtMillis)
        }

        file.parentFile?.mkdirs()
        val tmp = File("${file.path}.tmp")
        FileOutputStream(tmp).use { out ->
            out.write(root.toString().toByteArray(Charsets.UTF_8))
            out.fd.sync()
        }
        if (file.exists()) {
            file.delete()
        }
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }

    companion object {
        private const val SCHEMA_VERSION = 1
        private const val SNAPSHOTS_DIR_NAME = "device_snapshots"
        val DEFAULT_STOCK_LAUNCHERS = listOf(
            GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE,
            "com.google.android.tvlauncher",
            "com.google.android.leanbacklauncher",
            "com.mitv.tvhome",
            "com.tcl.tv.launcher",
            "com.sony.dtv.homelauncher",
        )
    }
}
