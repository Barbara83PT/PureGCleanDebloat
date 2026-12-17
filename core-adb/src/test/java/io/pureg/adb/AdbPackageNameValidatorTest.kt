package io.pureg.adb

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdbPackageNameValidatorTest {

    @Test
    fun `valida nomes de pacotes e componentes e rejeita injecoes shell`() {
        assertTrue(AdbPackageNameValidator.isValidPackageName("io.pureg.launcher"))
        assertTrue(AdbPackageNameValidator.isValidPackageName("com.google.android.apps.tv.launcherx"))
        assertFalse(AdbPackageNameValidator.isValidPackageName("com.foo;rm -rf /"))
        assertFalse(AdbPackageNameValidator.isValidPackageName("apenasumsegmento"))
        assertFalse(AdbPackageNameValidator.isValidPackageName(""))

        assertTrue(AdbPackageNameValidator.isValidComponentName("io.pureg.launcher/io.pureg.launcher.MainActivity"))
        assertTrue(AdbPackageNameValidator.isValidComponentName("com.google.android.apps.tv.launcherx/.HomeActivity"))
        assertFalse(AdbPackageNameValidator.isValidComponentName("io.pureg.launcher"))
        assertFalse(AdbPackageNameValidator.isValidComponentName("io.pureg.launcher/.Main;id"))
    }
}
