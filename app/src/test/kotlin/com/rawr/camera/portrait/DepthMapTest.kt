package com.rawr.camera.portrait

import org.junit.Test
import kotlin.test.*

class DepthMapTest {
    @Test fun rejectsInvalidPredictions() {
        listOf(floatArrayOf(), floatArrayOf(1f, Float.NaN), floatArrayOf(1f, 1f),
            floatArrayOf(Float.POSITIVE_INFINITY, 0f)).forEach {
            assertFailsWith<IllegalArgumentException> { DepthMap.normalize(it) }
        }
    }

    @Test fun robustRangePreservesNearToFarOrdering() {
        val values = FloatArray(100) { it.toFloat() }
        values[99] = 20000f
        val z = DepthMap.normalize(values)
        assertEquals(0f, z.first())
        assertEquals(1f, z.last())
        assertTrue(z[50] in 0.48f..0.52f)
        assertTrue(z.indices.drop(1).all { z[it] >= z[it-1] })
    }

    @Test fun handlesNonSquareGuidanceAndCornerTaps() {
        val map = DepthMap.refine(floatArrayOf(0f, 1f, 0f, 1f), 2,
            IntArray(24) { if (it % 8 < 4) 0 else 0xffffff }, 8, 3)
        assertTrue(map.at(-.1f, 0f) < .01f)
        assertTrue(map.at(1f, 1.5f) > .99f)
        assertTrue(map.at(.49f, .5f) < .01f)
        assertTrue(map.at(.51f, .5f) > .99f)
    }

    @Test fun guideRejectsBleedingAcrossSubjectBoundaries() {
        val depths = floatArrayOf(0f, 0f, 1f, 1f)
        val plain = DepthMap.refine(depths, 2, IntArray(32), 4, 8)
        val edges = DepthMap.refine(depths, 2, IntArray(32) { if (it < 16) 0 else 0xffffff }, 4, 8)
        assertTrue(edges.at(.5f,.49f) < plain.at(.5f,.49f))
        assertTrue(edges.at(.5f,.51f) > plain.at(.5f,.51f))
    }
}
