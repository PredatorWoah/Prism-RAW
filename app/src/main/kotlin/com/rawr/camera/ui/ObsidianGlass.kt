package com.rawr.camera.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlin.coroutines.resume

internal val Sun = Color(0xFFFFD21F)
internal val LocalGlass = staticCompositionLocalOf<GlassCamera?> { null }

internal class GlassCamera {
    var frame by mutableStateOf<BitmapShader?>(null)
    var thumbnail by mutableStateOf<ImageBitmap?>(null)
    var origin by mutableStateOf(Offset.Zero)
    var bounds by mutableStateOf(IntSize.Zero)
}

private fun Bitmap.mirrored() = BitmapShader(this, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR).apply {
    setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
}

private const val Width = 180
private const val Height = 240

@Composable
internal fun GlassSource(view: SurfaceView, target: GlassCamera) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(view) {
        val listener = android.view.View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val loc = IntArray(2)
            view.getLocationInWindow(loc)
            target.origin = Offset(loc[0].toFloat(), loc[1].toFloat())
            target.bounds = IntSize(view.width, view.height)
        }
        view.addOnLayoutChangeListener(listener)
        onDispose {
            view.removeOnLayoutChangeListener(listener)
            target.frame = null
            target.thumbnail = null
        }
    }
    LaunchedEffect(view, lifecycle, target) {
        val callback = Handler(Looper.getMainLooper())
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                while (isActive) {
                    val surface = view.holder.surface
                    if (surface.isValid && view.isShown) {
                        // Backpressure: one downsample in flight. Never wait on Vulkan from the UI thread.
                        val sample = withContext(Dispatchers.Default) {
                            val bitmap = Bitmap.createBitmap(Width, Height, Bitmap.Config.ARGB_8888)
                            val ok = suspendCancellableCoroutine<Boolean> { cont ->
                                try {
                                    PixelCopy.request(surface, bitmap, { cont.resume(it == PixelCopy.SUCCESS) }, callback)
                                } catch (_: IllegalArgumentException) {
                                    cont.resume(false)
                                }
                            }
                            if (ok) bitmap else null
                        }
                        if (sample != null) {
                            target.frame = sample.mirrored()
                            target.thumbnail = sample.asImageBitmap()
                        }
                    } else {
                        target.frame = null
                        target.thumbnail = null
                    }
                    delay(80)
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
    val result = remember(key) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(camera, key) {
        delay(300)
        result.value = snapshotFlow { camera?.thumbnail }.filterNotNull().first()
    }
    return result
}

private val obsidian = Brush.linearGradient(listOf(
    Color(0xFF3C3026), Color(0xFF08090B), Color(0xFF222A39), Color.Black
))

internal fun Modifier.obsidianBackdrop() = background(obsidian)

@Composable
internal fun Modifier.glass(
    shape: Shape = RoundedCornerShape(22.dp),
    source: GlassCamera? = LocalGlass.current,
    selected: Boolean = false
): Modifier {
    val position = remember { mutableStateOf(Offset.Zero) }
    val lens = remember { lazy { RuntimeShader(LiquidLens) } }
    val rim = if (selected) Modifier.border(1.3.dp, Sun, shape) else Modifier
    return onGloballyPositioned { position.value = it.positionInWindow() }.drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val rect = (outline as? Outline.Rounded)?.roundRect
        val radii = floatArrayOf(rect?.topLeftCornerRadius?.x ?: 0f, rect?.topRightCornerRadius?.x ?: 0f,
            rect?.bottomRightCornerRadius?.x ?: 0f, rect?.bottomLeftCornerRadius?.x ?: 0f)
        val studio = android.graphics.LinearGradient(0f, 0f, 310.dp.toPx(), 680.dp.toPx(),
            intArrayOf(0xFF3C3026.toInt(), 0xFF08090B.toInt(), 0xFF222A39.toInt(), 0xFF000000.toInt()),
            null, Shader.TileMode.MIRROR)
        onDrawBehind {
            if (!drawContext.canvas.nativeCanvas.isHardwareAccelerated || size.minDimension < 1f) {
                drawOutline(outline, Color(0xE6202126))
            } else {
                val shader = lens.value
                val frame = source?.frame
                val bounds = source?.bounds ?: IntSize.Zero
                val live = frame != null && bounds.width > 0 && bounds.height > 0
                val anchor = source?.origin ?: Offset.Zero
                val origin = if (live) position.value - anchor else position.value
                shader.setInputShader("content", frame ?: studio)
                shader.setFloatUniform("size", size.width, size.height)
                shader.setFloatUniform("origin", origin.x, origin.y)
                shader.setFloatUniform("scale", if (live) Width.toFloat()/bounds.width else 1f,
                    if (live) Height.toFloat()/bounds.height else 1f)
                shader.setFloatUniform("cornerRadii", radii)
                shader.setFloatUniform("density", density)
                shader.setFloatUniform("refractionHeight", minOf(14.dp.toPx(), size.minDimension * .44f))
                shader.setFloatUniform("refractionAmount", -19.dp.toPx())
                shader.setFloatUniform("angle", 1.04f)
                drawOutline(outline, ShaderBrush(shader))
            }
        }
    }.then(rim)
}
