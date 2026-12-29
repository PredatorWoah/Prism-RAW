package com.rawr.camera.ui.gallery

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.rawr.camera.ui.CaptureColors
import com.rawr.camera.ui.CaptureMono
import com.rawr.camera.ui.GlassSelectedBorder
import com.rawr.camera.ui.GlassSelectedFill
import com.rawr.camera.ui.GlassStyle
import com.rawr.camera.ui.GlassTileBorder
import com.rawr.camera.ui.glass
import kotlin.math.sqrt

/**
 * OriginOS Album-inspired dark Titanium frosted glass swipe-up Info Sheet.
 * Displays date/time, storage path, separate RAW/JPG specs, RGB+Luma histogram,
 * 5-column exposure strip, color/LUT metadata, and EXIF GPS (only when present).
 */
@Composable
internal fun GalleryInfoSheet(
    metadata: GalleryMetadata,
    showRawVersion: Boolean,
    hasDng: Boolean,
    onOpenRextone: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
    onFrameExport: () -> Unit = {}
) {
    val context = LocalContext.current
    val accent = CaptureColors.Accent
    var selectedSpecRaw by remember(metadata.filename, showRawVersion) {
        mutableStateOf(showRawVersion && metadata.dngSpec != null)
    }
    val activeSpec = when {
        selectedSpecRaw && metadata.dngSpec != null -> metadata.dngSpec
        metadata.jpgSpec != null -> metadata.jpgSpec
        else -> metadata.dngSpec
    }
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .glass(shape, source = null, style = GlassStyle.Frosted, dock = true, elevation = 14.dp)
            .background(Color(0xE80F1014), shape)
            .border(0.8.dp, Color.White.copy(alpha = 0.14f), shape)
            .testTag("gallery_exif")
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Drag handle
        Box(
            Modifier
                .align(Alignment.CenterHorizontally)
                .size(width = 38.dp, height = 4.dp)
                .background(Color.White.copy(alpha = 0.28f), CircleShape)
        )

        // Date/time headline + quick copy button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${metadata.dateTitle}  ${metadata.timeLabel}",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Name: ${metadata.filename}",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 12.sp,
                    fontFamily = CaptureMono,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Path: ${metadata.storagePath}",
                    color = Color.White.copy(alpha = 0.56f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.10f), CircleShape)
                    .border(0.75.dp, GlassTileBorder, CircleShape)
                    .clickable {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("Prism EXIF", metadata.formatClipboardSummary()))
                        Toast.makeText(context, "Metadata copied", Toast.LENGTH_SHORT).show()
                    }
                    .testTag("gallery_copy_exif")
                    .padding(horizontal = 11.dp, vertical = 7.dp)
            ) {
                Text("Copy EXIF", color = accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        // Camera & Exposure Glass Card (OriginOS Album layout)
        val cardShape = RoundedCornerShape(20.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White.copy(alpha = 0.06f), cardShape)
                .border(0.75.dp, Color.White.copy(alpha = 0.12f), cardShape)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = listOf(metadata.cameraModel, metadata.cameraMake).filter { it.isNotBlank() }.joinToString("  ")
                            .ifBlank { "Prism RAW Capture" },
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (metadata.lensModel.isNotBlank()) {
                        Text(
                            text = metadata.lensModel,
                            color = Color.White.copy(alpha = 0.58f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (metadata.dngSpec != null && metadata.jpgSpec != null) {
                    Row(
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.35f), CircleShape)
                            .border(0.6.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                            .padding(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        SpecTab("RAW", selectedSpecRaw) { selectedSpecRaw = true }
                        SpecTab("JPG", !selectedSpecRaw) { selectedSpecRaw = false }
                    }
                } else if (activeSpec != null) {
                    Text(
                        text = activeSpec.format,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = CaptureMono,
                        modifier = Modifier
                            .background(Color.White.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }

            if (activeSpec != null) {
                val eqPart = listOfNotNull(
                    metadata.focal35Mm?.let { "$it equivalent focal length" },
                    metadata.digitalZoomLabel
                ).joinToString(" · ")
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (eqPart.isNotBlank()) {
                        Text(eqPart, color = Color.White.copy(alpha = 0.62f), fontSize = 11.sp)
                    }
                    Text(
                        text = "${activeSpec.megapixels} · ${activeSpec.resolution} · ${activeSpec.sizeMb} · ${activeSpec.bitDepth}",
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 11.sp,
                        fontFamily = CaptureMono,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // 4-Channel RGB + Luminance Histogram
            metadata.histogram?.let { hist ->
                RgbLumaHistogram(hist, Modifier.fillMaxWidth().height(86.dp))
            }

            // 5-Column Tabular Exposure Strip
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                ExposureStat(metadata.iso ?: "—", "ISO")
                ExposureStat(metadata.focal35Mm ?: metadata.focalMm ?: "—", "Focal")
                ExposureStat(metadata.evBias ?: "0 EV", "EV")
                ExposureStat(metadata.aperture ?: "—", "Aperture")
                ExposureStat(metadata.shutter ?: "—", "Shutter")
            }
        }

        // Color, WB & LUT Processing Card
        val hasColorInfo = metadata.whiteBalance != null || metadata.colorProfile != null ||
            metadata.appliedLut != null || metadata.flashLabel != null
        if (hasColorInfo) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White.copy(alpha = 0.05f), cardShape)
                    .border(0.75.dp, Color.White.copy(alpha = 0.10f), cardShape)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("COLOR & PROCESSING", color = Color.White.copy(alpha = 0.50f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                metadata.whiteBalance?.let { MetaRow("White balance", it) }
                metadata.colorProfile?.let { MetaRow("Color profile", it) }
                metadata.appliedLut?.let { MetaRow("Look / LUT", it) }
                metadata.flashLabel?.let { MetaRow("Flash", it) }
            }
        }

        // GPS Card — rendered ONLY when EXIF location exists (never requests permissions).
        metadata.gps?.let { gps ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(Color.White.copy(alpha = 0.05f), cardShape)
                    .border(0.75.dp, Color.White.copy(alpha = 0.10f), cardShape)
                    .clickable {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, gps.mapsUri.toUri())) }
                    }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    Modifier
                        .size(42.dp)
                        .background(GlassSelectedFill, RoundedCornerShape(12.dp))
                        .border(0.8.dp, GlassSelectedBorder, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.LocationOn, null, tint = Color.White, modifier = Modifier.size(22.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(gps.locality ?: "Captured Location", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(gps.coordsLabel, color = Color.White.copy(alpha = 0.62f), fontSize = 11.sp, fontFamily = CaptureMono)
                }
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Open in Maps", tint = accent, modifier = Modifier.size(18.dp))
            }
        }

        // Quick Editing Shortcuts
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (hasDng) {
                SheetShortcut("Rextone Lab", Icons.Rounded.Edit, true, Modifier.weight(1f), onOpenRextone)
            }
            SheetShortcut("Edit Photo", Icons.Rounded.Edit, !hasDng, Modifier.weight(1f), onEdit)
            SheetShortcut("Frame", Icons.Rounded.Edit, false, Modifier.weight(1f), onFrameExport)
        }
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun SpecTab(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .then(
                if (selected) Modifier
                    .background(GlassSelectedFill, CircleShape)
                    .border(0.8.dp, GlassSelectedBorder, CircleShape)
                else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 3.dp)
    ) {
        Text(label, color = if (selected) Color.White else Color.White.copy(alpha = 0.62f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun RgbLumaHistogram(data: HistogramData, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(12.dp)
    val peak = remember(data) {
        val maxVal = maxOf(
            data.red.maxOrNull() ?: 1,
            data.green.maxOrNull() ?: 1,
            data.blue.maxOrNull() ?: 1,
            data.luma.maxOrNull() ?: 1
        ).coerceAtLeast(1)
        sqrt(maxVal.toFloat())
    }
    Box(
        modifier
            .clip(shape)
            .background(Color.Black.copy(alpha = 0.36f), shape)
            .border(0.6.dp, Color.White.copy(alpha = 0.08f), shape)
            .padding(horizontal = 6.dp, vertical = 6.dp)
    ) {
        Canvas(Modifier.matchParentSize()) {
            fun drawChannel(bins: IntArray, color: Color, strokeOnly: Boolean = false) {
                if (bins.isEmpty()) return
                val step = size.width / (bins.size - 1).coerceAtLeast(1)
                val path = Path()
                path.moveTo(0f, size.height)
                bins.forEachIndexed { idx, count ->
                    val y = size.height - (sqrt(count.toFloat()) / peak).coerceIn(0f, 1f) * size.height * 0.94f
                    path.lineTo(idx * step, y)
                }
                path.lineTo(size.width, size.height)
                path.close()
                if (strokeOnly) {
                    drawPath(path, color, style = Stroke(width = 1.2.dp.toPx()))
                } else {
                    drawPath(path, color.copy(alpha = 0.42f))
                }
            }
            // Faint quarter guides
            for (q in 1..3) {
                val x = size.width * (q / 4f)
                drawLine(Color.White.copy(alpha = 0.06f), Offset(x, 0f), Offset(x, size.height), 0.75.dp.toPx())
            }
            drawChannel(data.red, Color(0xFFFF5E6C))
            drawChannel(data.green, Color(0xFF53E38B))
            drawChannel(data.blue, Color(0xFF5CAFFF))
            drawChannel(data.luma, Color.White.copy(alpha = 0.78f), strokeOnly = true)
        }
    }
}

@Composable
private fun ExposureStat(value: String, caption: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, fontFamily = CaptureMono, maxLines = 1)
        Text(caption, color = Color.White.copy(alpha = 0.48f), fontSize = 9.sp, maxLines = 1)
    }
}

@Composable
private fun MetaRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White.copy(alpha = 0.60f), fontSize = 12.sp)
        Text(value, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SheetShortcut(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    primary: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .height(42.dp)
            .clip(CircleShape)
            .then(
                if (primary) Modifier
                    .background(GlassSelectedFill, CircleShape)
                    .border(0.9.dp, GlassSelectedBorder, CircleShape)
                else Modifier
                    .background(Color.White.copy(alpha = 0.08f), CircleShape)
                    .border(0.75.dp, GlassTileBorder, CircleShape)
            )
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(16.dp))
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}
