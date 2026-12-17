package io.pureg.cleanyourtv.cleanyourtv

import io.pureg.cleanyourtv.adb.AdbCommandWhitelist
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteDeviceInspectorTest {

    @Test
    fun `inspeciona TV remota integralmente via comandos ADB simulados`() = runTest {
        val inspector = RemoteDeviceInspector { cmd ->
            val out = when (cmd) {
                is AdbCommandWhitelist.AllowedAdbCommand.ListPackages -> when (cmd.filterFlag) {
                    null -> """
                        package:com.google.android.apps.tv.launcherx
                        package:io.pureg.launcher
                        package:com.google.android.feedback
                        package:com.netflix.ninja
                    """.trimIndent()
                    "-d" -> "package:com.google.android.feedback\n"
                    "-e" -> """
                        package:com.google.android.apps.tv.launcherx
                        package:io.pureg.launcher
                        package:com.netflix.ninja
                    """.trimIndent()
                    "-s" -> """
                        package:com.google.android.apps.tv.launcherx
                        package:com.google.android.feedback
                    """.trimIndent()
                    "-3" -> """
                        package:io.pureg.launcher
                        package:com.netflix.ninja
                    """.trimIndent()
                    "-u" -> """
                        package:com.google.android.apps.tv.launcherx
                        package:io.pureg.launcher
                        package:com.google.android.feedback
                        package:com.netflix.ninja
                        package:com.example.removed
                    """.trimIndent()
                    else -> ""
                }
                is AdbCommandWhitelist.AllowedAdbCommand.GetDeviceProp -> when (cmd.prop) {
                    AdbCommandWhitelist.AllowedDeviceProp.MANUFACTURER -> "Google\n"
                    AdbCommandWhitelist.AllowedDeviceProp.BRAND -> "google\n"
                    AdbCommandWhitelist.AllowedDeviceProp.MODEL -> "Chromecast\n"
                    AdbCommandWhitelist.AllowedDeviceProp.DEVICE -> "sabrina\n"
                    AdbCommandWhitelist.AllowedDeviceProp.ANDROID_RELEASE -> "14\n"
                    AdbCommandWhitelist.AllowedDeviceProp.SDK_INT -> "34\n"
                    AdbCommandWhitelist.AllowedDeviceProp.ADB_TLS_PORT -> "41234\n"
                }
                is AdbCommandWhitelist.AllowedAdbCommand.GetSecureSetting -> when (cmd.setting) {
                    AdbCommandWhitelist.AllowedSecureSetting.DEFAULT_INPUT_METHOD ->
                        "com.google.android.inputmethod.latin/com.android.inputmethod.latin.LatinIME\n"
                    AdbCommandWhitelist.AllowedSecureSetting.ENABLED_INPUT_METHODS ->
                        "com.google.android.inputmethod.latin/.LatinIME:com.custom.TvKeyboard/.Service;123\n"
                    AdbCommandWhitelist.AllowedSecureSetting.ENABLED_ACCESSIBILITY_SERVICES ->
                        "com.google.android.marvin.talkback/.TalkBackService\n"
                    AdbCommandWhitelist.AllowedSecureSetting.ACCESSIBILITY_ENABLED -> "1\n"
                }
                AdbCommandWhitelist.AllowedAdbCommand.ResolveDefaultHome -> """
                    priority=0 preferredOrder=0 match=0x108000 specificIndex=-1 isDefault=true
                    io.pureg.launcher/io.pureg.launcher.MainActivity
                """.trimIndent()
                AdbCommandWhitelist.AllowedAdbCommand.QueryHomeActivities -> """
                    io.pureg.launcher/io.pureg.launcher.MainActivity
                    com.google.android.apps.tv.launcherx/.HomeActivity
                """.trimIndent()
                is AdbCommandWhitelist.AllowedAdbCommand.CheckPackagePermission -> """
                    install permissions:
                      android.permission.READ_TV_LISTINGS: granted=true
                      android.permission.WRITE_SECURE_SETTINGS: granted=false
                """.trimIndent()
                else -> ""
            }
            Result.success(out)
        }

        val snapshot = inspector.inspectFullDevice().getOrThrow()
        assertEquals("Google", snapshot.deviceSpec.manufacturer)
        assertEquals("sabrina", snapshot.deviceSpec.device)
        assertEquals(34, snapshot.deviceSpec.sdkInt)
        assertTrue(snapshot.deviceSpec.isGoogleTv)
        assertEquals(setOf("com.google.android.feedback"), snapshot.packageStates.disabledPackages)
        assertEquals("io.pureg.launcher/io.pureg.launcher.MainActivity", snapshot.defaultHomeComponent)
        assertEquals("io.pureg.launcher", snapshot.defaultHomePackage)
        assertEquals(2, snapshot.homeActivityComponents.size)
        assertEquals(
            setOf("com.google.android.inputmethod.latin", "com.custom.tvkeyboard"),
            snapshot.activeKeyboardPackages,
        )
        assertEquals(setOf("com.example.removed"), snapshot.uninstalledPackages)
        assertTrue(
            inspector.isPermissionGranted(
                "io.pureg.launcher",
                AdbCommandWhitelist.AllowedPermission.READ_TV_LISTINGS,
            ),
        )
        assertFalse(
            inspector.isPermissionGranted(
                "io.pureg.launcher",
                AdbCommandWhitelist.AllowedPermission.WRITE_SECURE_SETTINGS,
            ),
        )
    }

    @Test
    fun `parseia o modo appops atual`() {
        assertEquals(
            "allow",
            RemoteDeviceInspector.parseAppOpsMode(
                "SYSTEM_ALERT_WINDOW: mode=allow; time=1",
                "SYSTEM_ALERT_WINDOW",
            ),
        )
        assertEquals(
            "deny",
            RemoteDeviceInspector.parseAppOpsMode(
                "SYSTEM_ALERT_WINDOW: deny; time=1",
                "SYSTEM_ALERT_WINDOW",
            ),
        )
        assertEquals(
            "default",
            RemoteDeviceInspector.parseAppOpsMode(
                "SYSTEM_ALERT_WINDOW: default",
                "SYSTEM_ALERT_WINDOW",
            ),
        )
        assertNull(
            RemoteDeviceInspector.parseAppOpsMode(
                "OTHER_OP: mode=allow",
                "SYSTEM_ALERT_WINDOW",
            ),
        )
    }
}
