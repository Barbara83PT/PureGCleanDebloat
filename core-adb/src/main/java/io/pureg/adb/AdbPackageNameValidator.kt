package io.pureg.adb

/**
 * Validador puro de nomes de pacotes Android, nomes de componentes e caracteres proibidos de shell.
 */
object AdbPackageNameValidator {

    val FORBIDDEN_SHELL_CHARS: CharArray = charArrayOf(
        ';', '|', '&', '$', '`', '\n', '\r', '>', '<', '\'', '"', '\\', '(', ')',
    )

    private val PACKAGE_NAME_REGEX =
        Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")

    private val COMPONENT_NAME_REGEX =
        Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+/[a-zA-Z0-9_.$]+$")

    fun containsForbiddenShellChars(input: String): Boolean {
        return input.any { it in FORBIDDEN_SHELL_CHARS || it == '\u0000' }
    }

    fun isValidPackageName(packageName: String): Boolean {
        if (packageName.length !in 3..160) return false
        if (packageName.any { it in FORBIDDEN_SHELL_CHARS || it.isWhitespace() || it == '\u0000' }) {
            return false
        }
        return PACKAGE_NAME_REGEX.matches(packageName)
    }

    fun isValidComponentName(componentName: String): Boolean {
        if (componentName.length !in 5..240) return false
        if (componentName.any { it in FORBIDDEN_SHELL_CHARS || it.isWhitespace() || it == '\u0000' }) {
            return false
        }
        return COMPONENT_NAME_REGEX.matches(componentName)
    }
}
