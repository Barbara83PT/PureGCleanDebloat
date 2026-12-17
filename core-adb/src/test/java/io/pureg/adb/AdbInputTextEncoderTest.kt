package io.pureg.adb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdbInputTextEncoderTest {

    @Test
    fun `codifica tokens, espacos e neutraliza injecoes shell dentro de aspas simples`() {
        assertEquals(
            "input text 'tmdb_token_12345'",
            AdbInputTextEncoder.encodeInputTextCommand("tmdb_token_12345").getOrThrow(),
        )
        assertEquals(
            "input text 'hello%sworld'",
            AdbInputTextEncoder.encodeInputTextCommand("hello world").getOrThrow(),
        )
        assertEquals(
            "input text 'abc;%srm%s-rf%s/'",
            AdbInputTextEncoder.encodeInputTextCommand("abc; rm -rf /").getOrThrow(),
        )
        assertEquals(
            "input text 'a'\\''b\"c|d&e\$(id)`reboot`'",
            AdbInputTextEncoder.encodeInputTextCommand("a'b\"c|d&e\$(id)`reboot`").getOrThrow(),
        )
    }

    @Test
    fun `rejeita texto vazio, excessivamente longo, quebras de linha e caracteres nao ASCII`() {
        assertTrue(AdbInputTextEncoder.encodeInputTextCommand("").isFailure)
        assertTrue(AdbInputTextEncoder.encodeInputTextCommand("a".repeat(513)).isFailure)
        assertTrue(AdbInputTextEncoder.encodeInputTextCommand("linha1\nlinha2").isFailure)
        assertTrue(AdbInputTextEncoder.encodeInputTextCommand("linha1\rlinha2").isFailure)
        assertTrue(AdbInputTextEncoder.encodeInputTextCommand("abc\u0000def").isFailure)
        assertTrue(AdbInputTextEncoder.encodeInputTextCommand("olá").isFailure)
    }

    @Test
    fun `codifica eventos de tecla corretamente`() {
        assertEquals("input keyevent 66", AdbInputTextEncoder.encodeKeyEventCommand(AdbInputTextEncoder.AdbKeyEvent.ENTER))
        assertEquals("input keyevent 4", AdbInputTextEncoder.encodeKeyEventCommand(AdbInputTextEncoder.AdbKeyEvent.BACK))
        assertEquals("input keyevent 3", AdbInputTextEncoder.encodeKeyEventCommand(AdbInputTextEncoder.AdbKeyEvent.HOME))
    }

    @Test
    fun `codifica teclas de TV, media e gamepad`() {
        assertEquals("input keyevent 178", AdbInputTextEncoder.encodeKeyEventCommand(AdbInputTextEncoder.AdbKeyEvent.TV_INPUT))
        assertEquals("input keyevent 224", AdbInputTextEncoder.encodeKeyEventCommand(AdbInputTextEncoder.AdbKeyEvent.WAKEUP))
        assertEquals("input keyevent 87", AdbInputTextEncoder.encodeKeyEventCommand(AdbInputTextEncoder.AdbKeyEvent.MEDIA_NEXT))
        assertEquals("input keyevent 61", AdbInputTextEncoder.encodeKeyEventCommand(AdbInputTextEncoder.AdbKeyEvent.TAB))
        assertEquals(
            "input gamepad keyevent 23",
            AdbInputTextEncoder.encodeGamepadKeyEventCommand(AdbInputTextEncoder.AdbKeyEvent.DPAD_CENTER),
        )
    }

    @Test
    fun `codifica toque por coordenadas dentro dos limites`() {
        assertEquals("input tap 540 960", AdbInputTextEncoder.encodeInputTapCommand(540, 960).getOrThrow())
        assertEquals(
            "input tap 0 10000",
            AdbInputTextEncoder.encodeInputTapCommand(0, AdbInputTextEncoder.MAX_TAP_COORDINATE).getOrThrow(),
        )
        assertTrue(AdbInputTextEncoder.encodeInputTapCommand(-1, 0).isFailure)
        assertTrue(AdbInputTextEncoder.encodeInputTapCommand(0, AdbInputTextEncoder.MAX_TAP_COORDINATE + 1).isFailure)
    }
}
