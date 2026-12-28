package com.rawr.camera.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.model.ZoomAnchor
import com.rawr.camera.model.ZoomTopology
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Floating Liquid Glass zoom ruler & quick-stop presets (`0.6×..20×`).
 * Always honest: marks digital crops with a subtle `CROP` badge and never upscales JPEGs or DNGs.
 */
@Composable
internal fun ObsidianZoomDial(
    visible: Boolean,
    totalZoom: Float,
    digitalFactor: Float,
    equivalentMm: Int?,
    anchors: List<ZoomAnchor>,
    onSelectZoom: (Float) -> Unit,
    onInteract: () -> Unit,
    modifier: Modifier = Modifier,
    isHardwareIsz: Boolean = false,
    focalLengthLabels: Boolean = false
) {
    val haptics = LocalCaptureHaptics.current
    val accent = CaptureColors.Accent
    val minZoom = ZoomTopology.minZoom(anchors)
    val maxZoom = ZoomTopology.maxZoom(anchors)
    val presets = remember(anchors) { ZoomTopology.presets(anchors) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val mainMm = remember(anchors, context) {
        val mainAnchor = anchors.firstOrNull { abs(it.baseZoom - 1.0f) < 0.1f } ?: anchors.firstOrNull()
        val lens = mainAnchor?.group?.lenses?.firstOrNull { it.id == mainAnchor.representativeLensId }
            ?: mainAnchor?.group?.lenses?.firstOrNull()
        lens?.let { LensOpticsResolver.resolve(context, it).equivalentFocalMm }
    }
    val classic = remember(anchors, context) {
        ZoomTopology.classicStops(anchors.mapNotNull { anchor ->
            val lens = anchor.group.lenses.firstOrNull { it.id == anchor.representativeLensId }
                ?: anchor.group.lenses.firstOrNull() ?: return@mapNotNull null
            LensOpticsResolver.resolve(context, lens).equivalentFocalMm?.let { anchor.baseZoom to it }
        }, maxZoom)
    }
    val latestZoom by rememberUpdatedState(totalZoom)
    val latestOnSelect by rememberUpdatedState(onSelectZoom)
    val latestOnInteract by rememberUpdatedState(onInteract)
    val smoothOut = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
    val isCrop = digitalFactor > 1.001f

    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = scaleIn(tween(150, easing = smoothOut), initialScale = 0.90f, transformOrigin = TransformOrigin(0.5f, 1f)) +
            fadeIn(tween(130, easing = smoothOut)),
        exit = scaleOut(tween(140, easing = smoothOut), targetScale = 0.92f, transformOrigin = TransformOrigin(0.5f, 1f)) +
            fadeOut(tween(120, easing = smoothOut))
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 368.dp)
                .fillMaxWidth()
                .testTag("obsidian_zoom_dial")
                .glass(RoundedCornerShape(22.dp), source = LocalGlass.current, style = GlassStyle.Frosted, dock = true, elevation = 6.dp)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = ZoomTopology.formatZoom(totalZoom),
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = CaptureMono,
                    modifier = Modifier.testTag("zoom_dial_readout")
                )
                if (equivalentMm != null) {
                    val zoomedMm = (equivalentMm * digitalFactor).roundToInt()
                    Text(
                        text = "${zoomedMm}mm",
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 12.sp,
                        fontFamily = CaptureMono
                    )
                }
                if (isHardwareIsz && !isCrop) {
                    Text(
                        text = "ISZ",
                        color = accent,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        modifier = Modifier
                            .background(GlassSelectedFill, CircleShape)
                            .border(0.75.dp, GlassSelectedBorder, CircleShape)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                } else if (isCrop) {
                    Text(
                        text = "CROP",
                        color = accent,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        modifier = Modifier
                            .background(GlassSelectedFill, CircleShape)
                            .border(0.75.dp, GlassSelectedBorder, CircleShape)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            // Logarithmic scrubbable ruler: smooth precision from 0.6x to 20x.
            var lastStopHit by remember { mutableFloatStateOf(-1f) }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .pointerInput(minZoom, maxZoom, presets) {
                        detectHorizontalDragGestures(
                            onDragStart = {
                                lastStopHit = -1f
                                latestOnInteract()
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                latestOnInteract()
                                val logMin = ln(minZoom.coerceAtLeast(0.4f))
                                val logMax = ln(maxZoom.coerceAtLeast(minZoom + 0.1f))
                                val span = (logMax - logMin).coerceAtLeast(0.01f)
                                val currentLog = ln(latestZoom.coerceIn(minZoom, maxZoom))
                                // Dragging left zooms IN (matches physical lens barrel rotation).
                                val nextLog = (currentLog - (dragAmount / size.width.toFloat()) * span).coerceIn(logMin, logMax)
                                val nextZoom = exp(nextLog).coerceIn(minZoom, maxZoom)
                                val near = presets.firstOrNull { abs(it - nextZoom) / it < 0.035f }
                                if (near != null && near != lastStopHit) {
                                    lastStopHit = near
                                    haptics.detent()
                                } else if (near == null) {
                                    lastStopHit = -1f
                                    haptics.sliderTick()
                                }
                                latestOnSelect(nextZoom)
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.fillMaxWidth().padding(horizontal = 4.dp).height(24.dp)) {
                    val logMin = ln(minZoom.coerceAtLeast(0.4f))
                    val logMax = ln(maxZoom.coerceAtLeast(minZoom + 0.1f))
                    val span = (logMax - logMin).coerceAtLeast(0.01f)
                    val curFrac = ((ln(totalZoom.coerceIn(minZoom, maxZoom)) - logMin) / span).coerceIn(0f, 1f)
                    val w = size.width
                    val cy = size.height * 0.5f

                    val ticks = 40
                    for (i in 0..ticks) {
                        val f = i.toFloat() / ticks
                        val x = f * w
                        val major = i % 5 == 0
                        val h = if (major) 12.dp.toPx() else 6.dp.toPx()
                        drawLine(
                            color = Color.White.copy(alpha = if (major) 0.58f else 0.24f),
                            start = Offset(x, cy - h * 0.5f),
                            end = Offset(x, cy + h * 0.5f),
                            strokeWidth = if (major) 1.4.dp.toPx() else 1.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                    presets.forEach { stop ->
                        val f = ((ln(stop.coerceIn(minZoom, maxZoom)) - logMin) / span).coerceIn(0f, 1f)
                        drawCircle(
                            color = Color.White.copy(alpha = 0.85f),
                            radius = 2.dp.toPx(),
                            center = Offset(f * w, size.height - 2.dp.toPx())
                        )
                    }
                    // Active needle marker.
                    val px = curFrac * w
                    drawLine(
                        color = accent,
                        start = Offset(px, 0f),
                        end = Offset(px, size.height),
                        strokeWidth = 2.4.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            if (classic.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    classic.forEach { (mm, zoom) ->
                        val active = equivalentMm != null && (equivalentMm * digitalFactor).roundToInt() == mm
                        Box(Modifier.weight(1f).height(30.dp).clip(CircleShape)
                            .then(if (active) Modifier.background(GlassSelectedFill)
                                .border(1.dp, GlassSelectedBorder, CircleShape) else Modifier)
                            .testTag("zoom_mm_$mm")
                            .holdDetail("${mm}mm", "Frame a JPEG crop at this equivalent focal length. RAW keeps the full sensor frame.")
                            .clickable {
                                haptics.selection()
                                latestOnInteract()
                                latestOnSelect(zoom)
                            }, contentAlignment = Alignment.Center) {
                            Text("${mm}mm", color = if (active) accent else Color.White, fontSize = 10.sp, maxLines = 1)
                        }
                    }
                }
            }
            // Quick-tap preset pills.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                presets.forEach { stop ->
                    val active = abs(totalZoom - stop) / stop.coerceAtLeast(0.5f) < 0.01f
                    val stopMm = mainMm?.let { (it * stop).roundToInt() }
                    Box(
                        modifier = Modifier
                            .height(26.dp)
                            .weight(1f)
                            .clip(CircleShape)
                            .then(
                                if (active) Modifier
                                    .background(GlassSelectedFill, CircleShape)
                                    .border(0.85.dp, GlassSelectedBorder, CircleShape)
                                else Modifier.background(Color.White.copy(alpha = 0.08f), CircleShape)
                            )
                            .testTag("zoom_preset_${stop.toString().replace('.', '_')}")
                            .clickable(role = Role.Button) {
                                haptics.selection()
                                latestOnInteract()
                                latestOnSelect(stop)
                            }
                            .padding(horizontal = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = ZoomTopology.formatStopLabel(stop, active, stopMm, focalLengthLabels),
                            color = if (active) Color.White else Color.White.copy(alpha = 0.80f),
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
