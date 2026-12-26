package com.rawr.camera.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.rawr.camera.architecture.*
import com.rawr.camera.model.*
import com.rawr.camera.ui.controls.*
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.outlined.Settings
import com.rawr.camera.ui.icons.rounded.Tune
import com.rawr.camera.i18n.tr

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale

@Composable
internal fun LookPreview(source: State<ImageBitmap?>?, option: RenderProfileQuickOption, active: Boolean) {
    val shape = RoundedCornerShape(13.dp)
    val accent = CaptureColors.Accent
    val image = source?.value
    // Keep a real sample when leaving a look. Never store a viewfinder frame on disk.
    var last by remember(option.id) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(active, image) { if (active && image != null) last = image }
    Box(Modifier.size(78.dp, 62.dp).clip(shape).border(if (active) 2.dp else .5.dp,
        if (active) accent else Color.White.copy(.4f), shape), contentAlignment = Alignment.Center) {
        val sample = last ?: image
        if (sample != null) Image(sample, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        if (!active && last == null) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(.34f)))
            Text(option.label.removePrefix("AgX ").removePrefix("RAWR ").take(3).uppercase(), color = Color.White, fontWeight = FontWeight.Medium, fontSize = 14.sp)
        }
    }
}
