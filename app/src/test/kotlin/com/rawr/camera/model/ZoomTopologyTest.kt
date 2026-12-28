package com.rawr.camera.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZoomTopologyTest {
    private val uw = PhysicalLensGroup("uw", "0.6x", listOf(LensCapability("UW", "0.6x")))
    private val main = PhysicalLensGroup(
        "main",
        "1x",
        listOf(LensCapability("1x", "1x"), LensCapability("H1x", "50 MP"))
    )
    private val tele = PhysicalLensGroup(
        "tele",
        "3.5x",
        listOf(LensCapability("3.5x", "3.5x"), LensCapability("H3.5x", "50 MP"))
    )
    private val anchors = ZoomTopology.anchors(
        groups = listOf(tele, uw, main),
        selectedLensId = "H1x",
        profileId = "vivo_x300_pro_v2514",
        preferredVariants = mapOf("main" to "H1x", "tele" to "H3.5x")
    )

    @Test
    fun anchorsSortOpticalAscendingAndExcludeSelfie() {
        val self = PhysicalLensGroup("self", "SELF", listOf(LensCapability("SELF", "Front")))
        val list = ZoomTopology.anchors(listOf(self, tele, main, uw), "1x", "", emptyMap())
        assertEquals(listOf(0.6f, 1.0f, 3.5f), list.map { it.baseZoom })
    }

    @Test
    fun preservesHighResVariantAndZeroDigitalCropAtOpticalStops() {
        val res1 = ZoomTopology.resolve(1.0f, anchors, "H1x")
        assertEquals("H1x", res1.lensId)
        assertEquals(1.0f, res1.digitalFactor, 0.001f)
        assertFalse(res1.isDigitalCrop)

        val resTele = ZoomTopology.resolve(3.5f, anchors, "H1x")
        assertEquals("H3.5x", resTele.lensId)
        assertEquals(1.0f, resTele.digitalFactor, 0.001f)
        assertFalse(resTele.isDigitalCrop)
    }

    @Test
    fun mapsUpTo20xHonestDigitalCropOnTele() {
        val res2 = ZoomTopology.resolve(2.0f, anchors, "H1x")
        assertEquals("H1x", res2.lensId)
        assertEquals(2.0f, res2.digitalFactor, 0.01f)
        assertTrue(res2.isDigitalCrop)

        val res20 = ZoomTopology.resolve(20.0f, anchors, "H1x")
        assertEquals("H3.5x", res20.lensId)
        assertEquals(20f / 3.5f, res20.digitalFactor, 0.02f)
        assertEquals(20.0f, res20.totalZoom, 0.05f)
    }

    @Test
    fun clampsBelowMinAndAboveMax() {
        val low = ZoomTopology.resolve(0.2f, anchors, "1x")
        assertEquals("UW", low.lensId)
        assertEquals(1.0f, low.digitalFactor, 0.001f)

        val high = ZoomTopology.resolve(50.0f, anchors, "H3.5x")
        assertEquals(20.0f, high.totalZoom, 0.05f)
    }

    @Test
    fun presetsIncludeOpticalAndMilestones() {
        assertEquals(listOf(0.6f, 1.0f, 2.0f, 3.5f, 5.0f, 10.0f, 20.0f), ZoomTopology.presets(anchors))
        assertEquals("0.6×", ZoomTopology.formatZoom(0.6f))
        assertEquals("1×", ZoomTopology.formatZoom(1.0f))
        assertEquals("3.5×", ZoomTopology.formatZoom(3.5f))
        assertEquals("20×", ZoomTopology.formatZoom(20.0f))
    }

    @Test
    fun barStopsAdaptToTelephotoNonTelephotoAndHardwareIsz() {
        // vivo X300 Pro (V2514): no verified 7x hardware ISZ -> omits 7x.
        assertEquals(listOf(0.6f, 1.0f, 2.0f, 3.5f, 5.0f, 10.0f), ZoomTopology.barStops(anchors))

        // vivo X300 Global (V2515): native 3x tele.
        val v2515Tele = PhysicalLensGroup("tele", "3x", listOf(LensCapability("3x", "3x")))
        val v2515Anchors = ZoomTopology.anchors(listOf(uw, main, v2515Tele), "1x", "vivo_x300", emptyMap())
        assertEquals(listOf(0.6f, 1.0f, 2.0f, 3.0f, 5.0f, 10.0f), ZoomTopology.barStops(v2515Anchors))

        // Dual-lens phone with no optical tele: substitutes 3x.
        val dualAnchors = ZoomTopology.anchors(listOf(uw, main), "1x", "generic", emptyMap())
        assertEquals(listOf(0.6f, 1.0f, 2.0f, 3.0f, 5.0f, 10.0f), ZoomTopology.barStops(dualAnchors))

        // Device with verified hardware 7x ISZ route (e.g. Z170): includes 7x and flags resolution.
        val isz7 = PhysicalLensGroup("isz7", "Z170", listOf(LensCapability("Z170", "7x ISZ")))
        val iszAnchors = ZoomTopology.anchors(listOf(uw, main, tele, isz7), "1x", "vivo_x300_ultra", emptyMap())
        assertEquals(listOf(0.6f, 1.0f, 2.0f, 3.5f, 5.0f, 7.0f, 10.0f), ZoomTopology.barStops(iszAnchors))
        val res7 = ZoomTopology.resolve(7.0f, iszAnchors, "1x")
        assertTrue(res7.isHardwareIsz)
        assertFalse(res7.isDigitalCrop)
    }

    @Test
    fun formatStopLabelHandlesZoomAndFocalMmModes() {
        assertEquals("0.6", ZoomTopology.formatStopLabel(0.6f, active = false, focalMm = 15, useFocalMm = false))
        assertEquals("1×", ZoomTopology.formatStopLabel(1.0f, active = true, focalMm = 24, useFocalMm = false))
        assertEquals("2", ZoomTopology.formatStopLabel(2.0f, active = false, focalMm = 48, useFocalMm = false))
        assertEquals("3.5×", ZoomTopology.formatStopLabel(3.5f, active = true, focalMm = 85, useFocalMm = false))
        assertEquals("15", ZoomTopology.formatStopLabel(0.6f, active = false, focalMm = 15, useFocalMm = true))
        assertEquals("24mm", ZoomTopology.formatStopLabel(1.0f, active = true, focalMm = 24, useFocalMm = true))
        assertEquals("48", ZoomTopology.formatStopLabel(2.0f, active = false, focalMm = 48, useFocalMm = true))
    }
}
