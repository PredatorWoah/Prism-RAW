package com.rawr.camera.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.model.RenderProfileQuickOption

internal data class FilmStockMeta(
    val code: String,
    val speedBadge: String,
    val accent: Color,
    val topColor: Color,
    val bottomColor: Color
)

private fun stockMeta(label: String): FilmStockMeta {
    val l = label.lowercase()
    return when {
        "ntrl" in l -> FilmStockMeta("NTRL", "RAW", Color(0xFFDFDFEA), Color(0xFF232734), Color(0xFF6B7285))
        "agx prism" in l -> FilmStockMeta("AGX", "AgX", Color(0xFFE69F56), Color(0xFF25364A), Color(0xFFE69F56))
        "mono" in l -> FilmStockMeta("MONO", "B&W", Color(0xFFC4C8D0), Color(0xFF1A1B1E), Color(0xFFA6A9B0))
        "portra" in l -> FilmStockMeta("P400", "ISO 400", Color(0xFFE8B48A), Color(0xFF5D463B), Color(0xFFE4B591))
        "kodak gold" in l || "gold 200" in l -> FilmStockMeta("G200", "ISO 200", Color(0xFFF2B653), Color(0xFF5C421C), Color(0xFFE9A840))
        "classic chrome" in l -> FilmStockMeta("CCHR", "DOC", Color(0xFF8AA8A1), Color(0xFF243336), Color(0xFF7B9B96))
        "400h" in l -> FilmStockMeta("400H", "ISO 400", Color(0xFF9AC7B5), Color(0xFF27423B), Color(0xFF92C2AE))
        "ektar" in l -> FilmStockMeta("E100", "ISO 100", Color(0xFFE06D53), Color(0xFF47252B), Color(0xFFD9644A))
        "velvia" in l -> FilmStockMeta("VLV50", "SLIDE", Color(0xFF6CC27A), Color(0xFF1E3E31), Color(0xFF69BF6D))
        "leica" in l -> FilmStockMeta("LEICA", "M-LOOK", Color(0xFFD6B99A), Color(0xFF222A33), Color(0xFFBFA182))
        "golden hour" in l -> FilmStockMeta("GOLD", "DUSK", Color(0xFFF4A950), Color(0xFF3A2940), Color(0xFFEF9E44))
        "cine 800t" in l || "800t" in l -> FilmStockMeta("800T", "CINE", Color(0xFF55B6EC), Color(0xFF152A4A), Color(0xFFD14B72))
        "kodachrome" in l -> FilmStockMeta("K64", "ISO 64", Color(0xFFD97D48), Color(0xFF3F2B22), Color(0xFFC9703E))
        "tri-x" in l || "trix" in l -> FilmStockMeta("TRIX", "400 BW", Color(0xFFD0D3D9), Color(0xFF0E0F12), Color(0xFF82868F))
        "acros" in l -> FilmStockMeta("ACRS", "100 BW", Color(0xFFE2E5EB), Color(0xFF181A1F), Color(0xFFAEB3BC))
        "tokyo neon" in l || "neon" in l -> FilmStockMeta("NEON", "NIGHT", Color(0xFFDA5FD4), Color(0xFF112A4A), Color(0xFFD94FC9))
        "teal" in l && "orange" in l -> FilmStockMeta("T&O", "CINE", Color(0xFF4CC3D9), Color(0xFF124559), Color(0xFFE68A45))
        "nordic" in l || "matte" in l -> FilmStockMeta("NRDC", "MATTE", Color(0xFF9FB4C7), Color(0xFF29323D), Color(0xFF899DB0))
        "agx" in l -> FilmStockMeta("AGX", "AgX", Color(0xFFE69F56), Color(0xFF25364A), Color(0xFFE69F56))
        "b&w" in l || "bw" in l || "noir" in l -> FilmStockMeta(label.take(4).uppercase(), "B&W", Color(0xFFB8BCC4), Color(0xFF1A1B1E), Color(0xFFA6A9B0))
        else -> FilmStockMeta(
            label.removePrefix("AgX ").removePrefix("PRISM ").take(5).uppercase(),
            "LUT",
            Color(0xFFDFDFEA),
            Color(0xFF232734),
            Color(0xFF8C92A4)
        )
    }
}

internal fun lookAccentColor(label: String): Color = stockMeta(label).accent

/**
 * Tactile 35mm film-cartridge / stock card (`78×92 dp`) for the 3D cylindrical drum.
 */
@Composable
internal fun LookPreview(source: State<ImageBitmap?>?, option: RenderProfileQuickOption, active: Boolean) {
    val shape = RoundedCornerShape(12.dp)
    val accent = CaptureColors.Accent
    val meta = remember(option.label) { stockMeta(option.label) }
    val swatchBrush = remember(meta.topColor, meta.bottomColor) {
        Brush.linearGradient(listOf(meta.topColor, meta.bottomColor))
    }
    val image = source?.value
    // Keep a real sample when leaving a look. Never store a viewfinder frame on disk.
    var last by remember(option.id) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(active, image) { if (active && image != null) last = image }
    val sample = last ?: image

    Column(
        modifier = Modifier
            .size(width = 78.dp, height = 92.dp)
            .clip(shape)
            .border(
                width = if (active) 1.75.dp else 1.dp,
                color = if (active) accent else Color.White.copy(alpha = 0.22f),
                shape = shape
            )
    ) {
        // Metallic film-canister top lip band with speed/category badge.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(17.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xFF23262E), Color(0xFF3E434E), Color(0xFF1F2229))
                    )
                )
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = meta.speedBadge,
                    color = if (active) accent else Color.White.copy(alpha = 0.80f),
                    fontFamily = CaptureMono,
                    fontSize = 7.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.4.sp,
                    maxLines = 1
                )
                Box(
                    Modifier
                        .size(5.dp)
                        .background(meta.accent, androidx.compose.foundation.shape.CircleShape)
                )
            }
        }
        // Graded preview window with subtle film-strip sprocket notches along the left/right edges.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(swatchBrush)
        ) {
            if (sample != null) {
                Image(
                    sample,
                    null,
                    Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    alpha = if (active || last != null) 1f else 0.72f
                )
            }
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 3.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                repeat(4) {
                    Box(
                        Modifier
                            .size(width = 3.dp, height = 5.dp)
                            .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(1.dp))
                    )
                }
            }
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 3.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                repeat(4) {
                    Box(
                        Modifier
                            .size(width = 3.dp, height = 5.dp)
                            .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(1.dp))
                    )
                }
            }
        }
        // Dark film-code bottom plate.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(21.dp)
                .background(Color(0xFF121110)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = meta.code,
                color = if (active) accent else Color(0xFFF5EFE6),
                fontFamily = CaptureMono,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                letterSpacing = 0.8.sp,
                maxLines = 1
            )
        }
    }
}
