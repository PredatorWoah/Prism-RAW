package com.rawr.camera.integration

import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.FocusMode
import com.rawr.camera.model.TargetStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class ShutterGuardTest {
    private class Fixture(scope: TestScope, afGate: Boolean = false) {
        val state = MutableStateFlow(CaptureUiState(NativeCapabilityProjection.pending()))
        var lensSwitchPending = false
        var afReadyGate = afGate
        var afState: Int? = null
        var foreground: Any? = Any()
        var fired = 0
        val guard = ShutterGuard(
            scope = scope.backgroundScope,
            state = state,
            isLensSwitchPending = { lensSwitchPending },
            afReadyGateEnabled = { afReadyGate },
            latestAfState = { afState },
            uptimeMs = { scope.testScheduler.currentTime },
            foregroundToken = { foreground },
            onReady = { fired++ }
        )
    }

    @Test
    fun firesImmediatelyWhenReady() = runTest {
        val f = Fixture(this)
        f.guard.submit(f.foreground!!)
        assertEquals(1, f.fired)
    }

    @Test
    fun lensSwitchGuardWaitsForLiveFrameAndTimesOutCleanly() = runTest {
        val f = Fixture(this)
        f.lensSwitchPending = true
        f.guard.submit(f.foreground!!)
        runCurrent()
        assertEquals(0, f.fired)

        advanceTimeBy(100)
        runCurrent()
        assertEquals(0, f.fired)

        f.lensSwitchPending = false
        advanceTimeBy(25)
        runCurrent()
        assertEquals(1, f.fired)

        // Timeout fallback at 350 ms even if preview still restoring
        f.state.update { it.copy(restoringPreview = true) }
        f.guard.submit(f.foreground!!)
        runCurrent()
        assertEquals(1, f.fired)
        advanceTimeBy(350)
        runCurrent()
        assertEquals(2, f.fired)
    }

    @Test
    fun afReadyGateWaitsWhenScanningInAfAndBypassesInMfOrAfLock() = runTest {
        val f = Fixture(this, afGate = true)
        f.afState = 3 // ACTIVE_SCAN
        f.guard.submit(f.foreground!!)
        runCurrent()
        assertEquals(0, f.fired)

        advanceTimeBy(75)
        f.afState = 4 // FOCUSED_LOCKED
        advanceTimeBy(25)
        runCurrent()
        assertEquals(1, f.fired)

        // Bypassed in MF even if afState previously scanning
        f.afState = 1
        f.state.update { it.copy(focus = it.focus.copy(mode = FocusMode.Mf, status = TargetStatus.Settling)) }
        f.guard.submit(f.foreground!!)
        assertEquals(2, f.fired)

        // Bypassed in AfLock
        f.state.update { it.copy(focus = it.focus.copy(mode = FocusMode.AfLock)) }
        f.guard.submit(f.foreground!!)
        assertEquals(3, f.fired)

        // Bypassed when toggle is OFF
        f.afReadyGate = false
        f.state.update { it.copy(focus = it.focus.copy(mode = FocusMode.Af)) }
        f.guard.submit(f.foreground!!)
        assertEquals(4, f.fired)
    }
}
