package com.rawr.camera.portrait

import com.rawr.camera.architecture.*
import com.rawr.camera.integration.NativeCapabilityProjection
import com.rawr.camera.model.*
import com.rawr.camera.settings.model.SettingsCatalog
import org.junit.Test
import kotlin.test.*

class PortraitModeTest {
    private val base = CaptureUiState(NativeCapabilityProjection.pending())
    private fun enter(stop: Float) = CaptureReducer.reduce(base, SetPortrait(stop))

    @Test fun apertureAndModeGuards() {
        for (f in apertures) assertEquals(f, enter(f).portraitShot()?.aperture)
        for (f in listOf(Float.NaN, 0f, 17f)) assertEquals(base, enter(f))
        assertEquals(base, CaptureReducer.reduce(enter(16f), SetPortrait(null)))
        val night = CaptureReducer.reduce(enter(2f), SetNightMode(true))
        assertNull(night.portraitShot())
        assertEquals(night, CaptureReducer.reduce(night, SetPortrait(2f)))
    }

    @Test fun portraitFreezesTheJpegCropWhileStudioStartsWithTheFullDng() {
        for (ratio in PhotoAspect.entries) {
            val state = enter(2f).copy(photoAspect = ratio)
            assertEquals(ratio, state.portraitShot()!!.aspect)
        }
        assertEquals(PhotoAspect.Native, PortraitShot(2f).aspect)
    }

    @Test fun activeEyeMapsBackToUncroppedRaw() {
        val face = FaceDetection(.1f, .2f, .3f, .4f, 90, true, .2f, .3f)
        val shot = enter(1.4f).copy(faceDetections = listOf(face), digitalZoomFactor = 2f).portraitShot()!!
        assertEquals(.35f, shot.x, .0001f)
        assertEquals(.4f, shot.y, .0001f)
        assertEquals(2f, shot.zoom)
    }

    @Test fun focusFallsBackToTapWhenNoFaceIsSteering() {
        val shot = enter(16f).copy(focus = FocusUiState(target = NormalizedPoint(.8f, .1f))).portraitShot()!!
        assertEquals(.8f, shot.x, .0001f)
        assertEquals(.1f, shot.y, .0001f)
        assertEquals(4, Iris.entries.size)
    }

    @Test fun presetDoesNotChangeSavedRecipe() {
        val saved = SettingsCatalog.initialState().values.copy(faceDetectionEnabled = false, experimentalMultiframeEnabled = true)
        assertTrue(saved.forPortrait(true).faceDetectionEnabled)
        assertFalse(saved.forPortrait(true).experimentalMultiframeEnabled)
        assertSame(saved, saved.forPortrait(false))
        assertFalse(saved.faceDetectionEnabled)
    }
}
