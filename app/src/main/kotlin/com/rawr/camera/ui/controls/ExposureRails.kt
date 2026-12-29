package com.rawr.camera.ui.controls

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.architecture.SetExposureCandidate
import com.rawr.camera.model.*
import com.rawr.camera.ui.CaptureDimens
import com.rawr.camera.ui.CaptureTestTags
import com.rawr.camera.ui.LocalCaptureHaptics
import com.rawr.camera.ui.detentScrub

@Composable
internal fun ExposureArea(state: CaptureUiState, dispatch: CaptureDispatch) {
    val owners = state.exposureOwners()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(CaptureDimens.ControlGap)) {
        owners.forEach { parameter ->
            ExposureScrub(parameter, state, dispatch, Modifier.weight(1f))
        }
    }
}

@Composable
internal fun ExposureScrub(
    parameter: ExposureParameter,
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    modifier: Modifier
) {
    val capability = state.capabilities.capabilityFor(parameter)
    val index = state.requestedCandidateIndexFor(parameter)
    val latestCommittedIndex by rememberUpdatedState(index)
    val latestRequestedId by rememberUpdatedState(state.requestedCandidateIdFor(parameter))
    val labels = capability.labelsAround(state.requestedCandidateIdFor(parameter))
    val title = parameter.displayLabel
    val haptics = LocalCaptureHaptics.current
    val isEv = parameter == ExposureParameter.Ev
    val zeroEvId = if (isEv) capability.zeroEvCandidateId() else null
    val zeroEvIndex = if (isEv && zeroEvId != null) capability.indexOf(zeroEvId).takeIf { it >= 0 } else null

    // Shutter/ISO use a dense backend grid so dragging feels continuous, while the
    // conventional 1/3-stop values act as magnetic detents. EV keeps the device's
    // native discrete compensation steps.
    var residualPx by remember(parameter, capability) { mutableFloatStateOf(0f) }
    var steppedPx by remember(parameter, capability) { mutableFloatStateOf(0f) }
    var dragging by remember(parameter, capability) { mutableStateOf(false) }
    var gestureIndex by remember(parameter, capability) { mutableIntStateOf(index) }
    val dragOffsetPx = steppedPx + residualPx
    val animatedTrackOffsetPx by animateFloatAsState(
        targetValue = if (dragging) dragOffsetPx else steppedPx,
        animationSpec = if (dragging) snap() else spring(dampingRatio = .78f, stiffness = 720f),
        label = "exposure-track-snap"
    )
    // The scale moves opposite the gesture beneath a fixed center index.
    val renderedTrackOffsetPx = -(if (dragging) dragOffsetPx else animatedTrackOffsetPx)

    Box(
        modifier
            .height(CaptureDimens.ExposureControlHeight)
            .testTag(
                when (parameter) {
                    ExposureParameter.Shutter -> CaptureTestTags.EXPOSURE_SCRUB_SHUTTER
                    ExposureParameter.Iso -> CaptureTestTags.EXPOSURE_SCRUB_ISO
                    ExposureParameter.Ev -> CaptureTestTags.EXPOSURE_SCRUB_EV
                }
            )
            .tapBesideValueToStep(
                onValueDoubleTap = if (isEv && zeroEvId != null && zeroEvIndex != null) ({
                    // Double-tap on the value resets EV to exactly +0.0. Drag movement cancels the tap, so a scrub
                    // never triggers a reset.
                    if (!dragging) {
                        haptics.selection()
                        gestureIndex = zeroEvIndex
                        residualPx = 0f
                        steppedPx = 0f
                        if (latestRequestedId != zeroEvId) dispatch(SetExposureCandidate(parameter, zeroEvId))
                    }
                }) else null
            ) { direction ->
                val target = capability.steppedIndex(latestCommittedIndex, direction)
                if (target != latestCommittedIndex) {
                    haptics.sliderTick()
                    gestureIndex = target
                    residualPx = 0f
                    steppedPx = 0f
                    dispatch(SetExposureCandidate(parameter, capability.candidates[target].id))
                }
            }.pointerInput(state.orientation, parameter, capability) {
                val detentPx = CaptureDimens.ExposureDetentSpacing.toPx()
                // Shutter/ISO use a dense 1/24-EV backend grid. One conventional
                // 1/3-stop interval therefore spans eight fine candidates. EV remains
                // on its device-advertised discrete grid and keeps the original spacing.
                val magnetic = capability.magneticSnapAnchorIds.isNotEmpty()
                val fineStepPx = if (magnetic) detentPx / 8f else detentPx
                var ticks = com.rawr.camera.ui.RulerTicks(detentPx / 3f)
                var travel = 0f
                val magneticReleasePx = if (magnetic) fineStepPx * 2.25f else fineStepPx
                detectDragGestures(
                    onDragStart = {
                        dragging = true
                        travel = 0f
                        ticks = com.rawr.camera.ui.RulerTicks(detentPx / 3f)
                        gestureIndex = latestCommittedIndex
                        residualPx = 0f
                        steppedPx = if (isEv) 0f else animatedTrackOffsetPx % detentPx
                    },
                    onDrag = { change, drag ->
                        change.consume()
                        val result = detentScrub(
                            index = gestureIndex,
                            trackOffsetPx = residualPx,
                            // Physical landscape maps to this same local horizontal axis.
                            deltaPx = drag.x,
                            lastIndex = capability.candidates.lastIndex,
                            fineStepPx = fineStepPx,
                            magneticReleasePx = magneticReleasePx,
                            magnetic = magnetic,
                            isAnchor = { capability.candidates[it].id in capability.magneticSnapAnchorIds }
                        ) { next, _ ->
                            if (isEv) dispatch(SetExposureCandidate(parameter, capability.candidates[next].id))
                        }
                        travel += result.steppedDistancePx
                        if (ticks.crossed(travel + result.trackOffsetPx)) haptics.sliderTick()
                        if (!isEv && result.index != gestureIndex) {
                            dispatch(SetExposureCandidate(parameter, capability.candidates[result.index].id))
                        }
                        gestureIndex = result.index
                        // Fine stops move the drawn scale by less than a full tick interval.
                        if (!isEv) steppedPx += result.steppedDistancePx
                        residualPx = result.trackOffsetPx
                    },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false }
                )
            }.semantics {
                contentDescription =
                    "$title scrub. ${labels.current}. Previous anchor ${labels.previousAnchor}. Next anchor ${labels.nextAnchor}. ${if (state.orientation == Orientation.Portrait) "Right" else "Up"} is brighter." +
                        if (isEv) " Double tap to reset." else ""
            }
    ) {
        ReferenceExposureRail(
            title = title,
            current = labels.current,
            previous = labels.previousAnchor,
            next = labels.nextAnchor,
            atMinimum = index == 0,
            atMaximum = index == capability.candidates.lastIndex,
            trackOffsetPx = renderedTrackOffsetPx,
            active = dragging,
            modifier = Modifier.matchParentSize()
        )
    }
}

/** Half the width of the zone around the centre value that tap-to-step leaves alone. */
internal val RulerValueHalfWidth = 36.dp

/** Which way a tap at [x] steps: left of the centre value lowers, right raises, null on the value itself. */
internal fun rulerTapDirection(x: Float, width: Float, valueHalfWidthPx: Float): Int? = when {
    x < width / 2f - valueHalfWidthPx -> -1
    x > width / 2f + valueHalfWidthPx -> 1
    else -> null
}

/**
 * Tap beside the centre value to step by one: left lowers, right raises, applied on release so it feels instant
 * (a double-tap steps twice). Taps on the value itself never step; a double-tap there runs [onValueDoubleTap].
 * One detector does both, because two tap detectors on a node consume each other's touch-up.
 */
internal fun Modifier.tapBesideValueToStep(
    enabled: Boolean = true,
    onValueDoubleTap: (() -> Unit)? = null,
    onStep: (Int) -> Unit
): Modifier = if (!enabled) this else pointerInput(onValueDoubleTap != null) {
    val half = RulerValueHalfWidth.toPx()
    detectTapGestures(
        onPress = { offset ->
            if (tryAwaitRelease()) rulerTapDirection(offset.x, size.width.toFloat(), half)?.let(onStep)
        },
        onDoubleTap = { offset ->
            if (rulerTapDirection(offset.x, size.width.toFloat(), half) == null) onValueDoubleTap?.invoke()
        }
    )
}

/** One step along the candidates; shutter/ISO move between the conventional 1/3-stop anchors, not the dense grid. */
private fun DiscreteExposureCapability.steppedIndex(from: Int, direction: Int): Int {
    var i = (from + direction).coerceIn(0, candidates.lastIndex)
    if (magneticSnapAnchorIds.isEmpty()) return i
    while (i in 1 until candidates.lastIndex && candidates[i].id !in magneticSnapAnchorIds) i += direction
    return i.coerceIn(0, candidates.lastIndex)
}

@Composable
internal fun ReferenceExposureRail(
    title: String,
    current: String,
    previous: String,
    next: String,
    atMinimum: Boolean,
    atMaximum: Boolean,
    trackOffsetPx: Float,
    modifier: Modifier = Modifier,
    active: Boolean = false
) {
    // Title and current value now live in the machined Leica Bay header above the well
    // so the micrometer scale gets the full width with zero cramped center text.
    val _title = title
    val _current = current
    if (_title.isEmpty() && _current.isEmpty()) Unit
    LeicaMicrometerWell(
        previous = previous,
        next = next,
        atMinimum = atMinimum,
        atMaximum = atMaximum,
        trackOffsetPx = trackOffsetPx,
        active = active,
        modifier = modifier
    )
}
