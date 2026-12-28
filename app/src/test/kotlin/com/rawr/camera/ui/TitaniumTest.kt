package com.rawr.camera.ui

import com.rawr.camera.model.ControlArrangement
import com.rawr.camera.model.ExposureMode
import com.rawr.camera.model.ExposureParameter
import org.junit.Assert.*
import org.junit.Test

class TitaniumTest {
    @Test fun releaseOnlySelectedManualAxis() {
        assertEquals(ExposureMode.ShutterPriority, autoModeFor(ExposureMode.Manual, ExposureParameter.Iso))
        assertEquals(ExposureMode.IsoPriority, autoModeFor(ExposureMode.Manual, ExposureParameter.Shutter))
        assertEquals(ExposureMode.Auto, autoModeFor(ExposureMode.IsoPriority, ExposureParameter.Iso))
        assertEquals(ExposureMode.ShutterPriority, autoModeFor(ExposureMode.ShutterPriority, ExposureParameter.Ev))
    }

    @Test fun rejectIncompleteOrOversizeGradients() {
        for (gradient in listOf("[]", "[\"sky\"]", "[\"sky\",\"bad\"]", "[\"red\",\"rose\",\"lime\",\"blue\"]")) {
            val restored = ControlArrangement.decode("""{"version":1,"glow":"sky","gradient":$gradient}""")
            assertTrue(restored.gradient.isEmpty())
            assertEquals("sky", restored.glow.id)
        }
    }

    @Test fun oneSoftPulsePerLineWithoutChatter() {
        val ticks = RulerTicks(8f)
        assertFalse(ticks.crossed(7.9f))
        assertTrue(ticks.crossed(8f))
        assertFalse(ticks.crossed(7.99f))
        assertTrue(ticks.crossed(16f))
        assertTrue(ticks.crossed(8f))
        assertTrue(ticks.crossed(-24f))
        assertFalse(ticks.crossed(-24f))
    }
}
