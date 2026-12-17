package io.pureg.cleanyourtv.ui.themes.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.pureg.cleanyourtv.ui.theme.PureGTvFonts
import io.pureg.cleanyourtv.ui.theme.TvPureGProfile
import io.pureg.cleanyourtv.ui.theme.TvPureGVisualScheme

/** PureG Glass (Cristal/tvOS) — vidro translúcido, pílulas 999dp, painéis 28dp. */
fun resolveGlassTvScheme(isDay: Boolean): TvPureGVisualScheme = if (!isDay) {
    // Noite (Apple tvOS vidro fumado leve)
    TvPureGVisualScheme(
        profile = TvPureGProfile.GLASS,
        isDay = false,
        surface = Color(0xFF101418),
        surfaceContainerLowest = Color(0xFF101418),
        surfaceContainerLow = Color(0xFF191C20),
        surfaceContainer = Color(0xFF1D2024),
        surfaceContainerHigh = Color(0xFF272A2E),
        surfaceContainerHighest = Color(0xFF31353B),
        onSurface = Color(0xFFF8FAFC),
        onSurfaceVariant = Color(0xFFC0C7D1),
        primary = Color(0xFF99CBFF),
        onPrimary = Color(0xFF003354),
        primaryContainer = Color(0xFF0E6BA8),
        onPrimaryContainer = Color(0xFFD5E8FF),
        secondary = Color(0xFFB0C9E6),
        onSecondary = Color(0xFF193249),
        secondaryContainer = Color(0xFF334B63),
        onSecondaryContainer = Color(0xFFD5E8FF),
        tertiary = Color(0xFF7DD3FC),
        onTertiary = Color(0xFF003354),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        outline = Color(0xFF8A919B),
        outlineVariant = Color(0xFF404750),
        accent = Color(0xFF7DD3FC),
        displayFont = PureGTvFonts.GlassDisplay,
        headlineFont = PureGTvFonts.GlassDisplay,
        bodyFont = PureGTvFonts.GlassBody,
        labelFont = PureGTvFonts.GlassBody,
        cardRadius = 22.dp,
        chipRadius = 999.dp,
        pillRadius = 999.dp,
        borderWidth = 1.dp,
        activeAccent = Color(0xFF99CBFF),
        onActiveAccent = Color(0xFF003354),
        itemNormalBg = Color(0x52182030),
        itemNormalBorder = Color.Transparent,
        itemNormalText = Color(0xFFC0C7D1),
        itemSelectedBg = Color(0xFF99CBFF),
        itemSelectedBorder = Color(0x997DD3FC),
        itemSelectedText = Color(0xFF003354),
        // Foco Luminoso Branco tvOS: pílula branca substitui o contorno (Border.None no foco)
        itemFocusedBg = Color(0xF5FFFFFF),
        itemFocusedBorder = Color.Transparent,
        itemFocusedText = Color(0xFF111111),
        focusSubtext = Color(0x9E111111),
    )
} else {
    // Dia (Apple tvOS vidro translúcido claro)
    TvPureGVisualScheme(
        profile = TvPureGProfile.GLASS,
        isDay = true,
        surface = Color(0xFFF7F9FF),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF2F3F9),
        surfaceContainer = Color(0xFFECEEF3),
        surfaceContainerHigh = Color(0xFFE6E8EE),
        surfaceContainerHighest = Color(0xFFDEE3EB),
        onSurface = Color(0xFF191C20),
        onSurfaceVariant = Color(0xFF404750),
        primary = Color(0xFF005284),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFF0E6BA8),
        onPrimaryContainer = Color(0xFFD5E8FF),
        secondary = Color(0xFF48617A),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFC6DFFD),
        onSecondaryContainer = Color(0xFF193249),
        tertiary = Color(0xFF0284C7),
        onTertiary = Color(0xFFFFFFFF),
        error = Color(0xFFDC2626),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF93000A),
        outline = Color(0xFF717881),
        outlineVariant = Color(0xFFC0C7D1),
        accent = Color(0xFF0284C7),
        displayFont = PureGTvFonts.GlassDisplay,
        headlineFont = PureGTvFonts.GlassDisplay,
        bodyFont = PureGTvFonts.GlassBody,
        labelFont = PureGTvFonts.GlassBody,
        cardRadius = 22.dp,
        chipRadius = 999.dp,
        pillRadius = 999.dp,
        borderWidth = 1.dp,
        activeAccent = Color(0xFF0E6BA8),
        onActiveAccent = Color(0xFFFFFFFF),
        itemNormalBg = Color(0x70FFFFFF),
        itemNormalBorder = Color.Transparent,
        itemNormalText = Color(0xFF404750),
        itemSelectedBg = Color(0xFF0E6BA8),
        itemSelectedBorder = Color(0x990284C7),
        itemSelectedText = Color(0xFFFFFFFF),
        // Foco Luminoso Branco tvOS: pílula branca substitui o contorno (Border.None no foco)
        itemFocusedBg = Color(0xFFFFFFFF),
        itemFocusedBorder = Color.Transparent,
        itemFocusedText = Color(0xFF191C20),
        focusSubtext = Color(0xFF404750),
    )
}

/**
 * Superfície de vidro tvOS: fundo translúcido + linha especular de `1.dp` no topo
 * (omitida no Modo Ultra-Leve) + borda fina. Sem blur pesado — a translucidez
 * sobre o fundo é o material base.
 */
fun Modifier.tvGlassSurface(
    baseColor: Color,
    specularColor: Color,
    borderColor: Color,
    cornerRadius: Dp,
    ultraLight: Boolean,
): Modifier {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(cornerRadius)
    return this
        .background(baseColor, shape)
        .then(
            if (!ultraLight && specularColor.alpha > 0f) {
                Modifier.drawWithCache {
                    val strokePx = 1.dp.toPx()
                    val insetX = cornerRadius.toPx().coerceAtMost(size.width * 0.25f)
                    onDrawBehind {
                        drawLine(
                            color = specularColor,
                            start = Offset(insetX, strokePx * 0.5f),
                            end = Offset(size.width - insetX, strokePx * 0.5f),
                            strokeWidth = strokePx,
                        )
                    }
                }
            } else {
                Modifier
            },
        )
        .border(1.dp, borderColor, shape)
}
