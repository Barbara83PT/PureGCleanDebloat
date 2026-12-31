package io.pureg.cleanyourtv.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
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

/** Indica se o shell ativo usa tabs horizontais no topo (`Nothing`) em vez de rail esquerda (`Material` e `Glass`). */
internal val LocalCompanionIsTopTabsLayout = staticCompositionLocalOf { false }

/** Indica se o painel inline de Atualizações está aberto (bloqueia escape para rail/tabs nos 3 temas). */
internal val LocalCompanionInlineUpdatesLocked = staticCompositionLocalOf { false }

/**
 * Medidas canónicas do shell alinhadas aos layouts finais validados da **PureG Launcher v1.0.0.46**:
 * - Material (**Ideia 1 · Tonal Fluido**): rail `272.dp` (`24.dp` radius) + gap `20.dp` + painel (`24.dp` radius), linhas `18.dp`;
 * - Glass (**Ideia 2 · 2 Painéis Flutuantes**): rail `244.dp` (`26.dp` radius) + gap `16.dp` + painel (`26.dp` radius), cartões `22.dp`, pílula de foco branca `999.dp`;
 * - Nothing (**Ideia 3 · Sinal Zero + Top Tabs Mate**): tabs horizontais mate `01`–`04` (`border 1.dp`, ponto `#D71921` à esquerda quando ativa) + painel único até `864.dp`, zero dot-matrix.
 */
internal object CompanionShellMetrics {
    val OUTER_PADDING_HORIZONTAL: Dp = 48.dp
    val OUTER_PADDING_VERTICAL: Dp = 27.dp
    val COMPACT_WIDTH_BREAKPOINT: Dp = 760.dp
    val COMPACT_HEIGHT_BREAKPOINT: Dp = 380.dp

    // PureG Material — Ideia 1 · Tonal Fluido
    val MATERIAL_RAIL_WIDTH: Dp = 272.dp
    val MATERIAL_RAIL_WIDTH_COMPACT: Dp = 188.dp
    val MATERIAL_PANE_GAP: Dp = 20.dp
    val MATERIAL_PANE_GAP_COMPACT: Dp = 12.dp
    val MATERIAL_PANEL_RADIUS: Dp = 24.dp
    val MATERIAL_ROW_RADIUS: Dp = 18.dp
    val MATERIAL_ICON_CIRCLE_SIZE: Dp = 40.dp
    val MATERIAL_HEADER_FONT_SIZE_SP: Int = 26
    val MATERIAL_NAV_MIN_HEIGHT: Dp = 52.dp

    // PureG Glass — 2 Painéis Flutuantes (espelho de GlassSettingsScreen final v1.0.0.46)
    val GLASS_RAIL_WIDTH: Dp = 244.dp
    val GLASS_RAIL_WIDTH_COMPACT: Dp = 212.dp
    val GLASS_PANE_GAP: Dp = 16.dp
    val GLASS_PANEL_RADIUS: Dp = 26.dp
    val GLASS_CARD_RADIUS: Dp = 22.dp
    val GLASS_ROW_RADIUS: Dp = 16.dp
    val GLASS_HEADER_FONT_SIZE_SP: Int = 22
    val GLASS_NAV_MIN_HEIGHT: Dp = 46.dp

    // PureG Nothing — Cartões mate 01–04 + Sinal Zero (zero dot-matrix)
    val NOTHING_CONTENT_MAX_WIDTH: Dp = 864.dp
    val NOTHING_TAB_MIN_HEIGHT: Dp = 40.dp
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
    val NOTHING_ACCENT_RED: Color = Color(0xFFD71921)
    const val MODE_NIGHT_PT: String = "MODO NOITE · GRAFITE TÉCNICA"
    const val MODE_DAY_PT: String = "MODO DIA · PAPEL TÉCNICO"
    const val FOOTER_NAV_PT: String = "D-PAD Navegar · OK Selecionar"
    const val FOOTER_BACK_PT: String = "BACK Voltar"

    fun modeLabelRes(isDay: Boolean): Int =
        if (isDay) R.string.companion_nothing_mode_day else R.string.companion_nothing_mode_night

    /** Ponto indicador verde semântico `#22C55E` de `Launcher OK` nos 3 temas (nunca vermelho `#D71921`). */
    fun resolveLauncherStatusDotColor(@Suppress("UNUSED_PARAMETER") scheme: TvPureGVisualScheme): Color =
        Color(0xFF22C55E)

    /** Ponto indicador semântico do estado ADB (verde ligado / âmbar desligado). */
    fun resolveAdbStatusDotColor(scheme: TvPureGVisualScheme, connected: Boolean): Color = when {
        connected -> resolveLauncherStatusDotColor(scheme)
        scheme.isDay -> Color(0xFFC2410C)
        else -> Color(0xFFF59E0B)
    }

    /** Formata estados booleanos como badge tabular `[ON]`/`[OFF]` em `Spline Sans Mono`. */
    fun formatTabularState(enabled: Boolean): String = if (enabled) "[ON]" else "[OFF]"

    /** Formata contadores como badge tabular `[N]` em `Spline Sans Mono`. */
    fun formatTabularCount(count: Int): String = "[$count]"
}

/**
 * Shell principal do **PureG Clean Debloat** alinhado aos 3 layouts finais da **PureG Launcher v1.0.0.46**:
 * - [TvPureGProfile.MATERIAL]: Ideia 1 · Tonal Fluido (2 colunas: rail `272.dp` + gap `20.dp` + painel `24.dp`, sem bordas `1.dp`);
 * - [TvPureGProfile.GLASS]: 2 painéis translúcidos flutuantes (`26.dp` radius, gap `16.dp`, rail `244.dp` + painel largo, White Focus Pill `999.dp`);
 * - [TvPureGProfile.NOTHING]: tabs horizontais mate `01`–`04` (`1.dp` border, ponto `#D71921` à esquerda quando ativa) + painel único até `864.dp`, zero dot-matrix.
 */
@Composable
internal fun CompanionThemedShell(
    state: CleanYourTvUiState,
    activeTabKey: String,
    onSelectTabKey: (String) -> Unit,
    onClose: () -> Unit,
    sidebarFocusRequesters: Map<String, FocusRequester>,
    activeContentFocusRequester: FocusRequester,
    isInlineUpdatesOpen: Boolean = false,
    onContentFocusChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = LocalPureGVisualScheme.current
    val navDebouncer = rememberFocusSelectionDebouncer()
    val isTopTabs = scheme.profile.isNothing

    CompositionLocalProvider(
        LocalCompanionIsTopTabsLayout provides isTopTabs,
        LocalCompanionInlineUpdatesLocked provides isInlineUpdatesOpen,
    ) {
        Box(modifier = modifier.fillMaxSize()) {
            when (scheme.profile) {
                TvPureGProfile.GLASS -> GlassCompanionShell(
                    state = state,
                    activeTabKey = activeTabKey,
                    onSelectTabKey = onSelectTabKey,
                    onClose = onClose,
                    sidebarFocusRequesters = sidebarFocusRequesters,
                    activeContentFocusRequester = activeContentFocusRequester,
                    isInlineUpdatesOpen = isInlineUpdatesOpen,
                    onContentFocusChange = onContentFocusChange,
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
                    isInlineUpdatesOpen = isInlineUpdatesOpen,
                    onContentFocusChange = onContentFocusChange,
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
                    isInlineUpdatesOpen = isInlineUpdatesOpen,
                    onContentFocusChange = onContentFocusChange,
                    navDebouncer = navDebouncer,
                    content = content,
                )
            }
        }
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
    isInlineUpdatesOpen: Boolean,
    onContentFocusChange: (Boolean) -> Unit,
    navDebouncer: FocusSelectionDebouncer,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = LocalPureGVisualScheme.current
    val panelShape = RoundedCornerShape(CompanionShellMetrics.MATERIAL_PANEL_RADIUS)
    val activeItem = CompanionNavItems.firstOrNull { it.key == activeTabKey } ?: CompanionNavItems.first()
    val closeFocusRequester = remember { FocusRequester() }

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
            // Rail esquerda tonal (272.dp, 24.dp radius, sem bordas 1.dp duras)
            Column(
                modifier = Modifier
                    .width(railWidth)
                    .fillMaxHeight()
                    .clip(panelShape)
                    .background(scheme.sheetSurface, panelShape)
                    .padding(horizontal = 10.dp, vertical = if (isCompactHeight) 10.dp else 14.dp)
                    .focusProperties {
                        canFocus = !isInlineUpdatesOpen
                    }
                    .focusGroup(),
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
                CompanionNavItems.forEachIndexed { index, item ->
                    val selected = item.key == activeTabKey
                    val itemRequester = sidebarFocusRequesters[item.key]
                    val prevRequester = CompanionNavItems.getOrNull(index - 1)?.let { sidebarFocusRequesters[it.key] }
                    val nextRequester = CompanionNavItems.getOrNull(index + 1)?.let { sidebarFocusRequesters[it.key] }
                    MaterialSidebarNavRow(
                        navKey = item.key,
                        label = stringResource(item.labelRes),
                        iconRes = item.iconRes,
                        iconVector = item.iconVector,
                        selected = selected,
                        enabled = !isInlineUpdatesOpen,
                        navDebouncer = navDebouncer,
                        onSelect = { if (!isInlineUpdatesOpen) onSelectTabKey(item.key) },
                        onFocused = { onContentFocusChange(false) },
                        prevRequester = prevRequester,
                        nextRequester = nextRequester ?: closeFocusRequester,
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
                    enabled = !isInlineUpdatesOpen,
                    navDebouncer = navDebouncer,
                    closeFocusRequester = closeFocusRequester,
                    upFocusRequester = CompanionNavItems.lastOrNull()?.let { sidebarFocusRequesters[it.key] },
                    onCloseFocused = { onContentFocusChange(false) },
                    onClose = onClose,
                )
            }

            // Painel tonal direito (24.dp radius, cabeçalho 26.sp Bold, sem bordas 1.dp duras)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(panelShape)
                    .background(scheme.sheetSurface, panelShape)
                    .onFocusChanged { onContentFocusChange(it.hasFocus) }
                    .focusGroup(),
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
                            fontWeight = FontWeight.Bold,
                            fontSize = if (isCompactHeight) {
                                20.sp
                            } else {
                                CompanionShellMetrics.MATERIAL_HEADER_FONT_SIZE_SP.sp
                            },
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
    isInlineUpdatesOpen: Boolean,
    onContentFocusChange: (Boolean) -> Unit,
    navDebouncer: FocusSelectionDebouncer,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = LocalPureGVisualScheme.current
    val ultraLight = LocalUltraLightMode.current
    val panelRadius = CompanionShellMetrics.GLASS_PANEL_RADIUS
    val activeItem = CompanionNavItems.firstOrNull { it.key == activeTabKey } ?: CompanionNavItems.first()
    val closeFocusRequester = remember { FocusRequester() }
    val adbConnected = state.adbStatus == AdbConnectionStatus.CONNECTED

    val backdropBrush = if (scheme.isDay) {
        Brush.linearGradient(
            listOf(Color(0xFFDCE6F4), Color(0xFFEEF3FA), Color(0xFFCFE0F2)),
        )
    } else {
        Brush.linearGradient(
            listOf(Color(0xFF070B12), Color(0xFF101829), Color(0xFF0A101B)),
        )
    }
    val glowColor = if (scheme.isDay) Color(0x40FFFFFF) else Color(0x287DD3FC)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(backdropBrush),
        contentAlignment = Alignment.Center,
    ) {
        // Realce atmosférico sutil sob os 2 painéis flutuantes de vidro puro
        if (!ultraLight) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(glowColor, Color.Transparent),
                        ),
                    ),
            )
        }

        val isCompactWidth = maxWidth < CompanionShellMetrics.COMPACT_WIDTH_BREAKPOINT
        val isCompactHeight = maxHeight < CompanionShellMetrics.COMPACT_HEIGHT_BREAKPOINT
        val railWidth = if (isCompactWidth) {
            CompanionShellMetrics.GLASS_RAIL_WIDTH_COMPACT
        } else {
            CompanionShellMetrics.GLASS_RAIL_WIDTH
        }
        val paneGap = CompanionShellMetrics.GLASS_PANE_GAP

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    horizontal = CompanionShellMetrics.OUTER_PADDING_HORIZONTAL,
                    vertical = CompanionShellMetrics.OUTER_PADDING_VERTICAL,
                ),
            horizontalArrangement = Arrangement.spacedBy(paneGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Painel Esquerdo — Rail translúcida de vidro (244.dp, radius 26.dp, aresta especular 1.dp)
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
                    .padding(
                        horizontal = 12.dp,
                        vertical = if (isCompactHeight) 10.dp else 14.dp,
                    )
                    .focusProperties {
                        canFocus = !isInlineUpdatesOpen
                    }
                    .focusGroup(),
                verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 5.dp else 7.dp),
            ) {
                SidebarBrandHeader(modifier = Modifier.padding(horizontal = 4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .height(1.dp)
                        .background(scheme.dividerSubtle),
                )
                CompanionNavItems.forEachIndexed { index, item ->
                    val selected = item.key == activeTabKey
                    val itemRequester = sidebarFocusRequesters[item.key]
                    val prevRequester = CompanionNavItems.getOrNull(index - 1)?.let { sidebarFocusRequesters[it.key] }
                    val nextRequester = CompanionNavItems.getOrNull(index + 1)?.let { sidebarFocusRequesters[it.key] }
                    GlassSidebarNavPill(
                        navKey = item.key,
                        indexLabel = item.indexLabel,
                        label = stringResource(item.labelRes),
                        iconRes = item.iconRes,
                        iconVector = item.iconVector,
                        selected = selected,
                        enabled = !isInlineUpdatesOpen,
                        navDebouncer = navDebouncer,
                        onSelect = { if (!isInlineUpdatesOpen) onSelectTabKey(item.key) },
                        onFocused = { onContentFocusChange(false) },
                        prevRequester = prevRequester,
                        nextRequester = nextRequester ?: closeFocusRequester,
                        rightFocusRequester = if (selected && !isInlineUpdatesOpen) activeContentFocusRequester else null,
                        modifier = if (itemRequester != null) {
                            Modifier.focusRequester(itemRequester)
                        } else {
                            Modifier
                        },
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                // Cápsula discreta de estado (Launcher OK ponto verde #22C55E + ADB)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (scheme.isDay) Color(0x8FFFFFFF) else Color(0x47182030),
                            RoundedCornerShape(16.dp),
                        )
                        .border(1.dp, scheme.sheetBorder, RoundedCornerShape(16.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (state.verifiedLauncherPackage != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .background(
                                        CompanionNothingChrome.resolveLauncherStatusDotColor(scheme),
                                        CircleShape,
                                    ),
                            )
                            Text(
                                text = stringResource(R.string.companion_launcher_short_ok),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = scheme.labelFont,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(
                                    CompanionNothingChrome.resolveAdbStatusDotColor(scheme, adbConnected),
                                    CircleShape,
                                ),
                        )
                        Text(
                            text = if (adbConnected) {
                                stringResource(R.string.companion_adb_short_connected)
                            } else {
                                stringResource(R.string.companion_adb_short_disconnected)
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = scheme.labelFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // Botão compacto fechar em White Focus Pill (999.dp)
                var closeFocused by remember { mutableStateOf(false) }
                Surface(
                    onClick = onClose,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 42.dp)
                        .focusRequester(closeFocusRequester)
                        .onFocusChanged {
                            closeFocused = it.isFocused
                            if (it.isFocused) {
                                navDebouncer.cancel()
                                onContentFocusChange(false)
                            }
                        }
                        .focusProperties {
                            canFocus = !isInlineUpdatesOpen
                            up = if (isInlineUpdatesOpen) {
                                FocusRequester.Cancel
                            } else {
                                CompanionNavItems.lastOrNull()?.let { sidebarFocusRequesters[it.key] }
                                    ?: FocusRequester.Cancel
                            }
                            down = FocusRequester.Cancel
                            left = FocusRequester.Cancel
                            right = FocusRequester.Cancel
                        },
                    shape = ClickableSurfaceDefaults.shape(shape = TvFocusDefaults.PureGPillShape),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = Color.Transparent,
                        contentColor = scheme.onSurfaceVariant,
                        focusedContainerColor = scheme.itemFocusedBg,
                        focusedContentColor = scheme.itemFocusedText,
                        pressedContainerColor = scheme.itemFocusedBg,
                        pressedContentColor = scheme.itemFocusedText,
                    ),
                    border = ClickableSurfaceDefaults.border(
                        border = Border(BorderStroke(1.dp, scheme.sheetBorder), shape = TvFocusDefaults.PureGPillShape),
                        focusedBorder = Border(
                            BorderStroke(scheme.focusBorderWidth, scheme.focusRingColor),
                            shape = TvFocusDefaults.PureGPillShape,
                        ),
                    ),
                    scale = ClickableSurfaceDefaults.scale(
                        focusedScale = if (ultraLight) 1.0f else scheme.focusScaleLine,
                    ),
                    glow = ClickableSurfaceDefaults.glow(glow = Glow.None, focusedGlow = Glow.None),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.app_menu_close),
                            tint = if (closeFocused) scheme.itemFocusedText else scheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.app_menu_close),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = scheme.headlineFont,
                                fontWeight = if (closeFocused) FontWeight.SemiBold else FontWeight.Medium,
                                fontSize = 13.sp,
                            ),
                            color = if (closeFocused) scheme.itemFocusedText else scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }

            // Painel Direito — Opções (Modifier.weight(1f), radius 26.dp, aresta especular 1.dp)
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
                    .onFocusChanged { onContentFocusChange(it.hasFocus) }
                    .focusGroup(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = if (isCompactWidth) 16.dp else 22.dp,
                            vertical = if (isCompactHeight) 10.dp else 14.dp,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(activeItem.labelRes),
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = scheme.displayFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (isCompactHeight) {
                                19.sp
                            } else {
                                CompanionShellMetrics.GLASS_HEADER_FONT_SIZE_SP.sp
                            },
                        ),
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = scheme.labelFont,
                            fontSize = 12.sp,
                            fontFeatureSettings = "tnum",
                        ),
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (isCompactWidth) 16.dp else 22.dp)
                        .height(1.dp)
                        .background(scheme.dividerSubtle),
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(
                            horizontal = if (isCompactWidth) 12.dp else 16.dp,
                            vertical = 12.dp,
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
    isInlineUpdatesOpen: Boolean,
    onContentFocusChange: (Boolean) -> Unit,
    navDebouncer: FocusSelectionDebouncer,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = LocalPureGVisualScheme.current
    val panelShape = RoundedCornerShape(CompanionShellMetrics.NOTHING_PANEL_RADIUS)
    val statusShape = RoundedCornerShape(CompanionShellMetrics.NOTHING_CHIP_RADIUS)
    val nothingRed = CompanionNothingChrome.NOTHING_ACCENT_RED
    val adbConnected = state.adbStatus == AdbConnectionStatus.CONNECTED
    val closeFocusRequester = remember { FocusRequester() }
    val ultraLight = LocalUltraLightMode.current
    val nothingCardBg = if (scheme.isDay) scheme.surfaceContainer else scheme.surfaceContainerLow

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(scheme.surface)
            .padding(
                horizontal = CompanionShellMetrics.OUTER_PADDING_HORIZONTAL,
                vertical = CompanionShellMetrics.OUTER_PADDING_VERTICAL,
            ),
        contentAlignment = Alignment.Center,
    ) {
        val isCompactWidth = maxWidth < CompanionShellMetrics.COMPACT_WIDTH_BREAKPOINT
        val isCompactHeight = maxHeight < CompanionShellMetrics.COMPACT_HEIGHT_BREAKPOINT

        // Sinal Zero: painel único sólido mate até 864.dp, border 1.dp, zero dot-matrix em Dia e Noite.
        Column(
            modifier = Modifier
                .widthIn(max = CompanionShellMetrics.NOTHING_CONTENT_MAX_WIDTH)
                .fillMaxWidth()
                .fillMaxHeight()
                .clip(panelShape)
                .background(scheme.sheetSurface, panelShape)
                .border(BorderStroke(1.dp, scheme.sheetBorder), panelShape)
                .padding(
                    horizontal = if (isCompactWidth) 14.dp else 20.dp,
                    vertical = if (isCompactHeight) 10.dp else 14.dp,
                ),
        ) {
            // Cabeçalho técnico compacto: título limpo + bloco mate 1.dp de estado (Launcher OK & ADB)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "PUREG CLEAN DEBLOAT // v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = scheme.headlineFont,
                        fontSize = if (isCompactWidth) 13.sp else 15.sp,
                        lineHeight = 19.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        fontFeatureSettings = "tnum",
                    ),
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                // Bloco tabular mate 1.dp com ponto verde #22C55E apenas em Launcher OK e ADB
                Row(
                    modifier = Modifier
                        .clip(statusShape)
                        .background(nothingCardBg, statusShape)
                        .border(BorderStroke(1.dp, scheme.outline), statusShape)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (state.verifiedLauncherPackage != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .background(
                                        CompanionNothingChrome.resolveLauncherStatusDotColor(scheme),
                                        CircleShape,
                                    ),
                            )
                            Text(
                                text = stringResource(R.string.companion_launcher_short_ok).uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = scheme.labelFont,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.4.sp,
                                ),
                                color = scheme.onSurface,
                                maxLines = 1,
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(
                                    CompanionNothingChrome.resolveAdbStatusDotColor(scheme, adbConnected),
                                    CircleShape,
                                ),
                        )
                        Text(
                            text = "ADB ${CompanionNothingChrome.formatTabularState(adbConnected)}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = scheme.labelFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                                letterSpacing = 0.4.sp,
                            ),
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(if (isCompactHeight) 6.dp else 10.dp))

            // 4 Tabs superiores 01–04 em cartões mate com borda 1.dp (espelho de TopNavigationBar do Launcher)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .focusProperties {
                        if (isInlineUpdatesOpen) {
                            canFocus = false
                        }
                    }
                    .focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompanionNavItems.forEachIndexed { index, item ->
                    val selected = item.key == activeTabKey
                    val itemRequester = sidebarFocusRequesters[item.key]
                    val prevRequester = CompanionNavItems.getOrNull(index - 1)?.let { sidebarFocusRequesters[it.key] }
                    val nextRequester = CompanionNavItems.getOrNull(index + 1)?.let { sidebarFocusRequesters[it.key] }
                    NothingTopTab(
                        navKey = item.key,
                        indexLabel = item.indexLabel,
                        label = stringResource(item.labelRes).uppercase(),
                        selected = selected,
                        enabled = !isInlineUpdatesOpen,
                        accentRed = nothingRed,
                        navDebouncer = navDebouncer,
                        onSelect = { if (!isInlineUpdatesOpen) onSelectTabKey(item.key) },
                        onFocused = { onContentFocusChange(false) },
                        prevRequester = prevRequester,
                        nextRequester = nextRequester ?: closeFocusRequester,
                        downFocusRequester = if (!isInlineUpdatesOpen) activeContentFocusRequester else FocusRequester.Cancel,
                        modifier = Modifier
                            .weight(1f)
                            .then(
                                if (itemRequester != null) {
                                    Modifier.focusRequester(itemRequester)
                                } else {
                                    Modifier
                                },
                            ),
                    )
                }

                // Botão compacto fechar no extremo direito da barra 01–04
                val closeShape = RoundedCornerShape(CompanionShellMetrics.NOTHING_CHIP_RADIUS)
                var closeFocused by remember { mutableStateOf(false) }
                Surface(
                    onClick = onClose,
                    modifier = Modifier
                        .heightIn(min = CompanionShellMetrics.NOTHING_TAB_MIN_HEIGHT)
                        .focusRequester(closeFocusRequester)
                        .onFocusChanged {
                            closeFocused = it.isFocused
                            if (it.isFocused) {
                                navDebouncer.cancel()
                                onContentFocusChange(false)
                            }
                        }
                        .focusProperties {
                            canFocus = !isInlineUpdatesOpen
                            up = FocusRequester.Cancel
                            down = if (!isInlineUpdatesOpen) activeContentFocusRequester else FocusRequester.Cancel
                            left = CompanionNavItems.lastOrNull()?.let { sidebarFocusRequesters[it.key] }
                                ?: FocusRequester.Cancel
                            right = FocusRequester.Cancel
                        },
                    shape = ClickableSurfaceDefaults.shape(shape = closeShape),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = nothingCardBg,
                        contentColor = scheme.onSurfaceVariant,
                        focusedContainerColor = scheme.itemFocusedBg,
                        focusedContentColor = scheme.itemFocusedText,
                        pressedContainerColor = scheme.itemFocusedBg,
                        pressedContentColor = scheme.itemFocusedText,
                    ),
                    border = ClickableSurfaceDefaults.border(
                        border = Border(BorderStroke(1.dp, scheme.outline), shape = closeShape),
                        focusedBorder = Border(
                            BorderStroke(1.dp, scheme.itemFocusedBorder),
                            shape = closeShape,
                        ),
                    ),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
                    glow = ClickableSurfaceDefaults.glow(glow = Glow.None, focusedGlow = Glow.None),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.app_menu_close),
                            tint = if (closeFocused) scheme.itemFocusedText else scheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp)
                    .height(1.dp)
                    .background(scheme.dividerSubtle),
            )

            // Painel único de conteúdo abaixo a largura total (até 864.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .onFocusChanged { onContentFocusChange(it.hasFocus) }
                    .focusGroup(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content,
            )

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
                        fontSize = 11.sp,
                        letterSpacing = 0.5.sp,
                        fontFeatureSettings = "tnum",
                    ),
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = stringResource(CompanionNothingChrome.modeLabelRes(scheme.isDay)),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = scheme.labelFont,
                        fontSize = 11.sp,
                        letterSpacing = 0.5.sp,
                        fontFeatureSettings = "tnum",
                    ),
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = stringResource(R.string.companion_nothing_footer_back),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = scheme.labelFont,
                        fontSize = 11.sp,
                        letterSpacing = 0.5.sp,
                        fontFeatureSettings = "tnum",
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
    val badgeShape = if (scheme.profile.isMaterial) CircleShape else RoundedCornerShape(10.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(CompanionShellMetrics.MATERIAL_ICON_CIRCLE_SIZE)
                .clip(badgeShape)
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
    enabled: Boolean,
    navDebouncer: FocusSelectionDebouncer,
    onSelect: () -> Unit,
    onFocused: () -> Unit,
    prevRequester: FocusRequester?,
    nextRequester: FocusRequester?,
    activeContentFocusRequester: FocusRequester?,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalPureGVisualScheme.current
    val ultraLight = LocalUltraLightMode.current
    val rowShape = RoundedCornerShape(CompanionShellMetrics.MATERIAL_ROW_RADIUS)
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
        onClick = { if (enabled) navDebouncer.confirmNow(onSelect) },
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = CompanionShellMetrics.MATERIAL_NAV_MIN_HEIGHT)
            .autoSelectOnFocus(
                debouncer = navDebouncer,
                key = navKey,
                isSelected = selected,
                onFocusStateChange = {
                    isFocused = it
                    if (it) onFocused()
                },
                onSelect = { if (enabled) onSelect() },
            )
            .focusProperties {
                canFocus = enabled
                up = if (enabled) prevRequester ?: FocusRequester.Cancel else FocusRequester.Cancel
                down = if (enabled) nextRequester ?: FocusRequester.Cancel else FocusRequester.Cancel
                left = FocusRequester.Cancel
                right = if (enabled) activeContentFocusRequester ?: FocusRequester.Cancel else FocusRequester.Cancel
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
    indexLabel: String,
    label: String,
    @DrawableRes iconRes: Int?,
    iconVector: ImageVector?,
    selected: Boolean,
    enabled: Boolean,
    navDebouncer: FocusSelectionDebouncer,
    onSelect: () -> Unit,
    onFocused: () -> Unit,
    prevRequester: FocusRequester?,
    nextRequester: FocusRequester?,
    rightFocusRequester: FocusRequester?,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalPureGVisualScheme.current
    val ultraLight = LocalUltraLightMode.current
    val pillShape = TvFocusDefaults.PureGPillShape
    var isFocused by remember { mutableStateOf(false) }

    val ink = when {
        isFocused -> scheme.itemFocusedText
        selected -> scheme.itemSelectedText
        else -> scheme.onSurfaceVariant
    }

    Surface(
        selected = selected,
        onClick = { if (enabled) navDebouncer.confirmNow(onSelect) },
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = CompanionShellMetrics.GLASS_NAV_MIN_HEIGHT)
            .autoSelectOnFocus(
                debouncer = navDebouncer,
                key = navKey,
                isSelected = selected,
                onFocusStateChange = {
                    isFocused = it
                    if (it) onFocused()
                },
                onSelect = { if (enabled) onSelect() },
            )
            .focusProperties {
                canFocus = enabled
                up = if (enabled) prevRequester ?: FocusRequester.Cancel else FocusRequester.Cancel
                down = if (enabled) nextRequester ?: FocusRequester.Cancel else FocusRequester.Cancel
                left = FocusRequester.Cancel
                right = if (enabled) rightFocusRequester ?: FocusRequester.Cancel else FocusRequester.Cancel
            },
        shape = SelectableSurfaceDefaults.shape(shape = pillShape),
        colors = SelectableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = scheme.onSurfaceVariant,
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
                BorderStroke(1.dp, scheme.focusRingColor.copy(alpha = 0.72f)),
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
        glow = SelectableSurfaceDefaults.glow(
            glow = Glow.None,
            focusedGlow = Glow.None,
            selectedGlow = Glow.None,
            focusedSelectedGlow = Glow.None,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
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
                text = "$indexLabel $label",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = scheme.displayFont,
                    fontWeight = if (selected || isFocused) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = 14.sp,
                    fontFeatureSettings = "tnum",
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
private fun NothingTopTab(
    navKey: String,
    indexLabel: String,
    label: String,
    selected: Boolean,
    enabled: Boolean,
    accentRed: Color,
    navDebouncer: FocusSelectionDebouncer,
    onSelect: () -> Unit,
    onFocused: () -> Unit,
    prevRequester: FocusRequester?,
    nextRequester: FocusRequester?,
    downFocusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalPureGVisualScheme.current
    val itemShape = RoundedCornerShape(CompanionShellMetrics.NOTHING_CHIP_RADIUS)
    var isFocused by remember { mutableStateOf(false) }

    // Cartões mate iguais aos separadores da Barra Superior do PureG Launcher v1.0.0.46:
    // - Inativa: #FFFFFF Dia / #121215 Noite, borda 1.dp suave
    // - Ativa (sem foco): mesmo fundo mate, ponto #D71921 à esquerda, texto Bold, borda 1.dp forte (onSurface)
    // - Focada (D-Pad): inversão monocromática (#111114/#F2F2F4 Dia · #F4F4F6/#0B0B0D Noite), mantendo ponto #D71921 se ativa
    val matteCardBg = if (scheme.isDay) scheme.surfaceContainer else scheme.surfaceContainerLow

    Surface(
        selected = selected,
        onClick = { if (enabled) navDebouncer.confirmNow(onSelect) },
        modifier = modifier
            .heightIn(min = CompanionShellMetrics.NOTHING_TAB_MIN_HEIGHT)
            .autoSelectOnFocus(
                debouncer = navDebouncer,
                key = navKey,
                isSelected = selected,
                onFocusStateChange = {
                    isFocused = it
                    if (it) onFocused()
                },
                onSelect = { if (enabled) onSelect() },
            )
            .focusProperties {
                canFocus = enabled
                up = FocusRequester.Cancel
                down = if (enabled) downFocusRequester else FocusRequester.Cancel
                left = if (enabled) prevRequester ?: FocusRequester.Cancel else FocusRequester.Cancel
                right = if (enabled) nextRequester ?: FocusRequester.Cancel else FocusRequester.Cancel
            },
        shape = SelectableSurfaceDefaults.shape(shape = itemShape),
        colors = SelectableSurfaceDefaults.colors(
            containerColor = matteCardBg,
            contentColor = scheme.onSurfaceVariant,
            selectedContainerColor = matteCardBg,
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
            border = Border(BorderStroke(1.dp, scheme.outline), shape = itemShape),
            selectedBorder = Border(BorderStroke(1.dp, scheme.onSurface), shape = itemShape),
            focusedBorder = Border(BorderStroke(1.dp, scheme.itemFocusedBorder), shape = itemShape),
            focusedSelectedBorder = Border(BorderStroke(1.dp, scheme.itemFocusedBorder), shape = itemShape),
        ),
        scale = SelectableSurfaceDefaults.scale(
            focusedScale = 1.0f,
            selectedScale = 1.0f,
            focusedSelectedScale = 1.0f,
        ),
        glow = SelectableSurfaceDefaults.glow(
            glow = Glow.None,
            focusedGlow = Glow.None,
            selectedGlow = Glow.None,
            focusedSelectedGlow = Glow.None,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        ) {
            if (selected) {
                // Ponto funcional #D71921 à esquerda quando ativa (mantido mesmo em foco monocromático)
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(accentRed, CircleShape),
                )
            }
            Text(
                text = indexLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = scheme.labelFont,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = when {
                    isFocused -> scheme.itemFocusedText.copy(alpha = 0.72f)
                    selected -> scheme.onSurfaceVariant
                    else -> scheme.onSurfaceVariant
                },
                maxLines = 1,
                softWrap = false,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = scheme.headlineFont,
                    fontSize = 11.sp,
                    fontWeight = if (selected || isFocused) FontWeight.Bold else FontWeight.SemiBold,
                    letterSpacing = 0.4.sp,
                ),
                color = when {
                    isFocused -> scheme.itemFocusedText
                    selected -> scheme.onSurface
                    else -> scheme.onSurfaceVariant
                },
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SidebarStatusFooter(
    state: CleanYourTvUiState,
    enabled: Boolean,
    navDebouncer: FocusSelectionDebouncer,
    closeFocusRequester: FocusRequester,
    upFocusRequester: FocusRequester?,
    onCloseFocused: () -> Unit,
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
    val closeShape = RoundedCornerShape(CompanionShellMetrics.MATERIAL_ROW_RADIUS)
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
                    .background(
                        CompanionNothingChrome.resolveAdbStatusDotColor(scheme, adbConnected),
                        CircleShape,
                    ),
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
            onClick = { if (enabled) onClose() },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .focusRequester(closeFocusRequester)
                .onFocusChanged { focusState ->
                    closeFocused = focusState.isFocused
                    if (focusState.isFocused) {
                        navDebouncer.cancel()
                        onCloseFocused()
                    }
                }
                .focusProperties {
                    canFocus = enabled
                    up = if (enabled) upFocusRequester ?: FocusRequester.Cancel else FocusRequester.Cancel
                    down = FocusRequester.Cancel
                    left = FocusRequester.Cancel
                    right = FocusRequester.Cancel
                },
            shape = ClickableSurfaceDefaults.shape(shape = closeShape),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = scheme.onSurfaceVariant,
                focusedContainerColor = scheme.itemFocusedBg,
                focusedContentColor = scheme.itemFocusedText,
                pressedContainerColor = scheme.itemFocusedBg,
                pressedContentColor = scheme.itemFocusedText,
            ),
            border = ClickableSurfaceDefaults.border(
                border = Border.None,
                focusedBorder = Border(
                    BorderStroke(scheme.focusBorderWidth, scheme.itemFocusedBorder),
                    shape = closeShape,
                ),
            ),
            scale = ClickableSurfaceDefaults.scale(
                focusedScale = if (ultraLight) 1.0f else scheme.focusScaleLine,
            ),
            glow = ClickableSurfaceDefaults.glow(glow = Glow.None, focusedGlow = Glow.None),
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
                    text = stringResource(R.string.app_menu_close),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = scheme.headlineFont,
                        fontWeight = if (closeFocused) FontWeight.SemiBold else FontWeight.Medium,
                        fontSize = 15.sp,
                    ),
                    color = if (closeFocused) scheme.itemFocusedText else scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}
