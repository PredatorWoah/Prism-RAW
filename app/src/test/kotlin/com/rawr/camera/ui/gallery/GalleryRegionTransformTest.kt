package com.rawr.camera.ui.gallery

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Rect
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GalleryRegionTransformTest {

    @Test
    fun roundTripsAcrossAllRotationsAndDimensions() {
        val sizes = listOf(4096 to 3072, 8160 to 6144)
        val rotations = listOf(0, 90, 180, 270)
        for ((rawW, rawH) in sizes) {
            for (rot in rotations) {
                val info = RegionSourceInfo(rawW, rawH, rot)
                val dw = info.displayWidth
                val dh = info.displayHeight
                val samples = listOf(
                    Rect(0, 0, dw, dh),
                    Rect(0, 0, 500, 400),
                    Rect(dw - 600, dh - 450, dw, dh),
                    Rect(dw / 5, dh / 7, dw * 3 / 4, dh * 5 / 6)
                )
                for (displayRect in samples) {
                    val rawRect = GalleryRegionTransform.displayRectToRawRect(displayRect, rawW, rawH, rot)
                    val back = GalleryRegionTransform.rawRectToDisplayRect(rawRect, rawW, rawH, rot)
                    assertEquals("rot=$rot size=${rawW}x$rawH rect=$displayRect", displayRect, back)
                }
            }
        }
    }

    @Test
    fun normalizesRotationAndExifOrientation() {
        assertEquals(0, GalleryRegionTransform.normalizeRotation(0))
        assertEquals(90, GalleryRegionTransform.normalizeRotation(90))
        assertEquals(270, GalleryRegionTransform.normalizeRotation(-90))
        assertEquals(180, GalleryRegionTransform.normalizeRotation(540))
        assertEquals(90, GalleryRegionTransform.exifOrientationToDegrees(6))
        assertEquals(180, GalleryRegionTransform.exifOrientationToDegrees(3))
        assertEquals(270, GalleryRegionTransform.exifOrientationToDegrees(8))
        assertEquals(0, GalleryRegionTransform.exifOrientationToDegrees(1))
    }

    @Test
    fun pixelQuadrantsAlignExactlyForAllRotations() {
        val rawW = 80
        val rawH = 60
        val raw = Bitmap.createBitmap(rawW, rawH, Bitmap.Config.ARGB_8888)
        for (y in 0 until rawH) {
            for (x in 0 until rawW) {
                val c = when {
                    y < rawH / 2 && x < rawW / 2 -> Color.RED
                    y < rawH / 2 && x >= rawW / 2 -> Color.GREEN
                    y >= rawH / 2 && x < rawW / 2 -> Color.BLUE
                    else -> Color.YELLOW
                }
                raw.setPixel(x, y, c)
            }
        }

        for (rot in listOf(0, 90, 180, 270)) {
            val expectedDisplay = if (rot == 0) raw else {
                Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(rot.toFloat()) }, true)
            }
            val info = RegionSourceInfo(rawW, rawH, rot)
            assertEquals(expectedDisplay.width, info.displayWidth)
            assertEquals(expectedDisplay.height, info.displayHeight)

            // Non-centered crop spanning multiple quadrants
            val cropDisplay = Rect(12, 8, info.displayWidth - 10, info.displayHeight - 14)
            val cropRaw = GalleryRegionTransform.displayRectToRawRect(cropDisplay, rawW, rawH, rot)
            val rawTile = Bitmap.createBitmap(raw, cropRaw.left, cropRaw.top, cropRaw.width(), cropRaw.height())
            val rotatedTile = if (rot == 0) rawTile else {
                Bitmap.createBitmap(rawTile, 0, 0, rawTile.width, rawTile.height, Matrix().apply { postRotate(rot.toFloat()) }, true)
            }

            assertEquals("tile width rot=$rot", cropDisplay.width(), rotatedTile.width)
            assertEquals("tile height rot=$rot", cropDisplay.height(), rotatedTile.height)

            // Verify all four corners and several interior points match exactly
            val checkPoints = listOf(
                1 to 1,
                cropDisplay.width() - 2 to 1,
                1 to cropDisplay.height() - 2,
                cropDisplay.width() - 2 to cropDisplay.height() - 2,
                cropDisplay.width() / 2 to cropDisplay.height() / 2,
                cropDisplay.width() / 4 to cropDisplay.height() * 3 / 4
            )
            for ((px, py) in checkPoints) {
                val expectedPx = expectedDisplay.getPixel(cropDisplay.left + px, cropDisplay.top + py)
                val actualPx = rotatedTile.getPixel(px, py)
                assertEquals("rot=$rot at ($px,$py)", expectedPx, actualPx)
            }
            if (rotatedTile !== rawTile) rotatedTile.recycle()
            if (rawTile !== raw) rawTile.recycle()
            if (expectedDisplay !== raw) expectedDisplay.recycle()
        }
        raw.recycle()
    }
}
