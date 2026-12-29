package com.rawr.camera.ui.gallery

import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.storage.RawrCaptureMedia
import com.rawr.camera.ui.CaptureColors
import com.rawr.camera.ui.GlassSelectedBorder
import com.rawr.camera.ui.GlassSelectedFill
import com.rawr.camera.ui.GlassStyle
import com.rawr.camera.ui.GlassTileBorder
import com.rawr.camera.ui.glass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun GalleryFrameSheet(
    shot: RawrCaptureMedia,
    metadata: GalleryMetadata,
    onExported: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var style by remember { mutableStateOf(GalleryFrameStyle.GalleryCard) }
    var theme by remember { mutableStateOf(GalleryFrameTheme.Light) }
    var previewSource by remember(shot.preview.uri) { mutableStateOf<Bitmap?>(null) }
    var previewFramed by remember { mutableStateOf<Bitmap?>(null) }
    var exporting by remember { mutableStateOf(false) }

    LaunchedEffect(shot.preview.uri) {
        previewSource = GalleryFrameExporter.loadSourceBitmap(context, shot, 1080)
    }
    LaunchedEffect(previewSource, style, theme, metadata) {
        val src = previewSource ?: return@LaunchedEffect
        val rendered = withContext(Dispatchers.Default) {
            GalleryFrameExporter.renderFramedBitmap(src, metadata, style, theme, maxEdge = 1080)
        }
        val old = previewFramed
        previewFramed = rendered
        if (old != null && old !== rendered) old.recycle()
    }
    DisposableEffect(Unit) {
        onDispose {
            previewFramed?.recycle()
            previewSource?.recycle()
        }
    }

    val pop = remember { androidx.compose.animation.core.Animatable(0.93f) }
    LaunchedEffect(Unit) {
        pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.84f, stiffness = 500f))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF08090B))
            .graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
                alpha = ((pop.value - 0.90f) / 0.10f).coerceIn(0f, 1f)
            }
            .clickable(onClick = {})
            .testTag("gallery_frame_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Frame & Export", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f), CircleShape)
                        .border(0.75.dp, GlassTileBorder, CircleShape)
                        .clickable { onDismiss() }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text("Close", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                val bmp = previewFramed
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Framed photo preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(8.dp))
                    )
                } else {
                    CircularProgressIndicator(color = CaptureColors.Accent, modifier = Modifier.size(28.dp))
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .glass(RoundedCornerShape(24.dp), source = null, style = GlassStyle.Frosted, dock = true, elevation = 10.dp)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GalleryFrameStyle.entries.forEach { option ->
                        val active = style == option
                        FrameChip(
                            label = option.label,
                            selected = active,
                            modifier = Modifier.weight(1f).testTag("frame_style_${option.name.lowercase()}")
                        ) { style = option }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GalleryFrameTheme.entries.forEach { option ->
                        val active = theme == option
                        FrameChip(
                            label = "${option.label} Paper",
                            selected = active,
                            modifier = Modifier.weight(1f).testTag("frame_theme_${option.name.lowercase()}")
                        ) { theme = option }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(CircleShape)
                            .background(GlassSelectedFill, CircleShape)
                            .border(0.95.dp, GlassSelectedBorder, CircleShape)
                            .testTag("frame_save_copy")
                            .clickable(enabled = !exporting) {
                                exporting = true
                                scope.launch {
                                    val saved = GalleryFrameExporter.exportFramedJpeg(context, shot, metadata, style, theme)
                                    exporting = false
                                    if (saved != null) {
                                        Toast.makeText(context, "Saved framed copy", Toast.LENGTH_SHORT).show()
                                        onExported()
                                    } else {
                                        Toast.makeText(context, "Export failed", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (exporting) "Exporting…" else "Save Framed Copy",
                            color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f), CircleShape)
                            .border(0.8.dp, GlassTileBorder, CircleShape)
                            .testTag("frame_share")
                            .clickable(enabled = !exporting) {
                                exporting = true
                                scope.launch {
                                    val saved = GalleryFrameExporter.exportFramedJpeg(context, shot, metadata, style, theme)
                                    exporting = false
                                    if (saved != null) {
                                        onExported()
                                        runCatching {
                                            val send = Intent(Intent.ACTION_SEND).apply {
                                                type = "image/jpeg"
                                                putExtra(Intent.EXTRA_STREAM, saved)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(Intent.createChooser(send, "Share framed photo"))
                                        }
                                    } else {
                                        Toast.makeText(context, "Export failed", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Share Framed", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun FrameChip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .height(36.dp)
            .clip(CircleShape)
            .then(
                if (selected) Modifier
                    .background(GlassSelectedFill, CircleShape)
                    .border(0.9.dp, GlassSelectedBorder, CircleShape)
                else Modifier
                    .background(Color.White.copy(alpha = 0.08f), CircleShape)
                    .border(0.75.dp, GlassTileBorder, CircleShape)
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.78f),
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1
        )
    }
}
