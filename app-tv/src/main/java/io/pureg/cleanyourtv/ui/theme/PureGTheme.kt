package io.pureg.cleanyourtv.ui.theme

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceBorder
import androidx.tv.material3.ClickableSurfaceColors
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ClickableSurfaceGlow
import androidx.tv.material3.ClickableSurfaceScale
import androidx.tv.material3.ColorScheme
import androidx.tv.material3.Glow
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.SelectableSurfaceBorder
import androidx.tv.material3.SelectableSurfaceColors
import androidx.tv.material3.SelectableSurfaceDefaults
import androidx.tv.material3.SelectableSurfaceScale
import androidx.tv.material3.Shapes
import androidx.tv.material3.darkColorScheme
import androidx.tv.material3.lightColorScheme
import io.pureg.cleanyourtv.ui.themes.glass.resolveGlassTvScheme
import io.pureg.cleanyourtv.ui.themes.nothing.resolveNothingTvScheme
import io.pureg.cleanyourtv.ui.themes.material.resolveMaterialTvScheme

val LocalUltraLightMode = staticCompositionLocalOf { false }

/**
 * Identidade da marca PG (logótipo do complemento) — permanece igual em todos os temas.
 */
object PureGTokens {
    val BrandBlue = Color(0xFF3359D4)
    val BrandPurple = Color(0xFF4F118C)
    val BrandPink = Color(0xFFF420A6)
    val BrandCoral = Color(0xFFFA6E5F)
    val BrandCyan = Color(0xFF3BB8CC)

    val BrandGradient = Brush.linearGradient(
        colors = listOf(BrandBlue, BrandPurple, BrandPink, BrandCoral, BrandCyan),
    )
    val ActionGradient = Brush.horizontalGradient(
        colors = listOf(BrandBlue, BrandPurple, BrandPink),
    )
}

fun resolveTvVisualScheme(profile: TvPureGProfile, isDay: Boolean): TvPureGVisualScheme =
    when (profile) {
        TvPureGProfile.MATERIAL -> resolveMaterialTvScheme(isDay)
        TvPureGProfile.GLASS -> resolveGlassTvScheme(isDay)
        TvPureGProfile.NOTHING -> resolveNothingTvScheme(isDay)
    }

fun shapesForTvProfile(profile: TvPureGProfile): Shapes = when (profile) {
    TvPureGProfile.MATERIAL -> Shapes(
        extraSmall = RoundedCornerShape(12.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(16.dp),
        extraLarge = RoundedCornerShape(16.dp),
    )

    TvPureGProfile.GLASS -> Shapes(
        extraSmall = RoundedCornerShape(14.dp),
        small = RoundedCornerShape(22.dp),
        medium = RoundedCornerShape(22.dp),
        large = RoundedCornerShape(22.dp),
        extraLarge = RoundedCornerShape(22.dp),
    )

    TvPureGProfile.NOTHING -> Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(8.dp),
        medium = RoundedCornerShape(12.dp),
        large = RoundedCornerShape(12.dp),
        extraLarge = RoundedCornerShape(12.dp),
    )
}

/**
 * Física de foco D-Pad única ("PureG Pro") baseada exclusivamente em [LocalPureGVisualScheme]:
 * - Em repouso: superfície limpa sem borda permanente (*Quiet Until Focused*), escala `1.0f`
 * - Focado: escala `1.04f` em tiles / `1.02f` em linhas (`1.0f` em Ultra-Leve), borda única
 *   `2.5.dp` e curva `tween(140ms, FastOutSlowInEasing)`
 */
object TvFocusDefaults {
    const val FOCUS_ANIMATION_DURATION_MS = 140
    val FocusEasing = FastOutSlowInEasing

    val PureGPillShape: Shape = RoundedCornerShape(percent = 50)

    val ExpressiveSpringSpec: AnimationSpec<Float> = spring(
        dampingRatio = 0.80f,
        stiffness = Spring.StiffnessMedium,
    )

    fun scaleAnimationSpec(ultraLight: Boolean): AnimationSpec<Float> =
        if (ultraLight) snap() else tween(FOCUS_ANIMATION_DURATION_MS, easing = FocusEasing)

    const val SCALE_HIGHLIGHT_BANNER: Float = 1.04f
    const val SCALE_HIGHLIGHT_ROW: Float = 1.02f
    const val SCALE_ULTRA: Float = 1.0f

    @Composable
    fun cardColors(
        containerColor: Color? = null,
        contentColor: Color? = null,
        focusedContainerColor: Color? = null,
        focusedContentColor: Color? = null,
        pressedContainerColor: Color? = null,
        pressedContentColor: Color? = null,
    ): ClickableSurfaceColors {
        val scheme = LocalPureGVisualScheme.current
        return ClickableSurfaceDefaults.colors(
            containerColor = containerColor ?: scheme.cardSurface,
            contentColor = contentColor ?: scheme.onSurface,
            focusedContainerColor = focusedContainerColor ?: scheme.itemFocusedBg,
            focusedContentColor = focusedContentColor ?: scheme.itemFocusedText,
            pressedContainerColor = pressedContainerColor ?: scheme.itemSelectedBg,
            pressedContentColor = pressedContentColor ?: scheme.itemSelectedText,
        )
    }

    @Composable
    fun cardBorder(shape: Shape = RoundedCornerShape(16.dp)): ClickableSurfaceBorder {
        val scheme = LocalPureGVisualScheme.current
        return ClickableSurfaceDefaults.border(
            border = Border.None,
            focusedBorder = Border(
                border = BorderStroke(scheme.focusBorderWidth, scheme.itemFocusedBorder),
                shape = shape,
            ),
            pressedBorder = Border(
                border = BorderStroke(scheme.focusBorderWidth, scheme.itemFocusedBorder),
                shape = shape,
            ),
        )
    }

    @Composable
    fun cardScale(isBanner: Boolean = false, isListRow: Boolean = false): ClickableSurfaceScale {
        val ultraLight = LocalUltraLightMode.current
        val scheme = LocalPureGVisualScheme.current
        val targetFocusedScale = when {
            ultraLight -> SCALE_ULTRA
            isListRow -> scheme.focusScaleLine
            else -> scheme.focusScale
        }
        return ClickableSurfaceDefaults.scale(
            focusedScale = targetFocusedScale,
            pressedScale = if (ultraLight) 1.0f else 0.98f,
        )
    }

    @Composable
    fun cardGlow(): ClickableSurfaceGlow {
        val ultraLight = LocalUltraLightMode.current
        val scheme = LocalPureGVisualScheme.current
        val focusedGlow = when {
            ultraLight -> Glow.None
            scheme.profile.isNothing -> Glow.None
            scheme.profile.isGlass -> Glow(elevationColor = Color(0x80000000), elevation = 20.dp)
            else -> Glow(elevationColor = scheme.primary.copy(alpha = 0.25f), elevation = 12.dp)
        }
        return ClickableSurfaceDefaults.glow(glow = Glow.None, focusedGlow = focusedGlow)
    }

    @Composable
    fun chipColors(): SelectableSurfaceColors {
        val scheme = LocalPureGVisualScheme.current
        return SelectableSurfaceDefaults.colors(
            containerColor = scheme.itemNormalBg,
            contentColor = scheme.itemNormalText,
            focusedContainerColor = scheme.itemFocusedBg,
            focusedContentColor = scheme.itemFocusedText,
            pressedContainerColor = scheme.itemFocusedBg,
            pressedContentColor = scheme.itemFocusedText,
            selectedContainerColor = scheme.itemSelectedBg,
            selectedContentColor = scheme.itemSelectedText,
            focusedSelectedContainerColor = scheme.itemFocusedBg,
            focusedSelectedContentColor = scheme.itemFocusedText,
            pressedSelectedContainerColor = scheme.itemFocusedBg,
            pressedSelectedContentColor = scheme.itemFocusedText,
        )
    }

    @Composable
    fun chipBorder(shape: Shape = PureGPillShape): SelectableSurfaceBorder {
        val scheme = LocalPureGVisualScheme.current
        val normalBorder = if (scheme.itemNormalBorder.alpha > 0f) {
            Border(
                border = BorderStroke(1.dp, scheme.itemNormalBorder),
                shape = shape,
            )
        } else {
            Border.None
        }
        return SelectableSurfaceDefaults.border(
            border = normalBorder,
            focusedBorder = Border(
                border = BorderStroke(scheme.focusBorderWidth, scheme.itemFocusedBorder),
                shape = shape,
            ),
            selectedBorder = Border(
                border = BorderStroke(scheme.selectedBorderWidth, scheme.itemSelectedBorder),
                shape = shape,
            ),
            focusedSelectedBorder = Border(
                border = BorderStroke(scheme.focusBorderWidth, scheme.itemFocusedBorder),
                shape = shape,
            ),
        )
    }

    @Composable
    fun chipScale(): SelectableSurfaceScale {
        val ultraLight = LocalUltraLightMode.current
        val scheme = LocalPureGVisualScheme.current
        val focusedScale = if (ultraLight) SCALE_ULTRA else scheme.focusScale
        return SelectableSurfaceDefaults.scale(
            focusedScale = focusedScale,
            selectedScale = 1.0f,
            focusedSelectedScale = focusedScale,
        )
    }
}

internal fun buildTvMaterialColorScheme(scheme: TvPureGVisualScheme): ColorScheme {
    return if (scheme.isDay) {
        lightColorScheme(
            primary = scheme.primary,
            onPrimary = scheme.onPrimary,
            primaryContainer = scheme.primaryContainer,
            onPrimaryContainer = scheme.onPrimaryContainer,
            secondary = scheme.secondary,
            onSecondary = scheme.onSecondary,
            secondaryContainer = scheme.secondaryContainer,
            onSecondaryContainer = scheme.onSecondaryContainer,
            tertiary = scheme.tertiary,
            onTertiary = scheme.onTertiary,
            background = scheme.surface,
            onBackground = scheme.onSurface,
            surface = scheme.sheetSurface,
            onSurface = scheme.onSurface,
            surfaceVariant = scheme.surfaceContainerHigh,
            onSurfaceVariant = scheme.onSurfaceVariant,
            border = scheme.outlineVariant,
            error = scheme.error,
            onError = scheme.onError,
        )
    } else {
        darkColorScheme(
            primary = scheme.primary,
            onPrimary = scheme.onPrimary,
            primaryContainer = scheme.primaryContainer,
            onPrimaryContainer = scheme.onPrimaryContainer,
            secondary = scheme.secondary,
            onSecondary = scheme.onSecondary,
            secondaryContainer = scheme.secondaryContainer,
            onSecondaryContainer = scheme.onSecondaryContainer,
            tertiary = scheme.tertiary,
            onTertiary = scheme.onTertiary,
            background = scheme.surface,
            onBackground = scheme.onSurface,
            surface = scheme.sheetSurface,
            onSurface = scheme.onSurface,
            surfaceVariant = scheme.surfaceContainerHigh,
            onSurfaceVariant = scheme.onSurfaceVariant,
            border = scheme.outlineVariant,
            error = scheme.error,
            onError = scheme.onError,
        )
    }
}

@Composable
fun CleanYourTvTheme(
    profile: TvPureGProfile,
    dayNightMode: TvDayNightMode,
    launcherThemeModeRaw: String,
    ultraLight: Boolean,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val isDay = when (dayNightMode) {
        TvDayNightMode.DAY -> true
        TvDayNightMode.NIGHT -> false
        TvDayNightMode.AUTO -> when (launcherThemeModeRaw.lowercase()) {
            "day" -> true
            "night" -> false
            else -> !systemDark
        }
    }
    val scheme = remember(profile, isDay) { resolveTvVisualScheme(profile, isDay) }
    val colorScheme = remember(scheme) { buildTvMaterialColorScheme(scheme) }
    val typography = remember(profile) { typographyForTvProfile(profile) }
    val shapes = remember(profile) { shapesForTvProfile(profile) }

    CompositionLocalProvider(
        LocalPureGVisualScheme provides scheme,
        LocalUltraLightMode provides ultraLight,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = shapes,
            content = content,
        )
    }
}
