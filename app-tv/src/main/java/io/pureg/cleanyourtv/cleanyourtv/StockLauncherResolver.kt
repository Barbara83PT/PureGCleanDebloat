package io.pureg.cleanyourtv.cleanyourtv

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

/**
 * Descobre o componente `<package>/<activity>` da launcher original (stock) instalada no dispositivo
 * para permitir a troca limpa com `cmd package set-home-activity`.
 */
object StockLauncherResolver {

    val KNOWN_STOCK_LAUNCHER_PACKAGES = listOf(
        GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE,
        "com.google.android.tvlauncher",
        "com.google.android.leanbacklauncher",
        "com.mitv.tvhome",
        "com.tcl.tv.launcher",
        "com.sony.dtv.homelauncher",
    )

    private val GOOGLE_TV_RECOVERY_PACKAGES = listOf(
        GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE,
    )

    private val NON_LAUNCHER_SYSTEM_PACKAGES = setOf(
        "android",
        "com.android.systemui",
        "com.android.settings",
        "com.android.tv.settings",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
    )

    data class StockLauncherCandidate(
        val packageName: String,
        val componentName: String,
    )

    fun isPackageInstalled(context: Context, packageName: String): Boolean {
        return runCatching {
            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            true
        }.getOrDefault(false)
    }

    fun isPackageInstalledAndEnabled(context: Context, packageName: String): Boolean {
        return runCatching {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            info.enabled
        }.getOrDefault(false)
    }

    fun isPackageDisabled(context: Context, packageName: String): Boolean {
        return runCatching {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            !info.enabled
        }.getOrDefault(false)
    }

    fun isGoogleTvRecoveryConflict(context: Context): Boolean {
        return isPackageDisabled(context, GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE) &&
            isPackageInstalledAndEnabled(context, GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE)
    }

    /**
     * Lista os pacotes de sistema ativos que concorrem pela ação `CATEGORY_HOME`
     * (incluindo componentes de recuperação Google TV como `setupwraith` mesmo quando
     * `RecoveryActivity` ainda está dormente) para fixação segura via ADB.
     */
    fun resolveCompetingActiveHomePackages(
        context: Context,
        excludedPackages: Set<String> = defaultPuregExcludedPackages(context),
    ): List<String> {
        val pm = context.packageManager
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val flags = PackageManager.MATCH_DEFAULT_ONLY

        val resolved = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(homeIntent, PackageManager.ResolveInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(homeIntent, flags)
            }
        }.getOrDefault(emptyList())

        val competing = resolved.mapNotNull { info ->
            val activity = info.activityInfo ?: return@mapNotNull null
            val pkg = activity.packageName
            if (pkg in excludedPackages || pkg in NON_LAUNCHER_SYSTEM_PACKAGES) return@mapNotNull null
            val isSystemApp = (activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
            if (!isSystemApp && pkg !in KNOWN_STOCK_LAUNCHER_PACKAGES) return@mapNotNull null
            pkg
        }.distinct()

        val activeRecoveryPackages = GOOGLE_TV_RECOVERY_PACKAGES.filter { pkg ->
            isPackageInstalledAndEnabled(context, pkg)
        }

        return GoogleTvRecoverySafetyPolicy.mergeCompetingHomePackages(
            activeSystemHomePackages = competing,
            installedActiveRecoveryPackages = activeRecoveryPackages,
            knownStockLauncherPackages = KNOWN_STOCK_LAUNCHER_PACKAGES,
        )
    }

    fun resolveStockLauncher(
        context: Context,
        excludedPackages: Set<String> = defaultPuregExcludedPackages(context),
    ): StockLauncherCandidate? {
        val pm = context.packageManager
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)

        val flags = PackageManager.MATCH_DISABLED_COMPONENTS or
            PackageManager.MATCH_DISABLED_UNTIL_USED_COMPONENTS or
            PackageManager.MATCH_UNINSTALLED_PACKAGES

        val resolved = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(homeIntent, PackageManager.ResolveInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(homeIntent, flags)
            }
        }.getOrDefault(emptyList())

        val candidates = resolved.mapNotNull { info ->
            val activity = info.activityInfo ?: return@mapNotNull null
            if (activity.packageName in excludedPackages) return@mapNotNull null
            StockLauncherCandidate(
                packageName = activity.packageName,
                componentName = "${activity.packageName}/${activity.name}",
            )
        }

        val primary = KNOWN_STOCK_LAUNCHER_PACKAGES.firstNotNullOfOrNull { knownPkg ->
            candidates.firstOrNull { it.packageName == knownPkg }
        } ?: candidates.firstOrNull()
        if (primary != null) return primary

        // Fallback: se a launcher stock estiver desativada e a resolução geral de intents não a detetar,
        // inspeciona diretamente os pacotes conhecidos de launchers stock instalados.
        for (pkg in KNOWN_STOCK_LAUNCHER_PACKAGES) {
            val candidate = runCatching {
                val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(
                        pkg,
                        PackageManager.PackageInfoFlags.of(
                            (PackageManager.GET_ACTIVITIES or flags).toLong(),
                        ),
                    )
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES or flags)
                }
                val homeActivity = pkgInfo.activities?.firstOrNull { act ->
                    act.name.contains("Home", ignoreCase = true) || act.name.contains("Main", ignoreCase = true)
                } ?: pkgInfo.activities?.firstOrNull()

                homeActivity?.let { act ->
                    StockLauncherCandidate(
                        packageName = pkg,
                        componentName = "$pkg/${act.name}",
                    )
                }
            }.getOrNull()

            if (candidate != null) return candidate
        }

        return null
    }

    private fun defaultPuregExcludedPackages(context: Context): Set<String> = setOf(
        context.packageName,
        ProtectedServicesPolicy.PUREG_BASE_PACKAGE,
        "${ProtectedServicesPolicy.PUREG_BASE_PACKAGE}.debug",
    )
}
