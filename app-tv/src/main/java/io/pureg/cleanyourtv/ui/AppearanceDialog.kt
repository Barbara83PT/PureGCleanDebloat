package io.pureg.cleanyourtv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import io.pureg.cleanyourtv.R
import io.pureg.cleanyourtv.ui.components.PureGFilterChip
import io.pureg.cleanyourtv.ui.components.PureGGlassDialogSurface
import io.pureg.cleanyourtv.ui.components.PureGTvDialog
import io.pureg.cleanyourtv.ui.theme.LocalPureGVisualScheme
import io.pureg.cleanyourtv.ui.theme.TvAppearanceState
import io.pureg.cleanyourtv.ui.theme.TvDayNightMode
import io.pureg.cleanyourtv.ui.theme.TvFocusDefaults
import io.pureg.cleanyourtv.ui.theme.TvPureGProfile

/**
 * Painel minimalista de Aparência: escolha de Material / Glass / Nothing e modo Noite/Dia,
 * no estilo do AppearanceSettingsPane da PureG Launcher. Persistência via AppearancePreferenceStore.
 */
@Composable
fun AppearanceDialog(
    appearance: TvAppearanceState,
    onDismiss: () -> Unit,
) {
    val scheme = LocalPureGVisualScheme.current

    PureGTvDialog(onDismissRequest = onDismiss) {
        PureGGlassDialogSurface(modifier = Modifier.widthIn(min = 460.dp, max = 620.dp)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = stringResource(R.string.appearance_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = scheme.onSurface,
                )

                Text(
                    text = stringResource(R.string.appearance_theme_visual_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TvPureGProfile.entries.forEach { profile ->
                        AppearanceProfileCard(
                            profile = profile,
                            selected = appearance.profile == profile,
                            onSelect = { appearance.onProfileSelected(profile) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.appearance_day_night_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TvDayNightMode.entries.forEach { mode ->
                        val label = stringResource(
                            when (mode) {
                                TvDayNightMode.AUTO -> R.string.appearance_day_night_auto
                                TvDayNightMode.DAY -> R.string.appearance_day_night_day
                                TvDayNightMode.NIGHT -> R.string.appearance_day_night_night
                            },
                        )
                        PureGFilterChip(
                            label = label,
                            selected = appearance.dayNightMode == mode,
                            onClick = { appearance.onDayNightModeSelected(mode) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppearanceProfileCard(
    profile: TvPureGProfile,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalPureGVisualScheme.current
    val label = stringResource(
        when (profile) {
            TvPureGProfile.MATERIAL -> R.string.appearance_theme_material
            TvPureGProfile.GLASS -> R.string.appearance_theme_glass
            TvPureGProfile.NOTHING -> R.string.appearance_theme_nothing
        },
    )
    val swatchBrush = remember(profile) { tvProfileSwatchBrush(profile) }
    val shape = RoundedCornerShape(scheme.cardRadius)

    Surface(
        onClick = onSelect,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        colors = TvFocusDefaults.cardColors(),
        border = TvFocusDefaults.cardBorder(shape = shape),
        scale = TvFocusDefaults.cardScale(),
        glow = TvFocusDefaults.cardGlow(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp)
                    .background(swatchBrush, RoundedCornerShape(10.dp))
                    .border(1.dp, Color(0x4DFFFFFF), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

/** Swatches de identidade do seletor de temas (valores oficiais do Launcher). */
private fun tvProfileSwatchBrush(profile: TvPureGProfile): Brush = when (profile) {
    TvPureGProfile.MATERIAL -> Brush.horizontalGradient(listOf(Color(0xFF0B57D0), Color(0xFFA8C7FA)))
    TvPureGProfile.GLASS -> Brush.horizontalGradient(listOf(Color(0xFF0E6BA8), Color(0xFF99CBFF)))
    TvPureGProfile.NOTHING -> Brush.horizontalGradient(listOf(Color(0xFF121215), Color(0xFFD71921)))
}
