package io.pureg.cleanyourtv.adb

import io.pureg.adb.AdbInputTextEncoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdbCommandWhitelistTest {

    private val selfPkg = "io.pureg.launcher.debug"

    @Test
    fun `constroi exatamente os cinco tipos de comandos seguros permitidos`() {
        assertEquals(
            "pm list packages",
            AdbCommandWhitelist.validateAndBuildShellCommand(
                AdbCommandWhitelist.AllowedAdbCommand.ListPackages(null),
                selfPkg,
            ),
        )
        assertEquals(
            "pm list packages -d",
            AdbCommandWhitelist.validateAndBuildShellCommand(
                AdbCommandWhitelist.AllowedAdbCommand.ListPackages("-d"),
                selfPkg,
            ),
        )
        assertEquals(
            "pm list packages -d --user 0",
            AdbCommandWhitelist.validateAndBuildShellCommand(
                AdbCommandWhitelist.AllowedAdbCommand.ListPackages("-d", userZero = true),
                selfPkg,
            ),
        )
        assertEquals(
            "pm list packages -e --user 0",
            AdbCommandWhitelist.validateAndBuildShellCommand(
                AdbCommandWhitelist.AllowedAdbCommand.ListPackages("-e", userZero = true),
                selfPkg,
            ),
        )
        assertEquals(
            "pm disable-user --user 0 com.google.android.videos",
            AdbCommandWhitelist.validateAndBuildShellCommand(
                AdbCommandWhitelist.AllowedAdbCommand.DisablePackageForUser0("com.google.android.videos"),
                selfPkg,
            ),
        )
        assertEquals(
            "pm enable --user 0 com.google.android.videos",
            AdbCommandWhitelist.validateAndBuildShellCommand(
                AdbCommandWhitelist.AllowedAdbCommand.EnablePackage("com.google.android.videos"),
                selfPkg,
            ),
        )
        assertEquals(
            "pm grant $selfPkg android.permission.WRITE_SECURE_SETTINGS",
            AdbCommandWhitelist.validateAndBuildShellCommand(
                AdbCommandWhitelist.AllowedAdbCommand.GrantWriteSecureSettings(selfPkg),
                selfPkg,
            ),
        )
        assertEquals(
            "pm grant $selfPkg android.permission.READ_TV_LISTINGS",
            AdbCommandWhitelist.validateAndBuildShellCommand(
                AdbCommandWhitelist.AllowedAdbCommand.GrantReadTvListings(selfPkg),
                selfPkg,
            ),
        )
        assertEquals(
            "pm revoke $selfPkg android.permission.WRITE_SECURE_SETTINGS",
            AdbCommandWhitelist.validateAndBuildShellCommand(
                AdbCommandWhitelist.AllowedAdbCommand.RevokeWriteSecureSettings(selfPkg),
                selfPkg,
            ),
        )
        assertEquals(
            "pm revoke $selfPkg android.permission.READ_TV_LISTINGS",
            AdbCommandWhitelist.validateAndBuildShellCommand(
                AdbCommandWhitelist.AllowedAdbCommand.RevokeReadTvListings(selfPkg),
                selfPkg,
            ),
        )
        assertEquals(
            "content query --uri content://android.media.tv/channel --projection _id:display_name:package_name:type",
            AdbCommandWhitelist.validateAndBuildShellCommand(
                AdbCommandWhitelist.AllowedAdbCommand.ContentQueryTv(
                    uri = "content://android.media.tv/channel",
                    projection = "_id:display_name:package_name:type",
                ),
                selfPkg,
            ),
        )
        assertEquals(
            "cmd package set-home-activity com.google.android.apps.tv.launcherx/.HomeActivity",
            AdbCommandWhitelist.validateAndBuildShellCommand(
                AdbCommandWhitelist.AllowedAdbCommand.SetHomeActivity(
                    "com.google.android.apps.tv.launcherx/.HomeActivity",
                ),
                selfPkg,
            ),
        )
        assertEquals(
            "content query --uri content://android.media.tv/watch_next_program --projection _id:package_name:title",
            AdbCommandWhitelist.validateAndBuildShellCommand(
                AdbCommandWhitelist.AllowedAdbCommand.ContentQueryTv(
                    uri = "content://android.media.tv/watch_next_program",
                    projection = "_id:package_name:title",
                ),
                selfPkg,
            ),
        )
        assertEquals(
            "content query --uri content://android.media.tv/preview_program --projection _id:package_name:title:browsable",
            AdbCommandWhitelist.validateAndBuildShellCommand(
                AdbCommandWhitelist.AllowedAdbCommand.ContentQueryTv(
                    uri = "content://android.media.tv/preview_program",
                    projection = "_id:package_name:title:browsable",
                ),
                selfPkg,
            ),
        )
    }

    @Test
    fun `rejeita pm uninstall injecao shell e concessao de permissoes a terceiros`() {
        assertTrue(
            AdbCommandWhitelist.isValidRawShellCommand(
                "pm uninstall -k --user 0 com.netflix.ninja",
                selfPkg,
                isTargetSystemPackage = false,
            ),
        )
        assertFalse(AdbCommandWhitelist.isValidRawShellCommand("pm uninstall com.netflix.ninja", selfPkg))
        assertFalse(AdbCommandWhitelist.isValidRawShellCommand("pm disable-user --user 0 com.foo.bar; rm -rf /", selfPkg))
        assertFalse(AdbCommandWhitelist.isValidRawShellCommand("pm enable com.foo.bar && id", selfPkg))
        assertFalse(AdbCommandWhitelist.isValidRawShellCommand("pm grant com.other.app android.permission.WRITE_SECURE_SETTINGS", selfPkg))
        assertFalse(AdbCommandWhitelist.isValidRawShellCommand("pm revoke com.other.app android.permission.READ_TV_LISTINGS", selfPkg))
        assertTrue(AdbCommandWhitelist.isValidRawShellCommand("pm revoke $selfPkg android.permission.READ_TV_LISTINGS", selfPkg))
        assertTrue(AdbCommandWhitelist.isValidRawShellCommand("pm revoke $selfPkg android.permission.WRITE_SECURE_SETTINGS", selfPkg))
        assertFalse(AdbCommandWhitelist.isValidRawShellCommand("pm grant $selfPkg android.permission.READ_CONTACTS", selfPkg))
        assertFalse(AdbCommandWhitelist.isValidRawShellCommand("pm disable-user --user 0 $selfPkg", selfPkg))
        assertFalse(AdbCommandWhitelist.isValidRawShellCommand("pm disable-user --user 0 com.android.vending", selfPkg))
        assertFalse(AdbCommandWhitelist.isValidRawShellCommand("pm disable-user --user 0 com.google.android.gms", selfPkg))
        assertFalse(AdbCommandWhitelist.isValidRawShellCommand("pm disable-user --user 0 com.google.android.apps.mediashell", selfPkg))
        assertFalse(AdbCommandWhitelist.isValidRawShellCommand("pm disable-user --user 0 com.google.android.tv.remote.service", selfPkg))
        assertFalse(AdbCommandWhitelist.isValidRawShellCommand("pm disable-user --user 0 com.tcl.ota", selfPkg))
        assertTrue(AdbCommandWhitelist.isValidRawShellCommand("pm disable-user --user 0 com.google.android.tvrecommendations", selfPkg))
        assertTrue(
            AdbCommandWhitelist.isValidRawShellCommand(
                "content query --uri content://android.media.tv/watch_next_program --projection _id:package_name:title",
                selfPkg,
            ),
        )
        assertFalse(
            AdbCommandWhitelist.isValidRawShellCommand(
                "content query --uri content://settings/secure --projection name:value",
                selfPkg,
            ),
        )
        assertFalse(
            AdbCommandWhitelist.isValidRawShellCommand(
                "content query --uri content://android.media.tv/watch_next_program --projection _id;rm -rf /",
                selfPkg,
            ),
        )
    }

    @Test
    fun `suporta comandos remotos seguros de inspecao e envio de texto bloqueando abusos`() {
        assertEquals(
            "getprop ro.product.model",
            AdbCommandWhitelist.validateAndBuildShellCommand(
                AdbCommandWhitelist.AllowedAdbCommand.GetDeviceProp(
                    AdbCommandWhitelist.AllowedDeviceProp.MODEL,
                ),
                selfPkg,
            ),
        )
        assertEquals(
            "settings get secure default_input_method",
            AdbCommandWhitelist.validateAndBuildShellCommand(
                AdbCommandWhitelist.AllowedAdbCommand.GetSecureSetting(
                    AdbCommandWhitelist.AllowedSecureSetting.DEFAULT_INPUT_METHOD,
                ),
                selfPkg,
            ),
        )
        assertEquals(
            "cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME",
            AdbCommandWhitelist.validateAndBuildShellCommand(
                AdbCommandWhitelist.AllowedAdbCommand.ResolveDefaultHome,
                selfPkg,
            ),
        )
        assertEquals(
            "dumpsys package io.pureg.launcher",
            AdbCommandWhitelist.validateAndBuildShellCommand(
                AdbCommandWhitelist.AllowedAdbCommand.CheckPackagePermission(
                    "io.pureg.launcher",
                    AdbCommandWhitelist.AllowedPermission.READ_TV_LISTINGS,
                ),
                selfPkg,
            ),
        )
        assertEquals(
            "input text 'token_abc%s123'",
            AdbCommandWhitelist.validateAndBuildShellCommand(
                AdbCommandWhitelist.AllowedAdbCommand.SendText("token_abc 123"),
                selfPkg,
            ),
        )
        assertEquals(
            "input keyevent 66",
            AdbCommandWhitelist.validateAndBuildShellCommand(
                AdbCommandWhitelist.AllowedAdbCommand.SendKeyEvent(AdbInputTextEncoder.AdbKeyEvent.ENTER),
                selfPkg,
            ),
        )

        assertTrue(AdbCommandWhitelist.isValidRawShellCommand("getprop ro.product.model", selfPkg))
        assertFalse(AdbCommandWhitelist.isValidRawShellCommand("getprop ro.serialno", selfPkg))
        assertFalse(AdbCommandWhitelist.isValidRawShellCommand("settings get secure android_id", selfPkg))
        assertFalse(AdbCommandWhitelist.isValidRawShellCommand("dumpsys activity", selfPkg))
    }

    @Test
    fun `suporta vitals, tweaks e gestao segura de apps bloqueando abusos`() {
        assertEquals(
            "df -k /data",
            AdbCommandWhitelist.validateAndBuildShellCommand(
                AdbCommandWhitelist.AllowedAdbCommand.ReadStorageStats,
                selfPkg,
            ),
        )
        assertEquals(
            "settings put global private_dns_specifier dns.adguard-dns.com",
            AdbCommandWhitelist.validateAndBuildShellCommand(
                AdbCommandWhitelist.AllowedAdbCommand.SetPrivateDnsSpecifier("dns.adguard-dns.com"),
                selfPkg,
            ),
        )
        assertEquals(
            "settings put global window_animation_scale 0.5",
            AdbCommandWhitelist.validateAndBuildShellCommand(
                AdbCommandWhitelist.AllowedAdbCommand.SetAnimationScale(
                    AdbCommandWhitelist.AllowedGlobalSetting.WINDOW_ANIMATION_SCALE,
                    "0.5",
                ),
                selfPkg,
            ),
        )
        assertEquals(
            "pm uninstall -k --user 0 com.example.userapp",
            AdbCommandWhitelist.validateAndBuildShellCommand(
                command = AdbCommandWhitelist.AllowedAdbCommand.UninstallUserApp("com.example.userapp"),
                allowedSelfPackage = selfPkg,
                isTargetSystemPackage = false,
            ),
        )

        // Deve rejeitar DNS com injeção shell
        val badDns = runCatching {
            AdbCommandWhitelist.validateAndBuildShellCommand(
                AdbCommandWhitelist.AllowedAdbCommand.SetPrivateDnsSpecifier("dns.example.com;id"),
                selfPkg,
            )
        }
        assertTrue(badDns.isFailure)

        // Deve rejeitar desinstalação de app de sistema
        val sysUninstall = runCatching {
            AdbCommandWhitelist.validateAndBuildShellCommand(
                command = AdbCommandWhitelist.AllowedAdbCommand.UninstallUserApp("com.google.android.tvrecommendations"),
                allowedSelfPackage = selfPkg,
                isTargetSystemPackage = true,
            )
        }
        assertTrue(sysUninstall.isFailure)

        // Deve rejeitar force-stop de pacote protegido
        val protectedStop = runCatching {
            AdbCommandWhitelist.validateAndBuildShellCommand(
                command = AdbCommandWhitelist.AllowedAdbCommand.ForceStopApp("com.android.vending"),
                allowedSelfPackage = selfPkg,
                isTargetSystemPackage = true,
            )
        }
        assertTrue(protectedStop.isFailure)

        // Instalação e limpeza estrita de APK temporário
        assertEquals(
            "pm install -r /data/local/tmp/pureg_install_12345.apk",
            AdbCommandWhitelist.validateAndBuildShellCommand(
                AdbCommandWhitelist.AllowedAdbCommand.InstallStagedApk("pureg_install_12345.apk"),
                selfPkg,
            ),
        )
        assertEquals(
            "rm -f /data/local/tmp/pureg_install_12345.apk",
            AdbCommandWhitelist.validateAndBuildShellCommand(
                AdbCommandWhitelist.AllowedAdbCommand.RemoveStagedApk("pureg_install_12345.apk"),
                selfPkg,
            ),
        )
        assertEquals(
            "getprop service.adb.tls.port",
            AdbCommandWhitelist.validateAndBuildShellCommand(
                AdbCommandWhitelist.AllowedAdbCommand.GetDeviceProp(
                    AdbCommandWhitelist.AllowedDeviceProp.ADB_TLS_PORT,
                ),
                selfPkg,
            ),
        )
        assertTrue(
            runCatching {
                AdbCommandWhitelist.validateAndBuildShellCommand(
                    AdbCommandWhitelist.AllowedAdbCommand.InstallStagedApk("../evil.apk"),
                    selfPkg,
                )
            }.isFailure,
        )
    }

    private fun build(
        command: AdbCommandWhitelist.AllowedAdbCommand,
        isTargetSystemPackage: Boolean = true,
    ): String = AdbCommandWhitelist.validateAndBuildShellCommand(
        command = command,
        allowedSelfPackage = selfPkg,
        isTargetSystemPackage = isTargetSystemPackage,
    )

    @Test
    fun `suporta energia rede teclado gestao reversivel e appops`() {
        assertEquals("svc power reboot", build(AdbCommandWhitelist.AllowedAdbCommand.RebootDevice))
        assertEquals("svc power shutdown", build(AdbCommandWhitelist.AllowedAdbCommand.PowerShutdown))
        assertEquals(
            "svc wifi enable",
            build(AdbCommandWhitelist.AllowedAdbCommand.SetWifiEnabled(enabled = true)),
        )
        assertEquals(
            "svc wifi disable",
            build(AdbCommandWhitelist.AllowedAdbCommand.SetWifiEnabled(enabled = false)),
        )
        assertEquals(
            "settings get global wifi_on",
            build(
                AdbCommandWhitelist.AllowedAdbCommand.GetGlobalSetting(
                    AdbCommandWhitelist.AllowedGlobalSetting.WIFI_ON,
                ),
            ),
        )
        assertEquals(
            "input keyevent 178",
            build(
                AdbCommandWhitelist.AllowedAdbCommand.SendKeyEvent(
                    AdbInputTextEncoder.AdbKeyEvent.TV_INPUT,
                ),
            ),
        )
        assertEquals(
            "input gamepad keyevent 23",
            build(
                AdbCommandWhitelist.AllowedAdbCommand.SendGamepadKeyEvent(
                    AdbInputTextEncoder.AdbKeyEvent.DPAD_CENTER,
                ),
            ),
        )
        assertEquals("input tap 100 200", build(AdbCommandWhitelist.AllowedAdbCommand.SendTap(100, 200)))
        assertEquals(
            "pm clear com.example.app",
            build(AdbCommandWhitelist.AllowedAdbCommand.ClearPackageData("com.example.app"), false),
        )
        assertEquals(
            "pm hide com.example.app",
            build(AdbCommandWhitelist.AllowedAdbCommand.HidePackage("com.example.app"), false),
        )
        assertEquals(
            "pm unhide com.example.app",
            build(AdbCommandWhitelist.AllowedAdbCommand.UnhidePackage("com.example.app")),
        )
        assertEquals(
            "pm suspend --user 0 com.example.app",
            build(AdbCommandWhitelist.AllowedAdbCommand.SuspendPackage("com.example.app"), false),
        )
        assertEquals(
            "pm unsuspend --user 0 com.example.app",
            build(AdbCommandWhitelist.AllowedAdbCommand.UnsuspendPackage("com.example.app")),
        )
        assertEquals(
            "pm install-existing --user 0 com.example.app",
            build(AdbCommandWhitelist.AllowedAdbCommand.InstallExistingPackage("com.example.app")),
        )
        assertEquals(
            "appops set com.example.app SYSTEM_ALERT_WINDOW allow",
            build(
                AdbCommandWhitelist.AllowedAdbCommand.SetAppOpMode(
                    "com.example.app",
                    AdbCommandWhitelist.AppOp.SYSTEM_ALERT_WINDOW,
                    AdbCommandWhitelist.AppOpMode.ALLOW,
                ),
                false,
            ),
        )
        assertEquals(
            "appops get com.example.app SYSTEM_ALERT_WINDOW",
            build(
                AdbCommandWhitelist.AllowedAdbCommand.GetAppOpMode(
                    "com.example.app",
                    AdbCommandWhitelist.AppOp.SYSTEM_ALERT_WINDOW,
                ),
            ),
        )
    }

    @Test
    fun `suporta ficheiros seguros captura para ficheiro e instalacao multipla`() {
        assertEquals(
            "mkdir -p '/sdcard/Nova Pasta'",
            build(AdbCommandWhitelist.AllowedAdbCommand.CreateDirectory("/sdcard/Nova Pasta")),
        )
        assertEquals(
            "mv '/sdcard/a.mp4' '/sdcard/Download/a.mp4'",
            build(
                AdbCommandWhitelist.AllowedAdbCommand.RenamePath(
                    "/sdcard/a.mp4",
                    "/sdcard/Download/a.mp4",
                ),
            ),
        )
        assertEquals(
            "rm -rf '/sdcard/Download/old'",
            build(AdbCommandWhitelist.AllowedAdbCommand.DeletePath("/sdcard/Download/old")),
        )
        assertEquals(
            "screencap -p '/data/local/tmp/pureg_shot_1.png'",
            build(
                AdbCommandWhitelist.AllowedAdbCommand.CaptureScreenshotToFile(
                    "/data/local/tmp/pureg_shot_1.png",
                ),
            ),
        )
        assertEquals(
            "rm -f '/data/local/tmp/pureg_shot_1.png'",
            build(
                AdbCommandWhitelist.AllowedAdbCommand.RemoveTempPath(
                    "/data/local/tmp/pureg_shot_1.png",
                ),
            ),
        )
        assertEquals(
            "df -k '/storage/emulated/0'",
            build(
                AdbCommandWhitelist.AllowedAdbCommand.ReadStorageStatsForPath(
                    "/storage/emulated/0",
                ),
            ),
        )
        assertEquals(
            "pm install-multiple -r /data/local/tmp/pureg_install_1.apk " +
                "/data/local/tmp/pureg_install_2.apk",
            build(
                AdbCommandWhitelist.AllowedAdbCommand.InstallMultipleStagedApks(
                    listOf("pureg_install_1.apk", "pureg_install_2.apk"),
                ),
            ),
        )
    }

    @Test
    fun `bloqueia ficheiros fora do armazenamento de utilizador e raizes`() {
        assertTrue(
            runCatching {
                build(AdbCommandWhitelist.AllowedAdbCommand.CreateDirectory("/system/app"))
            }.isFailure,
        )
        assertTrue(
            runCatching {
                build(AdbCommandWhitelist.AllowedAdbCommand.CreateDirectory("/data/local/tmp/x"))
            }.isFailure,
        )
        assertTrue(
            runCatching {
                build(AdbCommandWhitelist.AllowedAdbCommand.RenamePath("/sdcard", "/sdcard/foo"))
            }.isFailure,
        )
        assertTrue(
            runCatching {
                build(AdbCommandWhitelist.AllowedAdbCommand.DeletePath("/sdcard"))
            }.isFailure,
        )
        assertTrue(
            runCatching {
                build(
                    AdbCommandWhitelist.AllowedAdbCommand.DeletePath("/storage/emulated/0"),
                )
            }.isFailure,
        )
        assertTrue(
            runCatching {
                build(AdbCommandWhitelist.AllowedAdbCommand.DeletePath("/sdcard/../system"))
            }.isFailure,
        )
        assertTrue(
            runCatching {
                build(
                    AdbCommandWhitelist.AllowedAdbCommand.DeletePath(
                        "/sdcard/Download/a;rm -rf /",
                    ),
                )
            }.isFailure,
        )
        assertTrue(
            runCatching {
                build(
                    AdbCommandWhitelist.AllowedAdbCommand.CaptureScreenshotToFile(
                        "/sdcard/shot.png",
                    ),
                )
            }.isFailure,
        )
        assertTrue(
            runCatching {
                build(AdbCommandWhitelist.AllowedAdbCommand.RemoveTempPath("/data/local/tmp"))
            }.isFailure,
        )
        assertTrue(
            runCatching {
                build(AdbCommandWhitelist.AllowedAdbCommand.ReadStorageStatsForPath("/system"))
            }.isFailure,
        )
        assertTrue(
            runCatching {
                build(AdbCommandWhitelist.AllowedAdbCommand.InstallMultipleStagedApks(emptyList()))
            }.isFailure,
        )
        assertTrue(
            runCatching {
                build(
                    AdbCommandWhitelist.AllowedAdbCommand.InstallMultipleStagedApks(
                        listOf("../evil.apk"),
                    ),
                )
            }.isFailure,
        )
    }

    @Test
    fun `suporta leituras de diagnostico wm e acessibilidade`() {
        val readings = listOf(
            AdbCommandWhitelist.AllowedAdbCommand.ReadCpuStat to "cat /proc/stat",
            AdbCommandWhitelist.AllowedAdbCommand.ReadNetworkDev to "cat /proc/net/dev",
            AdbCommandWhitelist.AllowedAdbCommand.ReadThermalZone to
                "cat /sys/class/thermal/thermal_zone0/temp",
            AdbCommandWhitelist.AllowedAdbCommand.ReadDisplayState to "dumpsys display",
            AdbCommandWhitelist.AllowedAdbCommand.ReadAudioState to "dumpsys audio",
            AdbCommandWhitelist.AllowedAdbCommand.ReadHdmiState to "dumpsys hdmi_control",
            AdbCommandWhitelist.AllowedAdbCommand.ReadBluetoothState to "dumpsys bluetooth_manager",
            AdbCommandWhitelist.AllowedAdbCommand.ReadPowerState to "dumpsys power",
            AdbCommandWhitelist.AllowedAdbCommand.ReadWindowFocus to "dumpsys window",
            AdbCommandWhitelist.AllowedAdbCommand.ReadConnectivityState to "dumpsys connectivity",
            AdbCommandWhitelist.AllowedAdbCommand.ReadWifiState to "dumpsys wifi",
            AdbCommandWhitelist.AllowedAdbCommand.ReadAccessibilityState to "dumpsys accessibility",
            AdbCommandWhitelist.AllowedAdbCommand.ReadDisplaySize to "wm size",
            AdbCommandWhitelist.AllowedAdbCommand.ReadDisplayDensity to "wm density",
        )
        readings.forEach { (command, expected) ->
            assertEquals(expected, build(command))
        }

        assertEquals(
            "wm size 1920x1080",
            build(AdbCommandWhitelist.AllowedAdbCommand.SetDisplaySize(1920, 1080)),
        )
        assertEquals("wm size reset", build(AdbCommandWhitelist.AllowedAdbCommand.ResetDisplaySize))
        assertEquals(
            "wm density 320",
            build(AdbCommandWhitelist.AllowedAdbCommand.SetDisplayDensity(320)),
        )
        assertEquals(
            "wm density reset",
            build(AdbCommandWhitelist.AllowedAdbCommand.ResetDisplayDensity),
        )
        assertEquals(
            "settings put secure accessibility_enabled 1",
            build(AdbCommandWhitelist.AllowedAdbCommand.SetAccessibilityEnabled(true)),
        )
        assertEquals(
            "settings put secure accessibility_enabled 0",
            build(AdbCommandWhitelist.AllowedAdbCommand.SetAccessibilityEnabled(false)),
        )
        assertEquals(
            "settings put secure enabled_accessibility_services 'com.a/.ServiceA:com.b/.ServiceB'",
            build(
                AdbCommandWhitelist.AllowedAdbCommand.SetAccessibilityServices(
                    listOf("com.a/.ServiceA", "com.b/.ServiceB"),
                ),
            ),
        )
        assertEquals(
            "settings put secure enabled_accessibility_services ''",
            build(AdbCommandWhitelist.AllowedAdbCommand.SetAccessibilityServices(emptyList())),
        )
    }

    @Test
    fun `bloqueia wm fora dos limites e acessibilidade invalida`() {
        assertTrue(
            runCatching {
                build(AdbCommandWhitelist.AllowedAdbCommand.SetDisplaySize(50, 1080))
            }.isFailure,
        )
        assertTrue(
            runCatching {
                build(AdbCommandWhitelist.AllowedAdbCommand.SetDisplaySize(1920, 9000))
            }.isFailure,
        )
        assertTrue(
            runCatching {
                build(AdbCommandWhitelist.AllowedAdbCommand.SetDisplayDensity(50))
            }.isFailure,
        )
        assertTrue(
            runCatching {
                build(AdbCommandWhitelist.AllowedAdbCommand.SetDisplayDensity(2000))
            }.isFailure,
        )
        assertTrue(
            runCatching {
                build(
                    AdbCommandWhitelist.AllowedAdbCommand.SetAccessibilityServices(
                        listOf("com.a", "/.Service"),
                    ),
                )
            }.isFailure,
        )
        assertTrue(
            runCatching {
                build(
                    AdbCommandWhitelist.AllowedAdbCommand.SetAccessibilityServices(
                        listOf("com.a/.ServiceA;rm -rf /"),
                    ),
                )
            }.isFailure,
        )
        assertFalse(AdbCommandWhitelist.isValidRawShellCommand("wm size 10x10", selfPkg))
        assertFalse(AdbCommandWhitelist.isValidRawShellCommand("wm density abc", selfPkg))
        assertFalse(
            AdbCommandWhitelist.isValidRawShellCommand(
                "settings put secure androidx.foo 1",
                selfPkg,
            ),
        )
        assertTrue(AdbCommandWhitelist.isValidRawShellCommand("dumpsys audio", selfPkg))
        assertTrue(AdbCommandWhitelist.isValidRawShellCommand("wm size reset", selfPkg))
    }

    @Test
    fun `bloqueia limpeza ocultacao suspensao appops e tap sobre limites perigosos`() {
        assertTrue(
            runCatching {
                build(AdbCommandWhitelist.AllowedAdbCommand.ClearPackageData("com.example.app"), true)
            }.isFailure,
        )
        assertTrue(
            runCatching {
                build(
                    AdbCommandWhitelist.AllowedAdbCommand.ClearPackageData("com.android.vending"),
                    false,
                )
            }.isFailure,
        )
        assertTrue(
            runCatching {
                build(
                    AdbCommandWhitelist.AllowedAdbCommand.HidePackage("com.android.vending"),
                    false,
                )
            }.isFailure,
        )
        assertTrue(
            runCatching {
                build(
                    AdbCommandWhitelist.AllowedAdbCommand.SuspendPackage("com.google.android.apps.mediashell"),
                    false,
                )
            }.isFailure,
        )
        assertTrue(
            runCatching {
                build(
                    AdbCommandWhitelist.AllowedAdbCommand.SetAppOpMode(
                        "com.android.vending",
                        AdbCommandWhitelist.AppOp.REQUEST_INSTALL_PACKAGES,
                        AdbCommandWhitelist.AppOpMode.ALLOW,
                    ),
                    false,
                )
            }.isFailure,
        )
        assertTrue(
            runCatching {
                build(AdbCommandWhitelist.AllowedAdbCommand.SendTap(-1, 0))
            }.isFailure,
        )
        assertTrue(
            runCatching {
                build(AdbCommandWhitelist.AllowedAdbCommand.SendTap(0, 10_001))
            }.isFailure,
        )
    }

    @Test
    fun `permite SetAppOpMode ACCESS_RESTRICTED_SETTINGS allow para PureG Launcher bloqueando outros pacotes`() {
        val companionSelf = "io.pureg.cleandebloat"
        for (puregPkg in listOf("io.pureg.launcher", "io.pureg.launcher.debug")) {
            val cmd = AdbCommandWhitelist.validateAndBuildShellCommand(
                command = AdbCommandWhitelist.AllowedAdbCommand.SetAppOpMode(
                    packageName = puregPkg,
                    appOp = AdbCommandWhitelist.AppOp.ACCESS_RESTRICTED_SETTINGS,
                    mode = AdbCommandWhitelist.AppOpMode.ALLOW,
                ),
                allowedSelfPackage = companionSelf,
                allowedCompanionPackages = setOf(puregPkg),
                isTargetSystemPackage = true,
            )
            assertEquals("appops set $puregPkg ACCESS_RESTRICTED_SETTINGS allow", cmd)
            assertTrue(
                AdbCommandWhitelist.isValidRawShellCommand(
                    rawCommand = "appops set $puregPkg ACCESS_RESTRICTED_SETTINGS allow",
                    allowedSelfPackage = companionSelf,
                    isTargetSystemPackage = true,
                ),
            )
        }

        // Continua estritamente bloqueado para outros modos ou outras AppOps sobre a PureG Launcher
        assertTrue(
            runCatching {
                AdbCommandWhitelist.validateAndBuildShellCommand(
                    command = AdbCommandWhitelist.AllowedAdbCommand.SetAppOpMode(
                        packageName = "io.pureg.launcher",
                        appOp = AdbCommandWhitelist.AppOp.ACCESS_RESTRICTED_SETTINGS,
                        mode = AdbCommandWhitelist.AppOpMode.DENY,
                    ),
                    allowedSelfPackage = companionSelf,
                    isTargetSystemPackage = false,
                )
            }.isFailure,
        )
        assertTrue(
            runCatching {
                AdbCommandWhitelist.validateAndBuildShellCommand(
                    command = AdbCommandWhitelist.AllowedAdbCommand.SetAppOpMode(
                        packageName = "io.pureg.launcher",
                        appOp = AdbCommandWhitelist.AppOp.SYSTEM_ALERT_WINDOW,
                        mode = AdbCommandWhitelist.AppOpMode.ALLOW,
                    ),
                    allowedSelfPackage = companionSelf,
                    isTargetSystemPackage = false,
                )
            }.isFailure,
        )

        // Continua estritamente bloqueado para pacotes de sistema, protegidos ou arbitrários
        assertTrue(
            runCatching {
                AdbCommandWhitelist.validateAndBuildShellCommand(
                    command = AdbCommandWhitelist.AllowedAdbCommand.SetAppOpMode(
                        packageName = "com.example.systemapp",
                        appOp = AdbCommandWhitelist.AppOp.ACCESS_RESTRICTED_SETTINGS,
                        mode = AdbCommandWhitelist.AppOpMode.ALLOW,
                    ),
                    allowedSelfPackage = companionSelf,
                    isTargetSystemPackage = true,
                )
            }.isFailure,
        )
        assertTrue(
            runCatching {
                AdbCommandWhitelist.validateAndBuildShellCommand(
                    command = AdbCommandWhitelist.AllowedAdbCommand.SetAppOpMode(
                        packageName = "com.android.vending",
                        appOp = AdbCommandWhitelist.AppOp.ACCESS_RESTRICTED_SETTINGS,
                        mode = AdbCommandWhitelist.AppOpMode.ALLOW,
                    ),
                    allowedSelfPackage = companionSelf,
                    isTargetSystemPackage = false,
                )
            }.isFailure,
        )
        assertTrue(
            runCatching {
                AdbCommandWhitelist.validateAndBuildShellCommand(
                    command = AdbCommandWhitelist.AllowedAdbCommand.SetAppOpMode(
                        packageName = companionSelf,
                        appOp = AdbCommandWhitelist.AppOp.ACCESS_RESTRICTED_SETTINGS,
                        mode = AdbCommandWhitelist.AppOpMode.ALLOW,
                    ),
                    allowedSelfPackage = companionSelf,
                    isTargetSystemPackage = false,
                )
            }.isFailure,
        )
        assertFalse(
            AdbCommandWhitelist.isValidRawShellCommand(
                rawCommand = "appops set com.android.vending ACCESS_RESTRICTED_SETTINGS allow",
                allowedSelfPackage = companionSelf,
                isTargetSystemPackage = false,
            ),
        )
    }
}
