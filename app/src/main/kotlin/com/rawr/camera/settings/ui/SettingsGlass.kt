package com.rawr.camera.settings.ui

import android.graphics.RenderEffect
import android.graphics.Shader
import android.view.View
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.rawr.camera.i18n.tr
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.rounded.ArrowDropDown
import com.rawr.camera.ui.icons.rounded.Check
import com.rawr.camera.ui.liquidPressScale
import com.rawr.camera.ui.prismGlassBorderBrush
import com.rawr.camera.ui.prismGlassFillBrush
import com.rawr.camera.ui.rememberLiquidPress
import kotlin.math.roundToInt

/** Shared scrollable backdrop captured from [SettingsScreen] for live frosted headers & menus. */
internal class SettingsBackdrop {
    var layer by mutableStateOf<GraphicsLayer?>(null)
    var rootScreenOrigin by mutableStateOf(Offset.Zero)
    var rootSize by mutableStateOf(IntSize.Zero)
    var version by mutableIntStateOf(0)
}

internal val LocalSettingsBackdrop = staticCompositionLocalOf<SettingsBackdrop?> { null }

private fun View.screenOrigin(): Offset {
    val loc = IntArray(2)
    getLocationOnScreen(loc)
    return Offset(loc[0].toFloat(), loc[1].toFloat())
}

/** Records Settings content into [backdrop] without interrupting normal drawing. */
@Composable
internal fun Modifier.recordSettingsBackdrop(backdrop: SettingsBackdrop?): Modifier {
    if (backdrop == null) return this
    val layer = rememberGraphicsLayer()
    val view = LocalView.current
    return this
        .onGloballyPositioned { coords ->
            backdrop.rootScreenOrigin = view.screenOrigin() + coords.positionInRoot()
            backdrop.rootSize = coords.size
            backdrop.layer = layer
        }
        .drawWithContent {
            if (!drawContext.canvas.nativeCanvas.isHardwareAccelerated || size.minDimension <= 1f) {
                drawContent()
                return@drawWithContent
            }
            layer.record(size = IntSize(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))) {
                this@drawWithContent.drawContent()
            }
            backdrop.layer = layer
            backdrop.version++
            drawLayer(layer)
        }
}

/**
 * Lightweight BitChord-style Liquid Glass surface: translucent fill, top-lit internal sheen,
 * and directional specular rim + press highlight, with zero per-row backdrop capture so scrolling
 * stays 120 FPS.
 */
@Composable
internal fun Modifier.lightweightGlass(
    shape: Shape,
    palette: com.rawr.camera.ui.AccentPalette = com.rawr.camera.ui.LocalPalette.current,
    fillColor: Color = Color(0xD417181E),
    accentRim: Color? = null,
    prismSelected: Boolean = false,
    pressProgress: () -> Float = { 0f },
    enabled: Boolean = true,
): Modifier = clip(shape).drawBehind {
    val outline = shape.createOutline(size, layoutDirection, this)
    val press = pressProgress().coerceIn(0f, 1f)
    val alphaScale = if (enabled) 1f else 0.55f

    if (prismSelected) {
        drawOutline(outline, Color(0xD416161F))
        drawOutline(
            outline,
            brush = Brush.linearGradient(
                colors = listOf(
                    palette.start.copy(alpha = (0.28f + press * 0.08f) * alphaScale),
                    palette.middle.copy(alpha = (0.19f + press * 0.06f) * alphaScale),
                    palette.end.copy(alpha = (0.24f + press * 0.07f) * alphaScale)
                ),
                start = Offset.Zero,
                end = Offset(size.width, size.height)
            )
        )
    } else {
        drawOutline(outline, fillColor.copy(alpha = (fillColor.alpha + press * 0.08f).coerceAtMost(0.98f)))
    }

    // Soft overhead zenith sheen + lower depth (Apple iOS 26 glass curve).
    drawOutline(
        outline,
        brush = Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = (0.09f + press * 0.06f) * alphaScale),
                Color.Transparent,
                Color.Black.copy(alpha = 0.14f)
            )
        )
    )

    if (prismSelected) {
        drawOutline(
            outline,
            brush = Brush.linearGradient(
                colors = listOf(
                    palette.start.copy(alpha = (0.94f + press * 0.06f).coerceAtMost(1f) * alphaScale),
                    palette.middle.copy(alpha = 0.82f * alphaScale),
                    palette.end.copy(alpha = (0.90f + press * 0.06f).coerceAtMost(1f) * alphaScale)
                ),
                start = Offset.Zero,
                end = Offset(size.width, size.height)
            ),
            style = Stroke(width = 1.05.dp.toPx())
        )
    } else {
        // Directional diagonal specular rim (stronger top-left & bottom-right highlights).
        val rimPeak = accentRim?.copy(alpha = (0.62f + press * 0.20f) * alphaScale)
            ?: Color.White.copy(alpha = (0.36f + press * 0.18f) * alphaScale)
        val rimTail = accentRim?.copy(alpha = (0.28f + press * 0.10f) * alphaScale)
            ?: Color.White.copy(alpha = (0.18f + press * 0.10f) * alphaScale)
        drawOutline(
            outline,
            brush = Brush.linearGradient(
                colors = listOf(rimPeak, Color.White.copy(alpha = 0.06f * alphaScale), rimTail),
                start = Offset.Zero,
                end = Offset(size.width, size.height)
            ),
            style = Stroke(width = 0.85.dp.toPx())
        )
    }
}

/**
 * Floating frosted Liquid Glass surface that blurs & composites the live [LocalSettingsBackdrop]
 * behind it (falling back cleanly to smoked glass when software-rendered or outside the backdrop).
 */
@Composable
internal fun Modifier.settingsBackdropGlass(
    shape: Shape,
    tint: Color = Color(0xBD15161B),
    blurRadius: Dp = 18.dp,
    accentRim: Color? = null,
    pressProgress: () -> Float = { 0f },
): Modifier {
    val backdrop = LocalSettingsBackdrop.current
    val view = LocalView.current
    val screenOrigin = remember { mutableStateOf(Offset.Zero) }
    val blurredLayer = rememberGraphicsLayer()
    val density = LocalDensity.current

    return this
        .onGloballyPositioned { coords ->
            screenOrigin.value = view.screenOrigin() + coords.positionInRoot()
        }
        .clip(shape)
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val outlinePath = when (outline) {
                is androidx.compose.ui.graphics.Outline.Generic -> outline.path
                is androidx.compose.ui.graphics.Outline.Rounded ->
                    androidx.compose.ui.graphics.Path().apply { addRoundRect(outline.roundRect) }
                is androidx.compose.ui.graphics.Outline.Rectangle ->
                    androidx.compose.ui.graphics.Path().apply { addRect(outline.rect) }
            }
            val blurPx = with(density) { blurRadius.toPx() }
            onDrawBehind {
                val activeBackdrop = backdrop
                val layer = activeBackdrop?.layer
                val rootSize = activeBackdrop?.rootSize ?: IntSize.Zero
                val press = pressProgress().coerceIn(0f, 1f)
                val hardware = drawContext.canvas.nativeCanvas.isHardwareAccelerated
                // Read version inside draw so backdrop updates stay snapshot-reactive without recomposition.
                val version = activeBackdrop?.version ?: 0
                val drewBackdrop = if (
                    hardware && activeBackdrop != null && version > 0 &&
                    layer != null && rootSize.width > 0 && rootSize.height > 0 && size.minDimension > 1f
                ) {
                    val w = size.width.toInt().coerceAtLeast(1)
                    val h = size.height.toInt().coerceAtLeast(1)
                    val delta = activeBackdrop.rootScreenOrigin - screenOrigin.value
                    blurredLayer.renderEffect = RenderEffect
                        .createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
                        .asComposeRenderEffect()
                    blurredLayer.record(size = IntSize(w, h)) {
                        drawRect(Color(0xFF0A0A0D))
                        translate(delta.x, delta.y) {
                            drawLayer(layer)
                        }
                    }
                    clipPath(outlinePath) {
                        drawLayer(blurredLayer)
                    }
                    true
                } else {
                    false
                }
                val overlayAlpha = if (drewBackdrop) (tint.alpha + press * 0.08f) else 0.90f
                drawOutline(outline, tint.copy(alpha = overlayAlpha.coerceAtMost(0.96f)))
                drawOutline(
                    outline,
                    brush = Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.08f + press * 0.06f), Color.Transparent)
                    )
                )
                val rimStart = accentRim?.copy(alpha = 0.60f + press * 0.2f)
                    ?: Color.White.copy(alpha = 0.36f + press * 0.16f)
                val rimEnd = accentRim?.copy(alpha = 0.26f + press * 0.1f)
                    ?: Color.White.copy(alpha = 0.18f + press * 0.08f)
                drawOutline(
                    outline,
                    brush = Brush.linearGradient(
                        listOf(rimStart, Color.White.copy(alpha = 0.07f), rimEnd),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height)
                    ),
                    style = Stroke(width = 0.85.dp.toPx())
                )
            }
        }
}

/**
 * Apple iOS 26 stretching capsule switch (adapted from TeamBitChord/BitChord `IosSwitch.kt`).
 * Wide capsule track, white pill thumb that elongates toward its destination while pressed,
 * spring slide physics, subtle glass rim, and haptic detent on state change.
 */
@Composable
internal fun IosSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    compact: Boolean = false,
) {
    val trackWidth = if (compact) 44.dp else 54.dp
    val trackHeight = if (compact) 24.dp else 28.dp
    val thumbWidth = if (compact) 24.dp else 30.dp
    val thumbHeight = if (compact) 18.dp else 22.dp
    val thumbPadding = if (compact) 3.dp else 3.dp

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val position by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 700f),
        label = "iosSwitchThumb",
    )
    val stretch by animateFloatAsState(
        targetValue = if (pressed) 1.18f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 900f),
        label = "iosSwitchStretch",
    )
    val trackProgress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        label = "iosSwitchTrackProgress",
    )
    val trackBrush = Brush.horizontalGradient(
        colors = listOf(
            com.rawr.camera.ui.LocalPalette.current.start.copy(alpha = 0.92f * trackProgress),
            com.rawr.camera.ui.LocalPalette.current.middle.copy(alpha = 0.86f * trackProgress),
            com.rawr.camera.ui.LocalPalette.current.end.copy(alpha = 0.92f * trackProgress)
        )
    )
    val rimBrush = if (checked) {
        prismGlassBorderBrush(0.95f)
    } else {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.08f)))
    }
    val ltr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val haptics = LocalSettingsHaptics.current

    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(checked) {
        if (settled) haptics.detent()
        settled = true
    }

    Box(
        modifier = modifier
            .graphicsLayer { alpha = if (enabled) 1f else 0.42f }
            .then(
                if (onCheckedChange != null) {
                    Modifier.minimumInteractiveComponentSize().toggleable(
                        value = checked,
                        enabled = enabled,
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Switch,
                        onValueChange = onCheckedChange,
                    )
                } else {
                    Modifier
                },
            )
            .size(trackWidth, trackHeight)
            .clip(CircleShape)
            .background(Color(0xFF28292F))
            .background(trackBrush)
            .border(
                0.85.dp,
                rimBrush,
                CircleShape
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .graphicsLayer {
                    val travel = (trackWidth - thumbWidth - thumbPadding * 2).toPx()
                    val x = thumbPadding.toPx() + travel * position
                    translationX = if (ltr) x else -x
                    transformOrigin = TransformOrigin(if (checked == ltr) 1f else 0f, 0.5f)
                    scaleX = stretch
                }
                .size(thumbWidth, thumbHeight)
                .shadow(2.dp, CircleShape)
                .background(Color.White, CircleShape)
        )
    }
}

internal enum class GlassButtonTone { Default, Primary, Destructive, Subtle }

/** Pill Liquid Glass button with spring press scale, directional specular rim, and haptics. */
@Composable
internal fun SettingsGlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tone: GlassButtonTone = GlassButtonTone.Default,
    leadingIcon: ImageVector? = null,
    compact: Boolean = false,
) {
    val accent = MaterialTheme.colorScheme.primary
    val error = MaterialTheme.colorScheme.error
    val haptics = LocalSettingsHaptics.current
    val interaction = remember { MutableInteractionSource() }
    val press = rememberLiquidPress(interaction)

    val (fill, rim, ink) = when (tone) {
        GlassButtonTone.Primary -> Triple(
            Color(0xD4171822),
            null,
            Color.White
        )
        GlassButtonTone.Destructive -> Triple(
            error.copy(alpha = 0.18f),
            error.copy(alpha = 0.80f),
            error
        )
        GlassButtonTone.Subtle -> Triple(
            Color(0xA616171C),
            Color.White.copy(alpha = 0.65f),
            Color.White.copy(alpha = 0.88f)
        )
        GlassButtonTone.Default -> Triple(
            Color(0xCC202229),
            Color.White.copy(alpha = 0.82f),
            Color.White
        )
    }

    Row(
        modifier = modifier
            .heightIn(min = if (compact) 30.dp else 38.dp)
            .liquidPressScale({ press.value }, maxScale = 1.04f)
            .lightweightGlass(
                shape = CircleShape,
                fillColor = fill,
                accentRim = rim,
                prismSelected = tone == GlassButtonTone.Primary,
                pressProgress = { press.value },
                enabled = enabled
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = {
                    haptics.detent()
                    onClick()
                }
            )
            .padding(
                horizontal = if (compact) 12.dp else 16.dp,
                vertical = if (compact) 5.dp else 8.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
    ) {
        val textAlpha = if (enabled) 1f else 0.40f
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = ink.copy(alpha = textAlpha),
                modifier = Modifier.size(if (compact) 15.dp else 17.dp)
            )
        }
        Text(
            text = tr(text),
            style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = ink.copy(alpha = textAlpha),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Circular Liquid Glass icon button, optionally sampling the live [LocalSettingsBackdrop]. */
@Composable
internal fun SettingsGlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 36.dp,
    tone: GlassButtonTone = GlassButtonTone.Default,
    useBackdrop: Boolean = false,
    content: @Composable () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    val error = MaterialTheme.colorScheme.error
    val haptics = LocalSettingsHaptics.current
    val interaction = remember { MutableInteractionSource() }
    val press = rememberLiquidPress(interaction)

    val (fill, rim, ink) = when (tone) {
        GlassButtonTone.Primary -> Triple(Color(0xD4171822), null, Color.White)
        GlassButtonTone.Destructive -> Triple(error.copy(alpha = 0.18f), error.copy(alpha = 0.80f), error)
        GlassButtonTone.Subtle -> Triple(Color(0xA616171C), Color.White.copy(alpha = 0.65f), Color.White.copy(alpha = 0.86f))
        GlassButtonTone.Default -> Triple(Color(0xCC1E2026), Color.White.copy(alpha = 0.85f), Color.White)
    }

    val surfaceModifier = if (useBackdrop) {
        Modifier.settingsBackdropGlass(
            shape = CircleShape,
            tint = Color(0xBA15161B),
            blurRadius = 18.dp,
            accentRim = if (tone == GlassButtonTone.Default) null else rim,
            pressProgress = { press.value }
        )
    } else {
        Modifier.lightweightGlass(
            shape = CircleShape,
            fillColor = fill,
            accentRim = rim,
            prismSelected = tone == GlassButtonTone.Primary,
            pressProgress = { press.value },
            enabled = enabled
        )
    }

    Box(
        modifier = modifier
            .size(size)
            .liquidPressScale({ press.value }, maxScale = 1.06f)
            .then(surfaceModifier)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = {
                    haptics.detent()
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(LocalContentColor provides ink.copy(alpha = if (enabled) 1f else 0.38f)) {
            content()
        }
    }
}

/** Sleek capsule trigger shown at the right end of dropdown settings rows. */
@Composable
internal fun GlassSelectionPill(
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    compact: Boolean = false,
    expanded: Boolean = false,
) {
    val accent = MaterialTheme.colorScheme.primary
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 620f),
        label = "dropdownChevron"
    )
    Row(
        modifier = modifier
            .heightIn(min = if (compact) 26.dp else 32.dp)
            .widthIn(max = 180.dp)
            .lightweightGlass(
                shape = CircleShape,
                fillColor = if (expanded) Color(0xE0252730) else Color(0xCC1E2027),
                prismSelected = expanded,
                enabled = enabled
            )
            .padding(
                start = if (compact) 9.dp else 12.dp,
                end = if (compact) 5.dp else 7.dp,
                top = if (compact) 3.dp else 5.dp,
                bottom = if (compact) 3.dp else 5.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = accent.copy(alpha = if (enabled) 1f else 0.42f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Icon(
            imageVector = Icons.Rounded.ArrowDropDown,
            contentDescription = null,
            tint = Color.White.copy(alpha = if (enabled) 0.78f else 0.30f),
            modifier = Modifier
                .size(if (compact) 16.dp else 18.dp)
                .graphicsLayer { rotationZ = chevronRotation }
        )
    }
}

/** Circular Liquid Glass check badge replacing flat M3 checkmarks on selected options. */
@Composable
internal fun GlassCheckBadge(selected: Boolean, enabled: Boolean = true) {
    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
        if (selected) {
            val alpha = if (enabled) 1f else 0.38f
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .lightweightGlass(
                        shape = CircleShape,
                        prismSelected = true,
                        enabled = enabled
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Selected",
                    tint = Color.White.copy(alpha = alpha),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

internal data class GlassMenuOption<T>(
    val value: T,
    val label: String,
    val supportingText: String? = null,
    val selected: Boolean = false,
    val destructive: Boolean = false,
    val testTag: String? = null,
)

/**
 * BitChord-inspired iOS 26 Frosted Liquid Glass dropdown menu with continuous squircle corners,
 * backdrop frost, spring scale entrance, pressed glass highlight, and check badges.
 */
@Composable
internal fun <T> GlassDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    options: List<GlassMenuOption<T>>,
    onSelect: (T) -> Unit,
) {
    if (!expanded) return
    val density = LocalDensity.current
    val haptics = LocalSettingsHaptics.current
    val provider = remember(density) {
        val marginPx = with(density) { 14.dp.roundToPx() }
        val gapPx = with(density) { 6.dp.roundToPx() }
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize
            ): IntOffset {
                val x = if (layoutDirection == LayoutDirection.Ltr) {
                    (anchorBounds.right - popupContentSize.width)
                        .coerceIn(marginPx, (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(marginPx))
                } else {
                    anchorBounds.left
                        .coerceIn(marginPx, (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(marginPx))
                }
                val fitsBelow = anchorBounds.bottom + gapPx + popupContentSize.height <= windowSize.height - marginPx
                val y = if (fitsBelow) {
                    anchorBounds.bottom + gapPx
                } else {
                    (anchorBounds.top - gapPx - popupContentSize.height).coerceAtLeast(marginPx)
                }
                return IntOffset(x, y)
            }
        }
    }

    Popup(
        popupPositionProvider = provider,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true)
    ) {
        var visible by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { visible = true }
        val reveal by animateFloatAsState(
            targetValue = if (visible) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 580f),
            label = "glassMenuReveal"
        )
        val menuShape = RoundedCornerShape(22.dp)
        val accent = MaterialTheme.colorScheme.primary
        val error = MaterialTheme.colorScheme.error
        val scrollState: ScrollState = rememberScrollState()

        Column(
            modifier = Modifier
                .graphicsLayer {
                    val s = 0.90f + 0.10f * reveal
                    scaleX = s
                    scaleY = s
                    alpha = reveal
                    transformOrigin = TransformOrigin(0.90f, 0f)
                }
                .widthIn(min = 196.dp, max = 304.dp)
                .heightIn(max = 380.dp)
                .shadow(20.dp, menuShape, ambientColor = Color.Black, spotColor = Color.Black)
                .settingsBackdropGlass(shape = menuShape, tint = Color(0xDC16171C), blurRadius = 22.dp)
                .verticalScroll(scrollState)
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            options.forEachIndexed { index, option ->
                val itemInteraction = remember { MutableInteractionSource() }
                val itemPress = rememberLiquidPress(itemInteraction)
                val rowShape = RoundedCornerShape(14.dp)
                val labelColor = when {
                    option.destructive -> error
                    option.selected -> accent
                    else -> Color.White
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (option.testTag != null) Modifier.testTag(option.testTag) else Modifier)
                        .clip(rowShape)
                        .then(
                            if (option.selected) {
                                Modifier
                                    .background(prismGlassFillBrush(0.95f), rowShape)
                                    .border(0.8.dp, prismGlassBorderBrush(0.80f), rowShape)
                            } else {
                                Modifier
                            }
                        )
                        .drawBehind {
                            if (itemPress.value > 0.01f) {
                                drawRect(Color.White.copy(alpha = 0.12f * itemPress.value))
                            }
                        }
                        .clickable(
                            interactionSource = itemInteraction,
                            indication = null,
                            role = Role.Button,
                            onClick = {
                                haptics.detent()
                                onSelect(option.value)
                            }
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (option.selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = labelColor
                        )
                        if (!option.supportingText.isNullOrBlank()) {
                            Text(
                                text = option.supportingText,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.65f)
                            )
                        }
                    }
                    GlassCheckBadge(option.selected)
                }
                if (index != options.lastIndex && !option.selected && !options[index + 1].selected) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        thickness = 0.5.dp,
                        color = Color.White.copy(alpha = 0.07f)
                    )
                }
            }
        }
    }
}

/** Convenience overload for simple String action menus (Look actions, DCP sort, etc.). */
@Composable
internal fun GlassActionDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    actions: List<Pair<String, () -> Unit>>,
    tags: List<String>? = null,
) {
    GlassDropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        options = actions.mapIndexed { idx, (label, _) ->
            GlassMenuOption(
                value = idx,
                label = tr(label),
                destructive = label.equals("Delete", ignoreCase = true),
                testTag = tags?.getOrNull(idx)
            )
        },
        onSelect = { idx ->
            onDismissRequest()
            actions[idx].second.invoke()
        }
    )
}

/** Styled AlertDialog with Apple continuous corners, dark smoked glass fill, and clean contrast. */
@Composable
internal fun SettingsGlassDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
) {
    val dialogShape = RoundedCornerShape(26.dp)
    AlertDialog(
        onDismissRequest = onDismissRequest,
        modifier = modifier.border(
            BorderStroke(
                0.75.dp,
                Brush.linearGradient(
                    listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.14f))
                )
            ),
            dialogShape
        ),
        shape = dialogShape,
        containerColor = Color(0xF215161B),
        tonalElevation = 0.dp,
        titleContentColor = Color.White,
        textContentColor = Color.White.copy(alpha = 0.84f),
        title = title,
        text = text,
        confirmButton = confirmButton,
        dismissButton = dismissButton
    )
}
