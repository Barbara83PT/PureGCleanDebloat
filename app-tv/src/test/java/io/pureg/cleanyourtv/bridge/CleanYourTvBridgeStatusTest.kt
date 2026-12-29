package io.pureg.cleanyourtv.bridge

import io.pureg.cleanyourtv.adb.AdbCommandWhitelist
import io.pureg.cleanyourtv.adb.LocalAdbEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CleanYourTvBridgeStatusTest {

    @Test
    fun `getStatus serializa companion_version_code como Long e nao como Int`() {
        val strings = mutableMapOf<String, String?>()
        val booleans = mutableMapOf<String, Boolean>()
        val longs = mutableMapOf<String, Long>()

        CleanYourTvBridgeStatusCodec.writeStatusFields(
            adbStatus = "CONNECTED",
            activeEndpoint = "127.0.0.1:5555",
            hasWriteSecureSettings = true,
            hasReadTvListings = true,
            isPureGDefaultHome = true,
            companionVersionName = "0.1.4",
            companionVersionCode = 1011L,
            putString = { key, value -> strings[key] = value },
            putBoolean = { key, value -> booleans[key] = value },
            putLong = { key, value -> longs[key] = value },
        )

        assertEquals(1011L, longs[CleanYourTvBridgeContract.KEY_COMPANION_VERSION_CODE])
        assertEquals("0.1.4", strings[CleanYourTvBridgeContract.KEY_COMPANION_VERSION_NAME])
        assertEquals("CONNECTED", strings[CleanYourTvBridgeContract.KEY_ADB_STATUS])
        assertEquals(true, booleans[CleanYourTvBridgeContract.KEY_IS_PUREG_DEFAULT_HOME])

        val serviceFile = listOf(
            File("src/main/java/io/pureg/cleanyourtv/bridge/CleanYourTvBridgeService.kt"),
            File("app-tv/src/main/java/io/pureg/cleanyourtv/bridge/CleanYourTvBridgeService.kt"),
        ).first { it.exists() }
        val src = serviceFile.readText()
        assertTrue(src.contains("putLong(CleanYourTvBridgeContract.KEY_COMPANION_VERSION_CODE"))
        assertFalse(src.contains("putInt(CleanYourTvBridgeContract.KEY_COMPANION_VERSION_CODE"))
    }

    @Test
    fun `LocalAdbEngine nao marca isTargetSystem como true para SetAppOpMode dos pacotes PureG Launcher`() {
        val puregCmd = AdbCommandWhitelist.AllowedAdbCommand.SetAppOpMode(
            packageName = "io.pureg.launcher",
            appOp = AdbCommandWhitelist.AppOp.ACCESS_RESTRICTED_SETTINGS,
            mode = AdbCommandWhitelist.AppOpMode.ALLOW,
        )
        val puregDebugCmd = AdbCommandWhitelist.AllowedAdbCommand.SetAppOpMode(
            packageName = "io.pureg.launcher.debug",
            appOp = AdbCommandWhitelist.AppOp.ACCESS_RESTRICTED_SETTINGS,
            mode = AdbCommandWhitelist.AppOpMode.ALLOW,
        )
        val systemCmd = AdbCommandWhitelist.AllowedAdbCommand.SetAppOpMode(
            packageName = "com.example.systemapp",
            appOp = AdbCommandWhitelist.AppOp.ACCESS_RESTRICTED_SETTINGS,
            mode = AdbCommandWhitelist.AppOpMode.ALLOW,
        )

        assertFalse(LocalAdbEngine.resolveIsTargetSystemPackage(puregCmd) { true })
        assertFalse(LocalAdbEngine.resolveIsTargetSystemPackage(puregDebugCmd) { true })
        assertTrue(LocalAdbEngine.resolveIsTargetSystemPackage(systemCmd) { true })
        assertFalse(LocalAdbEngine.resolveIsTargetSystemPackage(systemCmd) { false })
    }
}
