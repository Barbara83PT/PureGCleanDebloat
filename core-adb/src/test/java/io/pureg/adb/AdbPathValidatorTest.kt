package io.pureg.adb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdbPathValidatorTest {

    @Test
    fun `normaliza caminhos de utilizador e rejeita traversal e injecao`() {
        assertEquals(
            "/sdcard/Download/file.mp4",
            AdbPathValidator.normalize("/sdcard//Download/file.mp4"),
        )
        assertNull(AdbPathValidator.normalize("/sdcard/../system/app"))
        assertNull(AdbPathValidator.normalize("sdcard/Download"))
        assertNull(AdbPathValidator.normalize("/sdcard/Download/a;rm -rf /"))
        assertNull(AdbPathValidator.normalize("/sdcard/Download/a\$b"))
        assertNull(AdbPathValidator.normalize("/sdcard/Download/a'b"))
    }

    @Test
    fun `distingue caminhos de utilizador temporario e armazenamento`() {
        assertTrue(AdbPathValidator.isValidUserPath("/sdcard"))
        assertTrue(AdbPathValidator.isValidUserPath("/sdcard/Download"))
        assertTrue(AdbPathValidator.isValidUserPath("/storage/emulated/0/Movies"))
        assertFalse(AdbPathValidator.isValidUserPath("/system/app"))
        assertFalse(AdbPathValidator.isValidUserPath("/sdcardX"))

        assertTrue(AdbPathValidator.isValidTempPath("/data/local/tmp/shot.png"))
        assertFalse(AdbPathValidator.isValidTempPath("/data/local/tmp"))
        assertFalse(AdbPathValidator.isValidTempPath("/data/local/tmp/../system"))

        assertTrue(AdbPathValidator.isValidStoragePath("/data"))
        assertTrue(AdbPathValidator.isValidStoragePath("/storage/emulated/0"))
        assertFalse(AdbPathValidator.isValidStoragePath("/data/app"))
    }

    @Test
    fun `valida nomes e resolve filhos`() {
        assertTrue(AdbPathValidator.isValidName("Nova Pasta"))
        assertTrue(AdbPathValidator.isValidName("vídeo_1.mp4"))
        assertFalse(AdbPathValidator.isValidName("../x"))
        assertFalse(AdbPathValidator.isValidName("a/b"))
        assertFalse(AdbPathValidator.isValidName("a;b"))
        assertFalse(AdbPathValidator.isValidName("."))
        assertFalse(AdbPathValidator.isValidName(""))

        assertEquals(
            "/sdcard/Nova Pasta",
            AdbPathValidator.resolveChild("/sdcard", "Nova Pasta"),
        )
        assertNull(AdbPathValidator.resolveChild("/system", "x"))
        assertNull(AdbPathValidator.resolveChild("/sdcard", "../x"))
    }

    @Test
    fun `bloqueia raizes e gera aspas seguras para shell`() {
        assertTrue(AdbPathValidator.isUserRoot("/sdcard"))
        assertTrue(AdbPathValidator.isUserRoot("/storage/emulated/0"))
        assertFalse(AdbPathValidator.isUserRoot("/sdcard/Download"))

        assertEquals(
            "'/sdcard/My File.mp4'",
            AdbPathValidator.quoteForShell("/sdcard/My File.mp4"),
        )
        assertTrue(
            runCatching { AdbPathValidator.quoteForShell("/system/app") }.isFailure,
        )
    }
}
