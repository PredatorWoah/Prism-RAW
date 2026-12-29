package com.rawr.camera.ui.gallery

import android.graphics.Bitmap
import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class GalleryFrameExporterTest {

    private fun sampleMetadata() = GalleryMetadata(
        dateTitle = "Dec 28, 2026",
        relativeDay = "Today",
        timeLabel = "20:15",
        filename = "PRISM_20261228.jpg",
        storagePath = "DCIM/Camera",
        cameraModel = "vivo X300 Pro",
        cameraMake = "vivo",
        lensModel = "85mm f/2.67",
        focalMm = "15mm",
        focal35Mm = "85mm",
        digitalZoomLabel = null,
        aperture = "f/2.67",
        iso = "ISO 50",
        shutter = "1/125s",
        evBias = "0 EV",
        flashLabel = null,
        whiteBalance = "Auto",
        colorProfile = "PRISM NTRL",
        appliedLut = null,
        jpgSpec = null,
        dngSpec = null,
        histogram = null,
        gps = null
    )

    @Test
    fun rendersAllStylesAndThemesWithExpectedPaperColors() {
        val src = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888)
        src.eraseColor(Color.rgb(40, 120, 200))
        val meta = sampleMetadata()

        for (style in GalleryFrameStyle.entries) {
            for (theme in GalleryFrameTheme.entries) {
                val out = GalleryFrameExporter.renderFramedBitmap(src, meta, style, theme)
                try {
                    assertTrue("height should grow for $style", out.height > src.height)
                    if (style == GalleryFrameStyle.InfoStrip) {
                        assertEquals(src.width, out.width)
                    } else {
                        assertTrue("width should grow for $style", out.width > src.width)
                    }
                    val corner = out.getPixel(1, out.height - 2)
                    val expected = if (theme == GalleryFrameTheme.Light) Color.rgb(250, 250, 250) else Color.rgb(16, 17, 20)
                    assertEquals("paper corner color for $style/$theme", expected, corner)
                } finally {
                    out.recycle()
                }
            }
        }
        src.recycle()
    }

    @Test
    fun downscalesOversizedSourceToMaxEdge() {
        val src = Bitmap.createBitmap(500, 250, Bitmap.Config.ARGB_8888)
        val out = GalleryFrameExporter.renderFramedBitmap(
            src, sampleMetadata(), GalleryFrameStyle.InfoStrip, GalleryFrameTheme.Dark, maxEdge = 200
        )
        try {
            assertEquals(200, out.width)
            assertTrue(out.height in 110..150)
        } finally {
            out.recycle()
            src.recycle()
        }
    }
}
