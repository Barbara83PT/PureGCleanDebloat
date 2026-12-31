package io.pureg.cleanyourtv.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.SelectableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import io.pureg.cleanyourtv.ui.theme.LocalPureGVisualScheme
import io.pureg.cleanyourtv.ui.theme.LocalUltraLightMode
import io.pureg.cleanyourtv.ui.theme.TvFocusDefaults
import io.pureg.cleanyourtv.ui.themes.glass.tvGlassSurface

@Composable
fun PureGTvDialog(
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit,
) {
    var consumedBackDown by remember { mutableStateOf(false) }
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .onPreviewKeyEvent { event ->
                    val isBackKey = event.key == Key.Back ||
                        event.key == Key.Escape ||
                        event.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_BACK ||
                        event.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_ESCAPE
                    if (!isBackKey) return@onPreviewKeyEvent false
                    when (event.type) {
                        KeyEventType.KeyDown -> {
                            if (event.nativeKeyEvent.repeatCount == 0) {
                                consumedBackDown = true
                                onDismissRequest()
                            }
                            consumedBackDown
                        }
                        KeyEventType.KeyUp -> {
                            if (consumedBackDown) {
                                consumedBackDown = false
                                true
                            } else {
                                false
                            }
                        }
                        else -> false
                    }
                }
                .padding(horizontal = 48.dp, vertical = 28.dp),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}

/** Shell de painel de diálogo por perfil (Material sheet tonal; Glass vidro + especular; Nothing mate sólido). */
@Composable
fun PureGGlassDialogSurface(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val scheme = LocalPureGVisualScheme.current
    val ultraLight = LocalUltraLightMode.current
    val radius = if (scheme.profile.isGlass) 28.dp else scheme.cardRadius
    val shape = RoundedCornerShape(radius)

    val shellModifier = when {
        scheme.profile.isGlass -> Modifier.tvGlassSurface(
            baseColor = scheme.sheetSurface,
            specularColor = scheme.glassTopSpecular,
            borderColor = scheme.sheetBorder,
            cornerRadius = radius,
            ultraLight = ultraLight,
        )

        scheme.profile.isNothing -> Modifier
            .clip(shape)
            .background(scheme.sheetSurface, shape)

        else -> Modifier.background(scheme.sheetSurface, shape)
    }

    Box(
        modifier = modifier
            .clip(shape)
            .then(shellModifier),
        contentAlignment = Alignment.TopStart,
    ) {
        content()
    }
}

@Composable
fun PureGLinearProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color? = null,
    trackColor: Color? = null,
) {
    val scheme = LocalPureGVisualScheme.current
    val clamped = progress.coerceIn(0f, 1f)
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(shape)
            .background(trackColor ?: scheme.surfaceContainer, shape),
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .fillMaxHeight()
                    .background(color ?: scheme.primary, shape),
            )
        }
    }
}

@Composable
fun PureGStatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
) {
    val scheme = LocalPureGVisualScheme.current
    val shape = if (scheme.profile.isNothing) {
        RoundedCornerShape(scheme.chipRadius)
    } else {
        RoundedCornerShape(999.dp)
    }
    Box(
        modifier = modifier
            .background(containerColor, shape)
            .padding(horizontal = 12.dp, vertical = 5.dp),
    ) {
        Text(
            text = if (scheme.profile.isNothing) text.uppercase() else text,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = if (scheme.profile.isNothing) scheme.labelFont else scheme.bodyFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                fontFeatureSettings = if (scheme.profile.isNothing) "tnum" else null,
            ),
            color = contentColor,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun PureGFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    leadingIconTint: Color? = null,
    compact: Boolean = false,
) {
    val scheme = LocalPureGVisualScheme.current
    val shape = if (scheme.profile.isGlass) {
        TvFocusDefaults.PureGPillShape
    } else {
        RoundedCornerShape(scheme.chipRadius)
    }
    var isFocused by remember { mutableStateOf(false) }

    Surface(
        selected = selected,
        onClick = onClick,
        modifier = modifier.onFocusChanged { isFocused = it.isFocused },
        shape = SelectableSurfaceDefaults.shape(shape = shape),
        colors = TvFocusDefaults.chipColors(),
        border = TvFocusDefaults.chipBorder(shape = shape),
        scale = TvFocusDefaults.chipScale(),
    ) {
        val isCompactNothing = compact && scheme.profile.isNothing
        val isCompactMaterialOrGlass = compact && (scheme.profile.isMaterial || scheme.profile.isGlass)
        val horizontalPadding = when {
            isCompactNothing -> 8.dp
            isCompactMaterialOrGlass -> 10.dp
            compact -> 12.dp
            else -> 16.dp
        }
        val verticalPadding = when {
            isCompactNothing -> 7.dp
            compact -> 8.dp
            else -> 9.dp
        }
        val iconGap = if (isCompactNothing || isCompactMaterialOrGlass) 4.dp else 6.dp
        Row(
            modifier = Modifier.padding(horizontal = horizontalPadding, vertical = verticalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(iconGap),
        ) {
            if (leadingIcon != null) {
                val effectiveTint = when {
                    isFocused -> scheme.itemFocusedText
                    selected && leadingIconTint != null -> scheme.itemSelectedText
                    leadingIconTint != null -> leadingIconTint
                    else -> LocalContentColor.current
                }
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = effectiveTint,
                    modifier = Modifier.size(if (isCompactNothing || isCompactMaterialOrGlass) 14.dp else 15.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = if (isCompactNothing || isCompactMaterialOrGlass) 12.sp else MaterialTheme.typography.labelLarge.fontSize,
                    letterSpacing = if (isCompactNothing || isCompactMaterialOrGlass) 0.sp else MaterialTheme.typography.labelLarge.letterSpacing,
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun PureGSectionCard(
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
    @DrawableRes iconRes: Int? = null,
    iconVector: ImageVector? = null,
    accentColor: Color? = null,
    descriptionMaxLines: Int = 3,
    onClick: (() -> Unit)? = null,
) {
    val scheme = LocalPureGVisualScheme.current
    val accent = accentColor ?: scheme.primary
    val sectionRadius = when {
        scheme.profile.isMaterial -> 18.dp
        scheme.profile.isGlass -> 22.dp
        else -> scheme.cardRadius
    }
    val shape = RoundedCornerShape(sectionRadius)
    val iconShape = if (scheme.profile.isMaterial) CircleShape else RoundedCornerShape(scheme.controlRadius)
    var isFocused by remember { mutableStateOf(false) }

    val content: @Composable () -> Unit = {
        val primaryTextColor = if (onClick != null && isFocused) scheme.itemFocusedText else scheme.onSurface
        val secondaryTextColor = if (onClick != null && isFocused) {
            scheme.focusSubtext
        } else {
            scheme.onSurfaceVariant
        }
        val effectiveIconTint = scheme.iconBadgeIconTint(
            accentColor = accent,
            isFocused = onClick != null && isFocused,
        )
        val effectiveIconBg = if (onClick != null && isFocused) {
            scheme.itemFocusedText.copy(alpha = 0.14f)
        } else {
            scheme.iconBadgeContainer
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (iconRes != null || iconVector != null) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(effectiveIconBg, iconShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (iconRes != null) {
                        Icon(
                            painter = painterResource(id = iconRes),
                            contentDescription = null,
                            tint = effectiveIconTint,
                            modifier = Modifier.size(20.dp),
                        )
                    } else if (iconVector != null) {
                        Icon(
                            imageVector = iconVector,
                            contentDescription = null,
                            tint = effectiveIconTint,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = primaryTextColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (badgeText != null) {
                        val badgeBg = if (onClick != null && isFocused) {
                            scheme.itemFocusedText.copy(alpha = 0.16f)
                        } else if (scheme.profile.isNothing) {
                            scheme.surfaceContainerHigh
                        } else {
                            accent.copy(alpha = 0.18f)
                        }
                        val badgeFg = when {
                            onClick != null && isFocused -> scheme.itemFocusedText
                            scheme.profile.isNothing -> scheme.onSurface
                            scheme.profile.isGlass && scheme.isDay -> scheme.onSurface
                            else -> accent
                        }
                        PureGStatusPill(
                            text = badgeText,
                            containerColor = badgeBg,
                            contentColor = badgeFg,
                            modifier = Modifier.widthIn(max = 160.dp),
                        )
                    }
                }
                if (description.isNotBlank()) {
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = secondaryTextColor,
                        maxLines = descriptionMaxLines,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    if (onClick != null) {
        val focusBorderColor = if (scheme.profile.isGlass) scheme.focusRingColor else scheme.itemFocusedBorder
        Surface(
            onClick = onClick,
            modifier = modifier
                .fillMaxWidth()
                .onFocusChanged { isFocused = it.isFocused },
            shape = ClickableSurfaceDefaults.shape(shape = shape),
            colors = TvFocusDefaults.cardColors(),
            border = ClickableSurfaceDefaults.border(
                border = Border.None,
                focusedBorder = Border(
                    border = BorderStroke(scheme.focusBorderWidth, focusBorderColor),
                    shape = shape,
                ),
                pressedBorder = Border(
                    border = BorderStroke(scheme.focusBorderWidth, focusBorderColor),
                    shape = shape,
                ),
            ),
            scale = TvFocusDefaults.cardScale(isListRow = true),
            glow = if (scheme.profile.isMaterial || scheme.profile.isNothing) {
                ClickableSurfaceDefaults.glow(glow = Glow.None, focusedGlow = Glow.None)
            } else {
                TvFocusDefaults.cardGlow()
            },
        ) {
            content()
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            colors = SurfaceDefaults.colors(
                containerColor = scheme.cardSurface,
                contentColor = scheme.onSurface,
            ),
            border = if (scheme.profile.isMaterial) {
                Border.None
            } else {
                Border(
                    border = BorderStroke(1.dp, scheme.sheetBorder),
                    shape = shape,
                )
            },
        ) {
            content()
        }
    }
}

@Composable
fun PureGActionRowCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes iconRes: Int? = null,
    iconVector: ImageVector? = null,
    trailingText: String? = null,
    accentColor: Color? = null,
    titleMaxLines: Int = 2,
) {
    val scheme = LocalPureGVisualScheme.current
    val ultraLight = LocalUltraLightMode.current
    val accent = accentColor ?: scheme.primary
    val rowRadius = when {
        scheme.profile.isMaterial -> 18.dp
        scheme.profile.isGlass -> 16.dp
        else -> scheme.chipRadius
    }
    val shape = RoundedCornerShape(rowRadius)
    val iconShape = if (scheme.profile.isMaterial) CircleShape else RoundedCornerShape(scheme.controlRadius)
    val focusBorderColor = if (scheme.profile.isGlass) scheme.focusRingColor else scheme.itemFocusedBorder
    var isFocused by remember { mutableStateOf(false) }

    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .onFocusChanged { isFocused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        colors = if (scheme.profile.isMaterial) {
            ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = scheme.onSurface,
                focusedContainerColor = scheme.itemFocusedBg,
                focusedContentColor = scheme.itemFocusedText,
                pressedContainerColor = scheme.itemFocusedBg,
                pressedContentColor = scheme.itemFocusedText,
            )
        } else {
            TvFocusDefaults.cardColors(containerColor = scheme.itemNormalBg)
        },
        border = ClickableSurfaceDefaults.border(
            border = Border.None,
            focusedBorder = Border(
                border = BorderStroke(scheme.focusBorderWidth, focusBorderColor),
                shape = shape,
            ),
            pressedBorder = Border(
                border = BorderStroke(scheme.focusBorderWidth, focusBorderColor),
                shape = shape,
            ),
        ),
        scale = if (scheme.profile.isMaterial) {
            ClickableSurfaceDefaults.scale(focusedScale = if (ultraLight) 1.0f else scheme.focusScaleLine)
        } else {
            TvFocusDefaults.cardScale(isListRow = true)
        },
        glow = if (scheme.profile.isMaterial || scheme.profile.isNothing) {
            ClickableSurfaceDefaults.glow(glow = Glow.None, focusedGlow = Glow.None)
        } else {
            TvFocusDefaults.cardGlow()
        },
    ) {
        val primaryTextColor = if (isFocused) scheme.itemFocusedText else scheme.onSurface
        val secondaryTextColor = if (isFocused) scheme.focusSubtext else scheme.onSurfaceVariant
        val effectiveIconTint = scheme.iconBadgeIconTint(
            accentColor = accent,
            isFocused = isFocused,
        )
        val effectiveIconBg = if (isFocused) {
            scheme.itemFocusedText.copy(alpha = 0.16f)
        } else {
            scheme.iconBadgeContainer
        }
        val pillBg = if (isFocused) scheme.itemFocusedText.copy(alpha = 0.16f) else scheme.surfaceContainerHigh
        val pillFg = when {
            isFocused -> scheme.itemFocusedText
            scheme.profile.isNothing -> scheme.onSurface
            else -> scheme.primary
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (iconRes != null || iconVector != null) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(effectiveIconBg, iconShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (iconRes != null) {
                        Icon(
                            painter = painterResource(id = iconRes),
                            contentDescription = null,
                            tint = effectiveIconTint,
                            modifier = Modifier.size(20.dp),
                        )
                    } else if (iconVector != null) {
                        Icon(
                            imageVector = iconVector,
                            contentDescription = null,
                            tint = effectiveIconTint,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = primaryTextColor,
                    maxLines = titleMaxLines,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = secondaryTextColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (trailingText != null) {
                PureGStatusPill(
                    text = trailingText,
                    containerColor = pillBg,
                    contentColor = pillFg,
                    modifier = Modifier.widthIn(max = 160.dp),
                )
            }
        }
    }
}

@Composable
fun PureGTvTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    onImeDone: () -> Unit = {},
    isError: Boolean = false,
    isSecret: Boolean = false,
) {
    val scheme = LocalPureGVisualScheme.current
    var wrapperFocused by remember { mutableStateOf(false) }
    var isEditing by remember { mutableStateOf(false) }
    val inputFocusRequester = remember { FocusRequester() }
    val wrapperFocusRequester = remember { FocusRequester() }
    val shape = RoundedCornerShape(scheme.controlRadius)

    LaunchedEffect(isEditing) {
        if (isEditing) {
            runCatching { inputFocusRequester.requestFocus() }
        }
    }

    Surface(
        onClick = { isEditing = true },
        modifier = modifier
            .focusRequester(wrapperFocusRequester)
            .onFocusChanged { wrapperFocused = it.isFocused }
            .onPreviewKeyEvent { event ->
                if (isEditing && event.key == Key.Back && event.type == KeyEventType.KeyUp) {
                    isEditing = false
                    runCatching { wrapperFocusRequester.requestFocus() }
                    return@onPreviewKeyEvent true
                }
                false
            },
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = scheme.cardSurface,
            contentColor = scheme.onSurface,
            focusedContainerColor = scheme.itemFocusedBg,
            focusedContentColor = scheme.itemFocusedText,
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(
                border = BorderStroke(1.dp, if (isError) scheme.error else scheme.sheetBorder),
                shape = shape,
            ),
            focusedBorder = Border(
                border = BorderStroke(
                    scheme.focusBorderWidth,
                    if (isError) scheme.error else scheme.itemFocusedBorder,
                ),
                shape = shape,
            ),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            val focusedContentColor = if (wrapperFocused) scheme.itemFocusedText else scheme.onSurface
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (wrapperFocused) scheme.focusSubtext else scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                enabled = isEditing,
                visualTransformation = if (isSecret) PasswordVisualTransformation() else VisualTransformation.None,
                cursorBrush = SolidColor(if (wrapperFocused) scheme.itemFocusedText else scheme.primary),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = focusedContentColor),
                keyboardOptions = KeyboardOptions(
                    keyboardType = keyboardType,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        isEditing = false
                        runCatching { wrapperFocusRequester.requestFocus() }
                        onImeDone()
                    },
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(inputFocusRequester),
            )
        }
    }
}

/**
 * Aplica desvanecimento suave no topo e/ou na base de listas roláveis (`LazyColumn`),
 * evitando cortes secos de cartões. Desligado em Modo Ultra-Leve (`enabled = false`).
 */
fun Modifier.verticalFadingEdges(
    topHeight: Dp = 14.dp,
    bottomHeight: Dp = 18.dp,
    enabled: Boolean = true,
): Modifier {
    if (!enabled || (topHeight <= 0.dp && bottomHeight <= 0.dp)) return this
    return this
        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
            drawContent()
            val h = size.height
            if (h <= 1f) return@drawWithContent
            val topPx = topHeight.toPx().coerceIn(0f, h * 0.45f)
            val bottomPx = bottomHeight.toPx().coerceIn(0f, h * 0.45f)
            val topStop = (topPx / h).coerceIn(0f, 0.45f)
            val bottomStop = (1f - bottomPx / h).coerceIn(0.55f, 1f)
            drawRect(
                brush = Brush.verticalGradient(
                    0f to if (topPx > 0f) Color.Transparent else Color.Black,
                    topStop to Color.Black,
                    bottomStop to Color.Black,
                    1f to if (bottomPx > 0f) Color.Transparent else Color.Black,
                ),
                blendMode = BlendMode.DstIn,
            )
        }
}

/**
 * Controla a seleção automática ao focar na barra lateral D-Pad com debounce curto (`140 ms`),
 * espelhando exatamente o comportamento de `PureG Launcher`.
 */
internal class FocusSelectionDebouncer(
    private val scope: CoroutineScope,
    private val debounceMillis: Long = DEFAULT_DEBOUNCE_MILLIS,
) {
    private var pendingJob: Job? = null
    private var pendingKey: Any? = null

    fun onItemFocusChanged(
        key: Any,
        isFocused: Boolean,
        isAlreadySelected: Boolean,
        onSelect: () -> Unit,
    ) {
        if (!isFocused) {
            if (pendingKey == key) {
                cancel()
            }
            return
        }
        if (isAlreadySelected) {
            cancel()
            return
        }
        if (pendingKey == key && pendingJob?.isActive == true) {
            return
        }
        pendingJob?.cancel()
        pendingKey = key
        pendingJob = scope.launch {
            delay(debounceMillis.coerceAtLeast(0L))
            pendingKey = null
            onSelect()
        }
    }

    fun confirmNow(onSelect: () -> Unit) {
        cancel()
        onSelect()
    }

    fun cancel() {
        pendingJob?.cancel()
        pendingJob = null
        pendingKey = null
    }

    companion object {
        const val DEFAULT_DEBOUNCE_MILLIS = 140L
    }
}

@Composable
internal fun rememberFocusSelectionDebouncer(
    debounceMillis: Long = FocusSelectionDebouncer.DEFAULT_DEBOUNCE_MILLIS,
): FocusSelectionDebouncer {
    val scope = rememberCoroutineScope()
    val debouncer = remember(scope, debounceMillis) {
        FocusSelectionDebouncer(scope = scope, debounceMillis = debounceMillis)
    }
    DisposableEffect(debouncer) {
        onDispose { debouncer.cancel() }
    }
    return debouncer
}

internal fun Modifier.autoSelectOnFocus(
    debouncer: FocusSelectionDebouncer,
    key: Any,
    isSelected: Boolean,
    onFocusStateChange: ((Boolean) -> Unit)? = null,
    onSelect: () -> Unit,
): Modifier = onFocusChanged { focusState ->
    val focused = focusState.isFocused
    onFocusStateChange?.invoke(focused)
    debouncer.onItemFocusChanged(
        key = key,
        isFocused = focused,
        isAlreadySelected = isSelected,
        onSelect = onSelect,
    )
}
