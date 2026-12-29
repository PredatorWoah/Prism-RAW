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

    @Test fun portraitRemembersPreviousLensAndClearsOnExitOrNight() {
        val fromHighRes = base.copy(selectedLensId = "H1x")
        val entered = CaptureReducer.reduce(fromHighRes, SetPortrait(2f))
        assertEquals("H1x", entered.portraitPreviousLens)
        val adjusted = CaptureReducer.reduce(entered, SetPortrait(5.6f))
        assertEquals("H1x", adjusted.portraitPreviousLens)
        val exited = CaptureReducer.reduce(adjusted, SetPortrait(null))
        assertNull(exited.portraitPreviousLens)
        assertNull(exited.portraitAperture)
        val night = CaptureReducer.reduce(entered, SetNightMode(true))
        assertNull(night.portraitPreviousLens)
        assertNull(night.portraitAperture)
    }

    @Test fun standardLensDropsAllHighResNamingSchemesToBinnedSibling() {
        val lenses = listOf(
            LensCapability("1x", "1x", "2"), LensCapability("H1x", "H1x", "2"),
            LensCapability("35", "1x", "3"), LensCapability("D35", "D35", "3"), LensCapability("Q35", "Q35", "3"), LensCapability("F35", "F35", "3"),
            LensCapability("1xO", "1x", "10"), LensCapability("1xF", "1xF", "10"),
            LensCapability("1x Normal", "1x Normal", "11"), LensCapability("1x 50MP", "1x 50MP", "11"),
            LensCapability("1xS", "1x", "12"), LensCapability("H1x25", "H1x25", "12")
        )
        assertEquals("1x", standardLens(lenses, "H1x"))
        assertEquals("35", standardLens(lenses, "Q35"))
        assertEquals("35", standardLens(lenses, "F35"))
        assertEquals("1xO", standardLens(lenses, "1xF"))
        assertEquals("1x Normal", standardLens(lenses, "1x 50MP"))
        assertEquals("1xS", standardLens(lenses, "H1x25"))
    }
}
