package com.rawr.camera.integration

import com.rawr.camera.architecture.*
import com.rawr.camera.model.*
import com.rawr.camera.settings.model.*
import org.junit.Test
import kotlin.test.*

class NightModeTest {
    @Test fun bracingNeedsSustainedStillnessAndMovementResetsIt() {
        val gyro = NightStability()
        repeat(70) { gyro.sample(it * 20_000_000L, .002f, .002f, .002f) }
        assertFalse(gyro.braced)
        gyro.sample(1_400_000_000L, .002f, .002f, .002f)
        assertTrue(gyro.braced)
        gyro.sample(1_420_000_000L, 0f, 0f, .15f)
        assertFalse(gyro.braced)
    }

    @Test fun gapsNoiseAndInvalidReadingsStayHandheld() {
        val gyro = NightStability()
        repeat(140) { gyro.sample(it * 20_000_000L, 0f, .032f, 0f) }
        assertFalse(gyro.braced)
        repeat(100) { gyro.sample(3_000_000_000L + it * 20_000_000L, 0f, 0f, 0f) }
        assertTrue(gyro.braced)
        gyro.sample(6_000_000_000L, 0f, 0f, 0f)
        assertFalse(gyro.braced)
        gyro.sample(6_020_000_000L, Float.NaN, 0f, 0f)
        assertTrue(gyro.speed.isFinite())
        assertFalse(gyro.braced)
    }

    @Test fun roundTripPreservesEveryExposureModeAndFlash() {
        val base = CaptureUiState(NativeCapabilityProjection.pending())
        for (mode in ExposureMode.entries) for (flash in FlashMode.entries) for (merge in listOf(true, false)) {
            val start = base.copy(exposureControl = ExposureControlState(mode, "S", "I", "E"),
                flashMode = flash, experimentalMultiframeEnabled = merge)
            val night = CaptureReducer.reduce(start, SetNightMode(true))
            assertEquals(ExposureMode.Auto, night.exposureControl.mode)
            assertEquals(FlashMode.Off, night.flashMode)
            assertTrue(night.experimentalMultiframeEnabled)
            assertEquals(night, CaptureReducer.reduce(night, ToggleMultiframe))
            val stable = CaptureReducer.reduce(night, NightStabilityChanged(true))
            assertTrue(stable.night!!.braced)
            assertEquals(start, CaptureReducer.reduce(stable, SetNightMode(false)))
        }
    }

    @Test fun switchOnlyToKnownSiblingOnSameHardware() {
        val lenses = listOf(LensCapability("H3.5x", "H3.5x", "3"), LensCapability("3.5x", "3.5x", "3"),
            LensCapability("H1x", "H1x", "0"), LensCapability("1x", "1x", "1"))
        assertEquals("3.5x", nightLens(lenses, "H3.5x"))
        assertEquals("H1x", nightLens(lenses, "H1x"))
        assertEquals("3.5x", nightLens(lenses, "3.5x"))
        assertEquals("missing", nightLens(lenses, "missing"))
    }

    @Test fun burstFreezesPolicyAndModeUntilAcquisitionEnds() {
        val busy = CaptureUiState(NativeCapabilityProjection.pending()).nightMode(true).copy(bracketHoldPresses = 1)
        val filling = busy.copy(bracketHoldPresses = 0, nightWindowMs = 970)
        assertTrue(filling.nightHolding)
        assertEquals(filling, filling.nightMode(false))
        assertTrue(busy.nightHolding)
        assertEquals(busy, CaptureReducer.reduce(busy, NightStabilityChanged(true)))
        assertEquals(busy, busy.nightMode(false))
        assertNull(busy.copy(bracketHoldPresses = 0).nightMode(false).night)
    }

    @Test fun derivedRecipesPreserveEngineAndFormatWithoutWritingDefaults() {
        for (engine in MultiframeMergeAlgorithm.entries) {
            val saved = SettingsCatalog.initialState().values.copy(experimentalMultiframeEnabled = false,
                flashMode = FlashMode.On, multiframeTuning = MultiframeTuning(engine, 2))
            val hand = saved.forNight(false)
            val brace = saved.forNight(true)
            assertSame(saved, saved.forNight(null))
            assertFalse(saved.experimentalMultiframeEnabled)
            assertEquals(2, saved.multiframeTuning.maxFrames)
            assertTrue(hand.rawrAe.maxShutterNs < brace.rawrAe.maxShutterNs)
            assertEquals(RawrBalance.LowIso, brace.rawrAe.balance)
            for (recipe in listOf(hand, brace)) {
                assertTrue(recipe.rawrAe.enabled && recipe.experimentalMultiframeEnabled)
                assertEquals(RawrNightLook.Bright, recipe.rawrAe.nightLook)
                assertEquals(engine, recipe.multiframeTuning.mergeAlgorithm)
                assertEquals(6, recipe.multiframeTuning.maxFrames)
                assertEquals(saved.dngEnabled, recipe.dngEnabled)
                assertEquals(saved.jpegEnabled, recipe.jpegEnabled)
                assertEquals(FlashMode.Off, recipe.flashMode)
            }
        }
    }
}
