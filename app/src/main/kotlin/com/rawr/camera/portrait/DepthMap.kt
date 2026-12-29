package com.rawr.camera.portrait

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/** Display-oriented relative inverse depth. A larger value is closer to the camera. */
internal class DepthMap(val width: Int, val height: Int, val values: FloatArray) {
    init {
        require(width > 0 && height > 0 && values.size == width * height)
    }

    fun at(x: Float, y: Float): Float {
        val column = (x.coerceIn(0f, 1f) * width).toInt().coerceAtMost(width - 1)
        val row = (y.coerceIn(0f, 1f) * height).toInt().coerceAtMost(height - 1)
        return values[row * width + column]
    }

    companion object {
        fun normalize(raw: FloatArray): FloatArray {
            require(raw.isNotEmpty() && raw.all { it.isFinite() }) { "Invalid depth prediction" }
            val sorted = raw.sortedArray()
            val trim = raw.size / 100
            val low = sorted[trim]
            val range = sorted[sorted.lastIndex - trim] - low
            require(range > 1e-6f) { "No depth separation found" }
            return FloatArray(raw.size) { ((raw[it] - low) / range).coerceIn(0f, 1f) }
        }

        // Joint bilateral upsampling uses the actual picture as the edge guide.
        // The network's 256-square field is stretched back to the original aspect.
        fun refine(raw: FloatArray, side: Int, guide: IntArray, width: Int, height: Int): DepthMap {
            require(side >= 2 && raw.size == side * side && guide.size == width * height)
            val z = normalize(raw)
            val colors = IntArray(side * side) { i ->
                val x = ((i % side + .5f) * width / side).toInt().coerceAtMost(width - 1)
                val y = ((i / side + .5f) * height / side).toInt().coerceAtMost(height - 1)
                guide[y * width + x]
            }
            val weights = FloatArray(766) { exp(-it * it / 7200f) }
            val output = FloatArray(guide.size)
            for (y in 0 until height) {
                val v = (y + .5f) * side / height - .5f
                val cy = (v + .5f).toInt()
                for (x in 0 until width) {
                    val u = (x + .5f) * side / width - .5f
                    val cx = (u + .5f).toInt()
                    val target = guide[y * width + x]
                    var sum = 0f
                    var mass = 0f
                    for (j in max(0, cy-1)..min(side-1, cy+1)) {
                        for (i in max(0, cx-1)..min(side-1, cx+1)) {
                            val index = j * side + i
                            val rgb = colors[index]
                            val delta = kotlin.math.abs((target shr 16 and 255) - (rgb shr 16 and 255)) +
                                kotlin.math.abs((target shr 8 and 255) - (rgb shr 8 and 255)) +
                                kotlin.math.abs((target and 255) - (rgb and 255))
                            val radius = (u-i)*(u-i) + (v-j)*(v-j)
                            val w = (.002f + weights[delta]) / ((.4f + radius) * (.4f + radius))
                            sum += w * z[index]
                            mass += w
                        }
                    }
                    output[y * width + x] = sum / mass
                }
            }
            return DepthMap(width, height, output)
        }
    }
}
