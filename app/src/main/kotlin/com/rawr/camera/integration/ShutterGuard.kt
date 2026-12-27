package com.rawr.camera.integration

import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.FocusMode
import com.rawr.camera.model.TargetStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Coordinates the always-on Lens-Switch Shutter Guard (up to 350 ms until the new lens delivers a live frame)
 * and the optional AF-Ready Shutter Gate (up to 300 ms in AF mode when focus is actively scanning).
 */
internal class ShutterGuard(
    private val scope: CoroutineScope,
    private val state: StateFlow<CaptureUiState>,
    private val isLensSwitchPending: () -> Boolean,
    private val afReadyGateEnabled: () -> Boolean,
    private val latestAfState: () -> Int?,
    private val uptimeMs: () -> Long,
    private val foregroundToken: () -> Any?,
    private val onReady: (Any) -> Unit
) {
    private var guardJob: Job? = null

    fun needsLensSwitchWait(): Boolean = isLensSwitchPending() || state.value.restoringPreview

    fun isAfScanning(): Boolean =
        state.value.focus.mode == FocusMode.Af &&
            (latestAfState() == 1 || latestAfState() == 3 ||
                (latestAfState() == null && state.value.focus.status == TargetStatus.Settling))

    fun submit(token: Any) {
        val waitForAf = afReadyGateEnabled() && isAfScanning()
        if (!needsLensSwitchWait() && !waitForAf) {
            guardJob?.cancel()
            guardJob = null
            onReady(token)
            return
        }
        guardJob?.cancel()
        guardJob = scope.launch {
            val startMs = uptimeMs()
            if (needsLensSwitchWait()) {
                val lensDeadline = startMs + LENS_SWITCH_SHUTTER_GUARD_MS
                while (isActive && needsLensSwitchWait() && uptimeMs() < lensDeadline) {
                    delay(SHUTTER_GUARD_POLL_MS)
                }
            }
            if (afReadyGateEnabled() && isAfScanning()) {
                val afDeadline = uptimeMs() + AF_READY_SHUTTER_GATE_MS
                while (isActive && isAfScanning() && uptimeMs() < afDeadline) {
                    delay(SHUTTER_GUARD_POLL_MS)
                }
            }
            if (foregroundToken() === token) {
                onReady(token)
            }
        }
    }

    fun cancel() {
        guardJob?.cancel()
        guardJob = null
    }

    companion object {
        const val LENS_SWITCH_SHUTTER_GUARD_MS = 350L
        const val AF_READY_SHUTTER_GATE_MS = 300L
        const val SHUTTER_GUARD_POLL_MS = 25L
    }
}
