package io.pureg.adb

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

data class RemoteFileEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val isSymlink: Boolean,
    val sizeBytes: Long,
    val mtimeSeconds: Long,
    val mode: Int,
)

data class RemoteFileStat(
    val path: String,
    val isDirectory: Boolean,
    val isSymlink: Boolean,
    val sizeBytes: Long,
    val mtimeSeconds: Long,
    val mode: Int,
)

/**
 * Codificação e validação pura do protocolo binário `ADB SYNC` (`sync:`):
 * - Envio de ficheiros (`SEND` + blocos `DATA` + `DONE`)
 * - Download em stream (`RECV` + `DATA` + `DONE`)
 * - Listagem (`LIST`/`LIS2`) e metadados (`STAT`/`STA2`)
 * - Validação estrita de caminhos remotos para impedir *path traversal* e injeção.
 */
object AdbSyncProtocol {

    const val SYNC_DATA_MAX = 64 * 1024
    const val DEFAULT_FILE_MODE = 420 // 0644 em octal (rw-r--r--)

    const val REMOTE_DIR_DOWNLOAD = "/sdcard/Download"
    const val REMOTE_DIR_MOVIES = "/sdcard/Movies"
    const val REMOTE_DIR_TMP = "/data/local/tmp"

    private val ID_SEND = "SEND".toByteArray(StandardCharsets.US_ASCII)
    private val ID_STAT = "STAT".toByteArray(StandardCharsets.US_ASCII)
    private val ID_STA2 = "STA2".toByteArray(StandardCharsets.US_ASCII)
    private val ID_LIST = "LIST".toByteArray(StandardCharsets.US_ASCII)
    private val ID_LIS2 = "LIS2".toByteArray(StandardCharsets.US_ASCII)
    private val ID_RECV = "RECV".toByteArray(StandardCharsets.US_ASCII)
    private val ID_DATA = "DATA".toByteArray(StandardCharsets.US_ASCII)
    private val ID_DONE = "DONE".toByteArray(StandardCharsets.US_ASCII)
    private val ID_QUIT = "QUIT".toByteArray(StandardCharsets.US_ASCII)

    fun sanitizeRemoteFileName(rawName: String, fallbackName: String = "file.bin"): String {
        val base = rawName.trim()
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace("..", "_")
            .replace(Regex("[^\\p{L}\\p{N}._ -]"), "_")
            .replace(Regex("\\s+"), "_")
            .trim('.', '_', ' ')
            .take(120)
        return base.ifEmpty { fallbackName }
    }

    fun buildSafeRemotePath(directory: String, rawFileName: String): String {
        require(
            AdbPathValidator.isValidUserPath(directory) ||
                directory == AdbPathValidator.TEMP_ROOT,
        ) {
            "Diretório remoto não autorizado para ADB SYNC: $directory"
        }
        val safeName = sanitizeRemoteFileName(rawFileName)
        return AdbPathValidator.normalize("$directory/$safeName")
            ?: throw IllegalArgumentException("Caminho remoto inválido para ADB SYNC.")
    }

    fun buildSendFrame(remotePath: String, mode: Int = DEFAULT_FILE_MODE): ByteArray {
        require(isValidSyncPath(remotePath)) {
            "Caminho remoto inválido para ADB SYNC SEND."
        }
        val specBytes = "$remotePath,$mode".toByteArray(StandardCharsets.UTF_8)
        return ByteBuffer.allocate(8 + specBytes.size)
            .order(ByteOrder.LITTLE_ENDIAN)
            .put(ID_SEND)
            .putInt(specBytes.size)
            .put(specBytes)
            .array()
    }

    fun buildStatFrame(remotePath: String, useSta2: Boolean = true): ByteArray {
        require(isValidSyncPath(remotePath)) {
            "Caminho remoto inválido para ADB SYNC STAT."
        }
        return buildPathFrame(if (useSta2) ID_STA2 else ID_STAT, remotePath)
    }

    fun buildListFrame(remotePath: String, useLis2: Boolean = true): ByteArray {
        require(isValidSyncPath(remotePath)) {
            "Caminho remoto inválido para ADB SYNC LIST."
        }
        return buildPathFrame(if (useLis2) ID_LIS2 else ID_LIST, remotePath)
    }

    fun buildRecvFrame(remotePath: String): ByteArray {
        require(isValidSyncPath(remotePath)) {
            "Caminho remoto inválido para ADB SYNC RECV."
        }
        return buildPathFrame(ID_RECV, remotePath)
    }

    fun buildDataFrame(buffer: ByteArray, length: Int): ByteArray {
        require(length in 1..SYNC_DATA_MAX && length <= buffer.size) {
            "Tamanho de bloco DATA inválido: $length"
        }
        return ByteBuffer.allocate(8 + length)
            .order(ByteOrder.LITTLE_ENDIAN)
            .put(ID_DATA)
            .putInt(length)
            .put(buffer, 0, length)
            .array()
    }

    fun buildDoneFrame(mtimeSeconds: Long): ByteArray {
        return ByteBuffer.allocate(8)
            .order(ByteOrder.LITTLE_ENDIAN)
            .put(ID_DONE)
            .putInt((mtimeSeconds and 0xFFFFFFFFL).toInt())
            .array()
    }

    fun buildQuitFrame(): ByteArray {
        return ByteBuffer.allocate(8)
            .order(ByteOrder.LITTLE_ENDIAN)
            .put(ID_QUIT)
            .putInt(0)
            .array()
    }

    fun parseSyncResponse(bytes: ByteArray): Result<Unit> {
        if (bytes.size < 8) {
            return Result.failure(IllegalStateException("Resposta ADB SYNC incompleta (${bytes.size} bytes)."))
        }
        val id = String(bytes, 0, 4, StandardCharsets.US_ASCII)
        val len = ByteBuffer.wrap(bytes, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
        return when (id) {
            "OKAY" -> Result.success(Unit)
            "FAIL" -> Result.failure(
                IllegalStateException("ADB SYNC FAIL: ${parseFailMessage(bytes)}"),
            )
            else -> Result.failure(IllegalStateException("Resposta ADB SYNC desconhecida: $id"))
        }
    }

    fun parseStatPayload(
        remotePath: String,
        payload: ByteArray,
        useSta2: Boolean,
    ): RemoteFileStat? {
        val required = if (useSta2) 20 else 12
        if (payload.size < required) return null
        val buffer = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        val mode = buffer.int
        val size = if (useSta2) {
            buffer.long
        } else {
            buffer.int.toLong() and 0xFFFFFFFFL
        }
        val mtime = if (useSta2) {
            buffer.long
        } else {
            buffer.int.toLong() and 0xFFFFFFFFL
        }
        return RemoteFileStat(
            path = remotePath,
            isDirectory = modeIsDirectory(mode),
            isSymlink = modeIsSymlink(mode),
            sizeBytes = size,
            mtimeSeconds = mtime,
            mode = mode,
        )
    }

    fun parseDentPayload(
        parentPath: String,
        payload: ByteArray,
        useLis2: Boolean,
    ): RemoteFileEntry? {
        val fixed = if (useLis2) 20 else 12
        if (payload.size < fixed + 4) return null
        val buffer = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        val mode = buffer.int
        val size = if (useLis2) {
            buffer.long
        } else {
            buffer.int.toLong() and 0xFFFFFFFFL
        }
        val mtime = if (useLis2) {
            buffer.long
        } else {
            buffer.int.toLong() and 0xFFFFFFFFL
        }
        val nameLen = buffer.int
        if (nameLen < 0 || nameLen > buffer.remaining()) return null
        val nameBytes = ByteArray(nameLen)
        buffer.get(nameBytes)
        val name = String(nameBytes, StandardCharsets.UTF_8)
        if (!AdbPathValidator.isValidName(name)) return null
        val path = AdbPathValidator.normalize("$parentPath/$name") ?: return null
        return RemoteFileEntry(
            name = name,
            path = path,
            isDirectory = modeIsDirectory(mode),
            isSymlink = modeIsSymlink(mode),
            sizeBytes = size,
            mtimeSeconds = mtime,
            mode = mode,
        )
    }

    fun parseFailMessage(payload: ByteArray): String {
        if (payload.size < 8) return "Falha ADB SYNC sem detalhe."
        val len = ByteBuffer.wrap(payload, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
        val safeLen = len.coerceIn(0, (payload.size - 8).coerceAtLeast(0))
        return if (safeLen > 0) {
            String(payload, 8, safeLen, StandardCharsets.UTF_8)
        } else {
            "Falha ADB SYNC sem detalhe."
        }
    }

    fun modeIsDirectory(mode: Int): Boolean = (mode and 0xF000) == 0x4000

    fun modeIsSymlink(mode: Int): Boolean = (mode and 0xF000) == 0xA000

    private fun isValidSyncPath(path: String): Boolean =
        AdbPathValidator.isValidUserPath(path) || AdbPathValidator.isValidTempPath(path)

    private fun buildPathFrame(id: ByteArray, path: String): ByteArray {
        val pathBytes = path.toByteArray(StandardCharsets.UTF_8)
        return ByteBuffer.allocate(8 + pathBytes.size)
            .order(ByteOrder.LITTLE_ENDIAN)
            .put(id)
            .putInt(pathBytes.size)
            .put(pathBytes)
            .array()
    }
}
