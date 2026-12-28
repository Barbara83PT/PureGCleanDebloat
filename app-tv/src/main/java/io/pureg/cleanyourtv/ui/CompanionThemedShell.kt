package io.pureg.cleanyourtv.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.SelectableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import io.pureg.cleanyourtv.BuildConfig
import io.pureg.cleanyourtv.R
import io.pureg.cleanyourtv.adb.AdbConnectionStatus
import io.pureg.cleanyourtv.ui.components.FocusSelectionDebouncer
import io.pureg.cleanyourtv.ui.components.autoSelectOnFocus
import io.pureg.cleanyourtv.ui.components.rememberFocusSelectionDebouncer
import io.pureg.cleanyourtv.ui.theme.LocalPureGVisualScheme
import io.pureg.cleanyourtv.ui.theme.LocalUltraLightMode
import io.pureg.cleanyourtv.ui.theme.TvFocusDefaults
import io.pureg.cleanyourtv.ui.theme.TvPureGProfile
import io.pureg.cleanyourtv.ui.theme.TvPureGVisualScheme
import io.pureg.cleanyourtv.ui.themes.glass.tvGlassSurface
import io.pureg.cleanyourtv.ui.themes.nothing.nothingDotMatrixBackground

/**
 * Medidas canónicas do shell alinhadas exatamente ao `PureG Launcher`
 * (`MaterialSettingsSplitView`, `GlassSettingsScreen` e `NothingSettingsScreen`).
 */
internal object CompanionShellMetrics {
    val OUTER_PADDING_HORIZONTAL: Dp = 48.dp
    val OUTER_PADDING_VERTICAL: Dp = 27.dp
    val COMPACT_WIDTH_BREAKPOINT: Dp = 760.dp
    val COMPACT_HEIGHT_BREAKPOINT: Dp = 380.dp

    val MATERIAL_RAIL_WIDTH: Dp = 288.dp
    val MATERIAL_RAIL_WIDTH_COMPACT: Dp = 188.dp
    val MATERIAL_PANE_GAP: Dp = 24.dp
    val MATERIAL_PANE_GAP_COMPACT: Dp = 12.dp
    val MATERIAL_NAV_MIN_HEIGHT: Dp = 52.dp

    val GLASS_RAIL_WIDTH: Dp = 264.dp
    val GLASS_RAIL_WIDTH_COMPACT: Dp = 184.dp
    val GLASS_PANE_GAP: Dp = 14.dp
    val GLASS_PANE_GAP_COMPACT: Dp = 10.dp
    val GLASS_PANEL_RADIUS: Dp = 22.dp

    val NOTHING_RAIL_WIDTH: Dp = 272.dp
    val NOTHING_RAIL_WIDTH_COMPACT: Dp = 180.dp
    val NOTHING_NAV_MIN_HEIGHT: Dp = 46.dp
    val NOTHING_PANEL_RADIUS: Dp = 12.dp
    val NOTHING_CHIP_RADIUS: Dp = 8.dp
}

internal data class CompanionNavItem(
    val key: String,
    val labelRes: Int,
    @DrawableRes val iconRes: Int? = null,
    val iconVector: ImageVector? = null,
    val indexLabel: String,
)

internal val CompanionNavItems = listOf(
    CompanionNavItem(
        key = io.pureg.cleanyourtv.bridge.CleanYourTvBridgeContract.TAB_OVERVIEW,
        labelRes = R.string.companion_tab_clean,
        iconRes = R.drawable.ic_shield_clean,
        indexLabel = "01",
    ),
    CompanionNavItem(
        key = io.pureg.cleanyourtv.bridge.CleanYourTvBridgeContract.TAB_MONITOR,
        labelRes = R.string.companion_tab_monitor,
        iconRes = R.drawable.ic_monitor,
        indexLabel = "02",
    ),
    CompanionNavItem(
        key = io.pureg.cleanyourtv.bridge.CleanYourTvBridgeContract.TAB_HOME,
        labelRes = R.string.companion_tab_home,
        iconVector = Icons.Rounded.Home,
        indexLabel = "03",
    ),
    CompanionNavItem(
        key = io.pureg.cleanyourtv.bridge.CleanYourTvBridgeContract.TAB_ADB,
        labelRes = R.string.companion_tab_adb,
        iconVector = Icons.Rounded.Settings,
        indexLabel = "04",
    ),
)

internal object CompanionNothingChrome {
    const val MODE_NIGHT_PT: String = "MODO NOITE · GRAFITE TÉCNICA"
    const val MODE_DAY_PT: String = "MODO DIA · PAPEL TÉCNICO"
    const val FOOTER_NAV_PT: String = "D-PAD Navegar · OK Selecionar"
    const val FOOTER_BACK_PT: String = "BACK Voltar"

    fun modeLabelRes(isDay: Boolean): Int =
        if (isDay) R.string.companion_nothing_mode_day else R.string.companion_nothing_mode_night

    fun resolveLauncherStatusDotColor(scheme: TvPureGVisualScheme): Color =
        if (scheme.profile.isNothing) scheme.success else scheme.primary
}

/**
 * Shell principal do **PureG Clean Debloat** alinhado aos 3 temas oficiais da **PureG Launcher**:
 * - [TvPureGProfile.MATERIAL]: Split-View tonal Android TV clássico (`288.dp` rail / `24.dp` gap);
 * - [TvPureGProfile.GLASS]: Centro de Controlo flutuante em vidro cristalino tvOS (`264.dp` rail / `14.dp` gap / `22.dp` painéis / `999.dp` pílulas);
 * - [TvPureGProfile.NOTHING]: Painel técnico modular Dot-Matrix (`272.dp` rail `01`–`04`, `12.dp` painel, `8.dp` itens, ponto `#D71921`).
 */
@Composable
internal fun CompanionThemedShell(
    state: CleanYourTvUiState,
    activeTabKey: String,
    onSelectTabKey: (String) -> Unit,
    onClose: () -> Unit,
    sidebarFocusRequesters: Map<String, FocusRequester>,
    activeContentFocusRequester: FocusRequester,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = LocalPureGVisualScheme.current
    val navDebouncer = rememberFocusSelectionDebouncer()
    when (scheme.profile) {
        TvPureGProfile.GLASS -> GlassCompanionShell(
            state = state,
            activeTabKey = activeTabKey,
            onSelectTabKey = onSelectTabKey,
            onClose = onClose,
            sidebarFocusRequesters = sidebarFocusRequesters,
            activeContentFocusRequester = activeContentFocusRequester,
            navDebouncer = navDebouncer,
            content = content,
        )
        TvPureGProfile.NOTHING -> NothingCompanionShell(
            state = state,
            activeTabKey = activeTabKey,
            onSelectTabKey = onSelectTabKey,
            onClose = onClose,
            sidebarFocusRequesters = sidebarFocusRequesters,
            activeContentFocusRequester = activeContentFocusRequester,
            navDebouncer = navDebouncer,
            content = content,
        )
        TvPureGProfile.MATERIAL -> MaterialCompanionShell(
            state = state,
            activeTabKey = activeTabKey,
            onSelectTabKey = onSelectTabKey,
            onClose = onClose,
            sidebarFocusRequesters = sidebarFocusRequesters,
            activeContentFocusRequester = activeContentFocusRequester,
            navDebouncer = navDebouncer,
            content = content,
        )
    }
}

@Composable
private fun MaterialCompanionShell(
    state: CleanYourTvUiState,
    activeTabKey: String,
    onSelectTabKey: (String) -> Unit,
    onClose: () -> Unit,
    sidebarFocusRequesters: Map<String, FocusRequester>,
    activeContentFocusRequester: FocusRequester,
    navDebouncer: FocusSelectionDebouncer,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = LocalPureGVisualScheme.current
    val panelShape = RoundedCornerShape(scheme.cardRadius)
    val activeItem = CompanionNavItems.firstOrNull { it.key == activeTabKey } ?: CompanionNavItems.first()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(scheme.surface)
            .padding(
                horizontal = CompanionShellMetrics.OUTER_PADDING_HORIZONTAL,
                vertical = CompanionShellMetrics.OUTER_PADDING_VERTICAL,
            ),
    ) {
        val isCompactWidth = maxWidth < CompanionShellMetrics.COMPACT_WIDTH_BREAKPOINT
        val isCompactHeight = maxHeight < CompanionShellMetrics.COMPACT_HEIGHT_BREAKPOINT
        val railWidth = if (isCompactWidth) {
            CompanionShellMetrics.MATERIAL_RAIL_WIDTH_COMPACT
        } else {
            CompanionShellMetrics.MATERIAL_RAIL_WIDTH
        }
        val paneGap = if (isCompactWidth) {
            CompanionShellMetrics.MATERIAL_PANE_GAP_COMPACT
        } else {
            CompanionShellMetrics.MATERIAL_PANE_GAP
        }

        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(paneGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Barra lateral fixa à esquerda (padrão MaterialSettingsSplitView: sem bordas inativas)
            Column(
                modifier = Modifier
                    .width(railWidth)
                    .fillMaxHeight()
                    .clip(panelShape)
                    .background(scheme.sheetSurface, panelShape)
                    .padding(horizontal = 10.dp, vertical = if (isCompactHeight) 10.dp else 14.dp),
                verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 4.dp else 6.dp),
            ) {
                SidebarBrandHeader(modifier = Modifier.padding(horizontal = 6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .height(1.dp)
                        .background(scheme.dividerSubtle),
                )
                CompanionNavItems.forEach { item ->
                    val selected = item.key == activeTabKey
                    val itemRequester = sidebarFocusRequesters[item.key]
                    MaterialSidebarNavRow(
                        navKey = item.key,
                        label = stringResource(item.labelRes),
                        iconRes = item.iconRes,
                        iconVector = item.iconVector,
                        selected = selected,
                        navDebouncer = navDebouncer,
                        onSelect = { onSelectTabKey(item.key) },
                        activeContentFocusRequester = if (selected) activeContentFocusRequester else null,
                        modifier = if (itemRequester != null) {
                            Modifier.focusRequester(itemRequester)
                        } else {
                            Modifier
                        },
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                SidebarStatusFooter(
                    state = state,
                    isNothing = false,
                    isGlass = false,
                    navDebouncer = navDebouncer,
                    onClose = onClose,
                )
            }

            // Painel tonal direito com cabeçalho + divisor 1.dp + área de conteúdo
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(panelShape)
                    .background(scheme.sheetSurface, panelShape),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = if (isCompactWidth) 16.dp else 24.dp,
                            vertical = if (isCompactHeight) 10.dp else 18.dp,
                        ),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(activeItem.labelRes),
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = scheme.headlineFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = if (isCompactHeight) 20.sp else 24.sp,
                        ),
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(scheme.dividerSubtle),
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(
                            horizontal = if (isCompactWidth) 12.dp else 20.dp,
                            vertical = 16.dp,
                        ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    content = content,
                )
            }
        }
    }
}

@Composable
private fun GlassCompanionShell(
    state: CleanYourTvUiState,
    activeTabKey: String,
    onSelectTabKey: (String) -> Unit,
    onClose: () -> Unit,
    sidebarFocusRequesters: Map<String, FocusRequester>,
    activeContentFocusRequester: FocusRequester,
    navDebouncer: FocusSelectionDebouncer,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = LocalPureGVisualScheme.current
    val ultraLight = LocalUltraLightMode.current
    val panelRadius = CompanionShellMetrics.GLASS_PANEL_RADIUS
    val activeItem = CompanionNavItems.firstOrNull { it.key == activeTabKey } ?: CompanionNavItems.first()

    val backdropBrush = if (scheme.isDay) {
        Brush.linearGradient(
            listOf(Color(0xFFEEF1F5), Color(0xFFF6F8FB), Color(0xFFE9EDF3)),
        )
    } else {
        Brush.linearGradient(
            listOf(Color(0xFF0A0D12), Color(0xFF11151E), Color(0xFF0C0F16)),
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(backdropBrush)
            .padding(
                horizontal = CompanionShellMetrics.OUTER_PADDING_HORIZONTAL,
                vertical = CompanionShellMetrics.OUTER_PADDING_VERTICAL,
            ),
    ) {
        val isCompactWidth = maxWidth < CompanionShellMetrics.COMPACT_WIDTH_BREAKPOINT
        val isCompactHeight = maxHeight < CompanionShellMetrics.COMPACT_HEIGHT_BREAKPOINT
        val railWidth = if (isCompactWidth) {
            CompanionShellMetrics.GLASS_RAIL_WIDTH_COMPACT
        } else {
            CompanionShellMetrics.GLASS_RAIL_WIDTH
        }
        val paneGap = if (isCompactWidth) {
            CompanionShellMetrics.GLASS_PANE_GAP_COMPACT
        } else {
            CompanionShellMetrics.GLASS_PANE_GAP
        }

        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(paneGap),
            verticalAlignment = Alignment.Top,
        ) {
            // Rail lateral flutuante em vidro cristalino (padrão GlassSettingsScreen: pílulas 999.dp)
            Column(
                modifier = Modifier
                    .width(railWidth)
                    .fillMaxHeight()
                    .tvGlassSurface(
                        baseColor = scheme.sheetSurface,
                        specularColor = scheme.glassTopSpecular,
                        borderColor = scheme.sheetBorder,
                        cornerRadius = panelRadius,
                        ultraLight = ultraLight,
                    )
                    .padding(horizontal = 10.dp, vertical = if (isCompactHeight) 10.dp else 14.dp),
                verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 4.dp else 6.dp),
            ) {
                SidebarBrandHeader(modifier = Modifier.padding(horizontal = 4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .height(1.dp)
                        .background(scheme.dividerSubtle),
                )
                CompanionNavItems.forEach { item ->
                    val selected = item.key == activeTabKey
                    val itemRequester = sidebarFocusRequesters[item.key]
                    GlassSidebarNavPill(
                        navKey = item.key,
                        label = stringResource(item.labelRes),
                        iconRes = item.iconRes,
                        iconVector = item.iconVector,
                        selected = selected,
                        navDebouncer = navDebouncer,
                        onSelect = { onSelectTabKey(item.key) },
                        activeContentFocusRequester = if (selected) activeContentFocusRequester else null,
                        modifier = if (itemRequester != null) {
                            Modifier.focusRequester(itemRequester)
                        } else {
                            Modifier
                        },
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                SidebarStatusFooter(
                    state = state,
                    isNothing = false,
                    isGlass = true,
                    navDebouncer = navDebouncer,
                    onClose = onClose,
                )
            }

            // Painel direito em vidro cristalino (padrão GlassSettingsScreen)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .tvGlassSurface(
                        baseColor = scheme.sheetSurface,
                        specularColor = scheme.glassTopSpecular,
                        borderColor = scheme.sheetBorder,
                        cornerRadius = panelRadius,
                        ultraLight = ultraLight,
                    )
                    .padding(vertical = if (isCompactHeight) 10.dp else 16.dp),
                verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 8.dp else 12.dp),
            ) {
                Text(
                    text = stringResource(activeItem.labelRes),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = scheme.headlineFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = if (isCompactHeight) 20.sp else 24.sp,
                    ),
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(
                        horizontal = if (isCompactWidth) 16.dp else 24.dp,
                    ),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (isCompactWidth) 16.dp else 24.dp)
                        .height(1.dp)
                        .background(scheme.dividerSubtle),
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(
                            horizontal = if (isCompactWidth) 12.dp else 20.dp,
                            vertical = 4.dp,
                        ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    content = content,
                )
            }
        }
    }
}

@Composable
private fun NothingCompanionShell(
    state: CleanYourTvUiState,
    activeTabKey: String,
    onSelectTabKey: (String) -> Unit,
    onClose: () -> Unit,
    sidebarFocusRequesters: Map<String, FocusRequester>,
    activeContentFocusRequester: FocusRequester,
    navDebouncer: FocusSelectionDebouncer,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = LocalPureGVisualScheme.current
    val ultraLight = LocalUltraLightMode.current
    val panelShape = RoundedCornerShape(CompanionShellMetrics.NOTHING_PANEL_RADIUS)
    val nothingRed = Color(0xFFD71921)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(scheme.surface)
            .padding(
                horizontal = CompanionShellMetrics.OUTER_PADDING_HORIZONTAL,
                vertical = CompanionShellMetrics.OUTER_PADDING_VERTICAL,
            ),
    ) {
        val isCompactWidth = maxWidth < CompanionShellMetrics.COMPACT_WIDTH_BREAKPOINT
        val isCompactHeight = maxHeight < CompanionShellMetrics.COMPACT_HEIGHT_BREAKPOINT
        val railWidth = if (isCompactWidth) {
            CompanionShellMetrics.NOTHING_RAIL_WIDTH_COMPACT
        } else {
            CompanionShellMetrics.NOTHING_RAIL_WIDTH
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(panelShape)
                .background(scheme.sheetSurface, panelShape)
                .border(BorderStroke(1.dp, scheme.sheetBorder), panelShape)
                .then(
                    if (!ultraLight) {
                        Modifier.nothingDotMatrixBackground(
                            enabled = true,
                            dotColor = scheme.onSurface.copy(alpha = 0.06f),
                        )
                    } else {
                        Modifier
                    },
                )
                .padding(
                    horizontal = if (isCompactWidth) 12.dp else 16.dp,
                    vertical = if (isCompactHeight) 10.dp else 14.dp,
                ),
        ) {
            // Cabeçalho técnico Nothing OS (espelho de NothingSectionHeader)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(nothingRed, CircleShape),
                    )
                    Text(
                        text = "PUREG CLEAN DEBLOAT // v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = scheme.headlineFont,
                            fontSize = 18.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.0.sp,
                        ),
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = stringResource(CompanionNothingChrome.modeLabelRes(scheme.isDay)),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = scheme.labelFont,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.6.sp,
                        fontFeatureSettings = "tnum",
                    ),
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
                    .height(1.dp)
                    .background(scheme.dividerSubtle),
            )

            // Corpo modular 2 colunas (rail técnico 01-04 + divisor 1.dp + painel de detalhe)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (isCompactWidth) 8.dp else 12.dp),
            ) {
                Column(
                    modifier = Modifier
                        .width(railWidth)
                        .fillMaxHeight()
                        .padding(horizontal = 8.dp, vertical = if (isCompactHeight) 6.dp else 10.dp),
                    verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 4.dp else 5.dp),
                ) {
                    CompanionNavItems.forEach { item ->
                        val selected = item.key == activeTabKey
                        val itemRequester = sidebarFocusRequesters[item.key]
                        NothingNavRow(
                            navKey = item.key,
                            indexLabel = item.indexLabel,
                            label = stringResource(item.labelRes).uppercase(),
                            selected = selected,
                            accentRed = nothingRed,
                            navDebouncer = navDebouncer,
                            onSelect = { onSelectTabKey(item.key) },
                            activeContentFocusRequester = if (selected) activeContentFocusRequester else null,
                            modifier = if (itemRequester != null) {
                                Modifier.focusRequester(itemRequester)
                            } else {
                                Modifier
                            },
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    SidebarStatusFooter(
                        state = state,
                        isNothing = true,
                        isGlass = false,
                        navDebouncer = navDebouncer,
                        onClose = onClose,
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(1.dp)
                        .background(scheme.dividerSubtle),
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(horizontal = 8.dp, vertical = if (isCompactHeight) 6.dp else 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    content = content,
                )
            }

            // Rodapé técnico Nothing OS (espelho de NothingSettingsScreen)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .height(1.dp)
                    .background(scheme.dividerSubtle),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.companion_nothing_footer_nav),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = scheme.labelFont,
                        fontSize = 10.sp,
                        letterSpacing = 0.6.sp,
                    ),
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = stringResource(R.string.companion_nothing_footer_back),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = scheme.labelFont,
                        fontSize = 10.sp,
                        letterSpacing = 0.6.sp,
                    ),
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SidebarBrandHeader(
    modifier: Modifier = Modifier,
) {
    val scheme = LocalPureGVisualScheme.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF3359D4), Color(0xFF4F118C), Color(0xFFF420A6)),
                    ),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_shield_clean),
                contentDescription = stringResource(R.string.app_name),
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = scheme.headlineFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                ),
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "v${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = scheme.labelFont,
                    fontFeatureSettings = "tnum",
                ),
                color = scheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun MaterialSidebarNavRow(
    navKey: String,
    label: String,
    @DrawableRes iconRes: Int?,
    iconVector: ImageVector?,
    selected: Boolean,
    navDebouncer: FocusSelectionDebouncer,
    onSelect: () -> Unit,
    activeContentFocusRequester: FocusRequester?,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalPureGVisualScheme.current
    val ultraLight = LocalUltraLightMode.current
    val rowShape = RoundedCornerShape(scheme.cardRadius)
    var isFocused by remember { mutableStateOf(false) }

    val iconTint = when {
        isFocused -> scheme.itemFocusedText
        selected -> scheme.primary
        else -> scheme.onSurfaceVariant
    }
    val textColor = when {
        isFocused -> scheme.itemFocusedText
        selected -> scheme.onSurface
        else -> scheme.onSurfaceVariant
    }

    Surface(
        selected = selected,
        onClick = { navDebouncer.confirmNow(onSelect) },
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = CompanionShellMetrics.MATERIAL_NAV_MIN_HEIGHT)
            .autoSelectOnFocus(
                debouncer = navDebouncer,
                key = navKey,
                isSelected = selected,
                onFocusStateChange = { isFocused = it },
                onSelect = onSelect,
            )
            .focusProperties {
                if (activeContentFocusRequester != null) {
                    right = activeContentFocusRequester
                }
            },
        shape = SelectableSurfaceDefaults.shape(shape = rowShape),
        colors = SelectableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = scheme.onSurfaceVariant,
            selectedContainerColor = scheme.surfaceContainer,
            selectedContentColor = scheme.onSurface,
            focusedContainerColor = scheme.itemFocusedBg,
            focusedContentColor = scheme.itemFocusedText,
            focusedSelectedContainerColor = scheme.itemFocusedBg,
            focusedSelectedContentColor = scheme.itemFocusedText,
            pressedContainerColor = scheme.itemFocusedBg,
            pressedContentColor = scheme.itemFocusedText,
            pressedSelectedContainerColor = scheme.itemFocusedBg,
            pressedSelectedContentColor = scheme.itemFocusedText,
        ),
        border = SelectableSurfaceDefaults.border(
            border = Border.None,
            selectedBorder = Border.None,
            focusedBorder = Border(
                BorderStroke(scheme.focusBorderWidth, scheme.itemFocusedBorder),
                shape = rowShape,
            ),
            focusedSelectedBorder = Border(
                BorderStroke(scheme.focusBorderWidth, scheme.itemFocusedBorder),
                shape = rowShape,
            ),
        ),
        scale = SelectableSurfaceDefaults.scale(
            focusedScale = if (ultraLight) 1.0f else scheme.focusScale,
            selectedScale = 1.0f,
            focusedSelectedScale = if (ultraLight) 1.0f else scheme.focusScale,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when {
                iconVector != null -> Icon(
                    imageVector = iconVector,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp),
                )
                iconRes != null -> Icon(
                    painter = painterResource(id = iconRes),
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = scheme.headlineFont,
                    fontWeight = if (selected || isFocused) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = 16.sp,
                ),
                color = textColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun GlassSidebarNavPill(
    navKey: String,
    label: String,
    @DrawableRes iconRes: Int?,
    iconVector: ImageVector?,
    selected: Boolean,
    navDebouncer: FocusSelectionDebouncer,
    onSelect: () -> Unit,
    activeContentFocusRequester: FocusRequester?,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalPureGVisualScheme.current
    val ultraLight = LocalUltraLightMode.current
    val pillShape = TvFocusDefaults.PureGPillShape
    var isFocused by remember { mutableStateOf(false) }

    val ink = when {
        isFocused -> scheme.itemFocusedText
        selected -> scheme.itemSelectedText
        else -> scheme.onSurface.copy(alpha = 0.88f)
    }

    Surface(
        selected = selected,
        onClick = { navDebouncer.confirmNow(onSelect) },
        modifier = modifier
            .fillMaxWidth()
            .autoSelectOnFocus(
                debouncer = navDebouncer,
                key = navKey,
                isSelected = selected,
                onFocusStateChange = { isFocused = it },
                onSelect = onSelect,
            )
            .focusProperties {
                if (activeContentFocusRequester != null) {
                    right = activeContentFocusRequester
                }
            },
        shape = SelectableSurfaceDefaults.shape(shape = pillShape),
        colors = SelectableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = scheme.onSurface.copy(alpha = 0.88f),
            selectedContainerColor = scheme.itemSelectedBg,
            selectedContentColor = scheme.itemSelectedText,
            focusedContainerColor = scheme.itemFocusedBg,
            focusedContentColor = scheme.itemFocusedText,
            focusedSelectedContainerColor = scheme.itemFocusedBg,
            focusedSelectedContentColor = scheme.itemFocusedText,
            pressedContainerColor = scheme.itemFocusedBg,
            pressedContentColor = scheme.itemFocusedText,
            pressedSelectedContainerColor = scheme.itemFocusedBg,
            pressedSelectedContentColor = scheme.itemFocusedText,
        ),
        border = SelectableSurfaceDefaults.border(
            border = Border.None,
            selectedBorder = Border(
                BorderStroke(1.dp, scheme.focusRingColor.copy(alpha = 0.45f)),
                shape = pillShape,
            ),
            focusedBorder = Border(
                BorderStroke(scheme.focusBorderWidth, scheme.focusRingColor),
                shape = pillShape,
            ),
            focusedSelectedBorder = Border(
                BorderStroke(scheme.focusBorderWidth, scheme.focusRingColor),
                shape = pillShape,
            ),
        ),
        scale = SelectableSurfaceDefaults.scale(
            focusedScale = if (ultraLight) 1.0f else scheme.focusScaleLine,
            selectedScale = 1.0f,
            focusedSelectedScale = if (ultraLight) 1.0f else scheme.focusScaleLine,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when {
                iconVector != null -> Icon(
                    imageVector = iconVector,
                    contentDescription = null,
                    tint = ink,
                    modifier = Modifier.size(18.dp),
                )
                iconRes != null -> Icon(
                    painter = painterResource(id = iconRes),
                    contentDescription = null,
                    tint = ink,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = scheme.headlineFont,
                    fontWeight = if (selected || isFocused) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = 14.sp,
                ),
                color = ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun NothingNavRow(
    navKey: String,
    indexLabel: String,
    label: String,
    selected: Boolean,
    accentRed: Color,
    navDebouncer: FocusSelectionDebouncer,
    onSelect: () -> Unit,
    activeContentFocusRequester: FocusRequester?,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalPureGVisualScheme.current
    val ultraLight = LocalUltraLightMode.current
    val itemShape = RoundedCornerShape(CompanionShellMetrics.NOTHING_CHIP_RADIUS)
    var isFocused by remember { mutableStateOf(false) }

    Surface(
        selected = selected,
        onClick = { navDebouncer.confirmNow(onSelect) },
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = CompanionShellMetrics.NOTHING_NAV_MIN_HEIGHT)
            .autoSelectOnFocus(
                debouncer = navDebouncer,
                key = navKey,
                isSelected = selected,
                onFocusStateChange = { isFocused = it },
                onSelect = onSelect,
            )
            .focusProperties {
                if (activeContentFocusRequester != null) {
                    right = activeContentFocusRequester
                }
            },
        shape = SelectableSurfaceDefaults.shape(shape = itemShape),
        colors = SelectableSurfaceDefaults.colors(
            containerColor = scheme.surfaceContainer.copy(alpha = if (scheme.isDay) 1f else 0.55f),
            contentColor = scheme.onSurface,
            selectedContainerColor = scheme.itemSelectedBg,
            selectedContentColor = scheme.itemSelectedText,
            focusedContainerColor = scheme.itemFocusedBg,
            focusedContentColor = scheme.itemFocusedText,
            focusedSelectedContainerColor = scheme.itemFocusedBg,
            focusedSelectedContentColor = scheme.itemFocusedText,
            pressedContainerColor = scheme.itemFocusedBg,
            pressedContentColor = scheme.itemFocusedText,
            pressedSelectedContainerColor = scheme.itemFocusedBg,
            pressedSelectedContentColor = scheme.itemFocusedText,
        ),
        border = SelectableSurfaceDefaults.border(
            border = if (scheme.isDay) {
                Border(BorderStroke(1.dp, scheme.surfaceContainerHigh), shape = itemShape)
            } else {
                Border.None
            },
            selectedBorder = Border(
                border = BorderStroke(1.dp, accentRed),
                shape = itemShape,
            ),
            focusedBorder = Border(
                border = BorderStroke(scheme.focusBorderWidth, scheme.itemFocusedBorder),
                shape = itemShape,
            ),
            focusedSelectedBorder = Border(
                border = BorderStroke(scheme.focusBorderWidth, scheme.itemFocusedBorder),
                shape = itemShape,
            ),
        ),
        scale = SelectableSurfaceDefaults.scale(
            focusedScale = if (ultraLight) 1.0f else scheme.focusScaleLine,
            selectedScale = 1.0f,
            focusedSelectedScale = if (ultraLight) 1.0f else scheme.focusScaleLine,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = indexLabel,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = scheme.displayFont,
                    fontSize = 15.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                ),
                color = when {
                    isFocused -> scheme.itemFocusedText
                    selected -> scheme.itemSelectedText
                    else -> scheme.onSurfaceVariant
                },
            )
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = scheme.headlineFont,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                ),
                color = when {
                    isFocused -> scheme.itemFocusedText
                    selected -> scheme.itemSelectedText
                    else -> scheme.onSurface
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (selected || isFocused) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(accentRed, CircleShape),
                )
            } else {
                Text(
                    text = ">",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = scheme.labelFont,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SidebarStatusFooter(
    state: CleanYourTvUiState,
    isNothing: Boolean,
    isGlass: Boolean,
    navDebouncer: FocusSelectionDebouncer,
    onClose: () -> Unit,
) {
    val scheme = LocalPureGVisualScheme.current
    val ultraLight = LocalUltraLightMode.current
    val adbConnected = state.adbStatus == AdbConnectionStatus.CONNECTED
    val adbLabel = if (adbConnected) {
        stringResource(R.string.companion_adb_short_connected)
    } else {
        stringResource(R.string.companion_adb_short_disconnected)
    }
    val closeShape = when {
        isGlass -> TvFocusDefaults.PureGPillShape
        isNothing -> RoundedCornerShape(CompanionShellMetrics.NOTHING_CHIP_RADIUS)
        else -> RoundedCornerShape(scheme.cardRadius)
    }
    var closeFocused by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(scheme.dividerSubtle),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(if (adbConnected) scheme.success else scheme.warning, CircleShape),
            )
            Text(
                text = adbLabel,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = scheme.labelFont,
                ),
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (state.verifiedLauncherPackage != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(
                            CompanionNothingChrome.resolveLauncherStatusDotColor(scheme),
                            CircleShape,
                        ),
                )
                Text(
                    text = stringResource(R.string.companion_launcher_short_ok),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = scheme.labelFont,
                    ),
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Surface(
            onClick = onClose,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (isNothing) 44.dp else 48.dp)
                .onFocusChanged { focusState ->
                    closeFocused = focusState.isFocused
                    if (focusState.isFocused) {
                        navDebouncer.cancel()
                    }
                },
            shape = ClickableSurfaceDefaults.shape(shape = closeShape),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = if (scheme.profile.isMaterial || isGlass) {
                    Color.Transparent
                } else {
                    scheme.surfaceContainer.copy(alpha = if (scheme.isDay) 1f else 0.55f)
                },
                contentColor = scheme.onSurfaceVariant,
                focusedContainerColor = scheme.itemFocusedBg,
                focusedContentColor = scheme.itemFocusedText,
                pressedContainerColor = scheme.itemFocusedBg,
                pressedContentColor = scheme.itemFocusedText,
            ),
            border = ClickableSurfaceDefaults.border(
                border = if (isNothing && scheme.isDay) {
                    Border(BorderStroke(1.dp, scheme.surfaceContainerHigh), shape = closeShape)
                } else {
                    Border.None
                },
                focusedBorder = Border(
                    BorderStroke(
                        scheme.focusBorderWidth,
                        if (isGlass) scheme.focusRingColor else scheme.itemFocusedBorder,
                    ),
                    shape = closeShape,
                ),
            ),
            scale = ClickableSurfaceDefaults.scale(
                focusedScale = if (ultraLight) 1.0f else scheme.focusScaleLine,
            ),
            glow = if (scheme.profile.isMaterial || isNothing) {
                ClickableSurfaceDefaults.glow(glow = Glow.None, focusedGlow = Glow.None)
            } else {
                TvFocusDefaults.cardGlow()
            },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    tint = if (closeFocused) scheme.itemFocusedText else scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = if (isNothing) {
                        stringResource(R.string.app_menu_close).uppercase()
                    } else {
                        stringResource(R.string.app_menu_close)
                    },
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = scheme.headlineFont,
                        fontWeight = if (closeFocused) FontWeight.SemiBold else FontWeight.Medium,
                        fontSize = if (isGlass || isNothing) 14.sp else 15.sp,
                    ),
                    color = if (closeFocused) scheme.itemFocusedText else scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}
