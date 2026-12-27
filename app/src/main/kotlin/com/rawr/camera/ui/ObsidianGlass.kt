package com.rawr.camera.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.View
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.core.graphics.createBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

// Apple iOS dark-mode Camera yellow.
internal val Sun = Color(0xFFFFD60A)
internal val LocalGlass = staticCompositionLocalOf<GlassCamera?> { null }

internal enum class GlassStyle { Clear, Frosted, Chrome, Tinted }

internal class GlassCamera {
    var frame by mutableStateOf<BitmapShader?>(null)
    var frameVersion by mutableIntStateOf(0)
    var thumbnail by mutableStateOf<ImageBitmap?>(null)
    var origin by mutableStateOf(Offset.Zero)
    var bounds by mutableStateOf(IntSize.Zero)

    // Positions and surface bounds use window pixels. Only the main thread
    // updates this registry, independently of the camera frame clock.
    val surfaces = mutableMapOf<Any, androidx.compose.ui.geometry.Rect>()
    var thumbnailReaders = 0

    fun needsFrame(): Boolean {
        if (thumbnailReaders > 0) return true
        val right = origin.x + bounds.width
        val bottom = origin.y + bounds.height
        return surfaces.values.any {
            it.left < right && it.right > origin.x && it.top < bottom && it.bottom > origin.y
        }
    }
}

private fun Bitmap.clampedShader() = BitmapShader(this, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
    setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
}

private const val SampleWidth = 240
private const val SampleHeight = 320
private const val DefaultLightAngle = -2.3561945f // -135 deg (top-left overhead)

@Composable
internal fun GlassSource(view: SurfaceView, target: GlassCamera) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(view, target) {
        fun updateBounds() {
            val loc = IntArray(2)
            view.getLocationInWindow(loc)
            target.origin = Offset(loc[0].toFloat(), loc[1].toFloat())
            target.bounds = IntSize(view.width, view.height)
        }
        updateBounds()
        val listener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateBounds() }
        view.addOnLayoutChangeListener(listener)
        onDispose {
            view.removeOnLayoutChangeListener(listener)
            target.frame = null
            target.thumbnail = null
        }
    }
    LaunchedEffect(view, lifecycle, target) {
        // Double-buffered reusable bitmaps eliminate per-frame GC churn.
        val bitmaps = arrayOf(
            createBitmap(SampleWidth, SampleHeight),
            createBitmap(SampleWidth, SampleHeight)
        )
        val shaders = arrayOf(bitmaps[0].clampedShader(), bitmaps[1].clampedShader())
        val imageBitmaps = arrayOf(bitmaps[0].asImageBitmap(), bitmaps[1].asImageBitmap())
        var activeIndex = 0
        val callback = Handler(Looper.getMainLooper())
        val loc = IntArray(2)
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                while (isActive) {
                    val surface = view.holder.surface
                    if (!target.needsFrame()) {
                        if (target.frame != null) {
                            target.frame = null
                            target.thumbnail = null
                        }
                        delay(42)
                        continue
                    }
                    if (surface.isValid && view.isShown) {
                        view.getLocationInWindow(loc)
                        val nextOrigin = Offset(loc[0].toFloat(), loc[1].toFloat())
                        val nextBounds = IntSize(view.width, view.height)
                        val nextIndex = 1 - activeIndex
                        val back = bitmaps[nextIndex]
                        val ok = withContext(Dispatchers.Default) {
                            suspendCancellableCoroutine<Boolean> { cont ->
                                try {
                                    PixelCopy.request(surface, back, { cont.resume(it == PixelCopy.SUCCESS) }, callback)
                                } catch (_: IllegalArgumentException) {
                                    cont.resume(false)
                                }
                            }
                        }
                        if (ok) {
                            activeIndex = nextIndex
                            target.origin = nextOrigin
                            target.bounds = nextBounds
                            target.frame = shaders[activeIndex]
                            target.thumbnail = imageBitmaps[activeIndex]
                            target.frameVersion++
                        }
                    } else {
                        target.frame = null
                        target.thumbnail = null
                    }
                    delay(48)
                }
            } finally {
                target.frame = null
                target.thumbnail = null
            }
        }
    }
}

@Composable
internal fun lookSample(camera: GlassCamera?, key: String): State<ImageBitmap?> {
    DisposableEffect(camera) {
        if (camera != null) camera.thumbnailReaders++
        onDispose { if (camera != null) camera.thumbnailReaders-- }
    }
    val result = remember(key) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(camera, key) {
        delay(300)
        result.value = snapshotFlow { camera?.thumbnail }.filterNotNull().first()
    }
    return result
}

// Apple iOS dark grouped background (clean neutral obsidian, zero brown/blue banding).
private val obsidian = Brush.verticalGradient(
    listOf(Color(0xFF0A0A0D), Color(0xFF000000), Color(0xFF000000))
)

internal fun Modifier.obsidianBackdrop() = background(obsidian)

@Composable
internal fun rememberLiquidPress(interactionSource: InteractionSource): State<Float> {
    val pressed by interactionSource.collectIsPressedAsState()
    return animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 560f),
        label = "liquidPress"
    )
}

internal fun Modifier.liquidPressScale(pressProgress: () -> Float, maxScale: Float = 1.05f): Modifier =
    graphicsLayer {
        val s = lerp(1f, maxScale, pressProgress())
        scaleX = s
        scaleY = s
    }

@Composable
internal fun Modifier.glass(
    shape: Shape = RoundedCornerShape(22.dp),
    source: GlassCamera? = LocalGlass.current,
    selected: Boolean = false,
    style: GlassStyle = GlassStyle.Clear,
    tint: Color = Color.Transparent,
    pressProgress: () -> Float = { 0f },
    pressOffset: Offset? = null,
    elevation: Dp = 6.dp
): Modifier {
    val position = remember { mutableStateOf(Offset.Zero) }
    val lens = remember { lazy { RuntimeShader(LiquidLens) } }
    val rim = if (selected) Modifier.border(1.25.dp, Sun, shape) else Modifier
    val provider = source.takeUnless { style == GlassStyle.Chrome }
    DisposableEffect(provider, position) {
        onDispose { provider?.surfaces?.remove(position) }
    }
    return onGloballyPositioned {
        val top = it.positionInWindow()
        position.value = top
        provider?.surfaces?.set(position, androidx.compose.ui.geometry.Rect(
            top.x, top.y, top.x + it.size.width, top.y + it.size.height
        ))
    }.drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val maxRadius = size.minDimension * 0.5f
        val rect = (outline as? Outline.Rounded)?.roundRect
        val radii = floatArrayOf(
            (rect?.topLeftCornerRadius?.x ?: 0f).coerceIn(0f, maxRadius),
            (rect?.topRightCornerRadius?.x ?: 0f).coerceIn(0f, maxRadius),
            (rect?.bottomRightCornerRadius?.x ?: 0f).coerceIn(0f, maxRadius),
            (rect?.bottomLeftCornerRadius?.x ?: 0f).coerceIn(0f, maxRadius)
        )
        val fallbackFill = when (style) {
            GlassStyle.Frosted -> Color(0xCC18191D)
            GlassStyle.Tinted -> tint.copy(alpha = 0.90f)
            GlassStyle.Chrome -> Color(0xB818191E)
            GlassStyle.Clear -> Color(0xA616171B)
        }
        val fallbackRim = Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = if (style == GlassStyle.Tinted) 0.28f else 0.32f),
                Color.White.copy(alpha = 0.06f),
                Color.White.copy(alpha = 0.18f)
            ),
            start = Offset.Zero,
            end = Offset(size.width, size.height)
        )
        val fallbackStroke = Stroke(width = 0.75.dp.toPx())
        val shadowStroke = if (elevation > 0.dp) Stroke(width = (elevation.toPx() * 0.45f).coerceAtMost(4.dp.toPx())) else null
        val studioFallback = android.graphics.LinearGradient(
            0f, 0f, 0f, size.height.coerceAtLeast(1f),
            intArrayOf(0xFF1E1F22.toInt(), 0xFF111215.toInt()),
            null, Shader.TileMode.CLAMP
        )
        val blurPx = when (style) {
            GlassStyle.Clear -> 3.2.dp.toPx()
            GlassStyle.Frosted -> 10.dp.toPx()
            GlassStyle.Chrome -> 0f
            GlassStyle.Tinted -> 2.dp.toPx()
        }
        val refractionHeightPx = minOf(
            when (style) {
                GlassStyle.Frosted -> 16.dp.toPx()
                GlassStyle.Chrome -> 10.dp.toPx()
                GlassStyle.Clear, GlassStyle.Tinted -> 12.dp.toPx()
            },
            size.minDimension * 0.46f
        ).coerceAtLeast(1f)
        val refractionAmountPx = when (style) {
            GlassStyle.Clear -> -14.dp.toPx()
            GlassStyle.Frosted -> -10.dp.toPx()
            GlassStyle.Chrome -> -6.dp.toPx()
            GlassStyle.Tinted -> -8.dp.toPx()
        }
        val modeValue = when (style) {
            GlassStyle.Clear -> 0f
            GlassStyle.Frosted -> 1f
            GlassStyle.Chrome -> 2f
            GlassStyle.Tinted -> 3f
        }
        onDrawBehind {
            if (shadowStroke != null) {
                drawOutline(outline, Color.Black.copy(alpha = 0.24f), style = shadowStroke)
            }
            if (!drawContext.canvas.nativeCanvas.isHardwareAccelerated || size.minDimension < 1f) {
                drawOutline(outline, fallbackFill)
                drawOutline(outline, fallbackRim, style = fallbackStroke)
            } else {
                // Read frameVersion inside draw so live viewfinder updates never trigger recomposition.
                val camera = provider?.takeIf {
                    val top = position.value - it.origin
                    top.y < it.bounds.height && top.y + size.height > 0f &&
                        top.x < it.bounds.width && top.x + size.width > 0f
                }
                val version = camera?.frameVersion ?: 0
                val frame = camera?.frame
                val bounds = camera?.bounds ?: IntSize.Zero
                val live = version > 0 && frame != null && bounds.width > 0 && bounds.height > 0 &&
                    style != GlassStyle.Chrome
                val anchor = camera?.origin ?: Offset.Zero
                val origin = if (live) position.value - anchor else position.value
                val shader = lens.value
                shader.setInputShader("content", frame ?: studioFallback)
                shader.setFloatUniform("size", size.width, size.height)
                shader.setFloatUniform("origin", origin.x, origin.y)
                shader.setFloatUniform(
                    "vfSize",
                    if (live) bounds.width.toFloat() else size.width,
                    if (live) bounds.height.toFloat() else size.height
                )
                shader.setFloatUniform(
                    "scale",
                    if (live) SampleWidth.toFloat() / bounds.width else 1f,
                    if (live) SampleHeight.toFloat() / bounds.height else 1f
                )
                shader.setFloatUniform("cornerRadii", radii)
                shader.setFloatUniform("refractionHeight", refractionHeightPx)
                shader.setFloatUniform("refractionAmount", refractionAmountPx)
                shader.setFloatUniform("blurRadius", blurPx)
                shader.setFloatUniform("density", density)
                shader.setFloatUniform("angle", DefaultLightAngle)
                shader.setFloatUniform("hasLive", if (live) 1f else 0f)
                shader.setFloatUniform("materialMode", modeValue)
                shader.setFloatUniform("tintColor", tint.red, tint.green, tint.blue, tint.alpha)
                shader.setFloatUniform("press", pressProgress().coerceIn(0f, 1f))
                val pPos = pressOffset ?: Offset(size.width * 0.5f, size.height * 0.5f)
                shader.setFloatUniform("pressPos", pPos.x, pPos.y)
                drawOutline(outline, ShaderBrush(shader))
            }
        }
    }.then(rim)
}

internal data class LiquidSegmentItem(
    val label: String,
    val testTag: String,
    val caption: String? = null,
    val onClick: () -> Unit
)

// Sample the rendered track including its glyphs, even when it sits below the camera.
private const val SegmentOptics = """
uniform shader track;
uniform float2 center;
uniform float2 halfExtent;
uniform float press;
uniform float density;
uniform float drift;
half4 main(float2 xy) {
    float2 local = xy - center;
    float radius = min(halfExtent.y, halfExtent.x);
    float2 axis = float2(clamp(local.x, -halfExtent.x+radius, halfExtent.x-radius), 0.0);
    float2 radial = local - axis;
    float dist = length(radial);
    float sd = dist - radius;
    if (sd > density) return track.eval(xy);
    float2 normal = radial / max(0.01, dist);
    float curvature = smoothstep(0.35, 1.0, dist / radius);
    float2 uv = xy - local * (0.006 + 0.084 * press)
        - normal * curvature * density * (0.6 + 3.1 * press);
    half4 pixel = track.eval(uv);
    float2 dispersion = normal * density * curvature * press * 0.65;
    pixel.r = track.eval(uv + dispersion).r;
    pixel.b = track.eval(uv - dispersion).b;
    float light = dot(normal, normalize(float2(-0.56 + drift * 0.6, -0.92)));
    float shine = pow(abs(light), 5.0);
    float rim = smoothstep(-1.45 * density, -0.15 * density, sd);
    float reflection = (0.12 + shine * 0.65) * rim + curvature * (0.06 + press * 0.16) * shine;
    float frost = 0.105 + 0.055 * press + 0.05 * saturate(-local.y/radius);
    half4 lens = mix(pixel, half4(0.84,0.91,1.0,1.0), frost);
    lens.rgb = min(half3(lens.a), lens.rgb + half3(reflection));
    return mix(lens, track.eval(xy), smoothstep(-0.5, 0.5, sd));
}
"""

@Composable
internal fun LiquidSegmentedPill(
    items: List<LiquidSegmentItem>,
    selectedIndex: Int,
    modifier: Modifier = Modifier,
    glassStyle: GlassStyle? = null,
    height: Dp = 40.dp,
    fontSize: TextUnit = 13.sp,
    activeTextColor: Color = Color.White,
    inactiveTextColor: Color = Color.White.copy(alpha = 0.78f),
    role: Role = Role.Tab,
    enabled: Boolean = true
) {
    if (items.isEmpty()) return
    val count = items.size
    val selectedSlot = selectedIndex.coerceIn(items.indices)
    val currentItems by rememberUpdatedState(items)
    val haptics = LocalCaptureHaptics.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val hardware = LocalView.current.isHardwareAccelerated
    val lens = remember { lazy { RuntimeShader(SegmentOptics) } }
    var finger by remember(count, enabled, rtl) { mutableStateOf<Float?>(null) }
    // A tap slides once. Only a sustained press or horizontal drag lifts the lens.
    var moving by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }
    val touching = finger != null
    LaunchedEffect(touching) {
        if (touching) {
            delay(125)
            held = true
        }
    }
    val tracking = touching && (held || moving)
    val target = if (tracking) finger ?: selectedSlot.toFloat() else selectedSlot.toFloat()
    val highlighted = target.roundToInt().coerceIn(items.indices)
    val travel by animateFloatAsState(target, spring(1f, if (tracking) 1750f else 660f), label = "lensCenter")
    val lift by animateFloatAsState(if (tracking) 1f else 0f, spring(1f, 590f), label = "lensLift")
    val touch = if (!enabled) Modifier else Modifier.pointerInput(count, rtl) {
        awaitEachGesture {
            val down = awaitFirstDown(pass = PointerEventPass.Initial)
            down.consume()
            val step = size.width.toFloat() / count
            fun slot(x: Float) = ((if (rtl) size.width - x else x) / step - 0.5f)
                .coerceIn(-0.14f, count - 0.86f)
            var active = slot(down.position.x).roundToInt().coerceIn(0, count - 1)
            finger = active.toFloat()
            moving = false
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    val point = change.position
                    if (change.isConsumed || event.changes.size > 1) break
                    change.consume()
                    val dx = abs(point.x - down.position.x)
                    if (dx > viewConfiguration.touchSlop) moving = true
                    if (moving) {
                        val next = slot(point.x)
                        finger = next
                        // A small dead band prevents repeated ticks at a boundary.
                        if (abs(next - active) > .56f) {
                            val nearest = next.roundToInt().coerceIn(0, count - 1)
                            if (nearest != active) haptics.detent()
                            active = nearest
                        }
                    }
                    if (!change.pressed) {
                        // Keep ownership outside the visible bounds. Sliding away
                        // and returning is allowed until the actual release.
                        val locked = moving || change.uptimeMillis - down.uptimeMillis >= 125L
                        val margin = if (locked) maxOf(size.height * 2.5f, 112.dp.toPx()) else size.height * .85f
                        if (point.y in -margin..size.height + margin) currentItems[active].onClick()
                        break
                    }
                }
            } finally {
                moving = false
                held = false
                finger = null
            }
        }
    }
    val track = if (glassStyle != null) Modifier.glass(CircleShape, style = glassStyle, elevation = 4.dp)
        else Modifier.background(Color.Black.copy(.24f), CircleShape)
    Box(modifier.height(height).then(touch).graphicsLayer {
        val cell = size.width / count
        val drift = (target - travel).coerceIn(-1f, 1f) * lift
        val pressure = lift.coerceIn(0f, 1.1f)

        if (hardware && size.minDimension > 0f) {
            val shader = lens.value
            val x = cell * (if (rtl) count - .5f - travel else travel + .5f)
            val width = minOf(size.width * .499f, cell * (.46f + pressure * .035f + abs(drift) * .10f))
            shader.setFloatUniform("center", x.coerceIn(width, size.width - width), size.height * .5f)
            shader.setFloatUniform("halfExtent", width, size.height * (.395f + .09f * pressure))
            shader.setFloatUniform("press", pressure)
            shader.setFloatUniform("density", density)
            shader.setFloatUniform("drift", if (rtl) -drift else drift)
            renderEffect = android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "track").asComposeRenderEffect()
        }
    }.then(track).selectableGroup()) {
        Row(Modifier.fillMaxSize()) {
            items.forEachIndexed { index, item ->
                val active = index == highlighted
                Box(Modifier.weight(1f).fillMaxHeight().testTag(item.testTag)
                    .then(if (!hardware && active) Modifier.background(Color.White.copy(.18f), CircleShape) else Modifier)
                    .selectable(selected = index == selectedSlot, enabled = enabled, role = role, onClick = item.onClick),
                    contentAlignment = Alignment.Center) {
                    androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        item.caption?.let { caption ->
                            Text(caption, color = if (active) activeTextColor else Color.White.copy(.68f),
                                fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                        }
                        Text(item.label, color = if (active) activeTextColor else inactiveTextColor,
                            fontSize = fontSize, lineHeight = fontSize * 1.2f, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp))
                    }
                }
            }
        }
    }
}
