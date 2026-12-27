package com.rawr.camera.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.model.RenderProfileQuickOption

private fun lookSwatchBrush(label: String): Brush {
    val l = label.lowercase()
    val pair = when {
        "b&w" in l || "bw" in l || "mono" in l || "acros" in l || "noir" in l ->
            Color(0xFFF0F0F0) to Color(0xFF56595F)
        "gold" in l || "kodak" in l || "portra" in l || "warm" in l || "koda" in l ->
            Color(0xFFF2B653) to Color(0xFFC56A32)
        "cine" in l || "800t" in l || "noct" in l || "night" in l || "cool" in l || "teal" in l ->
            Color(0xFF55B6EC) to Color(0xFF28588A)
        "classic" in l || "fuji" in l || "neg" in l || "pos" in l || "gr" in l ->
            Color(0xFFB7C97E) to Color(0xFF4F785A)
        "leica" in l || "zeiss" in l || "dslr" in l ->
            Color(0xFFD6B99A) to Color(0xFF6B5B51)
        else -> Color(0xFFDFDFEA) to Color(0xFF7B8190)
    }
    return Brush.horizontalGradient(listOf(pair.first, pair.second))
}

@Composable
internal fun LookPreview(source: State<ImageBitmap?>?, option: RenderProfileQuickOption, active: Boolean) {
    val shape = RoundedCornerShape(14.dp)
    val accent = CaptureColors.Accent
    val image = source?.value
    // Keep a real sample when leaving a look. Never store a viewfinder frame on disk.
    var last by remember(option.id) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(active, image) { if (active && image != null) last = image }
    val sample = last ?: image
    Box(
        modifier = Modifier
            .size(78.dp, 64.dp)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.08f), shape)
            .then(
                if (active) Modifier.border(1.5.dp, GlassSelectedBorder, shape)
                else Modifier.border(0.75.dp, GlassTileBorder, shape)
            ),
        contentAlignment = Alignment.Center
    ) {
        if (sample != null) {
            Image(sample, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        if (!active && last == null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (sample != null) 0.45f else 0.22f))
            )
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 9.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(lookSwatchBrush(option.label))
                )
                Text(
                    text = option.label.removePrefix("AgX ").removePrefix("PRISM ").take(5).uppercase(),
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    letterSpacing = 0.5.sp,
                    maxLines = 1
                )
            }
        } else if (sample == null) {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 9.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(lookSwatchBrush(option.label))
                )
                Text(
                    text = option.label.removePrefix("AgX ").removePrefix("PRISM ").take(5).uppercase(),
                    color = accent,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    letterSpacing = 0.5.sp,
                    maxLines = 1
                )
            }
        }
    }
}
