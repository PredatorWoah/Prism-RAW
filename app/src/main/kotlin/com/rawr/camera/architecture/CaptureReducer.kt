package com.rawr.camera.architecture

import com.rawr.camera.model.*

/** Pure reducer for presentation-only capture-screen state. */
object CaptureReducer {
    fun reduce(state: CaptureUiState, action: PresentationCaptureAction): CaptureUiState = when (action) {
        is SetPortrait -> if (state.night != null || state.bracketHoldActive || state.selfTimerRemainingMs != null ||
            state.longExposure.active || state.captureMode != CaptureMode.Photo ||
            (action.aperture != null && action.aperture !in apertures)) state
            else when {
                action.aperture == null -> state.copy(portraitAperture = null, portraitPreviousLens = null)
                state.portraitAperture == null -> state.copy(portraitAperture = action.aperture, portraitPreviousLens = state.selectedLensId)
                else -> state.copy(portraitAperture = action.aperture)
            }
        is SetNightMode -> state.nightMode(action.enabled).let {
            if (it.night != null) it.copy(portraitAperture = null, portraitPreviousLens = null) else it
        }
        is NightStabilityChanged -> if (state.night == null || state.nightHolding) state
            else state.copy(night = state.night.copy(braced = action.braced))
        is RestoreCapturePreferences -> {
            state.copy(
                jpegEnabled = action.jpegEnabled,
                dngEnabled = action.dngEnabled,
                grid = action.grid,
                armedOverlays = action.armedOverlays,
                falseColorManual = action.falseColorManual,
                activeScopes = action.activeScopes.distinct().take(3),
                expandedScope = state.expandedScope.takeIf(action.activeScopes::contains),
                waveformMode = action.waveformMode,
                filmSimEnabled = action.filmSimEnabled,
                experimentalMultiframeEnabled = state.night != null || action.experimentalMultiframeEnabled,
                multiframeAlgorithm = action.multiframeAlgorithm,
                captureMode = action.captureMode,
                videoResolution = action.videoResolution,
                videoFps = action.videoFps.coerceVideoFps(),
                videoLogEnabled = action.videoLogEnabled,
                videoAspect = action.videoAspect,
                photoAspect = action.photoAspect,
                selfTimer = action.selfTimer,
                flashMode = if (state.night == null) action.flashMode else com.rawr.camera.settings.model.FlashMode.Off,
                // A restored preference never resumes a mid-flight countdown.
                selfTimerRemainingMs = null
            )
        }

        is SetFlashMode -> if (state.night != null) state else state.copy(flashMode = action.mode)

        is SetVideoTorch -> state.copy(videoTorch = action.on)

        is SetOrientation -> {
            state.copy(orientation = action.value)
        }

        CycleOutputFormat -> {
            // A DNG-only lens shows DNG; the saved choice returns on other lenses.
            if (state.capabilities.dngOnly) state
            else CaptureOutputFormat.from(state.dngEnabled, state.jpegEnabled).next().let {
                state.copy(dngEnabled = it.dng, jpegEnabled = it.jpeg)
            }
        }

        is SetOutputFormat -> {
            // A DNG-only lens shows DNG; the saved choice returns on other lenses.
            if (state.capabilities.dngOnly) state else state.copy(dngEnabled = action.format.dng, jpegEnabled = action.format.jpeg)
        }

        ToggleMonitorPanel -> {
            state.copy(
                monitorPanelOpen = !state.monitorPanelOpen,
                whiteBalancePanelOpen = false,
                aspectPanelOpen = false,
                focus = state.focus.copy(selectorOpen = false)
            )
        }

        ToggleWhiteBalancePanel -> {
            state.copy(
                whiteBalancePanelOpen = !state.whiteBalancePanelOpen,
                monitorPanelOpen = false,
                aspectPanelOpen = false,
                focus = state.focus.copy(selectorOpen = false)
            )
        }

        ToggleAspectPanel -> {
            state.copy(
                aspectPanelOpen = !state.aspectPanelOpen,
                monitorPanelOpen = false,
                whiteBalancePanelOpen = false,
                focus = state.focus.copy(selectorOpen = false)
            )
        }

        ToggleWhiteBalancePick -> {
            state.copy(
                whiteBalancePickArmed = !state.whiteBalancePickArmed,
                whiteBalancePanelOpen = false,
                monitorPanelOpen = false,
                focus = state.focus.copy(selectorOpen = false)
            )
        }

        CloseTopBarPanels -> {
            state.copy(monitorPanelOpen = false, whiteBalancePanelOpen = false, aspectPanelOpen = false)
        }

        is SetControlSurfaceStyle -> {
            state.copy(controlSurfaceStyle = action.style)
        }

        is SetCaptureMode -> {
            if (action.mode == state.captureMode) {
                state
            } else {
                state.copy(
                    captureMode = action.mode,
                    selfTimerRemainingMs = null,
                    selfTimerRunId = state.selfTimerRunId + 1L
                )
            }
        }

        is SetCaptureGrid -> state.copy(grid = action.mode)

        CycleVideoResolution -> {
            state.copy(videoResolution = state.videoResolution.next())
        }

        is SetPhotoAspect -> state.copy(photoAspect = action.value)
        is SetDigitalZoom -> {
            val f = if (action.factor.isFinite() && action.factor > 1.001f) action.factor.coerceAtMost(20f) else 1f
            if (kotlin.math.abs(state.digitalZoomFactor - f) < 0.001f) state else state.copy(digitalZoomFactor = f)
        }
        is SetVideoAspect -> if (state.captureMode == CaptureMode.Video) state.copy(videoAspect = action.value) else state
        ToggleVideoLog -> if (state.captureMode == CaptureMode.Video) state.copy(videoLogEnabled = !state.videoLogEnabled) else state

        CycleVideoFps -> {
            state.copy(videoFps = if (state.videoFps == 24) 30 else 24)
        }

        CycleSelfTimer -> {
            state.copy(
                selfTimer = com.rawr.camera.settings.model.SelfTimer.nextCaptureOption(state.selfTimer),
                selfTimerRemainingMs = null,
                selfTimerRunId = state.selfTimerRunId + 1L
            )
        }

        is SetCaptureSelfTimer -> {
            if (action.value == state.selfTimer) {
                state
            } else {
                state.copy(
                    selfTimer = action.value,
                    selfTimerRemainingMs = null,
                    selfTimerRunId = state.selfTimerRunId + 1L
                )
            }
        }

        CancelSelfTimer -> {
            if (state.selfTimerRemainingMs == null) {
                state
            } else {
                state.copy(
                    selfTimerRemainingMs = null,
                    selfTimerRunId = state.selfTimerRunId + 1L
                )
            }
        }

        StartSelfTimerCountdown -> {
            val seconds = state.selfTimer.seconds
            if (seconds <= 0 || state.selfTimerRemainingMs != null) {
                state
            } else {
                state.copy(
                    selfTimerRemainingMs = seconds * 1000L,
                    selfTimerRunId = state.selfTimerRunId + 1L
                )
            }
        }

        is TickSelfTimer -> {
            val remaining = state.selfTimerRemainingMs ?: return state
            if (action.runId != state.selfTimerRunId) {
                state
            } else if (action.remainingMs <= 0L || remaining <= 0L) {
                state.copy(selfTimerRemainingMs = null)
            } else {
                state.copy(selfTimerRemainingMs = action.remainingMs)
            }
        }

        ToggleFilmSim -> {
            state.copy(filmSimEnabled = !state.filmSimEnabled)
        }

        ToggleMultiframe -> if (state.night != null) state else {
            state.copy(experimentalMultiframeEnabled = !state.experimentalMultiframeEnabled)
        }

        is ToggleOverlayArmed -> {
            state.copy(
                armedOverlays =
                    if (action.overlay in state.armedOverlays) state.armedOverlays - action.overlay
                    else state.armedOverlays + action.overlay
            )
        }

        is ToggleFalseColor -> {
            state.copy(falseColorManual = !state.falseColorManual)
        }

        is ToggleScope -> {
            state.toggleScope(action.scope)
        }

        is SetWaveformMode -> state.copy(waveformMode = action.mode)

        is ToggleScopeExpanded -> {
            if (action.scope in state.activeScopes) {
                state.copy(expandedScope = if (state.expandedScope == action.scope) null else action.scope)
            } else {
                state
            }
        }

        OpenFocusSelector -> {
            state.copy(
                focus = state.focus.copy(selectorOpen = true),
                monitorPanelOpen = false,
                whiteBalancePanelOpen = false,
                aspectPanelOpen = false
            )
        }

        CloseFocusSelector -> {
            state.copy(focus = state.focus.copy(selectorOpen = false))
        }
    }

    private fun Int.coerceVideoFps(): Int = if (this == 24 || this == 30) this else 30

    private fun CaptureUiState.toggleScope(scope: ScopeType): CaptureUiState {
        val active = if (scope in activeScopes) activeScopes - scope else activeScopes + scope
        return copy(
            activeScopes = active,
            expandedScope = expandedScope.takeIf(active::contains)
        )
    }
}
