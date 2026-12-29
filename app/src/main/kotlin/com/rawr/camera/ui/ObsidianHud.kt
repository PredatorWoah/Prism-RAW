package com.rawr.camera.ui

import com.rawr.camera.model.evReadout
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.ExposureFormat
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun ObsidianHudPill(
    state: CaptureUiState,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptics = LocalCaptureHaptics.current
    val activeLens = state.capabilities.lenses.firstOrNull { it.id == state.selectedLensId }
        ?: state.capabilities.lenses.first()
    val optics = remember(activeLens) { LensOpticsResolver.resolve(context, activeLens) }
    val live = state.withLiveReadouts()
    val applied = live.exposureApplied
    var extended by rememberSaveable { mutableStateOf(false) }

    val digitalZoom = state.digitalZoomFactor
    val isCrop = digitalZoom > 1.001f
    val parts = buildList {
        optics.equivalentFocalMm?.let { base ->
            val mm = if (isCrop) (base * digitalZoom).roundToInt() else base
            add("${mm}mm")
        }
        if (isCrop && extended) {
            add("${String.format(Locale.US, "%.1f", digitalZoom)}×")
        }
        optics.aperture?.let { add("f/%.1f".format(Locale.US, it)) }
        applied.shutter?.displayLabel?.let { add(it) }
        applied.iso?.displayLabel?.let { add("ISO $it") }
        live.evReadout()?.let { add(it) }
        if (extended) {
            add("${live.whiteBalanceTemperatureK}K")
            live.focus.appliedFocusDiopters?.let { add(ExposureFormat.formatFocusDistance(it)) }
        }
    }
    if (parts.isEmpty()) return

    val label = parts.joinToString(" · ")
    val interaction = remember { MutableInteractionSource() }
    val press = rememberLiquidPress(interaction)
    val pillShape = RoundedCornerShape(12.dp)

    Box(
        modifier = modifier
            .height(24.dp)
            .animateContentSize(spring(dampingRatio = 0.85f, stiffness = 540f))
            .liquidPressScale({ press.value })
            .background(Color(0xFF0E1015), pillShape)
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.06f))
                ),
                shape = pillShape
            )
            .clip(pillShape)
            .holdDetail(
                "Live Telemetry HUD",
                "Tap to switch between compact and extended camera readouts. Toggle on or off in Customize."
            )
            .testTag("obsidian_hud_pill")
            .semantics { contentDescription = "Camera telemetry: $label" }
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = {
                    haptics.selection()
                    extended = !extended
                }
            )
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.96f),
            style = TextStyle(
                fontFamily = CaptureMono,
                fontSize = 9.sp,
                lineHeight = 12.sp,
                letterSpacing = (-0.2).sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
                shadow = androidx.compose.ui.graphics.Shadow(
                    color = Color.Black.copy(alpha = 0.55f),
                    offset = androidx.compose.ui.geometry.Offset(0f, 1f),
                    blurRadius = 3f
                )
            ),
            maxLines = if (extended) 2 else 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
