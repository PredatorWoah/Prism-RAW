package com.rawr.camera.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.model.RenderProfileQuickOption

@Composable
internal fun LookPreview(source: State<ImageBitmap?>?, option: RenderProfileQuickOption, active: Boolean) {
    val shape = RoundedCornerShape(14.dp)
    val accent = CaptureColors.Accent
    val image = source?.value
    // Keep a real sample when leaving a look. Never store a viewfinder frame on disk.
    var last by remember(option.id) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(active, image) { if (active && image != null) last = image }
    Box(
        modifier = Modifier
            .size(78.dp, 64.dp)
            .clip(shape)
            .background(Color(0xFF1A1B1F), shape)
            .border(
                width = if (active) 1.8.dp else 0.6.dp,
                color = if (active) accent else Color.White.copy(alpha = 0.22f),
                shape = shape
            ),
        contentAlignment = Alignment.Center
    ) {
        val sample = last ?: image
        if (sample != null) {
            Image(sample, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        if (!active && last == null) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.42f)))
            Text(
                text = option.label.removePrefix("AgX ").removePrefix("PRISM ").take(3).uppercase(),
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                letterSpacing = 0.4.sp
            )
        }
    }
}
