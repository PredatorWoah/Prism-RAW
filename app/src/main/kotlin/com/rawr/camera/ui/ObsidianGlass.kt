package com.rawr.camera.ui

import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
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
import androidx.compose.foundation.shape.CornerBasedShape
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
import androidx.compose.ui.semantics.contentDescription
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
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

// Prism iridescent spectrum (cool-violet -> orchid-pink -> crystalline sky-blue).
internal val PrismViolet = Color(0xFF9B7BFF)
internal val PrismPink = Color(0xFFF472B6)
internal val PrismBlue = Color(0xFF5CC8FF)
// Luminous lavender accent replacing yellow for high-contrast icons/markers/badges.
internal val PrismAccent = Color(0xFFC4A7FF)
internal val Sun = PrismAccent
internal val LocalGlass = staticCompositionLocalOf<GlassCamera?> { null }

internal data class AccentPalette(val start: Color, val middle: Color, val end: Color, val accent: Color) {
    companion object {
        val prism = AccentPalette(PrismViolet, PrismPink, PrismBlue, PrismAccent)
    }
}

internal fun com.rawr.camera.model.ControlArrangement.palette(): AccentPalette {
    if (gradient.size in 2..3) {
        val first = Color(gradient.first().argb)
        val last = Color(gradient.last().argb)
        val mid = if (gradient.size == 3) Color(gradient[1].argb)
            else androidx.compose.ui.graphics.lerp(first, last, .5f)
        return AccentPalette(first, mid, last, first)
    }
    if (glow == com.rawr.camera.model.GlowColor.Prism) return AccentPalette.prism
    val color = Color(glow.argb)
    return AccentPalette(color, color, color, color)
}

internal val LocalPalette = staticCompositionLocalOf { AccentPalette.prism }

@Composable
internal fun prismGlassBorderBrush(alphaScale: Float = 1f): Brush {
    val a = alphaScale.coerceIn(0f, 1f)
    val p = LocalPalette.current
    return Brush.linearGradient(listOf(p.start.copy(.92f * a), p.middle.copy(.80f * a), p.end.copy(.90f * a)))
}

@Composable
internal fun prismGlassFillBrush(alphaScale: Float = 1f): Brush {
    val a = alphaScale.coerceIn(0f, 1f)
    val p = LocalPalette.current
    return Brush.linearGradient(listOf(p.start.copy(.28f * a), p.middle.copy(.20f * a), p.end.copy(.25f * a)))
}

@Composable
internal fun prismTrackBrush(alphaScale: Float = 1f, p: AccentPalette = LocalPalette.current): Brush {
    val a = alphaScale.coerceIn(0f, 1f)
    return Brush.horizontalGradient(listOf(p.start.copy(a), p.middle.copy(a), p.end.copy(a)))
}

internal enum class GlassStyle { Clear, Frosted, Chrome, Tinted }

internal class GlassCamera {
    var frame by mutableStateOf<BitmapShader?>(null)
    var frameVersion by mutableIntStateOf(0)
    var thumbnail by mutableStateOf<ImageBitmap?>(null)
    var origin by mutableStateOf(Offset.Zero)
    var bounds by mutableStateOf(IntSize.Zero)
    var paused by mutableStateOf(false)
    private var activeBitmap: Bitmap? = null

    fun setActiveBitmap(bitmap: Bitmap?) {
        activeBitmap = bitmap
    }

    /** Copies the current 160x214 preview frame so double-buffering never overwrites saved look cards. */
    fun snapshotThumbnail(): ImageBitmap? {
        val src = activeBitmap ?: return null
        return runCatching {
            val copy = src.copy(Bitmap.Config.ARGB_8888, false)
            copy?.asImageBitmap()
        }.getOrNull()
    }

    // Positions and surface bounds use window pixels. Only the main thread
    // updates this registry, independently of the camera frame clock.
    val surfaces = mutableMapOf<Any, androidx.compose.ui.geometry.Rect>()
    var thumbnailReaders = 0
    var dockReaders = 0
    var ambient by mutableStateOf<BitmapShader?>(null)
    var idlePowerSave by mutableStateOf(false)
    var heavySheetOpen by mutableStateOf(false)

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

private const val SampleWidth = 160
private const val SampleHeight = 214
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
        // A diffuse colour field, never a second detailed viewfinder.
        val swatches = Array(2) { createBitmap(8, 6) }
        val tints = swatches.map { it.clampedShader() }
        val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
        val destination = android.graphics.Rect(0, 0, 8, 6)
        val canvases = swatches.map { android.graphics.Canvas(it) }
        var activeIndex = 0
        val copyThread = android.os.HandlerThread("PrismGlassCopy").apply { start() }
        val callback = Handler(copyThread.looper)
        val loc = IntArray(2)
        try {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                view.getLocationInWindow(loc)
                target.origin = Offset(loc[0].toFloat(), loc[1].toFloat())
                target.bounds = IntSize(view.width, view.height)
                try {
                    while (isActive) {
                        val surface = view.holder.surface
                        if (target.paused) {
                            delay(120)
                            continue
                        }
                        val detail = target.needsFrame()
                        val tintOnly = !detail && target.dockReaders > 0
                        if (!detail && !tintOnly) {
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
                            val back = if (tintOnly) swatches[nextIndex] else bitmaps[nextIndex]
                            val needDockTint = detail && target.dockReaders > 0
                            val ok = withContext(Dispatchers.Default) {
                                val copied = withTimeoutOrNull(350L) {
                                    suspendCancellableCoroutine<Boolean> { cont ->
                                        try {
                                            PixelCopy.request(
                                                surface,
                                                back,
                                                { result -> if (cont.isActive) cont.resume(result == PixelCopy.SUCCESS) },
                                                callback
                                            )
                                        } catch (_: Throwable) {
                                            if (cont.isActive) cont.resume(false)
                                        }
                                    }
                                } ?: false
                                if (copied && needDockTint) {
                                    canvases[nextIndex].drawBitmap(back, null, destination, paint)
                                }
                                copied
                            }
                            if (ok) {
                                activeIndex = nextIndex
                                if (target.origin != nextOrigin) target.origin = nextOrigin
                                if (target.bounds != nextBounds) target.bounds = nextBounds
                                if (detail) {
                                    target.frame = shaders[activeIndex]
                                    target.setActiveBitmap(bitmaps[activeIndex])
                                    target.thumbnail = imageBitmaps[activeIndex]
                                    target.frameVersion++
                                } else {
                                    target.frame = null
                                    target.setActiveBitmap(null)
                                    target.thumbnail = null
                                }
                                if (target.dockReaders > 0) target.ambient = tints[activeIndex]
                            }
                        } else {
                            target.frame = null
                            target.setActiveBitmap(null)
                            target.thumbnail = null
                        }
                        delay(if (tintOnly) 140 else if (target.idlePowerSave) 240 else if (target.heavySheetOpen) 240 else 60)
                    }
                } finally {
                    // Only clear transient frames on pause/stop; keep copyThread alive for resume!
                    target.ambient = null
                    target.frame = null
                    target.setActiveBitmap(null)
                    target.thumbnail = null
                }
            }
        } finally {
            copyThread.quitSafely()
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
        if (camera == null) return@LaunchedEffect
        // Let the GPU LUT rebake and pipeline switch complete before snapshotting so the previous look never bleeds in.
        delay(450)
        val baseline = camera.frameVersion
        val fresh = snapshotFlow { camera.frameVersion to camera.thumbnail }
            .first { (v, bmp) -> v > baseline && bmp != null }
        result.value = camera.snapshotThumbnail() ?: fresh.second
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
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 480f),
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
    dock: Boolean = false,
    elevation: Dp = 6.dp
): Modifier {
    val palette = LocalPalette.current
    val position = remember { mutableStateOf(Offset.Zero) }
    val lens = remember { lazy { RuntimeShader(LiquidLens) } }
    val shaderBrush = remember { lazy { ShaderBrush(lens.value) } }
    val rim = if (selected) Modifier.border(1.3.dp, prismGlassBorderBrush(0.95f), shape) else Modifier
    val reflection = source.takeIf { dock }
    DisposableEffect(reflection) {
        if (reflection != null) reflection.dockReaders++
        onDispose { if (reflection != null) reflection.dockReaders-- }
    }
    val provider = source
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
        val radii = if (shape is CornerBasedShape) {
            val ltr = layoutDirection == LayoutDirection.Ltr
            val tl = shape.topStart.toPx(size, this)
            val tr = shape.topEnd.toPx(size, this)
            val br = shape.bottomEnd.toPx(size, this)
            val bl = shape.bottomStart.toPx(size, this)
            floatArrayOf(
                (if (ltr) tl else tr).coerceIn(0f, maxRadius),
                (if (ltr) tr else tl).coerceIn(0f, maxRadius),
                (if (ltr) br else bl).coerceIn(0f, maxRadius),
                (if (ltr) bl else br).coerceIn(0f, maxRadius)
            )
        } else {
            val rect = (outline as? Outline.Rounded)?.roundRect
            floatArrayOf(
                (rect?.topLeftCornerRadius?.x ?: 0f).coerceIn(0f, maxRadius),
                (rect?.topRightCornerRadius?.x ?: 0f).coerceIn(0f, maxRadius),
                (rect?.bottomRightCornerRadius?.x ?: 0f).coerceIn(0f, maxRadius),
                (rect?.bottomLeftCornerRadius?.x ?: 0f).coerceIn(0f, maxRadius)
            )
        }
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
        val fallbackStroke = Stroke(width = 1.dp.toPx())
        val shadowStroke = if (elevation > 0.dp) Stroke(width = (elevation.toPx() * 0.45f).coerceAtMost(4.dp.toPx())) else null
        val studioFallback = android.graphics.LinearGradient(
            0f, 0f, 0f, size.height.coerceAtLeast(1f),
            intArrayOf(0xFF1E1F22.toInt(), 0xFF111215.toInt()),
            null, Shader.TileMode.CLAMP
        )
        val blurPx = when (style) {
            GlassStyle.Clear -> 4.5.dp.toPx()
            GlassStyle.Frosted -> 10.dp.toPx()
            GlassStyle.Chrome -> 2.dp.toPx()
            GlassStyle.Tinted -> 3.dp.toPx()
        }
        val refractionHeightPx = minOf(
            when (style) {
                GlassStyle.Frosted -> 22.dp.toPx()
                GlassStyle.Chrome -> 10.dp.toPx()
                GlassStyle.Clear, GlassStyle.Tinted -> 12.dp.toPx()
            },
            size.minDimension * 0.46f
        ).coerceAtLeast(1f)
        val refractionAmountPx = when (style) {
            GlassStyle.Clear -> -14.dp.toPx()
            GlassStyle.Frosted -> -18.dp.toPx()
            GlassStyle.Chrome -> -8.dp.toPx()
            GlassStyle.Tinted -> -8.dp.toPx()
        }
        val modeValue = when (style) {
            GlassStyle.Clear -> 0f
            GlassStyle.Frosted -> 1f
            GlassStyle.Chrome -> 2f
            GlassStyle.Tinted -> 3f
        }
        val selectedFillBrush = if (selected) {
            Brush.linearGradient(
                colors = listOf(
                    palette.start.copy(alpha = 0.22f),
                    palette.middle.copy(alpha = 0.14f),
                    palette.end.copy(alpha = 0.19f)
                ),
                start = Offset.Zero,
                end = Offset(size.width, size.height)
            )
        } else null
        val selectedColorKey = palette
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
                val ambient = reflection?.ambient
                val frame = camera?.frame
                val bounds = camera?.bounds ?: IntSize.Zero
                val live = version > 0 && frame != null && bounds.width > 0 && bounds.height > 0
                val useAmbient = !live && ambient != null
                val anchor = camera?.origin ?: Offset.Zero
                val origin = if (live) position.value - anchor else position.value
                val shader = lens.value
                shader.setInputShader(
                    "content",
                    when {
                        live -> frame!!
                        useAmbient -> ambient!!
                        else -> studioFallback
                    }
                )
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
                shader.setFloatUniform("hasLive", when { live -> 1f; useAmbient -> 2f; else -> 0f })
                shader.setFloatUniform("materialMode", modeValue)
                shader.setFloatUniform("tintColor", tint.red, tint.green, tint.blue, tint.alpha)
                shader.setFloatUniform("press", pressProgress().coerceIn(0f, 1f))
                val pPos = pressOffset ?: Offset(size.width * 0.5f, size.height * 0.5f)
                shader.setFloatUniform("pressPos", pPos.x, pPos.y)
                drawOutline(outline, shaderBrush.value)
            }
            if (selectedFillBrush != null && selectedColorKey == palette) {
                drawOutline(outline, selectedFillBrush)
            } else if (selected) {
                drawOutline(
                    outline,
                    Brush.linearGradient(
                        colors = listOf(
                            palette.start.copy(alpha = 0.22f),
                            palette.middle.copy(alpha = 0.14f),
                            palette.end.copy(alpha = 0.19f)
                        ),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height)
                    )
                )
            }
        }
    }.then(rim)
}

internal data class LiquidSegmentItem(
    val label: String,
    val testTag: String,
    val caption: String? = null,
    val contentDescription: String? = null,
    val hintTitle: String? = null,
    val hintDetail: String? = null,
    val onClick: () -> Unit
)

// The resting selection is painted below the labels. During motion a padded
// layer lets the refracting capsule expand past both ends of the navigation bar.
private const val SegmentOptics = """
uniform shader track;
uniform float2 center;
uniform float2 halfExtent;
uniform float2 trackSize;
uniform float inset;
uniform float press;
uniform float density;
uniform float drift;

half4 main(float2 xy) {
    half4 background = track.eval(xy);
    float2 local = xy - center;
    float radius = min(halfExtent.y, halfExtent.x);
    float2 spine = float2(clamp(local.x, radius-halfExtent.x, halfExtent.x-radius), 0.0);
    float2 radial = local - spine;
    float dist = length(radial);
    float sd = dist - radius;
    float2 shadowDelta = radial - float2(0.0, density * 2.5 * press);
    float shadow = press * 0.32 * (1.0 - smoothstep(0.0, 7.0*density, length(shadowDelta)-radius));
    half4 under = mix(background, half4(0,0,0,1), shadow);
    if (sd > 1.0) return under;

    float2 normal = radial / max(0.001, dist);
    float slope = saturate(dist / max(radius, 1.0));
    float bend = 1.0 - sqrt(max(0.0, 1.0 - slope*slope));
    float2 uv = xy - local * (0.095 * press)
        - normal * bend * min(11.0*density, radius*.52) * press;
    float2 border = float2(inset + density * 1.5);
    uv = clamp(uv, border, trackSize + 2.0 * inset - border);
    half4 image = track.eval(uv);
    float2 fringe = normal * bend * density * 1.15 * press;
    image.r = track.eval(uv + fringe).r;
    image.b = track.eval(uv - fringe).b;
    // Only glass outside the curved track needs an independent backing.
    half3 base = image.rgb + (1.0 - image.a) * half3(0.085,0.095,0.12);
    float light = dot(normal, normalize(float2(-0.62 + drift*.8, -0.9)));
    float glint = pow(abs(light), 5.0);
    float rim = smoothstep(-1.25*density, -0.16*density, sd);
    float caustic = pow(slope, 6.0) * (0.04 + glint*.19);
    float lift = 0.08 + 0.065 * saturate(-local.y / radius);
    half3 rgb = mix(base, half3(0.80,0.89,1.0), lift);
    rgb += half3((0.19 + glint*.72)*rim + caustic);
    half4 glass = half4(saturate(rgb), 1.0);
    return mix(background, mix(glass, under, smoothstep(-0.7,0.7,sd)), press);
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
    onDoubleTap: ((Int) -> Unit)? = null,
    pulseOnTap: Boolean = (role == Role.Tab),
    showDotDividers: Boolean = false,
    enabled: Boolean = true
) {
    if (items.isEmpty()) return
    val count = items.size
    val palette = LocalPalette.current
    val selectedSlot = selectedIndex.coerceIn(items.indices)
    val currentItems by rememberUpdatedState(items)
    val doubleTap by rememberUpdatedState(onDoubleTap)
    val haptics = LocalCaptureHaptics.current
    val tooltip = LocalObsidianTooltip.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val hardware = LocalView.current.isHardwareAccelerated
    val lens = remember { lazy { RuntimeShader(SegmentOptics) } }
    var finger by remember(count, enabled, rtl) { mutableStateOf<Float?>(null) }
    // A tap slides once. Only a sustained press or horizontal drag lifts the lens.
    var moving by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }
    var tooltipShown by remember { mutableStateOf(false) }
    val touching = finger != null
    LaunchedEffect(touching) {
        if (touching) {
            delay(125)
            held = true
        }
    }
    LaunchedEffect(touching, moving, finger) {
        val heldSlot = finger?.roundToInt()?.coerceIn(0, count - 1) ?: return@LaunchedEffect
        if (touching && !moving && tooltip != null) {
            val item = currentItems[heldSlot]
            val title = item.hintTitle
            val detail = item.hintDetail
            if (title != null && detail != null) {
                delay(1_200L)
                tooltipShown = true
                haptics.detent()
                tooltip.show(title, detail)
            }
        }
    }
    val tracking = touching && (held || moving)
    val target = if (tracking) finger ?: selectedSlot.toFloat() else selectedSlot.toFloat()
    val highlighted = target.roundToInt().coerceIn(items.indices)
    val travel by animateFloatAsState(target, spring(if (tracking) 1f else 0.80f, if (tracking) 1750f else 560f), label = "lensCenter")
    // A direct tab change or lens switch lifts once with the refractive lens droplet.
    var pulse by remember { mutableStateOf(false) }
    var previousSlot by remember { mutableIntStateOf(selectedSlot) }
    LaunchedEffect(selectedSlot, pulseOnTap) {
        pulse = previousSlot != selectedSlot && pulseOnTap && hardware
        previousSlot = selectedSlot
        if (pulse) delay(112)
        pulse = false
    }
    val raised = tracking || pulse
    val lift by animateFloatAsState(if (raised) 1f else 0f, spring(1f, 850f), label = "lensLift")
    val spread by animateFloatAsState(if (raised) 1f else 0f, spring(1f, 510f), label = "lensWidth")
    val touch = if (!enabled) Modifier else Modifier.pointerInput(count, rtl) {
        var lastSlot = -1
        var lastUp = 0L
        awaitEachGesture {
            val down = awaitFirstDown(pass = PointerEventPass.Initial)
            down.consume()
            val step = size.width.toFloat() / count
            fun slot(x: Float) = ((if (rtl) size.width - x else x) / step - 0.5f)
                .coerceIn(-0.14f, count - 0.86f)
            var active = slot(down.position.x).roundToInt().coerceIn(0, count - 1)
            finger = active.toFloat()
            moving = false
            tooltipShown = false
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
                        if (!tooltipShown && point.y in -margin..size.height + margin) {
                            val reset = doubleTap
                            val tap = !moving && change.uptimeMillis - down.uptimeMillis < viewConfiguration.longPressTimeoutMillis
                            if (reset != null && tap && lastSlot == active &&
                                down.uptimeMillis - lastUp in 0..viewConfiguration.doubleTapTimeoutMillis) {
                                lastSlot = -1
                                haptics.selection()
                                reset(active)
                            } else {
                                lastSlot = if (tap) active else -1
                                lastUp = change.uptimeMillis
                                currentItems[active].onClick()
                            }
                        } else lastSlot = -1
                        break
                    }
                }
            } finally {
                moving = false
                held = false
                tooltipShown = false
                finger = null
            }
        }
    }
    val track = if (glassStyle != null) {
        Modifier.glass(CircleShape, style = glassStyle, dock = true, elevation = 4.dp)
    } else {
        Modifier
            .background(Color.Black.copy(alpha = 0.28f), CircleShape)
            .border(0.5.dp, Color.White.copy(alpha = 0.12f), CircleShape)
    }
    val opticalLayer = rememberGraphicsLayer()
    val restFillStops = remember(palette) {
        listOf(palette.start.copy(alpha = 0.30f), palette.middle.copy(alpha = 0.20f), palette.end.copy(alpha = 0.26f))
    }
    val restBorderStops = remember(palette) {
        listOf(palette.start.copy(alpha = 0.88f), palette.middle.copy(alpha = 0.74f), palette.end.copy(alpha = 0.84f))
    }
    Box(modifier.height(height).then(touch).drawWithContent {
        val pressure = lift.coerceIn(0f, 1f)
        if (!hardware || pressure < .001f || size.minDimension <= 1f) {
            drawContent()
            return@drawWithContent
        }

        val cell = size.width / count
        val drift = ((target - travel) * if (rtl) -1f else 1f).coerceIn(-1f, 1f)
        val stretch = abs(drift) * pressure
        val pad = 20.dp.roundToPx()
        val extent = cell * .46f + 6.dp.toPx() * spread + minOf(8.dp.toPx(), cell * .12f) * stretch
        val heightPx = size.height * .41f + 9.dp.toPx() * pressure - 2.dp.toPx() * stretch
        val x = cell * (if (rtl) count - .5f - travel else travel + .5f)
        val shader = lens.value
        shader.setFloatUniform("center", pad + x.coerceIn(cell*.46f, size.width-cell*.46f),
            pad + size.height * .5f - 1.dp.toPx() * pressure)
        shader.setFloatUniform("trackSize", size.width, size.height)
        shader.setFloatUniform("inset", pad.toFloat())
        shader.setFloatUniform("halfExtent", extent, heightPx)
        shader.setFloatUniform("press", pressure)
        shader.setFloatUniform("density", density)
        shader.setFloatUniform("drift", drift)
        opticalLayer.record(size = IntSize(size.width.toInt() + pad*2, size.height.toInt() + pad*2)) {
            translate(pad.toFloat(), pad.toFloat()) { this@drawWithContent.drawContent() }
        }
        opticalLayer.renderEffect = android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "track").asComposeRenderEffect()
        translate(-pad.toFloat(), -pad.toFloat()) { drawLayer(opticalLayer) }
    }.then(track).drawBehind {
        val cell = size.width / count
        val x = cell * (if (rtl) count - .5f - travel else travel + .5f)
        val driftAbs = abs((target - travel).coerceIn(-1f, 1f))
        val stretchX = 1f + (driftAbs * 0.14f)
        val stretchY = 1f / kotlin.math.sqrt(stretchX)
        val width = cell * .92f * stretchX
        val radius = size.height * .41f * stretchY
        if (showDotDividers && count > 1) {
            val cy = size.height * 0.5f
            val dotR = 1.1.dp.toPx()
            val dotGap = 2.4.dp.toPx()
            for (i in 1 until count) {
                val bx = cell * i
                val clearance = ((abs(bx - x) - width * 0.42f) / (cell * 0.25f)).coerceIn(0f, 1f)
                val alpha = 0.28f * clearance
                if (alpha > 0.01f) {
                    drawCircle(Color.White.copy(alpha = alpha), dotR, Offset(bx - dotGap * 0.5f, cy))
                    drawCircle(Color.White.copy(alpha = alpha), dotR, Offset(bx + dotGap * 0.5f, cy))
                }
            }
        }
        val resting = if (hardware) 1f - lift.coerceIn(0f, 1f) else 1f
        if (resting > 0.005f) {
            val left = (x - width / 2f).coerceIn(2.dp.toPx(), (size.width - width - 2.dp.toPx()).coerceAtLeast(2.dp.toPx()))
            val top = size.height / 2f - radius
            val pillSize = androidx.compose.ui.geometry.Size(width.coerceAtMost(size.width - 4.dp.toPx()), radius * 2f)
            val corner = androidx.compose.ui.geometry.CornerRadius(radius)
            val startPt = Offset(left, top)
            val endPt = Offset(left + width, top + pillSize.height)
            drawRoundRect(
                brush = Brush.linearGradient(colors = restFillStops, start = startPt, end = endPt),
                topLeft = startPt,
                size = pillSize,
                cornerRadius = corner,
                alpha = resting
            )
            drawRoundRect(
                brush = Brush.linearGradient(colors = restBorderStops, start = startPt, end = endPt),
                topLeft = startPt,
                size = pillSize,
                cornerRadius = corner,
                alpha = resting,
                style = Stroke(width = 1.0.dp.toPx())
            )
        }
    }.selectableGroup()) {
        Row(Modifier.fillMaxSize()) {
            items.forEachIndexed { index, item ->
                val active = index == highlighted
                Box(Modifier.weight(1f).fillMaxHeight().testTag(item.testTag)
                    .then(item.contentDescription?.let { desc -> Modifier.semantics { contentDescription = desc } } ?: Modifier)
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
