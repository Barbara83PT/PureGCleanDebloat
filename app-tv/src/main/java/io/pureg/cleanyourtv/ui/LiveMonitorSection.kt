package io.pureg.cleanyourtv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import io.pureg.cleanyourtv.R
import io.pureg.cleanyourtv.adb.AdbConnectionStatus
import io.pureg.cleanyourtv.cleanyourtv.CleanCategoryCatalog
import io.pureg.cleanyourtv.cleanyourtv.DebloatImpactReport
import io.pureg.cleanyourtv.cleanyourtv.PackageProcessSummary
import io.pureg.cleanyourtv.cleanyourtv.SystemTelemetryParser
import io.pureg.cleanyourtv.ui.components.PureGFilterChip
import io.pureg.cleanyourtv.ui.components.PureGStatusPill
import io.pureg.cleanyourtv.ui.components.verticalFadingEdges
import io.pureg.cleanyourtv.ui.theme.LocalPureGVisualScheme
import io.pureg.cleanyourtv.ui.theme.LocalUltraLightMode
import io.pureg.cleanyourtv.ui.theme.TvFocusDefaults
import io.pureg.cleanyourtv.ui.theme.TvPureGVisualScheme
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/**
 * Resolve a cor de destaque do medidor **Armazenamento** garantindo diferenciação visual
 * face a **CPU** (`scheme.primary`) e **Memória** (`scheme.success`) nos 3 temas (Material, Glass e Nothing).
 */
internal fun resolveMonitorStorageAccentColor(scheme: TvPureGVisualScheme): Color = when {
    scheme.profile.isMaterial -> scheme.tertiary
    scheme.profile.isNothing -> scheme.onSurfaceVariant
    else -> scheme.warning
}

@Composable
internal fun MonitorTabContent(
    state: CleanYourTvUiState,
    monitorState: LiveMonitorUiState,
    onConnectAdb: () -> Unit,
    firstFocusRequester: FocusRequester,
    activeSidebarFocusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalPureGVisualScheme.current
    val ultraLight = LocalUltraLightMode.current
    val isTopTabs = LocalCompanionIsTopTabsLayout.current
    val listState = rememberLazyListState()
    val snapshot = monitorState.latest
    val adbConnected = state.adbStatus == AdbConnectionStatus.CONNECTED && snapshot?.isAdbConnected == true
    val storageAccent = remember(scheme) { resolveMonitorStorageAccentColor(scheme) }
    val focusBorderColor = if (scheme.profile.isGlass) scheme.focusRingColor else scheme.itemFocusedBorder

    val cleanYourTvPackages = remember(state.allPackages) {
        state.allPackages
            .filter { CleanCategoryCatalog.isInCleanYourTvCatalog(it) }
            .mapTo(HashSet()) { it.packageName }
    }
    val packageDisplayNames = remember(state.allPackages) {
        state.allPackages.associate { it.packageName to it.displayName }
    }
    val sortedProcesses = remember(snapshot?.packageSummaries) {
        snapshot?.packageSummaries?.values
            ?.sortedByDescending { it.totalRssKb }
            ?.take(24)
            .orEmpty()
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .verticalFadingEdges(
                topHeight = if (listState.canScrollBackward) 12.dp else 0.dp,
                bottomHeight = if (listState.canScrollForward) 16.dp else 0.dp,
                enabled = !ultraLight,
            ),
        contentPadding = PaddingValues(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!adbConnected) {
            item(key = "monitor_adb_notice") {
                val shape = RoundedCornerShape(scheme.controlRadius)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = shape,
                    colors = SurfaceDefaults.colors(
                        containerColor = scheme.dangerContainer,
                        contentColor = scheme.onDangerContainer,
                    ),
                    border = Border(
                        border = BorderStroke(1.dp, scheme.onDangerContainer.copy(alpha = 0.35f)),
                        shape = shape,
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = scheme.onDangerContainer,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = stringResource(R.string.companion_monitor_adb_required_notice),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onDangerContainer,
                            modifier = Modifier.weight(1f),
                        )
                        PureGFilterChip(
                            label = stringResource(R.string.companion_monitor_connect_adb),
                            selected = false,
                            onClick = onConnectAdb,
                            compact = true,
                            modifier = if (isTopTabs) {
                                Modifier.focusProperties {
                                    up = activeSidebarFocusRequester
                                }
                            } else {
                                Modifier
                            },
                        )
                    }
                }
            }
        }

        // Cartão principal com 3 medidores circulares: CPU, Memória e Armazenamento (focável por D-Pad)
        item(key = "monitor_gauges") {
            val cardShape = RoundedCornerShape(if (scheme.profile.isMaterial) 18.dp else scheme.cardRadius)
            Surface(
                onClick = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(firstFocusRequester)
                    .focusProperties {
                        if (isTopTabs) {
                            up = activeSidebarFocusRequester
                            left = FocusRequester.Cancel
                        } else {
                            left = activeSidebarFocusRequester
                        }
                    },
                shape = ClickableSurfaceDefaults.shape(shape = cardShape),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = scheme.cardSurface,
                    contentColor = scheme.onSurface,
                    focusedContainerColor = scheme.cardSurface,
                    focusedContentColor = scheme.onSurface,
                    pressedContainerColor = scheme.cardSurface,
                    pressedContentColor = scheme.onSurface,
                ),
                border = ClickableSurfaceDefaults.border(
                    border = if (scheme.profile.isMaterial) {
                        Border.None
                    } else {
                        Border(
                            border = BorderStroke(1.dp, scheme.sheetBorder),
                            shape = cardShape,
                        )
                    },
                    focusedBorder = Border(
                        border = BorderStroke(scheme.focusBorderWidth, focusBorderColor),
                        shape = cardShape,
                    ),
                    pressedBorder = Border(
                        border = BorderStroke(scheme.focusBorderWidth, focusBorderColor),
                        shape = cardShape,
                    ),
                ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f, pressedScale = 1.0f),
                glow = ClickableSurfaceDefaults.glow(glow = Glow.None, focusedGlow = Glow.None),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val cpuPct = snapshot?.cpuPercent
                    CircularMetricGauge(
                        title = stringResource(R.string.companion_monitor_cpu_label),
                        percent = cpuPct,
                        centerText = cpuPct?.let { "${it.toInt()}%" } ?: "—",
                        subtitle = if (adbConnected) {
                            stringResource(R.string.companion_monitor_live_kernel)
                        } else {
                            stringResource(R.string.companion_monitor_adb_off_short)
                        },
                        accentColor = scheme.primary,
                        modifier = Modifier.weight(1f),
                    )

                    val mem = snapshot?.memory
                    CircularMetricGauge(
                        title = stringResource(R.string.companion_monitor_ram_label),
                        percent = mem?.usedPercent,
                        centerText = mem?.let { "${it.usedPercent.toInt()}%" } ?: "—",
                        subtitle = mem?.let {
                            stringResource(
                                R.string.companion_monitor_gb_ratio,
                                formatGb(it.usedBytes),
                                formatGb(it.totalBytes),
                            )
                        } ?: "—",
                        accentColor = scheme.success,
                        modifier = Modifier.weight(1f),
                    )

                    val storage = snapshot?.storage
                    CircularMetricGauge(
                        title = stringResource(R.string.companion_monitor_storage_label),
                        percent = storage?.usedPercent,
                        centerText = storage?.let { "${it.usedPercent.toInt()}%" } ?: "—",
                        subtitle = storage?.let {
                            stringResource(
                                R.string.companion_monitor_gb_ratio,
                                formatGb(it.usedBytes),
                                formatGb(it.totalBytes),
                            )
                        } ?: "—",
                        accentColor = storageAccent,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Gráfico linear dos últimos 60 segundos (CPU e RAM em tempo real — focável por D-Pad)
        item(key = "monitor_chart") {
            TelemetryHistoryChartCard(
                history = monitorState.history,
                cpuColor = scheme.primary,
                ramColor = scheme.success,
                activeSidebarFocusRequester = activeSidebarFocusRequester,
            )
        }

        // Cartão compacto com estado da box: Ligada há, Android, Processos ativos (focável por D-Pad)
        item(key = "monitor_box_status") {
            val cardShape = RoundedCornerShape(if (scheme.profile.isMaterial) 18.dp else scheme.controlRadius)
            Surface(
                onClick = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .focusProperties {
                        left = if (isTopTabs) FocusRequester.Cancel else activeSidebarFocusRequester
                    },
                shape = ClickableSurfaceDefaults.shape(shape = cardShape),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = scheme.cardSurface,
                    contentColor = scheme.onSurface,
                    focusedContainerColor = scheme.cardSurface,
                    focusedContentColor = scheme.onSurface,
                    pressedContainerColor = scheme.cardSurface,
                    pressedContentColor = scheme.onSurface,
                ),
                border = ClickableSurfaceDefaults.border(
                    border = if (scheme.profile.isMaterial) {
                        Border.None
                    } else {
                        Border(
                            border = BorderStroke(1.dp, scheme.sheetBorder),
                            shape = cardShape,
                        )
                    },
                    focusedBorder = Border(
                        border = BorderStroke(scheme.focusBorderWidth, focusBorderColor),
                        shape = cardShape,
                    ),
                    pressedBorder = Border(
                        border = BorderStroke(scheme.focusBorderWidth, focusBorderColor),
                        shape = cardShape,
                    ),
                ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f, pressedScale = 1.0f),
                glow = ClickableSurfaceDefaults.glow(glow = Glow.None, focusedGlow = Glow.None),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CompactMetaColumn(
                        label = stringResource(R.string.companion_monitor_uptime_label),
                        value = snapshot?.uptimeSeconds?.let { SystemTelemetryParser.formatUptime(it) } ?: "—",
                        modifier = Modifier.weight(1f),
                    )
                    CompactMetaColumn(
                        label = stringResource(R.string.companion_monitor_android_label),
                        value = "Android ${state.androidVersion} (API ${state.sdkInt})",
                        modifier = Modifier.weight(1f),
                    )
                    CompactMetaColumn(
                        label = stringResource(R.string.companion_monitor_processes_label),
                        value = snapshot?.totalProcessCount?.toString() ?: "—",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Cabeçalho da lista de processos em execução ordenados por RAM
        item(key = "monitor_proc_header") {
            Text(
                text = stringResource(R.string.companion_monitor_top_processes_title).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }

        if (sortedProcesses.isEmpty()) {
            item(key = "monitor_proc_empty") {
                Text(
                    text = if (adbConnected) {
                        stringResource(R.string.companion_monitor_processes_loading)
                    } else {
                        stringResource(R.string.companion_monitor_processes_unavailable)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        } else {
            items(
                items = sortedProcesses,
                key = { "proc_${it.packageName}" },
            ) { summary ->
                ProcessSummaryRow(
                    summary = summary,
                    friendlyName = packageDisplayNames[summary.packageName]
                        ?: CleanCategoryCatalog.resolveFriendlyName(null, summary.packageName),
                    isInCleanYourTv = summary.packageName in cleanYourTvPackages,
                    activeSidebarFocusRequester = activeSidebarFocusRequester,
                )
            }
        }
    }
}

@Composable
private fun CircularMetricGauge(
    title: String,
    percent: Float?,
    centerText: String,
    subtitle: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalPureGVisualScheme.current
    val trackColor = scheme.dividerSubtle

    Column(
        modifier = modifier.padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier.size(72.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeWidth = 7.dp.toPx()
                val inset = strokeWidth / 2f
                val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                val topLeft = Offset(inset, inset)

                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )

                val sweep = ((percent ?: 0f).coerceIn(0f, 100f) / 100f) * 360f
                if (percent != null && sweep > 0f) {
                    drawArc(
                        color = accentColor,
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                    )
                }
            }
            Text(
                text = centerText,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = if (scheme.profile.isNothing) scheme.labelFont else scheme.headlineFont,
                    fontFeatureSettings = "tnum",
                ),
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                maxLines = 1,
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onSurface,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun TelemetryHistoryChartCard(
    history: List<TelemetryHistoryPoint>,
    cpuColor: Color,
    ramColor: Color,
    activeSidebarFocusRequester: FocusRequester,
) {
    val scheme = LocalPureGVisualScheme.current
    val isTopTabs = LocalCompanionIsTopTabsLayout.current
    val cardShape = RoundedCornerShape(if (scheme.profile.isMaterial) 18.dp else scheme.controlRadius)
    val focusBorderColor = if (scheme.profile.isGlass) scheme.focusRingColor else scheme.itemFocusedBorder

    Surface(
        onClick = {},
        modifier = Modifier
            .fillMaxWidth()
            .focusProperties {
                left = if (isTopTabs) FocusRequester.Cancel else activeSidebarFocusRequester
            },
        shape = ClickableSurfaceDefaults.shape(shape = cardShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = scheme.cardSurface,
            contentColor = scheme.onSurface,
            focusedContainerColor = scheme.cardSurface,
            focusedContentColor = scheme.onSurface,
            pressedContainerColor = scheme.cardSurface,
            pressedContentColor = scheme.onSurface,
        ),
        border = ClickableSurfaceDefaults.border(
            border = if (scheme.profile.isMaterial) {
                Border.None
            } else {
                Border(
                    border = BorderStroke(1.dp, scheme.sheetBorder),
                    shape = cardShape,
                )
            },
            focusedBorder = Border(
                border = BorderStroke(scheme.focusBorderWidth, focusBorderColor),
                shape = cardShape,
            ),
            pressedBorder = Border(
                border = BorderStroke(scheme.focusBorderWidth, focusBorderColor),
                shape = cardShape,
            ),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f, pressedScale = 1.0f),
        glow = ClickableSurfaceDefaults.glow(glow = Glow.None, focusedGlow = Glow.None),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.companion_monitor_chart_title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LegendDot(color = cpuColor, label = stringResource(R.string.companion_monitor_cpu_label))
                    LegendDot(color = ramColor, label = stringResource(R.string.companion_monitor_ram_label))
                }
            }

            val gridColor = scheme.dividerSubtle
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp),
            ) {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) return@Canvas

                // Linhas horizontais subtis (0%, 50%, 100%)
                listOf(0f, 0.5f, 1f).forEach { frac ->
                    val y = h * frac
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.dp.toPx(),
                    )
                }

                val maxSlots = LiveSystemMonitorController.MAX_HISTORY_SAMPLES
                val startSlot = (maxSlots - history.size).coerceAtLeast(0)
                val stepX = if (maxSlots > 1) w / (maxSlots - 1).toFloat() else w

                fun drawSeries(color: Color, selector: (TelemetryHistoryPoint) -> Float?) {
                    val path = Path()
                    var started = false
                    history.forEachIndexed { idx, point ->
                        val v = selector(point)
                        if (v == null) {
                            started = false
                            return@forEachIndexed
                        }
                        val x = (startSlot + idx) * stepX
                        val y = h - (v.coerceIn(0f, 100f) / 100f) * h
                        if (!started) {
                            path.moveTo(x, y)
                            started = true
                        } else {
                            path.lineTo(x, y)
                        }
                    }
                    if (started) {
                        drawPath(
                            path = path,
                            color = color,
                            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }
                }

                drawSeries(ramColor) { it.ramPercent }
                drawSeries(cpuColor) { it.cpuPercent }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.companion_monitor_chart_start),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.companion_monitor_chart_now),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    val scheme = LocalPureGVisualScheme.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, CircleShape),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CompactMetaColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalPureGVisualScheme.current
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ProcessSummaryRow(
    summary: PackageProcessSummary,
    friendlyName: String,
    isInCleanYourTv: Boolean,
    activeSidebarFocusRequester: FocusRequester,
) {
    val scheme = LocalPureGVisualScheme.current
    val isTopTabs = LocalCompanionIsTopTabsLayout.current
    val shape = RoundedCornerShape(if (scheme.profile.isMaterial) 18.dp else scheme.controlRadius)
    val focusBorderColor = if (scheme.profile.isGlass) scheme.focusRingColor else scheme.itemFocusedBorder

    // Focável para navegação e scroll por D-Pad na TV, mas com destaque apenas de leitura (anel limpo, sem inversão de botão)
    Surface(
        onClick = {},
        modifier = Modifier
            .fillMaxWidth()
            .focusProperties {
                left = if (isTopTabs) FocusRequester.Cancel else activeSidebarFocusRequester
            },
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = scheme.cardSurface,
            contentColor = scheme.onSurface,
            focusedContainerColor = scheme.cardSurface,
            focusedContentColor = scheme.onSurface,
            pressedContainerColor = scheme.cardSurface,
            pressedContentColor = scheme.onSurface,
        ),
        border = ClickableSurfaceDefaults.border(
            border = if (scheme.profile.isMaterial) {
                Border.None
            } else {
                Border(
                    border = BorderStroke(1.dp, scheme.dividerSubtle),
                    shape = shape,
                )
            },
            focusedBorder = Border(
                border = BorderStroke(scheme.focusBorderWidth, focusBorderColor),
                shape = shape,
            ),
            pressedBorder = Border(
                border = BorderStroke(scheme.focusBorderWidth, focusBorderColor),
                shape = shape,
            ),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f, pressedScale = 1.0f),
        glow = ClickableSurfaceDefaults.glow(glow = Glow.None, focusedGlow = Glow.None),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = friendlyName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isInCleanYourTv) {
                        PureGStatusPill(
                            text = stringResource(R.string.companion_monitor_cleanyourtv_badge),
                            containerColor = scheme.primaryContainer,
                            contentColor = scheme.onPrimaryContainer,
                        )
                    }
                }
                Text(
                    text = summary.packageName,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = formatMb(summary.totalRssMb),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = if (scheme.profile.isNothing) scheme.labelFont else scheme.bodyFont,
                    fontFeatureSettings = "tnum",
                ),
                fontWeight = FontWeight.Bold,
                color = scheme.primary,
                maxLines = 1,
            )
        }
    }
}

/**
 * Cartão compacto «Impacto Real (Antes → Depois)» mostrado no ecrã Limpar após
 * desativar ou restaurar pacotes, com total transparência sobre processos encerrados e RAM.
 */
@Composable
internal fun DebloatImpactReportCard(
    report: DebloatImpactReport,
    onOpenMonitor: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = LocalPureGVisualScheme.current
    val shape = RoundedCornerShape(scheme.controlRadius)
    val timeLabel = remember(report.timestampMillis) {
        DateFormat.getTimeInstance(DateFormat.MEDIUM).format(Date(report.timestampMillis))
    }
    val stoppedItems = remember(report.targetImpacts) {
        report.targetImpacts.filter { it.wasRunningBefore && !it.isRunningAfter }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        colors = SurfaceDefaults.colors(
            containerColor = scheme.surfaceContainerHigh,
            contentColor = scheme.onSurface,
        ),
        border = Border(
            border = BorderStroke(1.dp, scheme.primary.copy(alpha = 0.45f)),
            shape = shape,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.companion_impact_title, timeLabel),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PureGFilterChip(
                        label = stringResource(R.string.companion_impact_open_monitor),
                        selected = true,
                        onClick = onOpenMonitor,
                        compact = true,
                    )
                    PureGFilterChip(
                        label = stringResource(R.string.app_menu_close),
                        selected = false,
                        onClick = onDismiss,
                        compact = true,
                    )
                }
            }

            val summaryLine = when {
                report.isRestoreOperation -> stringResource(
                    R.string.companion_impact_restore_summary,
                    report.targetImpacts.size,
                )
                report.stoppedTargetCount > 0 && report.alreadyInactiveTargetCount > 0 -> stringResource(
                    R.string.companion_impact_mixed_summary,
                    report.stoppedTargetCount,
                    formatMb(report.targetFreedRssMb),
                    report.alreadyInactiveTargetCount,
                )
                report.stoppedTargetCount > 0 -> stringResource(
                    R.string.companion_impact_stopped_summary,
                    report.stoppedTargetCount,
                    formatMb(report.targetFreedRssMb),
                )
                else -> stringResource(
                    R.string.companion_impact_inactive_only_summary,
                    report.alreadyInactiveTargetCount,
                )
            }

            Text(
                text = summaryLine,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            if (stoppedItems.isNotEmpty()) {
                val stoppedListText = stoppedItems.take(4).joinToString(" · ") { impact ->
                    val name = CleanCategoryCatalog.resolveFriendlyName(null, impact.packageName)
                    "$name (${formatMb(impact.freedRssMb)})"
                }
                Text(
                    text = stoppedListText,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            val ramBefore = report.ramAvailableBeforeBytes
            val ramAfter = report.ramAvailableAfterBytes
            val ramDeltaMb = report.ramAvailableDeltaMb
            if (ramBefore != null && ramAfter != null && ramDeltaMb != null) {
                val signedDelta = if (ramDeltaMb >= 0f) {
                    "+${formatMb(ramDeltaMb)}"
                } else {
                    "-${formatMb(-ramDeltaMb)}"
                }
                val procBefore = report.totalProcessesBefore
                val procAfter = report.totalProcessesAfter
                val procSuffix = if (procBefore != null && procAfter != null) {
                    " · ${stringResource(R.string.companion_impact_proc_transition, procBefore, procAfter)}"
                } else {
                    ""
                }
                Text(
                    text = stringResource(
                        R.string.companion_impact_ram_transition,
                        formatGb(ramBefore),
                        formatGb(ramAfter),
                        signedDelta,
                    ) + procSuffix,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (ramDeltaMb >= 0f) scheme.success else scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun formatGb(bytes: Long): String {
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    return String.format(Locale.getDefault(), "%.1f GB", gb)
}

private fun formatMb(mb: Float): String {
    return if (mb >= 10f) {
        String.format(Locale.getDefault(), "%.0f MB", mb)
    } else {
        String.format(Locale.getDefault(), "%.1f MB", mb)
    }
}
