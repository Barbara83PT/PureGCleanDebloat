package io.pureg.cleanyourtv.cleanyourtv

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DeviceSnapshotStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `guarda snapshot por deviceGuid, preserva baseline e gera plano de reversao seguro`() = runTest {
        val dir = tempFolder.newFolder("snapshots_test")
        val store1 = DeviceSnapshotStore(dir)

        val spec = TargetDeviceSpec(
            manufacturer = "Google",
            brand = "google",
            model = "Chromecast",
            device = "sabrina",
            androidRelease = "14",
            sdkInt = 34,
            isGoogleTv = true,
        )

        store1.captureBaselineIfAbsent(
            deviceId = "adb-sabrina-1234",
            deviceSpec = spec,
            defaultHomeBefore = "com.google.android.apps.tv.launcherx/.HomeActivity",
            initiallyDisabledPackages = setOf("com.vendor.already.disabled"),
            timestampMillis = 1000L,
        )
        // Segunda chamada não deve sobrescrever o baseline original
        store1.captureBaselineIfAbsent(
            deviceId = "adb-sabrina-1234",
            deviceSpec = spec,
            defaultHomeBefore = "io.pureg.launcher/.MainActivity",
            initiallyDisabledPackages = setOf("com.google.android.feedback"),
            timestampMillis = 2000L,
        )

        store1.recordDisabled("adb-sabrina-1234", GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE, "HOME_PIN", 3000L)
        store1.recordDisabled("adb-sabrina-1234", "com.google.android.feedback", "SAFE", 3100L)
        store1.recordDisabled("adb-sabrina-1234", GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE, "HOME_PIN", 3200L)

        // Recarrega noutra instância
        val store2 = DeviceSnapshotStore(dir)
        val loaded = store2.loadSnapshot("adb-sabrina-1234")
        assertNotNull(loaded)
        assertEquals("com.google.android.apps.tv.launcherx/.HomeActivity", loaded!!.defaultHomeBefore)
        assertEquals(setOf("com.vendor.already.disabled"), loaded.initiallyDisabledPackages)
        assertEquals(3, loaded.disabledByPureG.size)

        // Plano de reversão 1-toque deve ordenar launcherx ANTES de setupwraith e preservar defaultHomeBefore
        val plan = store2.buildFullRollbackPlan(
            deviceId = "adb-sabrina-1234",
            currentDisabledPackages = setOf(
                "com.vendor.already.disabled",
                GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE,
                GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE,
                "com.google.android.feedback",
            ),
            isLauncherXInstalled = true,
        )
        assertEquals("com.google.android.apps.tv.launcherx/.HomeActivity", plan.defaultHomeToRestore)
        assertEquals(
            listOf(
                GoogleTvRecoverySafetyPolicy.LAUNCHERX_PACKAGE,
                "com.google.android.feedback",
                GoogleTvRecoverySafetyPolicy.SETUPWRAITH_PACKAGE,
            ),
            plan.packagesToReenable,
        )
        assertFalse(plan.packagesToReenable.contains("com.vendor.already.disabled"))

        store2.recordRestored("adb-sabrina-1234", "com.google.android.feedback")
        assertEquals(2, store2.loadSnapshot("adb-sabrina-1234")!!.disabledByPureG.size)

        store2.deleteSnapshot("adb-sabrina-1234")
        assertNull(store2.loadSnapshot("adb-sabrina-1234"))
        assertTrue(store2.listSnapshots().isEmpty())
    }
}
