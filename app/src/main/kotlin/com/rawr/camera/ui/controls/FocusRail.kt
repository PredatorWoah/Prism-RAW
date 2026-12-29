package com.rawr.camera.ui.controls

import com.rawr.camera.ui.withLiveReadouts
import com.rawr.camera.ui.controls.MfExposureScrub
import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.architecture.SetManualFocus
import com.rawr.camera.model.*
import com.rawr.camera.ui.CaptureDimens
import com.rawr.camera.ui.CaptureTestTags
import com.rawr.camera.ui.LocalCaptureHaptics

/**
 * Manual-focus rail using the exact same reference-rail visuals as the
 * EV/ISO/Shutter scrubs ([ReferenceExposureRail]).
 * Drag is continuous and relative: the gesture starts at the current lens
 * distance and applies deltas, so there is no jump to the finger position.
 */
@Composable
internal fun MfExposureScrub(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    modifier: Modifier = Modifier,
    onScrubbingChanged: (Boolean) -> Unit = {}
) {
    val latestOnScrubbing by rememberUpdatedState(onScrubbingChanged)
    DisposableEffect(Unit) {
        onDispose { latestOnScrubbing(false) }
    }
    val state = state.withLiveReadouts()
    val haptics = LocalCaptureHaptics.current
    val capability = state.capabilities.manualFocus
    // The rail stays interactive outside MF: touching it auto-enters MF
    // (controller flips the mode on SetManualFocus). Only truly disabled when
    // the camera has no manual focus.
    val interactive = capability.supported
    val mf = state.focus.mfNormalized
    val latestMf by rememberUpdatedState(mf)
    val latestInMf by rememberUpdatedState(state.focus.mode == FocusMode.Mf)
    // Drag base when auto-entering from AF: the live lens position, so the first
    // movement continues from current focus instead of jumping to a stale value.
    val latestEntryBase by rememberUpdatedState(
        state.focus.appliedFocusDiopters?.let {
            mfNormalizedFromDiopters(it, capability.minimumFocusDistance)
        } ?: mf
    )
    val readout = state.focusDistanceLabel()
    val ladder = FocusLadder.forCapability(capability)

    var railWidthPx by remember { mutableIntStateOf(1) }
    var rawTrackOffsetPx by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var dragStartValue by remember { mutableFloatStateOf(mf) }
    var accumulatedPx by remember { mutableFloatStateOf(0f) }
    val animatedTrackOffsetPx by animateFloatAsState(
        targetValue = if (dragging) rawTrackOffsetPx else 0f,
        animationSpec = if (dragging) snap() else spring(dampingRatio = .78f, stiffness = 720f),
        label = "mf-track-snap"
    )
    // Same inverted presentation as the exposure rails: dragging right moves toward
    // far/∞ while the numbered scale travels left underneath the fixed center index.
    val renderedTrackOffsetPx = -(if (dragging) rawTrackOffsetPx else animatedTrackOffsetPx)

    fun setFocus(value: Float) {
        if (!interactive) return
        val clamped = value.coerceIn(capability.minNormalized, capability.maxNormalized)
        val anchor = ladder?.anchorNear(clamped, MF_RAIL_ANCHOR_SNAP)
        if (!dragging) haptics.sliderTick()
        dispatch(SetManualFocus(anchor?.normalized ?: clamped))
    }

    fun elasticVisual(accumulated: Float, start: Float, widthPx: Float): Float {
        if (widthPx <= 0f) return 0f
        val unclamped = start + accumulated / widthPx
        val clamped =
            unclamped.coerceIn(capability.minNormalized, capability.maxNormalized)
        val inRangePx = (clamped - start) * widthPx
        val overshoot = accumulated - inRangePx
        return inRangePx + overshoot * .18f
    }

    Box(
        modifier
            .height(CaptureDimens.ExposureControlHeight)
            .testTag(CaptureTestTags.FOCUS_SCRUB)
            .then(if (interactive) Modifier else Modifier.graphicsLayer(alpha = .45f))
            .then(
                if (interactive) {
                    Modifier.pointerInput(railWidthPx) {
                        detectTapGestures(
                            onTap = { offset ->
                                if (railWidthPx > 0) {
                                    val fraction = offset.x / railWidthPx
                                    setFocus(
                                        when {
                                            fraction >= 1f - MF_RAIL_END_ZONE -> 1f
                                            fraction <= MF_RAIL_END_ZONE -> 0f
                                            else -> fraction
                                        }
                                    )
                                }
                            }
                        )
                    }
                } else {
                    Modifier
                }
            )
            .then(
                if (interactive) {
                    Modifier.pointerInput(railWidthPx) {
                        var ticks = com.rawr.camera.ui.RulerTicks(CaptureDimens.ExposureDetentSpacing.toPx() / 3f)
                        try {
                            detectDragGestures(
                                onDragStart = {
                                    dragging = true
                                    latestOnScrubbing(true)
                                    // Auto-enter base: live lens position when coming
                                    // from AF, current value when already in MF.
                                    // Mode is read via updated-state because this
                                    // pointerInput block does not restart on mode taps.
                                    dragStartValue =
                                        if (latestInMf) latestMf else latestEntryBase
                                    accumulatedPx = 0f
                                    rawTrackOffsetPx = 0f
                                    ticks = com.rawr.camera.ui.RulerTicks(CaptureDimens.ExposureDetentSpacing.toPx() / 3f)
                                },
                                onDrag = { change, drag ->
                                    change.consume()
                                    if (railWidthPx > 0) {
                                        accumulatedPx += drag.x
                                        setFocus(dragStartValue + accumulatedPx / railWidthPx)
                                        rawTrackOffsetPx =
                                            elasticVisual(accumulatedPx, dragStartValue, railWidthPx.toFloat())
                                        if (ticks.crossed(rawTrackOffsetPx)) haptics.sliderTick()
                                    }
                                },
                                onDragEnd = {
                                    dragging = false
                                    latestOnScrubbing(false)
                                    rawTrackOffsetPx = 0f
                                },
                                onDragCancel = {
                                    dragging = false
                                    latestOnScrubbing(false)
                                    rawTrackOffsetPx = 0f
                                }
                            )
                        } finally {
                            dragging = false
                            latestOnScrubbing(false)
                            rawTrackOffsetPx = 0f
                        }
                    }
                } else {
                    Modifier
                }
            )
            .onSizeChanged { railWidthPx = it.width.coerceAtLeast(1) }
            .semantics {
                contentDescription =
                    "Manual focus scrub. $readout. ${if (state.orientation == Orientation.Portrait) "Right" else "Up"} is far. Drag or tap to focus manually."
            }
    ) {
        ReferenceExposureRail(
            title = "FOCUS",
            current = readout,
            previous = "NEAR",
            next = "∞",
            atMinimum = mf <= capability.minNormalized + 1e-6f,
            atMaximum = mf >= capability.maxNormalized - 1e-6f,
            trackOffsetPx = renderedTrackOffsetPx,
            active = dragging,
            modifier = Modifier.matchParentSize()
        )
    }
}

/** Rail share at each end that snaps a tap to NEAR / ∞. */
private const val MF_RAIL_END_ZONE = .06f

/** Drag positions this close to a ladder anchor snap onto it. */
private const val MF_RAIL_ANCHOR_SNAP = .015f
