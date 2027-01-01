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

    @Test
    fun preservesHighResTierAcrossOpticalSwitchesForAllDeviceNamingSchemes() {
        // vivo X300 Global (V2515): H1x -> H3x and HUW
        val v2515Uw = PhysicalLensGroup("uw", "0.6x", listOf(LensCapability("UW", "UW", "4"), LensCapability("HUW", "HUW", "4")))
        val v2515Main = PhysicalLensGroup("main", "1x", listOf(LensCapability("1x", "1x", "2"), LensCapability("H1x", "H1x", "2")))
        val v2515Tele = PhysicalLensGroup("tele", "3x", listOf(LensCapability("3x", "3x", "3"), LensCapability("H3x", "H3x", "3")))
        val v2515Anchors = ZoomTopology.anchors(listOf(v2515Uw, v2515Main, v2515Tele), "H1x", "vivo_x300_global_v2515", emptyMap())
        assertEquals("H3x", ZoomTopology.resolve(3.0f, v2515Anchors, "H1x").lensId)
        assertEquals("HUW", ZoomTopology.resolve(0.6f, v2515Anchors, "H1x").lensId)

        // vivo X200 Ultra: Q35 -> Q85 and F85 -> Q35 (falls back to 50 MP high-res if 200 MP absent)
        val x200Main = PhysicalLensGroup("m", "1x", listOf(LensCapability("35", "1x", "3"), LensCapability("Q35", "Q35", "3")))
        val x200Tele = PhysicalLensGroup(
            "t", "2.4x",
            listOf(LensCapability("85", "2.4x", "5"), LensCapability("Q85", "Q85", "5"), LensCapability("F85", "F85", "5"))
        )
        val x200Anchors = ZoomTopology.anchors(listOf(x200Main, x200Tele), "Q35", "vivo_x200_ultra", emptyMap())
        assertEquals("Q85", ZoomTopology.resolve(2.4f, x200Anchors, "Q35").lensId)
        assertEquals("Q35", ZoomTopology.resolve(1.0f, x200Anchors, "F85").lensId)

        // OPPO Find X9 Ultra 200MP: 1xF -> 3xF
        val oppoMain = PhysicalLensGroup("m", "1x", listOf(LensCapability("1x", "1x", "2"), LensCapability("1xF", "1xF", "2")))
        val oppoTele = PhysicalLensGroup("t", "3x", listOf(LensCapability("3x", "3x", "4"), LensCapability("3xF", "3xF", "4")))
        val oppoAnchors = ZoomTopology.anchors(listOf(oppoMain, oppoTele), "1xF", "oppo_x9u_200mp", emptyMap())
        assertEquals("3xF", ZoomTopology.resolve(3.0f, oppoAnchors, "1xF").lensId)

        // Xiaomi 17 Ultra: 1x 50MP -> 3x 50MP
        val xmMain = PhysicalLensGroup(
            "m", "1x",
            listOf(LensCapability("1x Normal", "1x Normal", "2"), LensCapability("1x 50MP", "1x 50MP", "2"))
        )
        val xmTele = PhysicalLensGroup(
            "t", "3x",
            listOf(LensCapability("3x Normal", "3x Normal", "4"), LensCapability("3x 50MP", "3x 50MP", "4"))
        )
        val xmAnchors = ZoomTopology.anchors(listOf(xmMain, xmTele), "1x 50MP", "xiaomi_17_ultra", emptyMap())
        assertEquals("3x 50MP", ZoomTopology.resolve(3.0f, xmAnchors, "1x 50MP").lensId)
    }

    @Test fun onePlusNord5ExcludesFrontHighResAndIncludes3xBarStop() {
        val uw = PhysicalLensGroup("camera:3", "0.6×", listOf(LensCapability("0.6x", "0.6x", "3")))
        val main = PhysicalLensGroup(
            "camera:2", "1×",
            listOf(LensCapability("1x", "1x", "2"), LensCapability("H1x", "H1x", "2"))
        )
        val front = PhysicalLensGroup(
            "camera:1", "Lens variants",
            listOf(LensCapability("SELF", "SELF", "1"), LensCapability("HSELF", "HSELF", "1"))
        )
        val anchors = ZoomTopology.anchors(listOf(uw, main, front), "1x", "oneplus_nord_5", emptyMap())
        assertEquals(listOf(0.6f, 1.0f), anchors.map { it.baseZoom })
        assertEquals(listOf(0.6f, 1.0f, 2.0f, 3.0f, 5.0f, 10.0f), ZoomTopology.barStops(anchors))
        assertEquals(50, ZoomTopology.highResTier("H1x"))
        assertEquals(50, ZoomTopology.highResTier("HSELF"))
    }

    @Test fun onePlus12PromotesHardwareIszAnchorsAndExcludes32MpFront() {
        val lenses = listOf(
            LensCapability("0.6x", "0.6x", "3"),
            LensCapability("1x", "1x", "0"),
            LensCapability("H1x", "H1x", "0"),
            LensCapability("2x ISZ", "2x ISZ", "0"),
            LensCapability("3x", "3x", "4"),
            LensCapability("6x ISZ", "6x ISZ", "5", physicalCameraId = "4"),
            LensCapability("SELF", "SELF", "1"),
            LensCapability("HSELF32", "HSELF32", "1")
        )
        val groups = physicalLensGroups(lenses)
        val anchors = ZoomTopology.anchors(groups, "1x", "oneplus_12", emptyMap())
        assertEquals(listOf(0.6f, 1.0f, 2.0f, 3.0f, 6.0f), anchors.map { it.baseZoom })
        assertEquals(listOf(false, false, true, false, true), anchors.map { it.isHardwareIsz })
        assertEquals(listOf(0.6f, 1.0f, 2.0f, 3.0f, 6.0f, 10.0f), ZoomTopology.barStops(anchors))

        val res2 = ZoomTopology.resolve(2.0f, anchors, "1x")
        assertEquals("2x ISZ", res2.lensId)
        assertTrue(res2.isHardwareIsz)
        assertEquals(1.0f, res2.digitalFactor, 0.001f)

        val res6 = ZoomTopology.resolve(6.0f, anchors, "3x")
        assertEquals("6x ISZ", res6.lensId)
        assertTrue(res6.isHardwareIsz)
        assertEquals(1.0f, res6.digitalFactor, 0.001f)

        assertEquals(32, ZoomTopology.highResTier("HSELF32"))
    }
}
