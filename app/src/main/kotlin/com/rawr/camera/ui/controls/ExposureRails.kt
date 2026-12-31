package com.rawr.camera.ui.controls

import com.rawr.camera.i18n.tr
import com.rawr.camera.ui.CaptureColors
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.architecture.SetExposureCandidate
import com.rawr.camera.model.*
import com.rawr.camera.ui.CaptureDimens
import com.rawr.camera.ui.CaptureLabelStyle
import com.rawr.camera.ui.CaptureTestTags
import com.rawr.camera.ui.LocalCaptureHaptics
import com.rawr.camera.ui.LocalGlowStyle
import com.rawr.camera.ui.ViewfinderTextStyle
import com.rawr.camera.ui.detentScrub
import kotlin.math.abs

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
            .captureRulerSurface(active = dragging).tapBesideValueToStep(
                onValueDoubleTap = if (isEv && zeroEvId != null && zeroEvIndex != null) ({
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

/**
 * Rails are plain at rest; while [active] (being dragged) a thin glowing line fades in along the
 * bottom edge. The glow is drawn outside any clip so the bloom can leave the rail.
 */
@Composable
internal fun Modifier.captureRulerSurface(active: Boolean = false): Modifier {
    val glow by animateFloatAsState(if (active) 1f else 0f, tween(160), label = "ruler-glow-line")
    val color = CaptureColors.Accent
    val style = LocalGlowStyle.current
    return drawWithContent {
        drawContent()
        drawRulerGlowLine(glow, color, style)
    }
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
    val font = CaptureLabelStyle.fontFamily
    val textStyle = LocalTextStyle.current.merge(ViewfinderTextStyle)
    val anchorColor = Color.White.copy(alpha = .72f)
    val activeGlow by animateFloatAsState(
        targetValue = if (active) 1f else 0.56f,
        animationSpec = if (active) tween(85) else tween(420, easing = FastOutSlowInEasing),
        label = "tickCenterGlow"
    )
    Box(modifier) {
        ExposureRailMarks(
            atMinimum = atMinimum,
            atMaximum = atMaximum,
            trackOffsetPx = trackOffsetPx,
            activeGlow = activeGlow,
            modifier = Modifier.matchParentSize()
        )

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .width(CaptureDimens.ExposureCenterGap),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                tr(title),
                color = Color.White.copy(alpha = .78f),
                style = textStyle,
                fontFamily = font,
                fontWeight = FontWeight.Medium,
                fontSize = 7.sp,
                lineHeight = 8.sp,
                letterSpacing = .5.sp
            )
            Text(
                tr(current),
                color = if (active) lerp(Color.White, CaptureColors.Accent, 0.25f) else Color.White.copy(alpha = .98f),
                style = textStyle,
                fontFamily = font,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                lineHeight = 14.sp,
                maxLines = 1
            )
        }

        Text(
            tr(previous),
            color = anchorColor,
            style = textStyle,
            fontFamily = font,
            fontSize = 8.sp,
            lineHeight = 9.sp,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = CaptureDimens.ExposureHorizontalInset, bottom = 2.dp)
        )
        Text(
            tr(next),
            color = anchorColor,
            style = textStyle,
            fontFamily = font,
            fontSize = 8.sp,
            lineHeight = 9.sp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = CaptureDimens.ExposureHorizontalInset, bottom = 2.dp)
        )
    }
}

@Composable
private fun ExposureRailMarks(
    atMinimum: Boolean,
    atMaximum: Boolean,
    trackOffsetPx: Float,
    activeGlow: Float,
    modifier: Modifier
) {
    val marker = CaptureColors.Accent
    val glowStyle = LocalGlowStyle.current
    Canvas(modifier) {
        val inset = CaptureDimens.ExposureHorizontalInset.toPx()
        val left = inset
        val right = size.width - inset
        val center = size.width / 2f
        val halfGap = CaptureDimens.ExposureCenterGap.toPx() / 2f
        val gapLeft = center - halfGap
        val gapRight = center + halfGap
        val railCenterY = CaptureDimens.ExposureRailCenterY.toPx()
        val detent = CaptureDimens.ExposureDetentSpacing.toPx()
        val minor = detent / 3f
        val tickWidth = 1.dp.toPx()
        val shadowSpread = .6.dp.toPx()
        val glowRadius = (size.width * 0.36f).coerceAtLeast(1f)
        val edgeFadeWidth = (size.width * 0.08f).coerceAtLeast(1f)

        fun drawMark(x: Float, top: Float, width: Float, height: Float, color: Color) {
            val l = x - width / 2f
            drawRoundRect(
                color = Color.Black.copy(alpha = .70f),
                topLeft = Offset(l - shadowSpread, top - shadowSpread),
                size = Size(width + 2 * shadowSpread, height + 2 * shadowSpread),
                cornerRadius = CornerRadius(width / 2f + shadowSpread)
            )
            drawRoundRect(color, Offset(l, top), Size(width, height), CornerRadius(width / 2f))
        }

        fun drawSegment(from: Float, to: Float, skip: Boolean) {
            if (skip || to <= from) return
            var x = center + trackOffsetPx % detent
            var n = 0
            while (x > from - detent) {
                x -= minor
                n--
            }
            while (x < to + detent) {
                if (x in from..to) {
                    val major = n % 3 == 0
                    val baseH = (if (major) CaptureDimens.ExposureMajorTickHeight else CaptureDimens.ExposureMinorTickHeight).toPx()
                    val dist = abs(x - center)
                    // Per-tick Apple-style center-weighted glow: luminous at center, fading smoothly outward.
                    val falloff = (1f - dist / glowRadius).coerceIn(0f, 1f)
                    val centerWeight = falloff * falloff
                    val edgeFade = (minOf(x - left, right - x) / edgeFadeWidth).coerceIn(0.18f, 1f)
                    val h = baseH * (1f + 0.20f * centerWeight * activeGlow)
                    val baseAlpha = (if (major) .88f else .52f) * edgeFade
                    val tickColor = if (glowStyle != GlowStyle.Off && activeGlow > 0.01f && centerWeight > 0.01f) {
                        val lit = lerp(Color.White, marker, centerWeight * (0.35f + 0.55f * activeGlow))
                        lit.copy(alpha = (baseAlpha + 0.14f * centerWeight * activeGlow).coerceIn(0f, 1f))
                    } else {
                        Color.White.copy(alpha = baseAlpha)
                    }
                    if (glowStyle != GlowStyle.Off && activeGlow > 0.01f && centerWeight > 0.05f) {
                        val outerAlpha = (if (glowStyle == GlowStyle.Neon) 0.26f else 0.16f) * centerWeight * activeGlow * edgeFade
                        val outerW = tickWidth * (if (glowStyle == GlowStyle.Neon) 7.5f else 5.5f)
                        drawRoundRect(
                            color = marker.copy(alpha = outerAlpha),
                            topLeft = Offset(x - outerW / 2f, railCenterY - h / 2f - 2.dp.toPx()),
                            size = Size(outerW, h + 4.dp.toPx()),
                            cornerRadius = CornerRadius(outerW / 2f)
                        )
                        val coreHaloAlpha = (if (glowStyle == GlowStyle.Neon) 0.48f else 0.30f) * centerWeight * activeGlow * edgeFade
                        val coreHaloW = tickWidth * (if (glowStyle == GlowStyle.Neon) 3.8f else 2.8f)
                        drawRoundRect(
                            color = marker.copy(alpha = coreHaloAlpha),
                            topLeft = Offset(x - coreHaloW / 2f, railCenterY - h / 2f - 1.dp.toPx()),
                            size = Size(coreHaloW, h + 2.dp.toPx()),
                            cornerRadius = CornerRadius(coreHaloW / 2f)
                        )
                    }
                    drawMark(x, railCenterY - h / 2f, tickWidth, h, tickColor)
                }
                x += minor
                n++
            }
        }

        drawSegment(left, gapLeft, skip = atMinimum)
        drawSegment(gapRight, right, skip = atMaximum)

        val markerWidth = 1.5.dp.toPx()
        val markerColor = marker.copy(alpha = .96f)
        val topStart = CaptureDimens.ExposureIndexTop.toPx()
        val topEnd = CaptureDimens.ExposureIndexTopEnd.toPx()
        val bottomStart = CaptureDimens.ExposureIndexBottomStart.toPx()
        val bottomEnd = CaptureDimens.ExposureIndexBottom.toPx()

        for ((spread, alpha) in listOf(5f to .09f, 3.2f to .16f)) {
            val halo = markerColor.copy(alpha = alpha + alpha * 0.6f * activeGlow)
            val w = markerWidth * spread
            drawRoundRect(halo, Offset(center - w / 2f, topStart - w / 2f), Size(w, topEnd - topStart + w), CornerRadius(w / 2f))
            drawRoundRect(halo, Offset(center - w / 2f, bottomStart - w / 2f), Size(w, bottomEnd - bottomStart + w), CornerRadius(w / 2f))
        }
        drawMark(center, topStart, markerWidth, topEnd - topStart, markerColor)
        drawMark(center, bottomStart, markerWidth, bottomEnd - bottomStart, markerColor)
    }
}
