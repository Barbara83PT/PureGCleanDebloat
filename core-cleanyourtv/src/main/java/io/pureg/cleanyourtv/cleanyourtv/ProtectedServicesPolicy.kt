package io.pureg.cleanyourtv.cleanyourtv

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import java.util.Locale

/**
 * Política inviolável e centralizada de proteção permanente do ecossistema PureG.
 *
 * Bloqueia permanentemente qualquer tentativa de desativação (`disable`) ou remoção (`uninstall`)
 * dos 5 pilares essenciais da TV, tanto nos perfis automáticos (Seguro / Hard) do CleanYourTV
 * como no controlo manual individual e na camada de execução ADB.
 */
object ProtectedServicesPolicy {

    const val PUREG_BASE_PACKAGE = "io.pureg.launcher"
    const val PUREG_CLEAN_DEBLOAT_BASE_PACKAGE = "io.pureg.cleandebloat"
    const val CLEANYOURTV_BASE_PACKAGE = "io.pureg.cleanyourtv"
    const val PUREG_TV_COMPANION_BASE_PACKAGE = "io.pureg.tvcompanion"

    enum class ProtectionPillar {
        PLAY_STORE_AND_ACCOUNT,
        CHROMECAST_BUILT_IN,
        GOOGLE_HOME_REMOTE,
        OTA_AND_REMOTE_FIRMWARE,
        ANTI_BRICK_AND_PUREG,
    }

    private val PLAY_STORE_AND_ACCOUNT_PACKAGES: Set<String> = setOf(
        "com.android.vending",
        "com.google.android.gms",
        "com.google.android.gsf",
        "com.google.android.gsf.login",
        "com.google.android.ext.services",
        "com.google.android.ext.shared",
        "android.ext.services",
        "android.ext.shared",
        "com.google.android.gms.policy_sidecar_aps",
    )

    private val CHROMECAST_EXACT_PACKAGES: Set<String> = setOf(
        "com.google.android.apps.mediashell",
    )

    private val GOOGLE_HOME_REMOTE_EXACT_PACKAGES: Set<String> = setOf(
        "com.google.android.tv.remote.service",
        "com.google.android.tv.remote",
        "com.android.tv.remote",
        "com.android.bluetooth",
        "com.google.android.bluetooth",
        "com.android.bluetoothmidiservice",
    )

    private val KNOWN_OTA_AND_FIRMWARE_PACKAGES: Set<String> = setOf(
        "com.google.android.tv.dfuservice",
        "com.google.android.factoryota",
        "com.google.android.gms.ota",
        "com.android.dynsystem",
        "com.android.ota",
        "com.google.android.ota",
        "com.tcl.ota",
        "com.tcl.fota",
        "com.tcl.systemupdate",
        "com.tcl.sysupdate",
        "com.tcl.rcu.update",
        "com.xiaomi.mitv.upgrade",
        "com.xiaomi.tv.upgrade",
        "com.xiaomi.tv.rcuupdate",
        "com.xiaomi.mitv.ota",
        "com.sony.dtv.ota",
        "com.sony.dtv.softwareupdate",
        "com.sony.dtv.remotecontrol",
        "org.droidtv.ota",
        "org.droidtv.rcuupdate",
        "org.droidtv.firmware",
        "com.hisense.ota",
        "com.hisense.fota",
        "com.hisense.systemupdate",
        "com.nvidia.ota",
        "com.nvidia.shield.ota",
        "com.nvidia.accessory",
        "com.nvidia.remotecontrol",
        "com.amlogic.ota",
        "com.amlogic.update",
        "com.droidlogic.ota",
        "com.mediatek.ota",
        "com.realtek.ota",
        "com.realtek.rcu",
    )

    private val ANTI_BRICK_EXACT_PACKAGES: Set<String> = setOf(
        "android",
        "com.android.systemui",
        "com.android.settings",
        "com.android.tv.settings",
        "com.android.tv.frameworkpackagestubs",
        "com.google.android.tv.frameworkpackagestubs",
        "com.android.providers.settings",
        "com.android.providers.tv",
        "com.google.android.partnersetup",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.android.networkstack",
        "com.google.android.networkstack",
        "com.android.wifi",
        "com.android.keychain",
        "com.android.shell",
        "com.android.se",
        "com.android.phone",
        "com.android.modulemetadata",
        "com.google.android.modulemetadata",
        "com.android.webview",
        "com.google.android.webview",
        "com.android.inputmethod.latin",
        "com.google.android.inputmethod.latin",
        "com.android.location.fused",
        "com.android.sdksandbox",
        "com.google.android.sdksandbox",
        "com.cltv.mal",
        "com.mediatek.tis",
        "com.mediatek.tv.service",
        "com.mediatek.tv.agent",
    )

    private val ANTI_BRICK_PREFIXES: List<String> = listOf(
        "android.",
        "com.android.providers.",
        "com.android.internal.",
        "com.android.server.",
        "com.android.networkstack.",
        "com.google.android.networkstack",
        "com.google.android.overlay.",
    )

    private val CAST_SUBSTRING_MARKERS = listOf(
        "mediashell",
        "chromecast",
        "googlecast",
        "cast.receiver",
    )

    private val REMOTE_SUBSTRING_MARKERS = listOf(
        "remote.service",
        "tv.remote.",
        "virtualremote",
        "android.bluetooth",
    )

    private val TV_REMOTE_EXACT_SUFFIX_REGEX = Regex("(^|\\.)tv\\.remote$")

    private val OTA_TOKEN_REGEX =
        Regex("(^|[._-])ota([._-]|$|service|update|updater|agent|client)")
    private val RCU_TOKEN_REGEX =
        Regex("(^|[._-])rcu([._-]|$|update|updater|service|firmware|manager|ota)")

    private val OTA_FIRMWARE_SUBSTRINGS = listOf(
        ".ota",
        "fota",
        "updater",
        "sysupdate",
        "systemupdate",
        "upgrade",
        "firmware",
        "remote.service",
        "accessory",
        "dfuservice",
        "ble.remote",
        "bt.remote",
    )

    private val REMOTE_CONTROL_FIRMWARE_SUFFIX_BLACKLIST = listOf(
        ".logging",
        ".telemetry",
        ".analytics",
        ".feedback",
    )

    /**
     * Devolve o pilar de proteção aplicável ao pacote, ou `null` se o pacote puder ser gerido
     * pelo utilizador / CleanYourTV.
     *
     * Por omissão, `isSystemPackage = true` (fail-closed) para que verificações sem contexto
     * protejam sempre pacotes suspeitos de OTA/firmware/Cast/Remote.
     */
    fun protectionPillarFor(
        packageName: String,
        selfPackageName: String = PUREG_BASE_PACKAGE,
        extraProtectedPackages: Set<String> = emptySet(),
        isSystemPackage: Boolean = true,
    ): ProtectionPillar? {
        val normalized = packageName.trim()
        if (normalized.isEmpty()) return ProtectionPillar.ANTI_BRICK_AND_PUREG
        val lower = normalized.lowercase(Locale.ROOT)
        val selfLower = selfPackageName.trim().lowercase(Locale.ROOT)
        val normalizedExtra = if (extraProtectedPackages.isEmpty()) {
            emptySet()
        } else {
            extraProtectedPackages.asSequence()
                .map { it.trim().lowercase(Locale.ROOT) }
                .filter { it.isNotEmpty() }
                .toSet()
        }

        if (lower == selfLower ||
            lower == PUREG_BASE_PACKAGE ||
            lower == "$PUREG_BASE_PACKAGE.debug" ||
            lower == PUREG_CLEAN_DEBLOAT_BASE_PACKAGE ||
            lower == "$PUREG_CLEAN_DEBLOAT_BASE_PACKAGE.debug" ||
            lower == CLEANYOURTV_BASE_PACKAGE ||
            lower == "$CLEANYOURTV_BASE_PACKAGE.debug" ||
            lower == PUREG_TV_COMPANION_BASE_PACKAGE ||
            lower == "$PUREG_TV_COMPANION_BASE_PACKAGE.debug" ||
            lower in normalizedExtra
        ) {
            return ProtectionPillar.ANTI_BRICK_AND_PUREG
        }

        if (lower in PLAY_STORE_AND_ACCOUNT_PACKAGES) {
            return ProtectionPillar.PLAY_STORE_AND_ACCOUNT
        }

        if (lower in CHROMECAST_EXACT_PACKAGES ||
            (isSystemPackage && CAST_SUBSTRING_MARKERS.any { it in lower })
        ) {
            return ProtectionPillar.CHROMECAST_BUILT_IN
        }

        if (lower in GOOGLE_HOME_REMOTE_EXACT_PACKAGES) {
            return ProtectionPillar.GOOGLE_HOME_REMOTE
        }

        if (lower in KNOWN_OTA_AND_FIRMWARE_PACKAGES) {
            return ProtectionPillar.OTA_AND_REMOTE_FIRMWARE
        }
        if (isSystemPackage && matchesOtaOrFirmwarePattern(lower)) {
            return ProtectionPillar.OTA_AND_REMOTE_FIRMWARE
        }

        if (isSystemPackage &&
            (REMOTE_SUBSTRING_MARKERS.any { it in lower } || TV_REMOTE_EXACT_SUFFIX_REGEX.containsMatchIn(lower)) &&
            REMOTE_CONTROL_FIRMWARE_SUFFIX_BLACKLIST.none { lower.endsWith(it) }
        ) {
            return ProtectionPillar.GOOGLE_HOME_REMOTE
        }

        if (lower in ANTI_BRICK_EXACT_PACKAGES ||
            ANTI_BRICK_PREFIXES.any { prefix -> lower.startsWith(prefix) }
        ) {
            return ProtectionPillar.ANTI_BRICK_AND_PUREG
        }

        return null
    }

    fun isProtected(
        packageName: String,
        selfPackageName: String = PUREG_BASE_PACKAGE,
        extraProtectedPackages: Set<String> = emptySet(),
        isSystemPackage: Boolean = true,
    ): Boolean = protectionPillarFor(
        packageName = packageName,
        selfPackageName = selfPackageName,
        extraProtectedPackages = extraProtectedPackages,
        isSystemPackage = isSystemPackage,
    ) != null

    fun filterProtectedPackages(
        candidates: Iterable<String>,
        selfPackageName: String = PUREG_BASE_PACKAGE,
        extraProtectedPackages: Set<String> = emptySet(),
        systemPackages: Set<String>? = null,
    ): List<String> {
        return candidates.filter { pkg ->
            val isSys = systemPackages?.let { pkg in it } ?: true
            !isProtected(
                packageName = pkg,
                selfPackageName = selfPackageName,
                extraProtectedPackages = extraProtectedPackages,
                isSystemPackage = isSys,
            )
        }
    }

    fun shouldIncludeInInventory(isProtected: Boolean, isDisabled: Boolean): Boolean =
        !isProtected || isDisabled

    fun filterProtectedDisableRequests(
        desiredDisabledMap: Map<String, Boolean>,
        isProtected: (String) -> Boolean,
    ): Map<String, Boolean> = desiredDisabledMap.filter { (packageName, shouldDisable) ->
        !shouldDisable || !isProtected(packageName)
    }

    /**
     * Resolve dinamicamente o teclado ativo e teclados habilitados no sistema local (versão TV).
     */
    fun resolveActiveKeyboardPackages(context: Context): Set<String> {
        val result = LinkedHashSet<String>()
        runCatching {
            val defaultIme = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.DEFAULT_INPUT_METHOD,
            )
            if (!defaultIme.isNullOrBlank()) {
                ComponentName.unflattenFromString(defaultIme)?.packageName
                    ?.lowercase(Locale.ROOT)
                    ?.let { result.add(it) }
            }
        }
        runCatching {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.enabledInputMethodList?.forEach { info ->
                info.packageName?.takeIf { it.isNotBlank() }?.lowercase(Locale.ROOT)?.let {
                    result.add(it)
                }
            }
        }
        return result
    }

    /**
     * Extrai os pacotes de teclados ativos de uma TV remota a partir das saídas ADB de
     * `settings get secure default_input_method` e `settings get secure enabled_input_methods`.
     */
    fun parseRemoteInputMethods(
        defaultInputMethodOutput: String?,
        enabledInputMethodsOutput: String?,
    ): Set<String> {
        val result = LinkedHashSet<String>()
        fun extractFromRaw(raw: String?) {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty() || trimmed.equals("null", ignoreCase = true)) return
            val lower = trimmed.lowercase(Locale.ROOT)
            if ("exception" in lower || "error:" in lower) return
            for (token in trimmed.split(':', '\n', '\r')) {
                val component = token.substringBefore(';').trim()
                val pkg = component.substringBefore('/', missingDelimiterValue = "").trim()
                if (pkg.isNotEmpty() && '.' in pkg) {
                    result.add(pkg.lowercase(Locale.ROOT))
                }
            }
        }
        extractFromRaw(defaultInputMethodOutput)
        extractFromRaw(enabledInputMethodsOutput)
        return result
    }

    private fun matchesOtaOrFirmwarePattern(lowerPackageName: String): Boolean {
        if (OTA_FIRMWARE_SUBSTRINGS.any { marker -> marker in lowerPackageName }) {
            return true
        }
        if ("remotecontrol" in lowerPackageName &&
            REMOTE_CONTROL_FIRMWARE_SUFFIX_BLACKLIST.none { lowerPackageName.endsWith(it) }
        ) {
            return true
        }
        if (OTA_TOKEN_REGEX.containsMatchIn(lowerPackageName)) {
            return true
        }
        if (RCU_TOKEN_REGEX.containsMatchIn(lowerPackageName)) {
            return true
        }
        return false
    }
}
