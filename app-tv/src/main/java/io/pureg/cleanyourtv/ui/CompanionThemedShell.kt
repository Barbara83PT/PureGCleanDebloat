package io.pureg.cleanyourtv.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.SelectableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import io.pureg.cleanyourtv.BuildConfig
import io.pureg.cleanyourtv.R
import io.pureg.cleanyourtv.adb.AdbConnectionStatus
import io.pureg.cleanyourtv.ui.theme.LocalPureGVisualScheme
import io.pureg.cleanyourtv.ui.theme.LocalUltraLightMode
import io.pureg.cleanyourtv.ui.theme.TvFocusDefaults
import io.pureg.cleanyourtv.ui.theme.TvPureGProfile
import io.pureg.cleanyourtv.ui.themes.glass.tvGlassSurface
import io.pureg.cleanyourtv.ui.themes.nothing.nothingDotMatrixBackground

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

/**
 * Shell principal do **PureG Clean Debloat** alinhado aos 3 temas oficiais da **PureG Launcher**:
 * - [TvPureGProfile.MATERIAL]: Split-View tonal Android TV clássico;
 * - [TvPureGProfile.GLASS]: Centro de Controlo flutuante em vidro cristalino tvOS;
 * - [TvPureGProfile.NOTHING]: Painel técnico modular Dot-Matrix com numeração `01`–`03` e ponto `#D71921`.
 */
@Composable
internal fun CompanionThemedShell(
    state: CleanYourTvUiState,
    activeTabKey: String,
    onSelectTabKey: (String) -> Unit,
    onClose: () -> Unit,
    firstFocusRequester: FocusRequester,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = LocalPureGVisualScheme.current
    when (scheme.profile) {
        TvPureGProfile.GLASS -> GlassCompanionShell(
            state = state,
            activeTabKey = activeTabKey,
            onSelectTabKey = onSelectTabKey,
            onClose = onClose,
            firstFocusRequester = firstFocusRequester,
            content = content,
        )
        TvPureGProfile.NOTHING -> NothingCompanionShell(
            state = state,
            activeTabKey = activeTabKey,
            onSelectTabKey = onSelectTabKey,
            onClose = onClose,
            firstFocusRequester = firstFocusRequester,
            content = content,
        )
        TvPureGProfile.MATERIAL -> MaterialCompanionShell(
            state = state,
            activeTabKey = activeTabKey,
            onSelectTabKey = onSelectTabKey,
            onClose = onClose,
            firstFocusRequester = firstFocusRequester,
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
    firstFocusRequester: FocusRequester,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = LocalPureGVisualScheme.current
    val panelShape = RoundedCornerShape(scheme.cardRadius)

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(scheme.surface)
            .padding(horizontal = 40.dp, vertical = 26.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // Barra lateral fixa à esquerda (padrão MaterialSettingsSplitView)
        Column(
            modifier = Modifier
                .width(268.dp)
                .fillMaxHeight()
                .clip(panelShape)
                .background(scheme.surfaceContainerLow, panelShape)
                .border(1.dp, scheme.outlineVariant, panelShape)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SidebarBrandHeader()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(scheme.dividerSubtle),
            )
            CompanionNavItems.forEachIndexed { index, item ->
                val selected = item.key == activeTabKey
                SidebarNavPill(
                    label = stringResource(item.labelRes),
                    iconRes = item.iconRes,
                    iconVector = item.iconVector,
                    selected = selected,
                    isGlass = false,
                    onClick = { onSelectTabKey(item.key) },
                    modifier = if (index == 0) {
                        Modifier.focusRequester(firstFocusRequester)
                    } else {
                        Modifier
                    },
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            SidebarStatusFooter(state = state, isNothing = false, onClose = onClose)
        }

        // Painel de conteúdo à direita
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(panelShape)
                .background(scheme.surfaceContainerLow, panelShape)
                .border(1.dp, scheme.outlineVariant, panelShape)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content,
        )
    }
}

@Composable
private fun GlassCompanionShell(
    state: CleanYourTvUiState,
    activeTabKey: String,
    onSelectTabKey: (String) -> Unit,
    onClose: () -> Unit,
    firstFocusRequester: FocusRequester,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = LocalPureGVisualScheme.current
    val ultraLight = LocalUltraLightMode.current
    val panelRadius = 22.dp

    val backdropBrush = if (scheme.isDay) {
        Brush.linearGradient(
            listOf(Color(0xFFEEF1F5), Color(0xFFF6F8FB), Color(0xFFE9EDF3)),
        )
    } else {
        Brush.linearGradient(
            listOf(Color(0xFF0A0D12), Color(0xFF11151E), Color(0xFF0C0F16)),
        )
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(backdropBrush)
            .padding(horizontal = 40.dp, vertical = 26.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // Rail lateral flutuante em vidro cristalino (padrão GlassSettingsScreen)
        Column(
            modifier = Modifier
                .width(272.dp)
                .fillMaxHeight()
                .tvGlassSurface(
                    baseColor = scheme.sheetSurface,
                    specularColor = scheme.glassTopSpecular,
                    borderColor = scheme.sheetBorder,
                    cornerRadius = panelRadius,
                    ultraLight = ultraLight,
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SidebarBrandHeader()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(scheme.dividerSubtle),
            )
            CompanionNavItems.forEachIndexed { index, item ->
                val selected = item.key == activeTabKey
                SidebarNavPill(
                    label = stringResource(item.labelRes),
                    iconRes = item.iconRes,
                    iconVector = item.iconVector,
                    selected = selected,
                    isGlass = true,
                    onClick = { onSelectTabKey(item.key) },
                    modifier = if (index == 0) {
                        Modifier.focusRequester(firstFocusRequester)
                    } else {
                        Modifier
                    },
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            SidebarStatusFooter(state = state, isNothing = false, onClose = onClose)
        }

        // Painel direito em vidro cristalino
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
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content,
        )
    }
}

@Composable
private fun NothingCompanionShell(
    state: CleanYourTvUiState,
    activeTabKey: String,
    onSelectTabKey: (String) -> Unit,
    onClose: () -> Unit,
    firstFocusRequester: FocusRequester,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = LocalPureGVisualScheme.current
    val ultraLight = LocalUltraLightMode.current
    val panelShape = RoundedCornerShape(12.dp)
    val nothingRed = Color(0xFFD71921)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(scheme.surface)
            .padding(horizontal = 40.dp, vertical = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(panelShape)
                .background(scheme.sheetSurface, panelShape)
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
                .border(1.dp, scheme.outline, panelShape),
        ) {
            // Cabeçalho técnico Nothing OS
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .background(nothingRed, CircleShape),
                    )
                    Text(
                        text = "PUREG CLEAN DEBLOAT // v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = scheme.displayFont,
                            letterSpacing = 1.6.sp,
                        ),
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                        maxLines = 1,
                    )
                }
                Text(
                    text = if (scheme.isDay) "DAY // D-PAD ↑↓←→" else "NIGHT // D-PAD ↑↓←→",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = scheme.labelFont,
                        letterSpacing = 1.2.sp,
                    ),
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(scheme.dividerSubtle),
            )

            // Corpo modular 2 colunas (rail 01-04 + painel técnico)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .width(268.dp)
                        .fillMaxHeight()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CompanionNavItems.forEachIndexed { index, item ->
                        val selected = item.key == activeTabKey
                        NothingNavRow(
                            indexLabel = item.indexLabel,
                            label = stringResource(item.labelRes).uppercase(),
                            selected = selected,
                            accentRed = nothingRed,
                            onClick = { onSelectTabKey(item.key) },
                            modifier = if (index == 0) {
                                Modifier.focusRequester(firstFocusRequester)
                            } else {
                                Modifier
                            },
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    SidebarStatusFooter(state = state, isNothing = true, onClose = onClose)
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(scheme.dividerSubtle),
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(horizontal = 24.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content,
                )
            }
        }
    }
}

@Composable
private fun SidebarBrandHeader() {
    val scheme = LocalPureGVisualScheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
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
                modifier = Modifier.size(22.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "v${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SidebarNavPill(
    label: String,
    @DrawableRes iconRes: Int?,
    iconVector: ImageVector?,
    selected: Boolean,
    isGlass: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalPureGVisualScheme.current
    val shape = RoundedCornerShape(if (isGlass) 999.dp else 14.dp)

    Surface(
        selected = selected,
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = SelectableSurfaceDefaults.shape(shape = shape),
        colors = SelectableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = scheme.onSurfaceVariant,
            selectedContainerColor = scheme.itemSelectedBg,
            selectedContentColor = scheme.itemSelectedText,
            focusedContainerColor = scheme.itemFocusedBg,
            focusedContentColor = scheme.itemFocusedText,
            focusedSelectedContainerColor = scheme.itemFocusedBg,
            focusedSelectedContentColor = scheme.itemFocusedText,
        ),
        border = SelectableSurfaceDefaults.border(
            border = Border.None,
            selectedBorder = Border(
                border = BorderStroke(scheme.selectedBorderWidth, scheme.itemSelectedBorder),
                shape = shape,
            ),
            focusedBorder = Border(
                border = BorderStroke(scheme.focusBorderWidth, scheme.itemFocusedBorder),
                shape = shape,
            ),
            focusedSelectedBorder = Border(
                border = BorderStroke(scheme.focusBorderWidth, scheme.itemFocusedBorder),
                shape = shape,
            ),
        ),
        scale = TvFocusDefaults.chipScale(),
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
                    modifier = Modifier.size(20.dp),
                )
                iconRes != null -> Icon(
                    painter = painterResource(id = iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun NothingNavRow(
    indexLabel: String,
    label: String,
    selected: Boolean,
    accentRed: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalPureGVisualScheme.current
    val shape = RoundedCornerShape(8.dp)

    Surface(
        selected = selected,
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = SelectableSurfaceDefaults.shape(shape = shape),
        colors = SelectableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = scheme.onSurfaceVariant,
            selectedContainerColor = scheme.surfaceContainerHigh,
            selectedContentColor = scheme.onSurface,
            focusedContainerColor = scheme.itemFocusedBg,
            focusedContentColor = scheme.itemFocusedText,
            focusedSelectedContainerColor = scheme.itemFocusedBg,
            focusedSelectedContentColor = scheme.itemFocusedText,
        ),
        border = SelectableSurfaceDefaults.border(
            border = Border(
                border = BorderStroke(1.dp, Color.Transparent),
                shape = shape,
            ),
            selectedBorder = Border(
                border = BorderStroke(1.dp, scheme.outline),
                shape = shape,
            ),
            focusedBorder = Border(
                border = BorderStroke(scheme.focusBorderWidth, scheme.itemFocusedBorder),
                shape = shape,
            ),
            focusedSelectedBorder = Border(
                border = BorderStroke(scheme.focusBorderWidth, scheme.itemFocusedBorder),
                shape = shape,
            ),
        ),
        scale = TvFocusDefaults.chipScale(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(if (selected) accentRed else Color.Transparent, CircleShape),
            )
            Text(
                text = indexLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = scheme.labelFont,
                    letterSpacing = 1.sp,
                ),
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = scheme.displayFont,
                    letterSpacing = 1.sp,
                ),
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SidebarStatusFooter(
    state: CleanYourTvUiState,
    isNothing: Boolean,
    onClose: () -> Unit,
) {
    val scheme = LocalPureGVisualScheme.current
    val adbConnected = state.adbStatus == AdbConnectionStatus.CONNECTED
    val adbLabel = if (adbConnected) {
        stringResource(R.string.companion_adb_short_connected)
    } else {
        stringResource(R.string.companion_adb_short_disconnected)
    }
    val closeShape = RoundedCornerShape(if (isNothing) 8.dp else 12.dp)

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
                style = MaterialTheme.typography.labelMedium,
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
                        .background(scheme.primary, CircleShape),
                )
                Text(
                    text = stringResource(R.string.companion_launcher_short_ok),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Surface(
            onClick = onClose,
            modifier = Modifier.fillMaxWidth(),
            shape = ClickableSurfaceDefaults.shape(shape = closeShape),
            colors = TvFocusDefaults.cardColors(
                containerColor = scheme.surfaceContainer,
                contentColor = scheme.onSurfaceVariant,
            ),
            border = TvFocusDefaults.cardBorder(shape = closeShape),
            scale = TvFocusDefaults.cardScale(),
            glow = TvFocusDefaults.cardGlow(),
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
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.app_menu_close),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }
        }
    }
}
