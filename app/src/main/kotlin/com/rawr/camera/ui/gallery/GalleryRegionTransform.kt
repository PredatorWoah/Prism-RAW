package com.rawr.camera.ui.gallery

import android.graphics.Rect

internal data class RegionSourceInfo(
    val rawWidth: Int,
    val rawHeight: Int,
    val rotationDegrees: Int
) {
    private val quarterTurn: Boolean get() = rotationDegrees % 180 != 0
    val displayWidth: Int get() = if (quarterTurn) rawHeight else rawWidth
    val displayHeight: Int get() = if (quarterTurn) rawWidth else rawHeight
}

/**
 * Pure coordinate transforms between EXIF-oriented display space (used by ImageDecoder and Compose)
 * and unrotated raw JPEG pixel space (used by BitmapRegionDecoder).
 */
internal object GalleryRegionTransform {
    fun normalizeRotation(degrees: Int): Int {
        val mod = ((degrees % 360) + 360) % 360
        return when (((mod + 45) / 90) % 4) {
            1 -> 90
            2 -> 180
            3 -> 270
            else -> 0
        }
    }

    fun exifOrientationToDegrees(orientation: Int): Int = when (orientation) {
        6 -> 90
        3 -> 180
        8 -> 270
        else -> 0
    }

    fun displayRectToRawRect(
        displayCrop: Rect,
        rawWidth: Int,
        rawHeight: Int,
        rotationDegrees: Int
    ): Rect {
        if (rawWidth <= 0 || rawHeight <= 0 || displayCrop.isEmpty) return Rect()
        val l = displayCrop.left
        val t = displayCrop.top
        val r = displayCrop.right
        val b = displayCrop.bottom
        val raw = when (normalizeRotation(rotationDegrees)) {
            90 -> Rect(t, rawHeight - r, b, rawHeight - l)
            180 -> Rect(rawWidth - r, rawHeight - b, rawWidth - l, rawHeight - t)
            270 -> Rect(rawWidth - b, l, rawWidth - t, r)
            else -> Rect(l, t, r, b)
        }
        if (!raw.intersect(0, 0, rawWidth, rawHeight)) return Rect()
        return raw
    }

    fun rawRectToDisplayRect(
        rawCrop: Rect,
        rawWidth: Int,
        rawHeight: Int,
        rotationDegrees: Int
    ): Rect {
        if (rawWidth <= 0 || rawHeight <= 0 || rawCrop.isEmpty) return Rect()
        val rot = normalizeRotation(rotationDegrees)
        val dispW = if (rot % 180 != 0) rawHeight else rawWidth
        val dispH = if (rot % 180 != 0) rawWidth else rawHeight
        val l = rawCrop.left
        val t = rawCrop.top
        val r = rawCrop.right
        val b = rawCrop.bottom
        val disp = when (rot) {
            90 -> Rect(rawHeight - b, l, rawHeight - t, r)
            180 -> Rect(rawWidth - r, rawHeight - b, rawWidth - l, rawHeight - t)
            270 -> Rect(t, rawWidth - r, b, rawWidth - l)
            else -> Rect(l, t, r, b)
        }
        if (!disp.intersect(0, 0, dispW, dispH)) return Rect()
        return disp
    }
}
