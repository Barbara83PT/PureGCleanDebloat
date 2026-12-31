package io.pureg.cleanyourtv.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.pureg.cleanyourtv.ui.themes.material.resolveMaterialTvScheme

/**
 * Os 3 perfis visuais oficiais da PureG Launcher alinhados no módulo TV:
 * - [MATERIAL]: **PureG Material** (Google TV Tonal)
 * - [GLASS]: **PureG Glass** (Cristal / Apple tvOS)
 * - [NOTHING]: **PureG Nothing** (Dot-Matrix)
 */
enum class TvPureGProfile {
    MATERIAL,
    GLASS,
    NOTHING,
    ;

    val isMaterial: Boolean
        get() = this == MATERIAL

    val isGlass: Boolean
        get() = this == GLASS

    val isNothing: Boolean
        get() = this == NOTHING
}

/**
 * Modo Noite/Dia escolhido no painel de Aparência.
 * [AUTO] segue o modo injetado pela PureG Launcher (`EXTRA_THEME_MODE`) com fallback ao sistema.
 */
enum class TvDayNightMode {
    AUTO,
    DAY,
    NIGHT,
}

/**
 * Esquema de tokens visuais resolvido para o tema e modo solar ativos.
 * Alinhado diretamente com o contrato `PureGVisualScheme` da PureG Launcher
 * (`ui/theme/ThemeSpec.kt`) — estados D-Pad "Quiet Until Focused" incluídos.
 */
@Immutable
data class TvPureGVisualScheme(
    val profile: TvPureGProfile,
    val isDay: Boolean,
    val surface: Color,
    val surfaceContainerLowest: Color,
    val surfaceContainerLow: Color,
    val surfaceContainer: Color,
    val surfaceContainerHigh: Color,
    val surfaceContainerHighest: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val secondary: Color,
    val onSecondary: Color,
    val secondaryContainer: Color,
    val onSecondaryContainer: Color,
    val tertiary: Color,
    val onTertiary: Color,
    val error: Color,
    val onError: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
    val outline: Color,
    val outlineVariant: Color,
    val accent: Color,
    val displayFont: FontFamily,
    val headlineFont: FontFamily,
    val bodyFont: FontFamily,
    val labelFont: FontFamily,
    val cardRadius: Dp,
    val chipRadius: Dp,
    val pillRadius: Dp,
    val borderWidth: Dp,
    val activeAccent: Color,
    val onActiveAccent: Color,
    // Estados D-Pad oficiais (Selecionado vs. Focado + Quiet Until Focused)
    val itemNormalBg: Color = surfaceContainer,
    val itemNormalBorder: Color = Color.Transparent,
    val itemNormalText: Color = onSurfaceVariant,
    val itemSelectedBg: Color = primaryContainer,
    val itemSelectedBorder: Color = primary.copy(alpha = 0.50f),
    val itemSelectedText: Color = onPrimaryContainer,
    val itemFocusedBg: Color = activeAccent,
    val itemFocusedBorder: Color = Color.White,
    val itemFocusedText: Color = onActiveAccent,
    val focusSubtext: Color = onActiveAccent.copy(alpha = 0.82f),
    val selectedBorderWidth: Dp = 1.dp,
    val focusBorderWidth: Dp = 2.5.dp,
    val focusScale: Float = 1.04f,
    val focusScaleLine: Float = 1.02f,
    val focusScaleBubble: Float = 1.08f,
    val focusAnimationDurationMs: Int = 140,
) {
    val success: Color
        get() = when {
            profile.isNothing -> if (isDay) Color(0xFF111114) else Color(0xFFF4F4F6)
            profile.isGlass -> Color(0xFF30D158)
            else -> Color(0xFF22C55E)
        }

    val onSuccess: Color
        get() = when {
            profile.isNothing -> if (isDay) Color(0xFFFFFFFF) else Color(0xFF111114)
            else -> Color(0xFF052E16)
        }

    val successContainer: Color
        get() = when {
            profile.isNothing -> if (isDay) Color(0xFFE8E8EC) else Color(0xFF24242B)
            isDay -> Color(0x2422C55E)
            else -> Color(0xFF052E16)
        }

    val onSuccessContainer: Color
        get() = when {
            profile.isNothing -> if (isDay) Color(0xFF111114) else Color(0xFFF4F4F6)
            isDay -> Color(0xFF052E16)
            else -> Color(0xFFC9F2DF)
        }

    val warning: Color
        get() = when {
            profile.isNothing -> if (isDay) Color(0xFF111114) else Color(0xFFF4F4F6)
            isDay -> Color(0xFFC2410C)
            else -> Color(0xFFF59E0B)
        }

    val warningContainer: Color
        get() = when {
            profile.isNothing -> if (isDay) Color(0xFFE8E8EC) else Color(0xFF24242B)
            isDay -> Color(0x24C2410C)
            else -> Color(0xFF42221E)
        }

    val iconBadgeContainer: Color
        get() = if (profile.isNothing) surfaceContainerHigh else primaryContainer

    val iconBadgeTint: Color
        get() = if (profile.isNothing) onSurface else onPrimaryContainer

    /** Tinta legível para ícones semânticos sobre [iconBadgeContainer] nos 3 temas (Dia e Noite). */
    fun iconBadgeIconTint(accentColor: Color, isFocused: Boolean = false): Color = when {
        isFocused -> itemFocusedText
        profile.isGlass || profile.isNothing -> iconBadgeTint
        accentColor == primary -> iconBadgeTint
        accentColor == success && isDay -> onSuccess
        else -> accentColor
    }

    /** Contentor de alerta/perigo com contraste WCAG AA garantido nos 3 temas (Dia e Noite). */
    val dangerContainer: Color
        get() = if (isDay) Color(0xFFFEE2E2) else Color(0xFF451A03)

    /** Texto e ícone sobre [dangerContainer] com contraste elevado em repouso e em foco. */
    val onDangerContainer: Color
        get() = if (isDay) Color(0xFF991B1B) else Color(0xFFFCD34D)

    /** Tinta legível de erro sobre cartões (garante WCAG AA >= 4.5:1 nos 6 esquemas). */
    val readableErrorText: Color
        get() = when {
            profile.isNothing && !isDay -> onErrorContainer
            profile.isGlass && isDay -> onDangerContainer
            else -> error
        }

    /** Fundo recomendado para painéis/folhas alinhado a `GlassTvOs.kt` e `ThemeSpec.kt` da PureG Launcher v1.0.0.46. */
    val sheetSurface: Color
        get() = when {
            profile.isGlass && !isDay -> Color(0xC2121826)
            profile.isGlass -> Color(0xB8F4F7FC)
            else -> surfaceContainerLow.copy(alpha = 0.95f)
        }

    /** Fundo secundário para sub-cartões e superfícies em repouso (WCAG AA garantido). */
    val cardSurface: Color
        get() = when {
            profile.isGlass && !isDay -> Color(0xB8182030)
            profile.isGlass -> Color(0xD9FFFFFF)
            else -> surfaceContainer
        }

    /** Borda subtil para folhas (Glass especular fina; Nothing hairline técnica 1dp). */
    val sheetBorder: Color
        get() = when {
            profile.isGlass && !isDay -> Color(0x2BFFFFFF)
            profile.isGlass -> Color(0xA6FFFFFF)
            profile.isNothing -> outline
            else -> outlineVariant
        }

    val dividerSubtle: Color
        get() = when {
            profile.isNothing && isDay -> Color(0xFFE4E4EA)
            profile.isNothing -> Color(0xFF1F1F25)
            else -> onSurface.copy(alpha = 0.12f)
        }

    val scrim: Color
        get() = when {
            profile.isGlass && isDay -> Color(0x140F172A)
            profile.isGlass -> Color(0x5C000000)
            profile.isNothing && isDay -> Color(0x59111114)
            profile.isNothing -> Color(0xA6000000)
            isDay -> Color(0x52131314)
            else -> Color(0xCC131314)
        }

    /** Brilho especular `1.dp` no topo das superfícies Glass Cristal (alinhado a `GlassTvOs.kt`). */
    val glassTopSpecular: Color
        get() = if (profile.isGlass) {
            if (isDay) Color(0xCCFFFFFF) else Color(0x3DFFFFFF)
        } else {
            Color.Transparent
        }

    /** Cor canónica do anel externo de foco D-Pad (`2.5.dp`). */
    val focusRingColor: Color
        get() = when (profile) {
            TvPureGProfile.MATERIAL -> if (isDay) Color(0xFF0B57D0) else Color(0xFFFFFFFF)
            TvPureGProfile.GLASS -> if (isDay) Color(0xFF0284C7) else Color(0xFF7DD3FC)
            TvPureGProfile.NOTHING -> if (isDay) Color(0xFF111114) else Color(0xFFF4F4F6)
        }

    /** Raio de controlos pequenos (campos de texto, badges de ícone): extraSmall de cada perfil. */
    val controlRadius: Dp
        get() = when (profile) {
            TvPureGProfile.MATERIAL -> 12.dp
            TvPureGProfile.GLASS -> 14.dp
            TvPureGProfile.NOTHING -> 8.dp
        }
}

val LocalPureGVisualScheme = compositionLocalOf {
    resolveMaterialTvScheme(isDay = false)
}
