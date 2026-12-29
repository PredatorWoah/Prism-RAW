package com.rawr.camera.model

import com.rawr.camera.settings.model.SettingsValues

enum class Iris(val label: String) { Circle("Circular"), CatEye("Cat's-Eye"), Swirl("Biotar Swirl"), Planar("Planar") }

data class PortraitShot(
    val aperture: Float,
    val x: Float = .5f,
    val y: Float = .5f,
    val zoom: Float = 1f,
    val iris: Iris = Iris.Circle,
    val aspect: PhotoAspect = PhotoAspect.Native
) {
    init {
        require(aperture in 1.4f..16f && x in 0f..1f && y in 0f..1f && zoom in 1f..20f)
    }
}

internal val apertures = listOf(1.4f, 1.6f, 1.8f, 2f, 2.2f, 2.5f, 2.8f, 3.2f, 3.5f, 4f,
    4.5f, 5f, 5.6f, 6.3f, 7.1f, 8f, 9f, 10f, 11f, 13f, 14f, 16f)

internal fun CaptureUiState.portraitShot(): PortraitShot? {
    val stop = portraitAperture ?: return null
    val face = faceDetections.firstOrNull { it.afTarget }
    val x = face?.let { it.eyeX ?: (it.x + it.w / 2) } ?: focus.target.x
    val y = face?.let { it.eyeY ?: (it.y + it.h / 2) } ?: focus.target.y
    val zoom = digitalZoomFactor.coerceIn(1f, 20f)
    return PortraitShot(stop, .5f + (x.coerceIn(0f, 1f) - .5f) / zoom,
        .5f + (y.coerceIn(0f, 1f) - .5f) / zoom, zoom, aspect = photoAspect)
}

internal fun SettingsValues.forPortrait(active: Boolean) = if (!active) this else
    copy(faceDetectionEnabled = true, experimentalMultiframeEnabled = false)
