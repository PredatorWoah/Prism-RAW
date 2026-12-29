package com.rawr.camera.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Shader
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import kotlin.math.hypot

/**
 * Procedural tileable Leica vulcanite / pebble-leatherette camera-body texture.
 * Generated once deterministically into a 128x128 ARGB bitmap and reused as a
 * repeated [ShaderBrush] so every chrome area gets physical grain with zero
 * per-frame allocations.
 */
internal object CameraBodyTexture {
    private const val SIZE = 128
    private const val CELLS = 22

    private data class Seed(val x: Float, val y: Float, val shade: Float)

    private val seeds: Array<Seed> by lazy {
        var state = 0x5A17C931
        fun nextFloat(): Float {
            state = state xor (state shl 13)
            state = state xor (state ushr 17)
            state = state xor (state shl 5)
            return ((state ushr 1) and 0xFFFFFF) / 16777216f
        }
        val out = ArrayList<Seed>(CELLS * CELLS)
        val cell = SIZE.toFloat() / CELLS
        for (cy in 0 until CELLS) {
            for (cx in 0 until CELLS) {
                // Jittered grid keeps pebbles tightly packed like vulcanite leatherette.
                val px = (cx + 0.18f + nextFloat() * 0.64f) * cell
                val py = (cy + 0.18f + nextFloat() * 0.64f) * cell
                val shade = (nextFloat() - 0.5f) * 0.18f
                out.add(Seed(px, py, shade))
            }
        }
        out.toTypedArray()
    }

    private val tileBitmap: Bitmap by lazy {
        val pixels = IntArray(SIZE * SIZE)
        val cell = SIZE.toFloat() / CELLS
        val grid = Array(CELLS * CELLS) { seeds[it] }
        val heights = FloatArray(SIZE * SIZE)

        for (y in 0 until SIZE) {
            val cy = ((y / cell).toInt()).coerceIn(0, CELLS - 1)
            for (x in 0 until SIZE) {
                val cx = ((x / cell).toInt()).coerceIn(0, CELLS - 1)
                var d1 = Float.MAX_VALUE
                var d2 = Float.MAX_VALUE
                var s1 = 0f
                for (oy in -1..1) {
                    val ny = (cy + oy + CELLS) % CELLS
                    for (ox in -1..1) {
                        val nx = (cx + ox + CELLS) % CELLS
                        val s = grid[ny * CELLS + nx]
                        var dx = x - s.x
                        var dy = y - s.y
                        if (dx > SIZE * 0.5f) dx -= SIZE
                        else if (dx < -SIZE * 0.5f) dx += SIZE
                        if (dy > SIZE * 0.5f) dy -= SIZE
                        else if (dy < -SIZE * 0.5f) dy += SIZE
                        val dist = hypot(dx, dy)
                        if (dist < d1) {
                            d2 = d1
                            d1 = dist
                            s1 = s.shade
                        } else if (dist < d2) {
                            d2 = dist
                        }
                    }
                }
                // Rounded pebble height: sharp crevices where d2 - d1 -> 0, plump dome in center.
                val edge = ((d2 - d1) / (cell * 0.58f)).coerceIn(0f, 1f)
                val dome = (1f - (d1 / (cell * 0.72f)).coerceIn(0f, 1f))
                heights[y * SIZE + x] = (edge * 0.72f + dome * 0.28f + s1 * 0.45f).coerceIn(0f, 1f)
            }
        }

        // Directional top-left studio lighting across the heightfield for tactile bump depth.
        val lx = -0.58f
        val ly = -0.66f
        val lz = 0.48f
        for (y in 0 until SIZE) {
            val yUp = (y - 1 + SIZE) % SIZE
            val yDn = (y + 1) % SIZE
            for (x in 0 until SIZE) {
                val xLt = (x - 1 + SIZE) % SIZE
                val xRt = (x + 1) % SIZE
                val h = heights[y * SIZE + x]
                val dx = (heights[y * SIZE + xRt] - heights[y * SIZE + xLt]) * 2.1f
                val dy = (heights[yDn * SIZE + x] - heights[yUp * SIZE + x]) * 2.1f
                val nz = 1f
                val invLen = 1f / kotlin.math.sqrt(dx * dx + dy * dy + nz * nz)
                val dot = ((-dx * lx - dy * ly + nz * lz) * invLen).coerceIn(0f, 1f)
                val spec = (dot * dot * dot * dot * 0.42f)

                // Deep crevice (#06070A) -> vulcanite midtone (#0C0E13) -> specular crest (#22252E).
                val t = (h * 0.62f + dot * 0.28f + spec).coerceIn(0f, 1f)
                val r = (6f + t * 28f).toInt().coerceIn(0, 255)
                val g = (7f + t * 30f).toInt().coerceIn(0, 255)
                val b = (10f + t * 36f).toInt().coerceIn(0, 255)
                pixels[y * SIZE + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        Bitmap.createBitmap(pixels, SIZE, SIZE, Bitmap.Config.ARGB_8888)
    }

    val brush: ShaderBrush by lazy {
        ShaderBrush(BitmapShader(tileBitmap, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT))
    }
}

/**
 * Paints the seamless Leica vulcanite / pebble-leatherette camera-body texture behind a node.
 */
internal fun Modifier.cameraBodySurface(
    alpha: Float = 1f,
    darkTint: Color = Color.Transparent
): Modifier = drawBehind {
    drawRect(brush = CameraBodyTexture.brush, alpha = alpha)
    if (darkTint.alpha > 0f) {
        drawRect(color = darkTint)
    }
}
