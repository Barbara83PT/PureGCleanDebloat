package io.pureg.cleanyourtv.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import io.pureg.cleanyourtv.R
import io.pureg.cleanyourtv.adb.AdbConnectionStatus
import io.pureg.cleanyourtv.bridge.CleanYourTvBridgeContract
import io.pureg.cleanyourtv.cleanyourtv.CleanCategoryCatalog
import io.pureg.cleanyourtv.cleanyourtv.CleanPresetMode
import io.pureg.cleanyourtv.cleanyourtv.ManagedPackageItem
import io.pureg.cleanyourtv.cleanyourtv.PackageRoleCategory
import io.pureg.cleanyourtv.core.R as CoreR
import io.pureg.cleanyourtv.ui.theme.TvPureGProfile
import io.pureg.cleanyourtv.ui.theme.buildTvMaterialColorScheme
import io.pureg.cleanyourtv.ui.theme.resolveTvVisualScheme
import io.pureg.cleanyourtv.updater.GitHubReleaseAsset
import io.pureg.cleanyourtv.updater.GitHubReleaseInfo
import io.pureg.cleanyourtv.updater.GitHubUpdaterUiState
import io.pureg.cleanyourtv.updater.UpdatePhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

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
    fun `dialogo modal GitHubUpdaterDialog foi substituido por painel inline`() {
        val dialogExists = runCatching {
            Class.forName("io.pureg.cleanyourtv.ui.GitHubUpdaterDialogKt")
        }.isSuccess
        assertFalse("GitHubUpdaterDialog modal não deve existir", dialogExists)

        val inlineExists = runCatching {
            Class.forName("io.pureg.cleanyourtv.ui.GitHubUpdaterInlinePaneKt")
        }.isSuccess
        assertTrue("GitHubUpdaterInlinePane deve existir no pacote ui", inlineExists)
    }

    @Test
    fun `tecla BACK no subpainel inline de Atualizacoes regressa a Sistema e ADB sem fechar a app`() {
        assertEquals(
            CompanionBackAction.CLOSE_INLINE_UPDATES,
            CompanionUpdatesPolicy.resolveBackAction(
                activeTabKey = CleanYourTvBridgeContract.TAB_ADB,
                isInlineUpdatesOpen = true,
            ),
        )
        assertEquals(
            CompanionBackAction.CLOSE_APP,
            CompanionUpdatesPolicy.resolveBackAction(
                activeTabKey = CleanYourTvBridgeContract.TAB_ADB,
                isInlineUpdatesOpen = false,
            ),
        )
        assertEquals(
            CompanionBackAction.CLOSE_APP,
            CompanionUpdatesPolicy.resolveBackAction(
                activeTabKey = CleanYourTvBridgeContract.TAB_OVERVIEW,
                isInlineUpdatesOpen = true,
            ),
        )
    }

    @Test
    fun `painel inline de Atualizacoes nunca oferece downgrade quando versao instalada e igual ou superior`() {
        fun sampleState(installed: String, remoteTag: String): GitHubUpdaterUiState = GitHubUpdaterUiState(
            currentVersionName = installed,
            repositorySlug = "Barbara83PT/PureGCleanDebloat",
            phase = UpdatePhase.UPDATE_AVAILABLE,
            latestRelease = GitHubReleaseInfo(
                tagName = remoteTag,
                releaseName = "Release $remoteTag",
                publishedAt = "2026-12-28T10:00:00Z",
                notes = "Melhorias gerais\n" + "a".repeat(64) + "  PureGCleanDebloat-TV.apk",
                apkAsset = GitHubReleaseAsset(
                    name = "PureGCleanDebloat-TV.apk",
                    apiUrl = "https://api.github.com/repos/Barbara83PT/PureGCleanDebloat/releases/assets/1",
                    sizeBytes = 10_485_760L,
                    contentType = "application/vnd.android.package-archive",
                ),
                isNewerThanCurrent = false,
            ),
        )

        assertFalse(CompanionUpdatesPolicy.canOfferUpdateAction(sampleState("0.1.5", "v0.1.4")))
        assertFalse(CompanionUpdatesPolicy.canOfferUpdateAction(sampleState("0.1.5", "v0.1.5")))
        assertTrue(CompanionUpdatesPolicy.canOfferUpdateAction(sampleState("0.1.5", "v0.1.6")))
        assertEquals("10.0 MB", CompanionUpdatesPolicy.formatSizeMb(10_485_760L))
        assertEquals("2.0 MB/s", CompanionUpdatesPolicy.formatDownloadSpeed(2_097_152L))
        assertEquals("512 KB/s", CompanionUpdatesPolicy.formatDownloadSpeed(524_288L))
        assertEquals(
            listOf("Melhorias gerais"),
            CompanionUpdatesPolicy.extractReadableNotes(
                "## Novidades\n- Melhorias gerais\nSHA-256:\n" + "a".repeat(64) + "  app.apk",
            ).filter { it != "Novidades" },
        )
    }

    @Test
    fun `medidas do shell e tokens dos 3 temas estao alinhados ao PureGLauncher v1_0_0_36`() {
        assertEquals(48.dp, CompanionShellMetrics.OUTER_PADDING_HORIZONTAL)
        assertEquals(27.dp, CompanionShellMetrics.OUTER_PADDING_VERTICAL)

        // Material — Ideia 1 · Tonal Fluido
        assertEquals(272.dp, CompanionShellMetrics.MATERIAL_RAIL_WIDTH)
        assertEquals(20.dp, CompanionShellMetrics.MATERIAL_PANE_GAP)
        assertEquals(24.dp, CompanionShellMetrics.MATERIAL_PANEL_RADIUS)
        assertEquals(18.dp, CompanionShellMetrics.MATERIAL_ROW_RADIUS)
        assertEquals(40.dp, CompanionShellMetrics.MATERIAL_ICON_CIRCLE_SIZE)
        assertEquals(26, CompanionShellMetrics.MATERIAL_HEADER_FONT_SIZE_SP)
        assertEquals(52.dp, CompanionShellMetrics.MATERIAL_NAV_MIN_HEIGHT)

        // Glass — Ideia 3 · Vidro Puro
        assertEquals(28.dp, CompanionShellMetrics.GLASS_SHEET_RADIUS)
        assertEquals(780.dp, CompanionShellMetrics.GLASS_SHEET_MIN_WIDTH)
        assertEquals(840.dp, CompanionShellMetrics.GLASS_SHEET_MAX_WIDTH)
        assertEquals(22.dp, CompanionShellMetrics.GLASS_PANEL_RADIUS)
        assertEquals(16.dp, CompanionShellMetrics.GLASS_ROW_RADIUS)

        // Nothing — Ideia 3 · Sinal Zero
        assertEquals(864.dp, CompanionShellMetrics.NOTHING_CONTENT_MAX_WIDTH)
        assertEquals(42.dp, CompanionShellMetrics.NOTHING_TAB_MIN_HEIGHT)
        assertEquals(2.dp, CompanionShellMetrics.NOTHING_HAIRLINE_HEIGHT)
        assertEquals(12.dp, CompanionShellMetrics.NOTHING_PANEL_RADIUS)
        assertEquals(8.dp, CompanionShellMetrics.NOTHING_CHIP_RADIUS)

        val materialScheme = resolveTvVisualScheme(TvPureGProfile.MATERIAL, isDay = false)
        val glassScheme = resolveTvVisualScheme(TvPureGProfile.GLASS, isDay = false)
        val nothingScheme = resolveTvVisualScheme(TvPureGProfile.NOTHING, isDay = false)
        assertEquals(16.dp, materialScheme.cardRadius)
        assertEquals(12.dp, materialScheme.chipRadius)
        assertEquals(22.dp, glassScheme.cardRadius)
        assertEquals(999.dp, glassScheme.chipRadius)
        assertEquals(12.dp, nothingScheme.cardRadius)
        assertEquals(8.dp, nothingScheme.chipRadius)
    }

    @Test
    fun `paridade exata de tokens Dia e Noite com ThemeSpec do PureGLauncher`() {
        val matNight = resolveTvVisualScheme(TvPureGProfile.MATERIAL, isDay = false)
        val matDay = resolveTvVisualScheme(TvPureGProfile.MATERIAL, isDay = true)
        assertEquals(Color(0xFF131314), matNight.surface)
        assertEquals(Color(0xFFA8C7FA), matNight.itemFocusedBg)
        assertEquals(Color(0xFFFFFFFF), matNight.itemFocusedBorder)
        assertEquals(Color(0xFF22C55E), matNight.success)
        assertEquals(Color(0xFF052E16), matNight.onSuccess)
        assertEquals(Color(0xFFF8F9FA), matDay.surface)
        assertEquals(Color(0xFF0B57D0), matDay.itemFocusedBg)
        assertEquals(Color(0xFF0B57D0), matDay.itemFocusedBorder)
        assertEquals(Color(0xFF22C55E), matDay.success)
        assertEquals(Color(0xFF052E16), matDay.onSuccess)

        val glassNight = resolveTvVisualScheme(TvPureGProfile.GLASS, isDay = false)
        val glassDay = resolveTvVisualScheme(TvPureGProfile.GLASS, isDay = true)
        assertEquals(Color(0xFF101418), glassNight.surface)
        assertEquals(Color(0xFF99CBFF), glassNight.primary)
        assertEquals(Color(0xFF7DD3FC), glassNight.itemFocusedBorder)
        assertEquals(Color(0xF5FFFFFF), glassNight.itemFocusedBg)
        assertEquals(Color(0xFF111111), glassNight.itemFocusedText)
        assertEquals(Color(0xB8111111), glassNight.focusSubtext)
        assertEquals(Color(0x75121826), glassNight.sheetSurface)
        assertEquals(Color(0x8A182030), glassNight.cardSurface)
        assertEquals(Color(0x24FFFFFF), glassNight.sheetBorder)
        assertEquals(Color(0x3DFFFFFF), glassNight.glassTopSpecular)
        assertEquals(Color(0xFF30D158), glassNight.success)
        assertEquals(Color(0xFF052E16), glassNight.onSuccess)

        assertEquals(Color(0xFFF7F9FF), glassDay.surface)
        assertEquals(Color(0xFF191C20), glassDay.onSurface)
        assertEquals(Color(0xFFFFFFFF), glassDay.onPrimaryContainer)
        assertEquals(Color(0xFF0284C7), glassDay.itemFocusedBorder)
        assertEquals(Color(0xF0FFFFFF), glassDay.itemFocusedBg)
        assertEquals(Color(0xFF191C20), glassDay.itemFocusedText)
        assertEquals(Color(0xFF333A44), glassDay.focusSubtext)
        assertEquals(Color(0x9EFFFFFF), glassDay.sheetSurface)
        assertEquals(Color(0xDBECEEF3), glassDay.cardSurface)
        assertEquals(Color(0xB8FFFFFF), glassDay.sheetBorder)
        assertEquals(Color(0xE6FFFFFF), glassDay.glassTopSpecular)
        assertEquals(Color(0xFF30D158), glassDay.success)
        assertEquals(Color(0xFF052E16), glassDay.onSuccess)

        val nothingNight = resolveTvVisualScheme(TvPureGProfile.NOTHING, isDay = false)
        val nothingDay = resolveTvVisualScheme(TvPureGProfile.NOTHING, isDay = true)
        assertEquals(Color(0xFF0B0B0D), nothingNight.surface)
        assertEquals(Color(0xFFD71921), nothingNight.primary)
        assertEquals(Color(0xFFF4F4F6), nothingNight.onSurface)
        assertEquals(Color(0xFFF4F4F6), nothingNight.itemFocusedBg)
        assertEquals(Color(0xFF0B0B0D), nothingNight.itemFocusedText)
        assertEquals(Color(0xFFF4F4F6), nothingNight.success)
        assertEquals(Color(0xFF111114), nothingNight.onSuccess)
        assertEquals(Color(0xFF1F1F25), nothingNight.dividerSubtle)

        assertEquals(Color(0xFFF2F2F4), nothingDay.surface)
        assertEquals(Color(0xFF111114), nothingDay.onSurface)
        assertEquals(Color(0xFF111114), nothingDay.itemFocusedBg)
        assertEquals(Color(0xFFF2F2F4), nothingDay.itemFocusedText)
        assertEquals(Color(0xFF111114), nothingDay.success)
        assertEquals(Color(0xFFFFFFFF), nothingDay.onSuccess)
        assertEquals(Color(0xFFE4E4EA), nothingDay.dividerSubtle)
    }

    @Test
    fun `contraste de foco, selecao, badges e onSuccess respeita WCAG AA nos 6 esquemas`() {
        for (profile in TvPureGProfile.entries) {
            for (isDay in listOf(false, true)) {
                val scheme = resolveTvVisualScheme(profile = profile, isDay = isDay)
                val label = "$profile (isDay=$isDay)"
                assertTrue(
                    "Contraste insuficiente no foco para $label",
                    contrastRatio(scheme.itemFocusedText, scheme.itemFocusedBg) >= 4.5f,
                )
                assertTrue(
                    "Contraste insuficiente em selecionado para $label",
                    contrastRatio(scheme.itemSelectedText, scheme.itemSelectedBg) >= 4.5f,
                )
                assertTrue(
                    "Contraste insuficiente em onPrimary/primary para $label",
                    contrastRatio(scheme.onPrimary, scheme.primary) >= 4.5f,
                )
                assertTrue(
                    "Contraste insuficiente em onPrimaryContainer/primaryContainer para $label",
                    contrastRatio(scheme.onPrimaryContainer, scheme.primaryContainer) >= 4.5f,
                )
                assertTrue(
                    "Contraste insuficiente em onSuccess/success para $label",
                    contrastRatio(scheme.onSuccess, scheme.success) >= 4.5f,
                )
                assertTrue(
                    "Contraste insuficiente no badge de perigo para $label",
                    contrastRatio(scheme.onDangerContainer, scheme.dangerContainer) >= 4.5f,
                )
                assertTrue(
                    "Contraste insuficiente no ícone de badge primary para $label",
                    contrastRatio(scheme.iconBadgeIconTint(scheme.primary), scheme.iconBadgeContainer) >= 3.0f,
                )
                assertTrue(
                    "Contraste insuficiente no ícone de badge success para $label",
                    contrastRatio(scheme.iconBadgeIconTint(scheme.success), scheme.iconBadgeContainer) >= 3.0f,
                )
                assertEquals(
                    scheme.itemFocusedText,
                    scheme.iconBadgeIconTint(scheme.success, isFocused = true),
                )
                assertTrue(
                    "Contraste insuficiente de erro do Updater para $label",
                    contrastRatio(scheme.readableErrorText, scheme.cardSurface) >= 4.5f,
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

    @Test
    fun `pluralizacao de rodape distingue corretamente 1 app de varias apps`() {
        assertEquals("Desativar 1 app", CompanionUiHelpers.formatCleanActionLabelPt(1, isDisabledView = false))
        assertEquals("Desativar 7 apps", CompanionUiHelpers.formatCleanActionLabelPt(7, isDisabledView = false))
        assertEquals("Reativar 1 app", CompanionUiHelpers.formatCleanActionLabelPt(1, isDisabledView = true))
        assertEquals("Reativar 3 apps", CompanionUiHelpers.formatCleanActionLabelPt(3, isDisabledView = true))
    }

    @Test
    fun `subtitulo do cartao Fixar PureG Launcher reflete estado real do ADB`() {
        assertEquals(
            CoreR.string.debloat_pureg_default_home_badge,
            CompanionUiHelpers.resolvePinHomeSubtitleRes(
                isPureGDefaultHome = true,
                adbStatus = AdbConnectionStatus.CONNECTED,
            ),
        )
        assertEquals(
            R.string.companion_pin_pureg_home_adb_ready,
            CompanionUiHelpers.resolvePinHomeSubtitleRes(
                isPureGDefaultHome = false,
                adbStatus = AdbConnectionStatus.CONNECTED,
            ),
        )
        assertEquals(
            CoreR.string.home_button_adb_required,
            CompanionUiHelpers.resolvePinHomeSubtitleRes(
                isPureGDefaultHome = false,
                adbStatus = AdbConnectionStatus.DISCONNECTED,
            ),
        )
    }

    @Test
    fun `Glass Dia garante separacao e contraste visivel em chips inativos e divisorias`() {
        val glassDay = resolveTvVisualScheme(TvPureGProfile.GLASS, isDay = true)
        assertNotEquals(glassDay.sheetSurface, glassDay.itemNormalBg)
        assertTrue("Borda de chip inativo em Glass Dia deve ser visível", glassDay.itemNormalBorder.alpha > 0f)
        assertNotEquals(glassDay.sheetSurface, glassDay.dividerSubtle)
        assertTrue(
            "Divisória Glass Dia deve contrastar sobre o painel branco",
            glassDay.dividerSubtle.luminance() < glassDay.sheetSurface.luminance(),
        )
        val chipTextContrast = contrastRatio(glassDay.itemNormalText, glassDay.itemNormalBg)
        assertTrue("Contraste do texto em chips inativos Glass Dia: $chipTextContrast", chipTextContrast >= 4.5f)
    }

    @Test
    fun `contrato Nothing usa pt-PT, ponto verde Launcher OK, badges tabulares e Armazenamento distinto`() {
        assertEquals(R.string.companion_nothing_mode_night, CompanionNothingChrome.modeLabelRes(isDay = false))
        assertEquals(R.string.companion_nothing_mode_day, CompanionNothingChrome.modeLabelRes(isDay = true))
        assertEquals("MODO NOITE · GRAFITE TÉCNICA", CompanionNothingChrome.MODE_NIGHT_PT)
        assertEquals("MODO DIA · PAPEL TÉCNICO", CompanionNothingChrome.MODE_DAY_PT)
        assertEquals("D-PAD Navegar · OK Selecionar", CompanionNothingChrome.FOOTER_NAV_PT)
        assertEquals("BACK Voltar", CompanionNothingChrome.FOOTER_BACK_PT)
        assertEquals("[ON]", CompanionNothingChrome.formatTabularState(true))
        assertEquals("[OFF]", CompanionNothingChrome.formatTabularState(false))
        assertEquals("[7]", CompanionNothingChrome.formatTabularCount(7))
        assertEquals("PureGCleanDebloat", CompanionUpdatesPolicy.shortRepositoryName("Barbara83PT/PureGCleanDebloat"))

        for (profile in TvPureGProfile.entries) {
            for (isDay in listOf(false, true)) {
                val scheme = resolveTvVisualScheme(profile = profile, isDay = isDay)
                val dotColor = CompanionNothingChrome.resolveLauncherStatusDotColor(scheme)
                assertNotEquals(Color(0xFFD71921), dotColor)
                assertTrue(
                    "Ponto Launcher OK deve ser verde em $profile (isDay=$isDay)",
                    dotColor.green > dotColor.red && dotColor.green > dotColor.blue,
                )

                val storageAccent = resolveMonitorStorageAccentColor(scheme)
                assertNotEquals(
                    "Armazenamento deve ser distinto de CPU em $profile (isDay=$isDay)",
                    scheme.primary,
                    storageAccent,
                )
                assertNotEquals(
                    "Armazenamento deve ser distinto de Memória em $profile (isDay=$isDay)",
                    scheme.success,
                    storageAccent,
                )
            }
        }
    }

    @Test
    fun `contrato estrutural dos 3 novos shells, D-Pad do Updater e invariantes`() {
        val shellSrc = appSourceFile("src/main/java/io/pureg/cleanyourtv/ui/CompanionThemedShell.kt").readText()
        val componentsSrc = appSourceFile("src/main/java/io/pureg/cleanyourtv/ui/components/CompanionComponents.kt").readText()
        val updaterSrc = appSourceFile("src/main/java/io/pureg/cleanyourtv/ui/GitHubUpdaterInlinePane.kt").readText()
        val monitorSrc = appSourceFile("src/main/java/io/pureg/cleanyourtv/ui/LiveMonitorSection.kt").readText()
        val screenSrc = appSourceFile("src/main/java/io/pureg/cleanyourtv/ui/CleanYourTvAppScreen.kt").readText()

        // 1. Material — Ideia 1 · Tonal Fluido (rail 272.dp/24.dp, gap 20.dp, header 26.sp, ícones circulares 40.dp)
        assertTrue(shellSrc.contains("CompanionShellMetrics.MATERIAL_RAIL_WIDTH"))
        assertTrue(shellSrc.contains("CompanionShellMetrics.MATERIAL_PANEL_RADIUS"))
        assertTrue(shellSrc.contains("CompanionShellMetrics.MATERIAL_HEADER_FONT_SIZE_SP"))
        assertTrue(componentsSrc.contains("if (scheme.profile.isMaterial) CircleShape"))
        assertTrue(componentsSrc.contains("scheme.profile.isMaterial -> 18.dp"))

        // 2. Nothing — Ideia 3 · Sinal Zero (tabs horizontais 01–04, hairline 2.dp #D71921, zero dot-matrix)
        assertTrue(shellSrc.contains("NothingTopTab("))
        assertTrue(shellSrc.contains("CompanionShellMetrics.NOTHING_CONTENT_MAX_WIDTH"))
        assertTrue(shellSrc.contains("CompanionShellMetrics.NOTHING_HAIRLINE_HEIGHT"))
        assertFalse(shellSrc.contains("DotMatrix", ignoreCase = true))
        assertFalse(shellSrc.contains("NothingSidebarNav"))

        // 3. Glass — Ideia 3 · Vidro Puro (folha única 28.dp com tabs pill no topo + cápsula de estado)
        assertTrue(shellSrc.contains("GlassTopNavPill("))
        assertTrue(shellSrc.contains("CompanionShellMetrics.GLASS_SHEET_RADIUS"))
        assertTrue(shellSrc.contains("CompanionShellMetrics.GLASS_SHEET_MAX_WIDTH"))
        assertFalse(shellSrc.contains("GlassSidebarNavPill("))

        // 4. autoSelectOnFocus nas 4 secções + contenção D-Pad do painel inline de Atualizações
        assertTrue(shellSrc.contains(".autoSelectOnFocus("))
        assertTrue(shellSrc.contains("if (isInlineUpdatesOpen)"))
        assertTrue(shellSrc.contains("canFocus = false"))
        assertTrue(updaterSrc.contains("LocalCompanionInlineUpdatesLocked"))
        assertTrue(updaterSrc.contains("up = FocusRequester.Cancel"))
        assertTrue(updaterSrc.contains("isDone -> scheme.onSuccess"))

        // 5. Monitor estável com ProcessSummaryRow apenas com realce de leitura + proteção Google TV
        assertTrue(monitorSrc.contains("private fun ProcessSummaryRow("))
        assertTrue(monitorSrc.contains("scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f, pressedScale = 1.0f)"))
        assertTrue(screenSrc.contains("Google TV (launcherx / setupwraith)"))
        assertTrue(screenSrc.contains("isInlineUpdatesOpen = showInlineUpdatesPane"))
    }

    @Test
    fun `Glass usa anel de foco uniforme e Modo Dia usa lightColorScheme`() {
        for (isDay in listOf(false, true)) {
            val glass = resolveTvVisualScheme(TvPureGProfile.GLASS, isDay = isDay)
            assertEquals(glass.focusRingColor, glass.itemFocusedBorder)
            assertTrue("Anel de foco Glass deve ser visível (isDay=$isDay)", glass.itemFocusedBorder.alpha > 0f)
        }

        val dayScheme = resolveTvVisualScheme(TvPureGProfile.MATERIAL, isDay = true)
        val nightScheme = resolveTvVisualScheme(TvPureGProfile.MATERIAL, isDay = false)
        val dayColors = buildTvMaterialColorScheme(dayScheme)
        val nightColors = buildTvMaterialColorScheme(nightScheme)
        assertTrue(dayColors.background.luminance() > 0.5f)
        assertTrue(nightColors.background.luminance() < 0.2f)
        assertTrue(dayColors.surfaceVariant.luminance() > nightColors.surfaceVariant.luminance())
    }

    @Test
    fun `tema Nothing nao tem grelha dot-matrix e mantem fundos solidos mate`() {
        val schemeClass = Class.forName("io.pureg.cleanyourtv.ui.themes.nothing.NothingSchemeKt")
        val dotMatrixMethods = schemeClass.declaredMethods.filter { it.name.contains("DotMatrix", ignoreCase = true) }
        assertTrue(
            "A grelha dot-matrix do tema Nothing deve estar completamente removida",
            dotMatrixMethods.isEmpty(),
        )

        for (isDay in listOf(false, true)) {
            val scheme = resolveTvVisualScheme(TvPureGProfile.NOTHING, isDay = isDay)
            assertEquals("Fundo Nothing deve ser mate sólido (superfície opaca)", 1f, scheme.surface.alpha)
            assertTrue(
                "Fundo Nothing mate deve ter opacidade >= 0.94 (quantização 16-bit do Color)",
                scheme.sheetSurface.alpha >= 0.94f,
            )
            assertEquals(1.dp, scheme.borderWidth)
        }
    }

    @Test
    fun `extra legado de densidade de pontos e ignorado sem erro pelo contrato e aparencia`() {
        assertNull(io.pureg.cleanyourtv.ui.theme.AppearancePreferenceStore.parseProfile("extra_nothing_dot_density"))
        assertNull(io.pureg.cleanyourtv.ui.theme.AppearancePreferenceStore.parseProfile("nothing_dot_density"))
        assertEquals(
            TvPureGProfile.NOTHING,
            io.pureg.cleanyourtv.ui.theme.AppearancePreferenceStore.parseProfile("NOTHING_DOT"),
        )
        assertFalse(
            "O contrato não deve expor chaves de densidade de pontos",
            CleanYourTvBridgeContract::class.java.declaredFields.any { it.name.contains("DOT", ignoreCase = true) },
        )
    }

    private fun appSourceFile(relativePath: String): File =
        listOf(File(relativePath), File("app-tv/$relativePath")).first { it.exists() }

    private fun contrastRatio(fg: Color, bg: Color): Float {
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(bg)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05f) / (darker + 0.05f)
    }

    private fun relativeLuminance(color: Color): Float {
        fun linear(channel: Float): Double {
            val value = channel.toDouble()
            return if (value <= 0.03928) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
        }
        return (0.2126 * linear(color.red) + 0.7152 * linear(color.green) + 0.0722 * linear(color.blue)).toFloat()
    }
}
