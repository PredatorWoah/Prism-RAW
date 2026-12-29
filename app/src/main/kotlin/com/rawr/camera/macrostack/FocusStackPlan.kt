package com.rawr.camera.macrostack

import com.rawr.camera.macrostack.fusion.StackFusion
import kotlin.math.abs

/**
 * Focus-bracketing plan for Prism RAW's MacroStack mode.
 *
 * Adapted from MacroStack (https://github.com/macrostackapp/macrostack, GPL-3.0).
 * [nearNormalized] and [farNormalized] use Prism RAW's normalized manual focus scale (`0f` = near, `1f` = infinity).
 */
data class FocusStackPlan(
    val nearNormalized: Float = 0.25f,
    val farNormalized: Float = 0.65f,
    val frames: Int = 10,
    val method: StackFusion.Method = StackFusion.Method.DEPTH_MAP,
    val keepFrames: Boolean = false
) {
    init {
        require(frames >= 2) { "A focus stack needs at least 2 frames" }
    }

    /** Normalized manual-focus positions from near to far, inclusive, clamped to `[0f, 1f]`. */
    fun normalizedSteps(): List<Float> {
        val a = nearNormalized.coerceIn(0f, 1f)
        val b = farNormalized.coerceIn(0f, 1f)
        val start = minOf(a, b)
        val end = maxOf(a, b)
        return List(frames) { i ->
            if (i == frames - 1) end else start + (end - start) * i / (frames - 1)
        }
    }

    val span: Float get() = abs(farNormalized.coerceIn(0f, 1f) - nearNormalized.coerceIn(0f, 1f))
}
