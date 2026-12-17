package io.pureg.adb

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdbSessionCommandPolicyTest {

    @Test
    fun `permite apenas desinstalacao reversivel do utilizador 0`() {
        assertTrue(AdbSessionManager.isAllowedShellCommand("pm uninstall -k --user 0 com.example.app"))
        assertTrue(AdbSessionManager.isAllowedShellCommand("pm disable-user --user 0 com.example.app"))
        assertTrue(AdbSessionManager.isAllowedShellCommand("svc power reboot"))

        assertFalse(AdbSessionManager.isAllowedShellCommand("pm uninstall com.example.app"))
        assertFalse(AdbSessionManager.isAllowedShellCommand("pm uninstall -k --user 10 com.example.app"))
        assertFalse(
            AdbSessionManager.isAllowedShellCommand(
                "pm uninstall -k --user 0 com.example.app; rm -rf /",
            ),
        )
        assertFalse(
            AdbSessionManager.isAllowedShellCommand(
                "pm uninstall -k --user 0 com.example.app\nreboot",
            ),
        )
        assertFalse(AdbSessionManager.isAllowedShellCommand(""))
    }
}
