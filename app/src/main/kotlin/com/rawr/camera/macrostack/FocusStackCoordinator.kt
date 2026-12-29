package com.rawr.camera.macrostack

import android.net.Uri
import android.util.Log
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.architecture.SelectLens
import com.rawr.camera.architecture.SetFocusMode
import com.rawr.camera.architecture.SetManualFocus
import com.rawr.camera.architecture.SetOutputFormat
import com.rawr.camera.architecture.ToggleMultiframe
import com.rawr.camera.architecture.TriggerCapture
import com.rawr.camera.model.CaptureOutputFormat
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.FocusMode
import com.rawr.camera.model.nightLens
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Orchestrates sequential manual-focus bracket captures on top of Prism RAW's verified
 * still-capture pipeline and forwards the captured frames to [FocusStackFusionManager].
 *
 * Adapted from MacroStack (https://github.com/macrostackapp/macrostack, GPL-3.0).
 */
class FocusStackCoordinator(
    private val fusionManager: FocusStackFusionManager,
    private val stateProvider: () -> CaptureUiState,
    private val dispatch: CaptureDispatch
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var shootJob: Job? = null
    @Volatile
    private var waitingFrame: CompletableDeferred<Uri>? = null

    val isShooting: Boolean get() = shootJob?.isActive == true

    fun onJpegPublished(uri: Uri) {
        waitingFrame?.complete(uri)
    }

    fun start(plan: FocusStackPlan) {
        if (isShooting) {
            cancel()
            return
        }
        val steps = plan.normalizedSteps()
        if (steps.size < 2) {
            fusionManager.setError("Select at least 2 frames")
            return
        }
        shootJob = scope.launch {
            val before = stateProvider()
            val prevFocusMode = before.focus.mode
            val prevMf = before.focus.mfNormalized
            val prevFormat = CaptureOutputFormat.from(before.dngEnabled, before.jpegEnabled, before.capabilities.dngOnly)
            val prevMultiframe = before.experimentalMultiframeEnabled
            val prevLensId = before.selectedLensId
            val fastLensId = nightLens(before.capabilities.lenses, prevLensId)
            val captured = ArrayList<Uri>(steps.size)
            try {
                // Disable multiframe merging while focus motor moves between bracket steps.
                if (prevMultiframe) {
                    dispatch(ToggleMultiframe)
                    delay(120L)
                }
                // Drop from H (50 MP) full-sensor route to matching standard 12.5 MP sibling for fast bracketing.
                if (fastLensId != prevLensId) {
                    dispatch(SelectLens(fastLensId))
                    delay(650L)
                }
                // Ensure JPEG output so the background fusion engine receives decoded frames quickly.
                if (!before.jpegEnabled && !before.capabilities.dngOnly) {
                    dispatch(SetOutputFormat(if (before.dngEnabled) CaptureOutputFormat.DngAndJpeg else CaptureOutputFormat.Jpeg))
                    delay(120L)
                }
                dispatch(SetFocusMode(FocusMode.Mf))
                delay(150L)

                for ((index, target) in steps.withIndex()) {
                    fusionManager.setShooting(index, steps.size)
                    dispatch(SetManualFocus(target))
                    // Allow lens focus motor to park cleanly on MT6993 without risky vendor burst keys.
                    delay(220L)

                    val frameDeferred = CompletableDeferred<Uri>()
                    waitingFrame = frameDeferred
                    dispatch(TriggerCapture)
                    val uri = withTimeoutOrNull(FRAME_TIMEOUT_MS) { frameDeferred.await() }
                    waitingFrame = null
                    if (uri == null) {
                        fusionManager.setError("Timed out waiting for frame ${index + 1}/${steps.size}")
                        return@launch
                    }
                    captured.add(uri)
                    fusionManager.setShooting(index + 1, steps.size)
                    delay(150L)
                }

                Log.i(TAG, "Captured ${captured.size} focus-bracket frames; starting fusion")
                fusionManager.enqueue(captured, plan)
            } catch (_: CancellationException) {
                fusionManager.cancel()
            } catch (t: Throwable) {
                Log.e(TAG, "Focus bracket failed", t)
                fusionManager.setError(t.message ?: "Focus bracket failed")
            } finally {
                waitingFrame = null
                withContext(NonCancellable) {
                    dispatch(SetManualFocus(prevMf))
                    dispatch(SetFocusMode(prevFocusMode))
                    if (fastLensId != prevLensId) {
                        dispatch(SelectLens(prevLensId))
                    }
                    if (prevMultiframe) {
                        dispatch(ToggleMultiframe)
                    }
                    if (!before.capabilities.dngOnly && !before.jpegEnabled) {
                        dispatch(SetOutputFormat(prevFormat))
                    }
                }
            }
        }
    }

    fun cancel() {
        waitingFrame?.cancel()
        waitingFrame = null
        shootJob?.cancel()
        shootJob = null
        fusionManager.cancel()
    }

    companion object {
        private const val TAG = "FocusStackCoordinator"
        private const val FRAME_TIMEOUT_MS = 25_000L
    }
}
