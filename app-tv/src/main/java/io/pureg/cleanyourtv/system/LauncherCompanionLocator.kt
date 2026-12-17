package io.pureg.cleanyourtv.system

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import io.pureg.cleanyourtv.bridge.CleanYourTvBridgeContract
import io.pureg.cleanyourtv.bridge.CompanionSignatureVerifier

/**
 * Descobre e comunica com a instalação verificada da PureG Launcher
 * e abre ecrãs de sistema Android TV (Definições / Opções de Programador).
 */
object LauncherCompanionLocator {

    data class VerifiedLauncherInfo(
        val packageName: String,
        val homeActivityComponent: String?,
        val isDefaultHome: Boolean,
        val hasReadTvListings: Boolean,
    )

    fun findVerifiedLauncherPackage(context: Context, preferredPackage: String? = null): String? {
        val candidates = buildList {
            preferredPackage?.takeIf { it.isNotBlank() }?.let(::add)
            add(CleanYourTvBridgeContract.LAUNCHER_PACKAGE)
            add(CleanYourTvBridgeContract.LAUNCHER_DEBUG_PACKAGE)
        }.distinct()

        for (pkg in candidates) {
            if (!isPackageInstalled(context, pkg)) continue
            val trust = CompanionSignatureVerifier.verifyCallerPackage(context, pkg)
            if (trust is CompanionSignatureVerifier.TrustResult.Trusted) {
                return pkg
            }
        }
        return null
    }

    fun inspectLauncher(context: Context, preferredPackage: String? = null): VerifiedLauncherInfo? {
        val pkg = findVerifiedLauncherPackage(context, preferredPackage) ?: return null
        val component = resolveHomeActivityComponent(context, pkg)
        val defaultHomePkg = resolveCurrentDefaultHomePackage(context)
        val hasReadTv = context.packageManager.checkPermission(
            "android.permission.READ_TV_LISTINGS",
            pkg,
        ) == PackageManager.PERMISSION_GRANTED
        return VerifiedLauncherInfo(
            packageName = pkg,
            homeActivityComponent = component,
            isDefaultHome = defaultHomePkg == pkg,
            hasReadTvListings = hasReadTv,
        )
    }

    fun resolveHomeActivityComponent(context: Context, launcherPackage: String): String? {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .setPackage(launcherPackage)
        val flags = PackageManager.MATCH_DISABLED_COMPONENTS or
            PackageManager.MATCH_DISABLED_UNTIL_USED_COMPONENTS or
            PackageManager.MATCH_UNINSTALLED_PACKAGES
        val resolved = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, flags)
            }
        }.getOrDefault(emptyList())
        val first = resolved.firstOrNull()?.activityInfo ?: return "$launcherPackage/io.pureg.launcher.MainActivity"
        return "${first.packageName}/${first.name}"
    }

    fun resolveCurrentDefaultHomePackage(context: Context): String? {
        val pm = context.packageManager
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveActivity(
                    homeIntent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
                )
            } else {
                @Suppress("DEPRECATION")
                pm.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
            }
        }.getOrNull() ?: return null
        val pkg = resolved.activityInfo?.packageName ?: return null
        if (pkg == "android" || pkg == "com.android.internal.app") return null
        return pkg
    }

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

    fun openLauncher(context: Context, preferredPackage: String? = null): Boolean {
        val pkg = findVerifiedLauncherPackage(context, preferredPackage) ?: return false
        val pm = context.packageManager
        val launchIntent = pm.getLeanbackLaunchIntentForPackage(pkg)
            ?: pm.getLaunchIntentForPackage(pkg)
            ?: Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(pkg)
        return runCatching {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }

    fun openSystemSettings(context: Context): Boolean {
        val intent = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openDefaultHomePicker(context: Context): Boolean {
        val homeIntent = Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(homeIntent)
            true
        }.getOrElse {
            openSystemSettings(context)
        }
    }
}
