package io.pureg.adb

/**
 * Codificador seguro para envio rápido de texto/clipboard e teclas de navegação
 * do telemóvel para a TV via ADB (`input text` / `input keyevent`), prevenindo
 * qualquer tentativa de injeção de comandos shell.
 */
object AdbInputTextEncoder {

    const val MAX_TEXT_LENGTH = 512
    const val MAX_TAP_COORDINATE = 10_000

    enum class AdbKeyEvent(val keyCode: Int) {
        ENTER(66),
        BACK(4),
        HOME(3),
        DEL(67),
        DPAD_UP(19),
        DPAD_DOWN(20),
        DPAD_LEFT(21),
        DPAD_RIGHT(22),
        DPAD_CENTER(23),
        MENU(82),
        VOLUME_UP(24),
        VOLUME_DOWN(25),
        VOLUME_MUTE(164),
        MEDIA_PLAY_PAUSE(85),
        SLEEP(223),
        POWER(26),
        TAB(61),
        PAGE_UP(92),
        PAGE_DOWN(93),
        SEARCH(84),
        MEDIA_NEXT(87),
        MEDIA_PREVIOUS(88),
        MEDIA_STOP(86),
        MEDIA_REWIND(89),
        MEDIA_FAST_FORWARD(90),
        TV_INPUT(178),
        CHANNEL_UP(166),
        CHANNEL_DOWN(167),
        INFO(165),
        SETTINGS(176),
        WAKEUP(224),
        NUM_0(7),
        NUM_1(8),
        NUM_2(9),
        NUM_3(10),
        NUM_4(11),
        NUM_5(12),
        NUM_6(13),
        NUM_7(14),
        NUM_8(15),
        NUM_9(16),
    }

    /**
     * Valida e codifica texto ASCII imprimível (`0x20..0x7E`) para `input text '...'`.
     * Espaços são convertidos em `%s` (convenção do comando `input` do Android) e aspas simples
     * são escapadas com a sequência POSIX segura `'\''`, garantindo que `/system/bin/sh` nunca
     * interpreta metacaracteres (`;`, `|`, `&`, `$`, `` ` ``, etc.).
     */
    fun encodeInputTextCommand(rawText: String): Result<String> {
        if (rawText.isEmpty()) {
            return Result.failure(IllegalArgumentException("O texto a enviar está vazio."))
        }
        if (rawText.length > MAX_TEXT_LENGTH) {
            return Result.failure(
                IllegalArgumentException("O texto excede o limite de $MAX_TEXT_LENGTH caracteres."),
            )
        }
        if (rawText.any { it.code !in 0x20..0x7E }) {
            return Result.failure(
                IllegalArgumentException(
                    "O texto contém caracteres não suportados (apenas ASCII imprimível sem quebras de linha).",
                ),
            )
        }

        val escaped = buildString(rawText.length + 16) {
            for (ch in rawText) {
                when (ch) {
                    ' ' -> append("%s")
                    '\'' -> append("'\\''")
                    else -> append(ch)
                }
            }
        }
        return Result.success("input text '$escaped'")
    }

    fun encodeKeyEventCommand(event: AdbKeyEvent): String {
        return "input keyevent ${event.keyCode}"
    }

    fun encodeGamepadKeyEventCommand(event: AdbKeyEvent): String {
        return "input gamepad keyevent ${event.keyCode}"
    }

    fun encodeInputTapCommand(x: Int, y: Int): Result<String> {
        if (x !in 0..MAX_TAP_COORDINATE || y !in 0..MAX_TAP_COORDINATE) {
            return Result.failure(
                IllegalArgumentException(
                    "Coordenadas fora do intervalo permitido (0..$MAX_TAP_COORDINATE).",
                ),
            )
        }
        return Result.success("input tap $x $y")
    }
}
