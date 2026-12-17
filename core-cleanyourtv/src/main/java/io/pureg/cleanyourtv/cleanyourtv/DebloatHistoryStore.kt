package io.pureg.cleanyourtv.cleanyourtv

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * Registo local persistente em JSON dos pacotes desativados pela versão TV
 * para garantir reversão integral (`pm enable`) via rollback.
 */
class DebloatHistoryStore(
    filesDir: File,
    preloadSynchronously: Boolean = true,
) {

    constructor(context: Context) : this(
        filesDir = context.applicationContext.filesDir,
        preloadSynchronously = false,
    )

    private val logFile = File(filesDir, LOG_FILE_NAME)

    private val _entries = MutableStateFlow<List<DebloatHistoryEntry>>(emptyList())
    val entries: StateFlow<List<DebloatHistoryEntry>> = _entries.asStateFlow()

    @Volatile
    private var loadedFromDisk = false

    init {
        if (preloadSynchronously) {
            ensureLoadedLocked()
        }
    }

    suspend fun ensureLoaded() = withContext(Dispatchers.IO) {
        ensureLoadedLocked()
    }

    @Synchronized
    private fun ensureLoadedLocked() {
        if (loadedFromDisk) return
        loadedFromDisk = true
        _entries.value = loadEntries()
    }

    @Synchronized
    fun recordDisabled(packageName: String, mode: String, timestampMillis: Long = System.currentTimeMillis()) {
        ensureLoadedLocked()
        val current = _entries.value.filterNot { it.packageName == packageName }.toMutableList()
        current.add(
            DebloatHistoryEntry(
                packageName = packageName,
                disabledAtMillis = timestampMillis,
                previousState = "ENABLED",
                mode = mode,
            ),
        )
        persist(current)
    }

    @Synchronized
    fun removeRestored(packageName: String) {
        ensureLoadedLocked()
        val updated = _entries.value.filterNot { it.packageName == packageName }
        persist(updated)
    }

    @Synchronized
    fun clearAll() {
        loadedFromDisk = true
        persist(emptyList())
    }

    fun recordedPackages(): Set<String> {
        ensureLoadedLocked()
        return _entries.value.map { it.packageName }.toSet()
    }

    private fun loadEntries(): List<DebloatHistoryEntry> {
        if (!logFile.isFile) return emptyList()
        return runCatching {
            val array = JSONArray(logFile.readText(Charsets.UTF_8))
            val list = ArrayList<DebloatHistoryEntry>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val pkg = obj.optString("packageName").trim()
                if (pkg.isEmpty()) continue
                list.add(
                    DebloatHistoryEntry(
                        packageName = pkg,
                        disabledAtMillis = obj.optLong("disabledAtMillis", 0L),
                        previousState = obj.optString("previousState", "ENABLED"),
                        mode = obj.optString("mode", "AUTO"),
                    ),
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    private fun persist(entries: List<DebloatHistoryEntry>) {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(
                JSONObject().apply {
                    put("packageName", entry.packageName)
                    put("disabledAtMillis", entry.disabledAtMillis)
                    put("previousState", entry.previousState)
                    put("mode", entry.mode)
                },
            )
        }
        logFile.parentFile?.mkdirs()
        val tmp = File("${logFile.path}.tmp")
        FileOutputStream(tmp).use { out ->
            out.write(array.toString().toByteArray(Charsets.UTF_8))
            out.fd.sync()
        }
        if (logFile.exists()) {
            logFile.delete()
        }
        if (!tmp.renameTo(logFile)) {
            tmp.copyTo(logFile, overwrite = true)
            tmp.delete()
        }
        _entries.value = entries
    }

    companion object {
        private const val LOG_FILE_NAME = "debloat_rollback_log.json"
    }
}
