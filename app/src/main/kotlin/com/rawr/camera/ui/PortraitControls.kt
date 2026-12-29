package com.rawr.camera.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.model.ZoomAnchor
import com.rawr.camera.model.ZoomTopology
import com.rawr.camera.model.apertures
import com.rawr.camera.ui.controls.LeicaMicrometerWell
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ApertureSlider(value: Float, modifier: Modifier, change: (Float) -> Unit) {
    val accent = LocalPalette.current.accent
    val haptics = LocalCaptureHaptics.current
    val index = apertures.indexOf(value).coerceAtLeast(0)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            "ƒ/" + value.toString().removeSuffix(".0"),
            color = Color(0xFFF5F5F7),
            fontFamily = CaptureMono,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.width(46.dp)
        )
        Slider(
            value = index.toFloat(),
            onValueChange = {
                val next = apertures[it.roundToInt().coerceIn(0, apertures.lastIndex)]
                if (next != value) { haptics.selection(); change(next) }
            },
            valueRange = 0f..apertures.lastIndex.toFloat(),
            steps = apertures.size - 2,
            thumb = {
                Box(
                    Modifier
                        .size(16.dp)
                        .border(1.dp, Color.Black.copy(alpha = 0.35f), CircleShape)
                        .padding(0.5.dp)
                        .background(Color(0xFFF5F5F7), CircleShape)
                        .border(2.dp, accent, CircleShape)
                )
            },
            track = { state ->
                val range = (state.valueRange.endInclusive - state.valueRange.start).coerceAtLeast(1f)
                val fraction = ((state.value - state.valueRange.start) / range).coerceIn(0f, 1f)
                BoxWithConstraints(
                    Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.22f))
                ) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .width(maxWidth * fraction)
                            .background(accent, CircleShape)
                    )
                }
            },
            modifier = Modifier.weight(1f).testTag("portrait_aperture").semantics { contentDescription = "Virtual aperture" }
        )
    }
}

/**
 * Leica-grade Portrait Studio controls for the Unified Machined Bay:
 * - Row 1: `35 · 50 · 85 mm` focal plates + live `ƒ/2.0` readout + inline LUT chip slot.
 * - Row 2: Full-width machined [LeicaMicrometerWell] aperture dial with Apple center glow.
 */
@Composable
internal fun PortraitControls(
    anchors: List<ZoomAnchor>,
    zoom: Float,
    select: (Float) -> Unit,
    aperture: Float,
    change: (Float) -> Unit,
    inlineLookChip: (@Composable () -> Unit)? = null
) {
    val context = LocalContext.current
    val haptic = LocalCaptureHaptics.current
    val accent = CaptureColors.Accent
    val stops = remember(anchors, context) {
        val optics = anchors.mapNotNull { anchor ->
            val lens = anchor.group.lenses.firstOrNull { it.id == anchor.representativeLensId } ?: return@mapNotNull null
            anchor.baseZoom to (LensOpticsResolver.resolve(context, lens).equivalentFocalMm ?: return@mapNotNull null)
        }
        val classic = ZoomTopology.classicStops(optics, 20f)
        val main = optics.minByOrNull { abs(it.first - 1f) }?.second ?: 24
        listOf(35, 50, 85).associateWith { mm ->
            optics.firstOrNull { abs(it.second - mm) <= 2 }?.first ?: classic[mm] ?: mm.toFloat() / main
        }
    }
    val currentIndex = apertures.indexOf(aperture).coerceAtLeast(0)
    val latestIndex by rememberUpdatedState(currentIndex)
    val latestChange by rememberUpdatedState(change)
    var dragging by remember { mutableStateOf(false) }
    var dragAccum by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(28.dp).padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                stops.forEach { (mm, target) ->
                    val selected = abs(zoom - target) < .06f
                    Box(
                        Modifier
                            .height(24.dp)
                            .widthIn(min = 34.dp)
                            .background(Color(0xFF0E1015), CircleShape)
                            .border(
                                width = 1.dp,
                                brush = Brush.verticalGradient(
                                    if (selected) listOf(accent.copy(alpha = 0.80f), accent.copy(alpha = 0.34f))
                                    else listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.05f))
                                ),
                                shape = CircleShape
                            )
                            .clip(CircleShape)
                            .holdDetail("$mm mm Portrait", "Frames at ${mm}mm equivalent using optical lens or honest digital crop.")
                            .testTag("portrait_$mm")
                            .semantics { contentDescription = "$mm mm" }
                            .clickable(role = Role.Button) { haptic.selection(); select(target) }
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "$mm",
                            color = if (selected) accent else Color.White.copy(alpha = 0.78f),
                            fontFamily = CaptureMono,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 10.sp
                        )
                    }
                }
                Text(
                    "ƒ/" + aperture.toString().removeSuffix(".0"),
                    color = Color(0xFFF5F5F7),
                    fontFamily = CaptureMono,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 6.dp)
                )
            }
            inlineLookChip?.invoke()
        }

        val trackOffsetPx = -(currentIndex * CaptureDimens.ExposureDetentSpacing.value * androidx.compose.ui.platform.LocalDensity.current.density) - dragAccum
        LeicaMicrometerWell(
            previous = "ƒ/1.4",
            next = "ƒ/16",
            atMinimum = currentIndex == 0,
            atMaximum = currentIndex == apertures.lastIndex,
            trackOffsetPx = trackOffsetPx,
            active = dragging,
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .testTag("portrait_aperture")
                .semantics { contentDescription = "Virtual aperture" }
                .pointerInput(Unit) {
                    val stepPx = CaptureDimens.ExposureDetentSpacing.toPx()
                    var startIndex = latestIndex
                    var totalDrag = 0f
                    detectDragGestures(
                        onDragStart = {
                            dragging = true
                            startIndex = latestIndex
                            totalDrag = 0f
                            dragAccum = 0f
                        },
                        onDrag = { changeEvent, drag ->
                            changeEvent.consume()
                            totalDrag += drag.x
                            dragAccum = totalDrag
                            val deltaSteps = (-totalDrag / stepPx).roundToInt()
                            val nextIdx = (startIndex + deltaSteps).coerceIn(0, apertures.lastIndex)
                            val nextAperture = apertures[nextIdx]
                            if (nextIdx != latestIndex) {
                                haptic.sliderTick()
                                latestChange(nextAperture)
                            }
                        },
                        onDragEnd = { dragging = false; dragAccum = 0f },
                        onDragCancel = { dragging = false; dragAccum = 0f }
                    )
                }
        )
    }
}
