package io.pureg.cleanyourtv.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.pureg.cleanyourtv.bridge.CleanYourTvBridgeContract
import io.pureg.cleanyourtv.ui.theme.TvPureGProfile
import io.pureg.cleanyourtv.ui.theme.resolveTvVisualScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

class CompanionNavigationAndThemeTest {

    @Test
    fun `barra lateral tem exatamente 3 seccoes limpas sem separador de Aplicacoes nem Aparencia`() {
        assertEquals(3, CompanionNavItems.size)
        assertEquals(
            listOf(
                CleanYourTvBridgeContract.TAB_OVERVIEW,
                CleanYourTvBridgeContract.TAB_HOME,
                CleanYourTvBridgeContract.TAB_ADB,
            ),
            CompanionNavItems.map { it.key },
        )
        assertEquals(listOf("01", "02", "03"), CompanionNavItems.map { it.indexLabel })
        assertFalse(CompanionNavItems.any { it.key == CleanYourTvBridgeContract.TAB_PACKAGES })
    }

    @Test
    fun `dialogo manual de Aparencia foi removido do pacote ui`() {
        val exists = runCatching {
            Class.forName("io.pureg.cleanyourtv.ui.AppearanceDialogKt")
        }.isSuccess
        assertFalse("AppearanceDialog não deve existir na app complementar", exists)
    }

    @Test
    fun `contraste de foco e selecao respeita WCAG AA em Material, Glass e Nothing (Dia e Noite)`() {
        for (profile in TvPureGProfile.entries) {
            for (isDay in listOf(false, true)) {
                val scheme = resolveTvVisualScheme(profile = profile, isDay = isDay)
                val focusContrast = contrastRatio(scheme.itemFocusedText, scheme.itemFocusedBg)
                assertTrue(
                    "Contraste insuficiente no foco para $profile (isDay=$isDay): $focusContrast",
                    focusContrast >= 4.5f,
                )
                val selectedContrast = contrastRatio(scheme.itemSelectedText, scheme.itemSelectedBg)
                assertTrue(
                    "Contraste insuficiente em selecionado para $profile (isDay=$isDay): $selectedContrast",
                    selectedContrast >= 4.5f,
                )
            }
        }
    }

    private fun contrastRatio(fg: Color, bg: Color): Float {
        val l1 = fg.luminance()
        val l2 = bg.luminance()
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05f) / (darker + 0.05f)
    }
}
