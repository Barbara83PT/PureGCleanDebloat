package io.pureg.cleanyourtv.ui.themes.nothing

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.pureg.cleanyourtv.ui.theme.PureGTvFonts
import io.pureg.cleanyourtv.ui.theme.TvPureGProfile
import io.pureg.cleanyourtv.ui.theme.TvPureGVisualScheme

/** PureG Nothing (Dot) — industrial monocromático com vermelho cirúrgico #D71921. */
fun resolveNothingTvScheme(isDay: Boolean): TvPureGVisualScheme = if (!isDay) {
    // Noite (Industrial minimalista com vermelho cirúrgico #D71921)
    TvPureGVisualScheme(
        profile = TvPureGProfile.NOTHING,
        isDay = false,
        surface = Color(0xFF0B0B0D),
        surfaceContainerLowest = Color(0xFF0B0B0D),
        surfaceContainerLow = Color(0xFF121215),
        surfaceContainer = Color(0xFF1A1A1F),
        surfaceContainerHigh = Color(0xFF24242B),
        surfaceContainerHighest = Color(0xFF2E2E36),
        onSurface = Color(0xFFF4F4F6),
        onSurfaceVariant = Color(0xFFA6A6AD),
        primary = Color(0xFFD71921),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFF24242B),
        onPrimaryContainer = Color(0xFFF4F4F6),
        secondary = Color(0xFFA6A6AD),
        onSecondary = Color(0xFF0B0B0D),
        secondaryContainer = Color(0xFF24242B),
        onSecondaryContainer = Color(0xFFF4F4F6),
        tertiary = Color(0xFFD71921),
        onTertiary = Color(0xFFFFFFFF),
        error = Color(0xFFD71921),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFF3F0D10),
        onErrorContainer = Color(0xFFFFDAD6),
        outline = Color(0xFF2C2C34),
        outlineVariant = Color(0xFF2C2C34),
        accent = Color(0xFFD71921),
        displayFont = PureGTvFonts.NothingDot,
        headlineFont = PureGTvFonts.NothingBody,
        bodyFont = PureGTvFonts.NothingBody,
        labelFont = PureGTvFonts.NothingMono,
        cardRadius = 12.dp,
        chipRadius = 8.dp,
        pillRadius = 8.dp,
        borderWidth = 1.dp,
        activeAccent = Color(0xFFD71921),
        onActiveAccent = Color(0xFFFFFFFF),
        itemNormalBg = Color(0xFF1A1A1F),
        itemNormalBorder = Color.Transparent,
        itemNormalText = Color(0xFFA6A6AD),
        itemSelectedBg = Color(0xFF24242B),
        itemSelectedBorder = Color(0xFFD71921),
        itemSelectedText = Color(0xFFF4F4F6),
        // Bloco monocromático invertido + anel 2.5dp no mesmo monocromático
        itemFocusedBg = Color(0xFFF4F4F6),
        itemFocusedBorder = Color(0xFFF4F4F6),
        itemFocusedText = Color(0xFF0B0B0D),
        focusSubtext = Color(0xFF0B0B0D),
    )
} else {
    // Dia (Industrial off-white #F2F2F4 + vermelho cirúrgico #D71921)
    TvPureGVisualScheme(
        profile = TvPureGProfile.NOTHING,
        isDay = true,
        surface = Color(0xFFF2F2F4),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFFAFAFC),
        surfaceContainer = Color(0xFFFFFFFF),
        surfaceContainerHigh = Color(0xFFE8E8EC),
        surfaceContainerHighest = Color(0xFFD4D4DC),
        onSurface = Color(0xFF111114),
        onSurfaceVariant = Color(0xFF5A5A62),
        primary = Color(0xFFD71921),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFE8E8EC),
        onPrimaryContainer = Color(0xFF111114),
        secondary = Color(0xFF5A5A62),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE8E8EC),
        onSecondaryContainer = Color(0xFF111114),
        tertiary = Color(0xFFD71921),
        onTertiary = Color(0xFFFFFFFF),
        error = Color(0xFFD71921),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF93000A),
        outline = Color(0xFFD4D4DC),
        outlineVariant = Color(0xFFD4D4DC),
        accent = Color(0xFFD71921),
        displayFont = PureGTvFonts.NothingDot,
        headlineFont = PureGTvFonts.NothingBody,
        bodyFont = PureGTvFonts.NothingBody,
        labelFont = PureGTvFonts.NothingMono,
        cardRadius = 12.dp,
        chipRadius = 8.dp,
        pillRadius = 8.dp,
        borderWidth = 1.dp,
        activeAccent = Color(0xFFD71921),
        onActiveAccent = Color(0xFFFFFFFF),
        itemNormalBg = Color(0xFFFFFFFF),
        itemNormalBorder = Color.Transparent,
        itemNormalText = Color(0xFF5A5A62),
        itemSelectedBg = Color(0xFFE8E8EC),
        itemSelectedBorder = Color(0xFFD71921),
        itemSelectedText = Color(0xFF111114),
        // Bloco monocromático invertido + anel 2.5dp no mesmo monocromático
        itemFocusedBg = Color(0xFF111114),
        itemFocusedBorder = Color(0xFF111114),
        itemFocusedText = Color(0xFFF2F2F4),
        focusSubtext = Color(0xFFF2F2F4),
    )
}

/**
 * Fundo técnico em grelha de pontos (tema Nothing Dot) sem alocações por frame
 * (`drawWithCache`): pontos de `1.1.dp` com `8.dp` de espaçamento e `6%` opacidade.
 * Desligada automaticamente no Modo Ultra-Leve.
 */
fun Modifier.nothingDotMatrixBackground(
    enabled: Boolean,
    dotColor: Color,
    spacingDp: Dp = 8.dp,
): Modifier {
    if (!enabled) return this
    return this.drawWithCache {
        val step = spacingDp.toPx().coerceAtLeast(8f)
        val radius = 1.1.dp.toPx()
        val cols = (size.width / step).toInt() + 1
        val rows = (size.height / step).toInt() + 1
        val points = ArrayList<Offset>(cols * rows)
        for (r in 0 until rows) {
            val y = r * step
            for (c in 0 until cols) {
                points += Offset(c * step, y)
            }
        }
        onDrawBehind {
            for (i in 0 until points.size) {
                drawCircle(color = dotColor, radius = radius, center = points[i])
            }
        }
    }
}
