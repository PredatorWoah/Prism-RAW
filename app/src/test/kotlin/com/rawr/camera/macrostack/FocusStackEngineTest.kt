package com.rawr.camera.macrostack

import com.rawr.camera.macrostack.fusion.GrayImage
import com.rawr.camera.macrostack.fusion.Parallel
import com.rawr.camera.macrostack.fusion.StackFusion
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FocusStackEngineTest {
    @Test fun planGeneratesOrderedClampedSteps() {
        val plan = FocusStackPlan(nearNormalized = 0.8f, farNormalized = 0.2f, frames = 5)
        val steps = plan.normalizedSteps()
        assertEquals(5, steps.size)
        assertEquals(0.2f, steps.first(), 1e-4f)
        assertEquals(0.8f, steps.last(), 1e-4f)
        for (i in 1 until steps.size) {
            assertTrue(steps[i] >= steps[i - 1])
        }
        val clamped = FocusStackPlan(nearNormalized = -0.3f, farNormalized = 1.4f, frames = 3).normalizedSteps()
        assertEquals(listOf(0f, 0.5f, 1f), clamped)
    }

    @Test fun depthMapAndPyramidFuseBothHalvesSharp() {
        val w = 160
        val h = 120
        val frames = List(5) { idx ->
            val focusLeft = idx < 2
            val focusRight = idx >= 3
            val shiftX = idx - 2 // slight simulated breathing / handshake shift
            val rgb = IntArray(w * h)
            for (y in 0 until h) {
                for (x in 0 until w) {
                    val sx = (x - shiftX).coerceIn(0, w - 1)
                    val sharp = (sx < w / 2 && focusLeft) || (sx >= w / 2 && focusRight)
                    val base = if (sharp) {
                        val pattern = sin(sx * 0.85) * sin(y * 0.85)
                        (128.0 + 100.0 * pattern).toInt().coerceIn(0, 255)
                    } else {
                        128
                    }
                    rgb[y * w + x] = (0xFF shl 24) or (base shl 16) or (base shl 8) or base
                }
            }
            SyntheticFrame(w, h, rgb)
        }
        val parallel = Parallel(2)
        for (method in listOf(StackFusion.Method.DEPTH_MAP, StackFusion.Method.PYRAMID)) {
            val result = StackFusion(parallel).run(
                frames = frames,
                listener = object : StackFusion.Listener {},
                method = method
            )
            val out = result.image
            val leftEnergy = regionGradient(out.pixels, out.width, out.height, 8, out.width / 2 - 12)
            val rightEnergy = regionGradient(out.pixels, out.width, out.height, out.width / 2 + 12, out.width - 8)
            assertTrue(leftEnergy > 20.0, "Left half should be sharp for $method (energy=$leftEnergy)")
            assertTrue(rightEnergy > 20.0, "Right half should be sharp for $method (energy=$rightEnergy)")
        }
    }

    private fun regionGradient(px: IntArray, w: Int, h: Int, x0: Int, x1: Int): Double {
        var sum = 0.0
        var count = 0
        for (y in 8 until h - 8) {
            for (x in x0 until x1 - 1) {
                val c0 = px[y * w + x] and 0xFF
                val c1 = px[y * w + x + 1] and 0xFF
                sum += abs(c1 - c0)
                count++
            }
        }
        return if (count > 0) sum / count else 0.0
    }

    private class SyntheticFrame(
        private val w: Int,
        private val h: Int,
        private val px: IntArray
    ) : StackFusion.Frame {
        override fun loadSmall(): GrayImage =
            GrayImage(w, h, FloatArray(w * h) { (px[it] and 0xFF).toFloat() })

        override fun openFull(sampleSize: Int): StackFusion.FullFrame =
            object : StackFusion.FullFrame {
                override val width: Int = w
                override val height: Int = h
                override fun readRows(y: Int, count: Int, dst: IntArray) {
                    val safeY = y.coerceIn(0, h - 1)
                    val safeCount = count.coerceIn(0, h - safeY)
                    if (safeCount > 0) System.arraycopy(px, safeY * w, dst, 0, safeCount * w)
                }
                override fun close() = Unit
            }
    }
}
