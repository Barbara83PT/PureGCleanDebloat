package io.pureg.cleanyourtv.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.pureg.cleanyourtv.bridge.CleanYourTvBridgeContract
import io.pureg.cleanyourtv.cleanyourtv.CleanCategoryCatalog
import io.pureg.cleanyourtv.cleanyourtv.CleanPresetMode
import io.pureg.cleanyourtv.cleanyourtv.ManagedPackageItem
import io.pureg.cleanyourtv.cleanyourtv.PackageRoleCategory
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
    fun `barra lateral tem exatamente 4 seccoes limpas com Monitor sem separador de Aplicacoes nem Aparencia`() {
        assertEquals(4, CompanionNavItems.size)
        assertEquals(
            listOf(
                CleanYourTvBridgeContract.TAB_OVERVIEW,
                CleanYourTvBridgeContract.TAB_MONITOR,
                CleanYourTvBridgeContract.TAB_HOME,
                CleanYourTvBridgeContract.TAB_ADB,
            ),
            CompanionNavItems.map { it.key },
        )
        assertEquals(listOf("01", "02", "03", "04"), CompanionNavItems.map { it.indexLabel })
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
                val dangerContrast = contrastRatio(scheme.onDangerContainer, scheme.dangerContainer)
                assertTrue(
                    "Contraste insuficiente no badge de perigo para $profile (isDay=$isDay): $dangerContrast",
                    dangerContrast >= 4.5f,
                )
            }
        }
    }

    @Test
    fun `5 abas sao 100 por cento disjuntas com Streaming isolado sem risco e Outras com confirmacao`() {
        val sample = listOf(
            ManagedPackageItem(
                packageName = "com.google.android.feedback",
                displayName = "Google Feedback",
                roleCategory = PackageRoleCategory.ADS_TELEMETRY,
                impactDescriptionRes = 0,
                isDisabled = false,
                isRecommendedSafe = true,
                isRecommendedHard = true,
            ),
            ManagedPackageItem(
                packageName = "com.google.android.play.games",
                displayName = "Google Play Games",
                roleCategory = PackageRoleCategory.OEM_BLOATWARE,
                impactDescriptionRes = 0,
                isDisabled = false,
                isRecommendedSafe = false,
                isRecommendedHard = true,
            ),
            ManagedPackageItem(
                packageName = "com.netflix.ninja",
                displayName = "Netflix",
                roleCategory = PackageRoleCategory.OEM_BLOATWARE,
                impactDescriptionRes = 0,
                isDisabled = false,
                isRecommendedSafe = false,
                isRecommendedHard = true,
            ),
            ManagedPackageItem(
                packageName = "com.google.android.youtube.tv",
                displayName = "YouTube",
                roleCategory = PackageRoleCategory.OEM_BLOATWARE,
                impactDescriptionRes = 0,
                isDisabled = false,
                isRecommendedSafe = false,
                isRecommendedHard = false,
            ),
            ManagedPackageItem(
                packageName = "org.vendor.unlisted.tool",
                displayName = "Vendor Tool",
                roleCategory = PackageRoleCategory.OEM_BLOATWARE,
                impactDescriptionRes = 0,
                isDisabled = false,
                isRecommendedSafe = false,
                isRecommendedHard = false,
            ),
            ManagedPackageItem(
                packageName = "io.pureg.launcher",
                displayName = "PureG Launcher",
                roleCategory = PackageRoleCategory.STOCK_LAUNCHER,
                impactDescriptionRes = 0,
                isDisabled = false,
                isRecommendedSafe = false,
                isRecommendedHard = false,
            ),
        )

        val safe = CleanCategoryCatalog.groupPackages(sample, CleanPresetMode.RECOMMENDED_SAFE)
            .flatMap { it.items }
            .map { it.packageName }
            .toSet()
        val max = CleanCategoryCatalog.groupPackages(sample, CleanPresetMode.MAXIMUM_ADVANCED)
            .flatMap { it.items }
            .map { it.packageName }
            .toSet()
        val streaming = CleanCategoryCatalog.groupPackages(sample, CleanPresetMode.STREAMING)
            .flatMap { it.items }
            .map { it.packageName }
            .toSet()
        val unlisted = CleanCategoryCatalog.groupPackages(sample, CleanPresetMode.UNLISTED_DANGER)
            .flatMap { it.items }
            .map { it.packageName }
            .toSet()

        assertEquals(setOf("com.google.android.feedback"), safe)
        assertEquals(setOf("com.google.android.play.games"), max)
        assertEquals(setOf("com.netflix.ninja", "com.google.android.youtube.tv"), streaming)
        assertEquals(setOf("org.vendor.unlisted.tool"), unlisted)

        val activeSets = listOf(safe, max, streaming, unlisted)
        for (i in activeSets.indices) {
            for (j in i + 1 until activeSets.size) {
                assertTrue((activeSets[i] intersect activeSets[j]).isEmpty())
            }
        }

        assertTrue(CleanCategoryCatalog.defaultSelection(sample, CleanPresetMode.MAXIMUM_ADVANCED).isEmpty())
        assertTrue(CleanCategoryCatalog.defaultSelection(sample, CleanPresetMode.STREAMING).isEmpty())
        assertTrue(CleanCategoryCatalog.defaultSelection(sample, CleanPresetMode.UNLISTED_DANGER).isEmpty())
        assertFalse(
            CleanCategoryCatalog.requiresDangerConfirmation(
                preset = CleanPresetMode.STREAMING,
                items = sample,
                selectedPackages = setOf("com.netflix.ninja", "com.google.android.youtube.tv"),
            ),
        )
        assertTrue(
            CleanCategoryCatalog.requiresDangerConfirmation(
                preset = CleanPresetMode.UNLISTED_DANGER,
                items = sample,
                selectedPackages = setOf("org.vendor.unlisted.tool"),
            ),
        )
    }

    private fun contrastRatio(fg: Color, bg: Color): Float {
        val l1 = fg.luminance()
        val l2 = bg.luminance()
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05f) / (darker + 0.05f)
    }
}
