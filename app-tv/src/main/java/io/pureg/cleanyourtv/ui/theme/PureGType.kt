package io.pureg.cleanyourtv.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Typography
import io.pureg.cleanyourtv.R

/**
 * Famílias tipográficas oficiais por tema (PureG Launcher):
 * - Material: SansSerif nativo do Android TV
 * - Glass: Wix Madefor Display (títulos) + Instrument Sans (corpo/etiquetas)
 * - Nothing: Space Grotesk (títulos/corpo) + Spline Sans Mono (etiquetas) + Tiny5 (dot-matrix)
 */
object PureGTvFonts {
    val MaterialDisplay: FontFamily = FontFamily.SansSerif
    val MaterialBody: FontFamily = FontFamily.SansSerif

    val GlassDisplay: FontFamily = FontFamily(
        Font(R.font.wix_madefor_display_medium, FontWeight.Medium),
        Font(R.font.wix_madefor_display_medium, FontWeight.SemiBold),
        Font(R.font.wix_madefor_display_bold, FontWeight.Bold),
    )

    val GlassBody: FontFamily = FontFamily(
        Font(R.font.instrument_sans_regular, FontWeight.Normal),
        Font(R.font.instrument_sans_semibold, FontWeight.Medium),
        Font(R.font.instrument_sans_semibold, FontWeight.SemiBold),
        Font(R.font.instrument_sans_semibold, FontWeight.Bold),
    )

    val NothingDot: FontFamily = FontFamily(
        Font(R.font.tiny5_regular, FontWeight.Normal),
        Font(R.font.tiny5_regular, FontWeight.Medium),
        Font(R.font.tiny5_regular, FontWeight.Bold),
    )

    val NothingBody: FontFamily = FontFamily(
        Font(R.font.space_grotesk_medium, FontWeight.Normal),
        Font(R.font.space_grotesk_medium, FontWeight.Medium),
        Font(R.font.space_grotesk_medium, FontWeight.SemiBold),
        Font(R.font.space_grotesk_bold, FontWeight.Bold),
    )

    val NothingMono: FontFamily = FontFamily(
        Font(R.font.spline_sans_mono_regular, FontWeight.Normal),
        Font(R.font.spline_sans_mono_semibold, FontWeight.Medium),
        Font(R.font.spline_sans_mono_semibold, FontWeight.SemiBold),
        Font(R.font.spline_sans_mono_semibold, FontWeight.Bold),
    )
}

/** Tipografia otimizada para leitura confortável a 2–3 metros (PureG Material). */
val PureGTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = PureGTvFonts.MaterialDisplay,
        fontWeight = FontWeight.Bold,
        fontSize = 40.sp,
        lineHeight = 46.sp,
        letterSpacing = (-0.8).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = PureGTvFonts.MaterialDisplay,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.4).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = PureGTvFonts.MaterialDisplay,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = PureGTvFonts.MaterialBody,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.1.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = PureGTvFonts.MaterialBody,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = PureGTvFonts.MaterialBody,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.15.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = PureGTvFonts.MaterialBody,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.2.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = PureGTvFonts.MaterialBody,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.3.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = PureGTvFonts.MaterialBody,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = PureGTvFonts.MaterialBody,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.3.sp,
    ),
)

/** Tipografia editorial translúcida para PureG Glass (Wix Madefor Display + Instrument Sans). */
val GlassTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = PureGTvFonts.GlassDisplay,
        fontWeight = FontWeight.Bold,
        fontSize = 40.sp,
        lineHeight = 46.sp,
        letterSpacing = (-0.8).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = PureGTvFonts.GlassDisplay,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = PureGTvFonts.GlassDisplay,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = PureGTvFonts.GlassBody,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = PureGTvFonts.GlassBody,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = PureGTvFonts.GlassBody,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = PureGTvFonts.GlassBody,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = PureGTvFonts.GlassBody,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = PureGTvFonts.GlassBody,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = PureGTvFonts.GlassBody,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
)

/** Tipografia técnica de alto contraste para PureG Nothing (Space Grotesk + Spline Sans Mono). */
val NothingOsTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = PureGTvFonts.NothingBody,
        fontWeight = FontWeight.Bold,
        fontSize = 38.sp,
        lineHeight = 44.sp,
        letterSpacing = 0.2.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = PureGTvFonts.NothingBody,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = 0.2.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = PureGTvFonts.NothingBody,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = 0.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = PureGTvFonts.NothingBody,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.1.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = PureGTvFonts.NothingBody,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = PureGTvFonts.NothingBody,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = PureGTvFonts.NothingBody,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.8.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = PureGTvFonts.NothingMono,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = PureGTvFonts.NothingBody,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = PureGTvFonts.NothingMono,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp,
    ),
)

/** Variante Dot: display em Tiny5 dot-matrix, títulos/corpo em Space Grotesk. */
val NothingDotTypography = NothingOsTypography.copy(
    displaySmall = NothingOsTypography.displaySmall.copy(
        fontFamily = PureGTvFonts.NothingDot,
        letterSpacing = 1.sp,
    ),
)

fun typographyForTvProfile(profile: TvPureGProfile): Typography = when (profile) {
    TvPureGProfile.MATERIAL -> PureGTypography
    TvPureGProfile.GLASS -> GlassTypography
    TvPureGProfile.NOTHING -> NothingDotTypography
}
