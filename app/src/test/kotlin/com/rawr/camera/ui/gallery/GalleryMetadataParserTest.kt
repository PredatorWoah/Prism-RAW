package com.rawr.camera.ui.gallery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GalleryMetadataParserTest {
    @Test
    fun formatsShutterSpeedsCleanly() {
        assertEquals("1/25s", GalleryMetadataParser.formatShutter(0.04))
        assertEquals("1/1000s", GalleryMetadataParser.formatShutter(0.001))
        assertEquals("2.5s", GalleryMetadataParser.formatShutter(2.5))
        assertEquals("1s", GalleryMetadataParser.formatShutter(1.0))
    }

    @Test
    fun parsesAppliedLutAndColorProfile() {
        assertEquals(
            "Hasselblad Refined v5.0",
            GalleryMetadataParser.parseAppliedLut("Software: Prism RAW\nLUT: Hasselblad Refined v5.0")
        )
        assertNull(GalleryMetadataParser.parseAppliedLut("LUT: none"))
        assertEquals("Display P3", GalleryMetadataParser.parseColorProfile("Profile=Display P3", 65535))
        assertEquals("sRGB", GalleryMetadataParser.parseColorProfile("", 1))
    }

    @Test
    fun clipboardSummaryIncludesPairedSpecs() {
        val meta = GalleryMetadata(
            dateTitle = "Monday, December 28, 2026",
            relativeDay = "Today",
            timeLabel = "12:47 PM",
            filename = "PRISM_20261228_124745_993",
            storagePath = "Phone storage/DCIM/Camera",
            cameraModel = "X300 Pro",
            cameraMake = "vivo",
            lensModel = "24mm f/1.57",
            focalMm = "6.88mm",
            focal35Mm = "24mm",
            digitalZoomLabel = null,
            aperture = "f/1.57",
            iso = "ISO 134",
            shutter = "1/25s",
            evBias = "0 EV",
            flashLabel = "No flash",
            whiteBalance = "Auto WB",
            colorProfile = "Display P3",
            appliedLut = "Hasselblad Refined",
            jpgSpec = FileSpecDetail("JPG", "JPG", "8192 × 6144", "50.3 MP", "43.80 MB", "8-bit"),
            dngSpec = FileSpecDetail("RAW", "DNG", "8192 × 6144", "50.3 MP", "35.05 MB", "16-bit RAW"),
            histogram = null,
            gps = null
        )
        val text = meta.formatClipboardSummary()
        assert(text.contains("RAW: 8192 × 6144"))
        assert(text.contains("JPG: 8192 × 6144"))
        assert(text.contains("Hasselblad Refined"))
    }
}
