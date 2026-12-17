package io.pureg.adb

/**
 * Validação pura de caminhos remotos usados pelo ADB SYNC e pela whitelist de comandos.
 * Restringe a gestão de ficheiros a caminhos de utilizador e ao diretório temporário,
 * bloqueando path traversal, separadores Windows e metacaracteres de shell.
 */
object AdbPathValidator {

    const val USER_ROOT = "/sdcard"
    const val USER_EMULATED_ROOT = "/storage/emulated/0"
    const val TEMP_ROOT = "/data/local/tmp"
    const val DATA_ROOT = "/data"

    private val USER_ROOTS = listOf(USER_ROOT, USER_EMULATED_ROOT)
    private val FORBIDDEN_CHARS = charArrayOf(
        ';', '|', '&', '$', '`', '<', '>', '\'', '"', '\\', '\n', '\r', '\u0000',
        '*', '?', ':',
    )
    private val ALLOWED_PUNCTUATION = setOf(
        ' ', '.', '_', '-', '+', ',', '@', '#', '%', '!', '(', ')', '[', ']', '{', '}',
    )
    private const val MAX_NAME_LENGTH = 128

    /**
     * Normaliza um caminho absoluto POSIX. Devolve `null` para caminhos relativos,
     * com `..`/`.`, caracteres de controlo/metacaracteres ou segmentos demasiado longos.
     */
    fun normalize(rawPath: String): String? {
        val trimmed = rawPath.trim()
        if (trimmed.isEmpty() || !trimmed.startsWith("/")) return null
        if (trimmed.any { it in FORBIDDEN_CHARS }) return null
        val segments = trimmed.split('/').filter { it.isNotEmpty() }
        if (segments.any { it == "." || it == ".." }) return null
        if (segments.any { it.length > MAX_NAME_LENGTH }) return null
        if (segments.any { segment -> segment.any { !isAllowedNameChar(it) } }) return null
        return "/" + segments.joinToString("/")
    }

    fun isValidUserPath(path: String): Boolean {
        val normalized = normalize(path) ?: return false
        return isUserRoot(normalized) || USER_ROOTS.any { normalized.startsWith("$it/") }
    }

    fun isValidTempPath(path: String): Boolean {
        val normalized = normalize(path) ?: return false
        return normalized.startsWith("$TEMP_ROOT/")
    }

    fun isValidStoragePath(path: String): Boolean {
        val normalized = normalize(path) ?: return false
        return normalized == DATA_ROOT || isValidUserPath(normalized)
    }

    fun isValidName(name: String): Boolean {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_NAME_LENGTH) return false
        if (trimmed == "." || trimmed == ".." || '/' in trimmed) return false
        if (trimmed.any { it in FORBIDDEN_CHARS }) return false
        return trimmed.all { isAllowedNameChar(it) }
    }

    /**
     * Resolve um filho de um diretório de utilizador, validando o pai e o nome.
     * Devolve `null` se o resultado não for um caminho de utilizador válido.
     */
    fun resolveChild(parent: String, name: String): String? {
        val normalizedParent = normalize(parent) ?: return null
        if (!isValidUserPath(normalizedParent)) return null
        if (!isValidName(name)) return null
        return normalize("$normalizedParent/${name.trim()}")
    }

    fun isUserRoot(path: String): Boolean {
        val normalized = normalize(path) ?: return false
        return normalized in USER_ROOTS
    }

    /**
     * Envolve um caminho válido em aspas simples. O validador proíbe aspas simples,
     * pelo que não é necessária qualquer sequência de escape adicional.
     */
    fun quoteForShell(path: String): String {
        val normalized = normalize(path)
            ?: throw IllegalArgumentException("Caminho remoto inválido: $path")
        require(
            isValidUserPath(normalized) ||
                isValidTempPath(normalized) ||
                normalized == DATA_ROOT,
        ) {
            "Caminho remoto não autorizado: $path"
        }
        return "'$normalized'"
    }

    private fun isAllowedNameChar(ch: Char): Boolean {
        if (ch.isLetterOrDigit()) return true
        return ch in ALLOWED_PUNCTUATION
    }
}
