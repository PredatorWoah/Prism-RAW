package com.rawr.camera.ui.drawers

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rawr.camera.model.CaptureOutputFormat
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.ui.CaptureColors
import com.rawr.camera.ui.CaptureTestTags
import com.rawr.camera.ui.CaptureText
import com.rawr.camera.ui.GlassSelectedBorder
import com.rawr.camera.ui.GlassSelectedFill
import com.rawr.camera.ui.GlassStyle
import com.rawr.camera.ui.GlassTileBorder
import com.rawr.camera.ui.LabelColor
import com.rawr.camera.ui.MutedLabelColor
import com.rawr.camera.ui.TileColor
import com.rawr.camera.ui.TileShape
import com.rawr.camera.ui.glass
import com.rawr.camera.ui.holdDetail
import com.rawr.camera.ui.verticalSwipe
import com.rawr.camera.ui.withLiveReadouts
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun ObsidianDiagnosticsSheet(
    state: CaptureUiState,
    multiframeEnabled: Boolean,
    maxSheetHeight: Dp,
    onClose: () -> Unit
) {
    val live = state.withLiveReadouts()
    val diag = live.diagnostics
    val shape = RoundedCornerShape(26.dp)
    val lens = state.capabilities.lenses.firstOrNull { it.id == state.selectedLensId }
    val physId = diag.physicalCameraId.ifBlank { lens?.physicalCameraId.orEmpty() }
    val cameraLabel = if (physId.isNotBlank()) "ID ${diag.cameraId.ifBlank { "?" }} (Phys $physId)" else "ID ${diag.cameraId.ifBlank { "?" }}"
    val sensorLabel = if (diag.rawWidth > 0 && diag.rawHeight > 0) "${diag.rawWidth}×${diag.rawHeight}" else "Probing…"
    val keptSuffix = if (diag.keptWidth > 0 && diag.keptHeight > 0 && (diag.keptWidth != diag.rawWidth || diag.keptHeight != diag.rawHeight)) {
        "Kept ${diag.keptWidth}×${diag.keptHeight}"
    } else null
    val fpsLabel = buildString {
        append(live.rawFps?.let { "${it.roundToInt()} RAW" } ?: "— RAW")
        append(" / ")
        append(live.viewfinderFps?.let { "${it.roundToInt()} VF" } ?: "— VF")
    }
    val format = CaptureOutputFormat.from(state.dngEnabled, state.jpegEnabled, state.capabilities.dngOnly)
    val formatLabel = when (format) {
        CaptureOutputFormat.Dng -> if (state.capabilities.dngOnly) "DNG Only (Full Res)" else "DNG"
        CaptureOutputFormat.DngAndJpeg -> "DNG + JPG"
        CaptureOutputFormat.Jpeg -> "JPG"
    }

    Column(
        Modifier
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .widthIn(max = 540.dp)
            .fillMaxWidth()
            .heightIn(max = maxSheetHeight)
            .testTag("obsidian_diagnostics_sheet")
            .glass(shape, style = GlassStyle.Frosted, dock = true, elevation = 10.dp)
            .clip(shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().verticalSwipe(down = false, onSwipe = onClose),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            CaptureText(
                "HAL & ZSL Diagnostics",
                LabelColor,
                size = 15,
                emphasized = true,
                modifier = Modifier.padding(start = 2.dp)
            )
            Icon(
                Icons.Rounded.Close,
                "Close diagnostics",
                tint = Color.White,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .testTag(CaptureTestTags.panelItem("close_diagnostics"))
                    .holdDetail("Close Diagnostics", "Return to the camera viewfinder.")
                    .clickable(onClick = onClose)
                    .padding(8.dp)
            )
        }

        Column(
            Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ZslRingCard(diag.zslTotal, diag.zslReady, diag.zslPinned, diag.zslFree, diag.zslUsedBytes, multiframeEnabled)

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DiagnosticMetricTile(
                    id = "diag_profile",
                    title = "Device Profile",
                    value = state.capabilities.cameraProfileId.ifBlank { "generic" },
                    hint = "Active device calibration & camera routing profile loaded by the native engine.",
                    modifier = Modifier.weight(1f)
                )
                DiagnosticMetricTile(
                    id = "diag_lens",
                    title = "Active Lens",
                    value = lens?.displayName?.ifBlank { state.selectedLensId } ?: state.selectedLensId.ifBlank { "—" },
                    hint = "Selected logical lens and resolution variant currently streaming.",
                    modifier = Modifier.weight(1f)
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DiagnosticMetricTile(
                    id = "diag_camera_id",
                    title = "Camera IDs",
                    value = cameraLabel,
                    hint = "Camera2 logical open ID and physical sub-sensor ID.",
                    modifier = Modifier.weight(1f)
                )
                DiagnosticMetricTile(
                    id = "diag_raw_size",
                    title = "RAW Geometry",
                    value = if (keptSuffix != null) "$sensorLabel ($keptSuffix)" else sensorLabel,
                    hint = "Raw sensor buffer dimensions from the Camera2 session.",
                    modifier = Modifier.weight(1f)
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DiagnosticMetricTile(
                    id = "diag_ingress",
                    title = "Ingress Path",
                    value = if (diag.rawCpuIngress) "CPU Copy" else "GPU Zero-Copy",
                    hint = "GPU Zero-Copy imports sensor buffers directly into Vulkan without CPU copies.",
                    active = !diag.rawCpuIngress,
                    modifier = Modifier.weight(1f)
                )
                DiagnosticMetricTile(
                    id = "diag_fps",
                    title = "Stream Rates",
                    value = fpsLabel,
                    hint = "Sensor-reported RAW frame rate vs measured viewfinder presentation FPS.",
                    modifier = Modifier.weight(1f)
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DiagnosticMetricTile(
                    id = "diag_af",
                    title = "AF Engine State",
                    value = formatAfState(diag.afState),
                    hint = "Live Camera2 CONTROL_AF_STATE reported on the latest frame.",
                    modifier = Modifier.weight(1f)
                )
                DiagnosticMetricTile(
                    id = "diag_output",
                    title = "Output Pipeline",
                    value = formatLabel,
                    hint = "Active still export pipeline (DNG / JPEG or DNG-only on full-resolution streams).",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Box(
            Modifier.fillMaxWidth().padding(top = 2.dp).verticalSwipe(down = false, onSwipe = onClose),
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.size(width = 36.dp, height = 4.dp).background(Color.White.copy(alpha = 0.28f), RoundedCornerShape(2.dp)))
        }
    }
}

@Composable
private fun ZslRingCard(
    total: Int,
    ready: Int,
    pinned: Int,
    free: Int,
    usedBytes: Long,
    multiframeEnabled: Boolean
) {
    val active = total > 0
    val mb = usedBytes / (1024.0 * 1024.0)
    val summary = if (active) {
        "$ready ready · $pinned pinned · $free free / $total slots (${String.format(Locale.US, "%.0f", mb)} MB VRAM)"
    } else if (multiframeEnabled) {
        "Ring idle on full-size photo stream"
    } else {
        "Ring unallocated (Multiframe Off)"
    }
    Column(
        Modifier
            .fillMaxWidth()
            .then(
                if (active) Modifier
                    .background(GlassSelectedFill, TileShape)
                    .border(0.85.dp, GlassSelectedBorder, TileShape)
                else Modifier
                    .background(TileColor, TileShape)
                    .border(0.75.dp, GlassTileBorder, TileShape)
            )
            .holdDetail(
                "ZSL Burst Ring Buffer",
                "Rolling GPU RAW16 buffer feeding zero-shutter-lag Multiframe bursts. Pinned slots stay locked while a capture merges."
            )
            .testTag("diag_zsl_ring")
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            CaptureText("ZSL Burst Ring", LabelColor, size = 12, emphasized = true)
            CaptureText(if (active) "$free/$total free" else "Idle", if (active) CaptureColors.Accent else MutedLabelColor, size = 11, emphasized = true)
        }
        if (active) {
            val denom = total.coerceAtLeast(1).toFloat()
            val readyFrac = ((ready - pinned).coerceAtLeast(0) / denom).coerceIn(0f, 1f)
            val pinnedFrac = (pinned.coerceAtLeast(0) / denom).coerceIn(0f, 1f - readyFrac)
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.12f))
            ) {
                if (pinnedFrac > 0f) {
                    Box(Modifier.fillMaxHeight().weight(pinnedFrac).background(CaptureColors.Accent))
                }
                if (readyFrac > 0f) {
                    Box(Modifier.fillMaxHeight().weight(readyFrac).background(Color(0xFF6CE5A4)))
                }
                val rem = (1f - pinnedFrac - readyFrac).coerceAtLeast(0f)
                if (rem > 0f) Box(Modifier.fillMaxHeight().weight(rem))
            }
        }
        CaptureText(summary, MutedLabelColor, size = 11, maxLines = 1, fit = true)
    }
}

@Composable
private fun DiagnosticMetricTile(
    id: String,
    title: String,
    value: String,
    hint: String,
    modifier: Modifier = Modifier,
    active: Boolean = false
) {
    Column(
        modifier
            .then(
                if (active) Modifier
                    .background(GlassSelectedFill, TileShape)
                    .border(0.85.dp, GlassSelectedBorder, TileShape)
                else Modifier
                    .background(TileColor, TileShape)
                    .border(0.75.dp, GlassTileBorder, TileShape)
            )
            .holdDetail(title, hint)
            .testTag(CaptureTestTags.panelItem(id))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        CaptureText(title, MutedLabelColor, size = 10, maxLines = 1, fit = true)
        CaptureText(value, LabelColor, size = 12, maxLines = 1, emphasized = true, fit = true)
    }
}

private fun formatAfState(afState: Int?): String = when (afState) {
    null -> "—"
    0 -> "Inactive"
    1 -> "Passive Scan"
    2 -> "Passive Focused"
    3 -> "Active Scan"
    4 -> "Locked (Focused)"
    5 -> "Not Focused"
    6 -> "Passive Unfocused"
    else -> "State $afState"
}
