package com.rawr.camera.ui.gallery

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.rawr.camera.model.Iris
import com.rawr.camera.model.PortraitShot
import com.rawr.camera.portrait.PortraitRender
import com.rawr.camera.ui.ApertureSlider
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rawr.camera.portrait.DepthMap
import com.rawr.camera.portrait.PortraitDepth
import com.rawr.camera.ui.LocalPalette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class View { Bokeh, Photo, Depth, Plane }

@Composable
internal fun GalleryDepthSheet(source: Bitmap, raw: Uri?, saved: () -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accent = LocalPalette.current.accent
    var ready by remember { mutableStateOf(PortraitDepth.installed(context)) }
    var working by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(-1) }
    var failure by remember { mutableStateOf<String?>(null) }
    var result by remember(source) { mutableStateOf<PortraitDepth.Result?>(null) }
    var view by remember { mutableStateOf(View.Photo) }
    var focus by remember { mutableFloatStateOf(.5f) }
    val session = remember(raw) { raw?.let { PortraitRender(context, it) } }
    var original by remember { mutableStateOf(source) }
    var rendered by remember { mutableStateOf<Bitmap?>(null) }
    var shot by remember { mutableStateOf(PortraitShot(2f)) }
    var saving by remember { mutableStateOf(false) }
    var rendering by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(session) {
        try { kotlinx.coroutines.awaitCancellation() } finally { session?.close() }
    }
    var confirmRemoval by remember { mutableStateOf(false) }

    fun analyze() {
        if (working) return
        working = true
        failure = null
        progress = if (ready) -1 else 0
        scope.launch {
            try {
                original = session?.preview() ?: source
                val prediction = PortraitDepth.estimate(context, original, !ready) { progress = it }
                result = prediction
                focus = prediction.depth.at(shot.x, shot.y)
                view = if (session != null) View.Bokeh else View.Depth
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (e: Exception) {
                android.util.Log.w("PrismDepth", "Depth preview failed", e)
                failure = if (progress >= 0) "Download failed. Check your connection and try again."
                    else "Depth unavailable. Check Google Play services or download the model again."
            } finally {
                ready = PortraitDepth.installed(context)
                working = false
            }
        }
    }

    LaunchedEffect(session) { if (ready) analyze() }
    val map = result?.depth
    LaunchedEffect(map, shot, view) {
        status = null
        if (map != null && session != null && view == View.Bokeh) {
            rendering = true
            try {
                kotlinx.coroutines.delay(110)
                rendered = session.preview(map, shot)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                rendered = null
                android.util.Log.w("PrismPortrait", "Preview failed", e)
                status = "Preview unavailable. Try another aperture."
            } finally { rendering = false }
        }
    }
    val overlay by produceState<Bitmap?>(null, map, view, focus) {
        value = if (map == null || view == View.Photo || view == View.Bokeh) null else {
            val plane = if (view == View.Plane) focus else null
            withContext(Dispatchers.Default) { visualize(map, plane) }
        }
    }
    Dialog(onDismissRequest = { if (!saving) close() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BackHandler { if (!saving) close() }
        val pop = remember { androidx.compose.animation.core.Animatable(0.93f) }
        LaunchedEffect(Unit) {
            pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.84f, stiffness = 500f))
        }
        Column(Modifier.fillMaxSize().background(Color(0xFF08090B)).graphicsLayer {
            scaleX = pop.value
            scaleY = pop.value
            alpha = ((pop.value - 0.90f) / 0.10f).coerceIn(0f, 1f)
        }.systemBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp).testTag("depth_studio"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Portrait Studio", color = Color.White, fontSize = 21.sp,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                TextButton(enabled = !saving, onClick = close, modifier = Modifier.testTag("depth_close")) {
                    Text("Done", color = accent)
                }
            }
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Box(Modifier.aspectRatio(original.width.toFloat()/original.height)
                    .testTag("depth_preview").pointerInput(map, saving) {
                        if (map != null && !saving) detectTapGestures { tap ->
                            shot = shot.copy(x = (tap.x / size.width).coerceIn(0f, 1f), y = (tap.y / size.height).coerceIn(0f, 1f))
                            focus = map.at(shot.x, shot.y)
                            view = if (session != null && view != View.Plane) View.Bokeh else View.Plane
                        }
                    }) {
                    val bokeh = view == View.Bokeh
                    Image((if (bokeh) rendered ?: original else original).asImageBitmap(),
                        if (bokeh) "Portrait preview" else "Original photograph", Modifier.fillMaxSize())
                    if (bokeh) androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                        val at = androidx.compose.ui.geometry.Offset(size.width * shot.x, size.height * shot.y)
                        drawCircle(Color.Black.copy(.5f), 14.dp.toPx(), at, style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
                        drawCircle(accent, 14.dp.toPx(), at, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
                    }
                    if (view == View.Plane || view == View.Depth) overlay?.let {
                        Image(it.asImageBitmap(), if (view == View.Plane) "Selected depth range" else "Relative depth",
                            Modifier.fillMaxSize())
                    }
                }
            }
            val sheetMaxHeight = with(androidx.compose.ui.platform.LocalDensity.current) {
                androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height.toDp() * 0.43f
            }
            Column(Modifier.fillMaxWidth().background(Color(0xff1d1e25), RoundedCornerShape(24.dp))
                .heightIn(max = sheetMaxHeight)
                .verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (map != null) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        View.entries.filter { session != null || it != View.Bokeh }.forEach { mode ->
                            FilterChip(enabled = !saving, selected = view == mode, onClick = { view = mode },
                                label = { Text(mode.name, color = Color.White) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = accent.copy(.35f)),
                                modifier = Modifier.testTag("depth_${mode.name}"))
                        }
                    }
                    if (session != null && view == View.Bokeh) {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Iris.entries.forEach { iris ->
                                FilterChip(enabled = !saving, selected = shot.iris == iris,
                                    onClick = { shot = shot.copy(iris = iris) },
                                    label = { Text(iris.label, color = Color.White) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = accent.copy(.35f)))
                            }
                        }
                        ApertureSlider(shot.aperture, Modifier.fillMaxWidth()) { if (!saving) shot = shot.copy(aperture = it) }
                        Button(enabled = !saving && !rendering && rendered != null, modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black),
                            onClick = {
                                saving = true
                                scope.launch {
                                    try {
                                        session.export(map, shot)
                                        status = "JPEG saved. Original preserved."
                                        saved()
                                    } catch (e: CancellationException) { throw e }
                                    catch (e: Exception) {
                                        android.util.Log.w("PrismPortrait", "Export failed", e)
                                        status = "Could not save JPEG. Check available storage."
                                    } finally { saving = false }
                                }
                            }) { Text(if (saving) "Developing RAW…" else "Save JPEG copy") }
                    }
                    Text(status ?: when (view) {
                        View.Bokeh -> if (rendering) "Rendering…" else "Tap your subject to refocus."
                        View.Depth -> "Bright areas are closer. Tap a subject to select its depth."
                        View.Plane -> "Mint shows the selected depth range. Tap to move it."
                        View.Photo -> if (session == null) "Open a DNG for bokeh export." else "Tap to refocus."
                    }, color = Color.White, fontSize = 14.sp)
                } else if (working) {
                    Text(if (progress < 0) "Estimating depth on device…" else "Downloading model · $progress%",
                        color = Color.White)
                    if (progress < 0) LinearProgressIndicator(Modifier.fillMaxWidth(), color = accent)
                    else LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth(), color = accent)
                } else {
                    Text(failure ?: "Explore depth and select a focus plane. Photos stay on this device and originals are unchanged.",
                        color = Color.White, fontSize = 15.sp)
                    Button(onClick = ::analyze, modifier = Modifier.fillMaxWidth().testTag("depth_download"),
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black)) {
                        Text(if (ready) "Try again" else "Download model · 33.5 MB")
                    }
                }
                Text("MiDaS Small · FP16 · " + (result?.accelerator ?: "Google Play services"),
                    color = Color.LightGray, fontSize = 12.sp)
                if (ready && !working && !saving && !rendering) TextButton(onClick = { confirmRemoval = true },
                    modifier = Modifier.testTag("depth_remove")) { Text("Remove model", color = accent) }
            }
        }
        if (confirmRemoval) AlertDialog(
            onDismissRequest = { confirmRemoval = false },
            title = { Text("Remove depth model?") },
            text = { Text("This frees 33.5 MB. You can download it again at any time.") },
            confirmButton = { TextButton(onClick = {
                confirmRemoval = false
                scope.launch {
                    PortraitDepth.remove(context)
                    ready = PortraitDepth.installed(context)
                    rendered = null
                    result = null
                    failure = null
                    view = View.Photo
                }
            }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { confirmRemoval = false }) { Text("Cancel") } }
        )
    }
}

private fun visualize(map: DepthMap, plane: Float?): Bitmap {
    val pixels = IntArray(map.values.size) { i ->
        val z = map.values[i]
        if (plane == null) {
            val level = (z * 255f).toInt().coerceIn(0, 255)
            android.graphics.Color.rgb(level, level, level)
        } else {
            val weight = (1f - kotlin.math.abs(z - plane) / .085f).coerceIn(0f, 1f)
            android.graphics.Color.argb((weight * 160).toInt(), 88, 255, 193)
        }
    }
    return Bitmap.createBitmap(pixels, map.width, map.height, Bitmap.Config.ARGB_8888)
}
