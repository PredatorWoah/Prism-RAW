package com.rawr.camera.ui.gallery

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import androidx.exifinterface.media.ExifInterface
import androidx.core.graphics.scale
import android.net.Uri
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import com.rawr.camera.ui.icons.Icons as CaptureIcons
import com.rawr.camera.ui.icons.rounded.Tune
import com.rawr.camera.ui.icons.rounded.Image as GalleryIcon
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.renderer.RendererActivity
import com.rawr.camera.renderer.library.DngLibrary
import com.rawr.camera.storage.*
import com.rawr.camera.ui.GlassStyle
import com.rawr.camera.ui.glass
import com.rawr.camera.ui.holdDetail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.*

private data class Review(val bitmap: Bitmap?, val metadata: String, val bins: IntArray, val mp: String)

private fun String.fmt(vararg args: Any) = String.format(Locale.US, this, *args)

private suspend fun loadReview(context: Context, shot: RawrCaptureMedia): Review = withContext(Dispatchers.IO) {
    val file = shot.preview
    val resolver = context.contentResolver
    val bitmap = runCatching {
        if (file.raw) {
            val embedded = runCatching { resolver.openInputStream(file.uri)?.use { stream ->
                val exif = ExifInterface(stream)
                exif.thumbnailBitmap?.let { image ->
                    val degrees = when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
                        6 -> 90f
                        3 -> 180f
                        8 -> 270f
                        else -> 0f
                    }
                    Bitmap.createBitmap(image, 0, 0, image.width, image.height, android.graphics.Matrix().apply { postRotate(degrees) }, true)
                }
            } }.getOrNull()
            embedded?.takeIf { max(it.width, it.height) >= 1024 }
                ?: DngLibrary.get(context).thumbnail(file.uri, 1024) ?: embedded
        }
        else ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, file.uri)) { decoder, info, _ ->
            val size = info.size
            val ratio = min(1f, 2400f / max(size.width, size.height))
            decoder.setTargetSize(max(1, (size.width * ratio).roundToInt()), max(1, (size.height * ratio).roundToInt()))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }.getOrNull()
    val exif = runCatching { resolver.openInputStream(file.uri)?.use { ExifInterface(it) } }.getOrNull()
    fun value(key: String) = exif?.getAttributeDouble(key, Double.NaN)?.takeIf { it.isFinite() }
    val w = file.width.takeIf { it > 0 } ?: value(ExifInterface.TAG_IMAGE_WIDTH)?.toInt() ?: 0
    val h = file.height.takeIf { it > 0 } ?: value(ExifInterface.TAG_IMAGE_LENGTH)?.toInt() ?: 0
    val info = listOfNotNull(
        value(ExifInterface.TAG_FOCAL_LENGTH)?.let { "%.1f mm".fmt(it) },
        value(ExifInterface.TAG_F_NUMBER)?.let { "f/%.2f".fmt(it).trimEnd('0').trimEnd('.') },
        value(ExifInterface.TAG_EXPOSURE_TIME)?.takeIf { it > 0 }?.let {
            if (it < .5) "1/${(1 / it).roundToInt()} s" else "%.2f s".fmt(it)
        },
        value("ISOSpeedRatings")?.let { "ISO ${it.toInt()}" },
        value(ExifInterface.TAG_EXPOSURE_BIAS_VALUE)?.let { "%+.1f EV".fmt(it) }
    ).joinToString("   ")
    val model = listOfNotNull(exif?.getAttribute(ExifInterface.TAG_MODEL), exif?.getAttribute("LensModel")).joinToString(" · ")
    val pixels = if (w > 0 && h > 0) "$w × $h   " else ""
    val raw = shot.dng
    val rawPixels = if (raw != null && shot.jpg != null && raw.width > 0 && raw.height > 0)
        "DNG  ${raw.width} × ${raw.height}" else ""
    val sensorPixels = if (rawPixels.isNotEmpty()) requireNotNull(raw).let { it.width.toDouble() * it.height } else w.toDouble() * h
    val bytes = "%.1f MB".fmt(shot.files.sumOf { it.bytes } / 1e6)
    val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.MEDIUM).format(Date(file.time))
    val bins = IntArray(96)
    if (bitmap != null) {
        val sample = bitmap.scale(160, 160)
        val data = IntArray(160 * 160)
        sample.getPixels(data, 0, 160, 0, 0, 160, 160)
        for (pixel in data) {
            val y = 54 * (pixel shr 16 and 255) + 183 * (pixel shr 8 and 255) + 19 * (pixel and 255)
            bins[y * bins.size / 65536]++
        }
    }
    Review(bitmap, listOf(model, info, rawPixels, (if (rawPixels.isNotEmpty()) "JPG  " else "") + pixels + bytes, date, file.name).filter { it.isNotBlank() }.joinToString("\n"),
        bins, if (sensorPixels == 0.0) "" else "%.1f MP · ".fmt(sensorPixels / 1e6))
}

@Composable
internal fun GalleryReviewSheet(latest: Uri?, changed: () -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    var revision by remember { mutableIntStateOf(0) }
    var entries by remember { mutableStateOf<List<RawrCaptureMedia>?>(null) }
    var info by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<RawrCaptureMedia?>(null) }
    var chrome by remember { mutableStateOf(true) }
    val items = entries.orEmpty()
    val pager = rememberPagerState { items.size }
    val shot = items.getOrNull(pager.currentPage)
    val deletion = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        if (it.resultCode == Activity.RESULT_OK) {
            revision++
            changed()
        }
    }
    LaunchedEffect(revision, latest) {
        entries = withContext(Dispatchers.IO) {
            runCatching {
                val list = GalleryMediaStore(context).queryRecentRawrCaptures()
                if (list.isNotEmpty() || latest == null) {
                    list
                } else {
                    val raw = GalleryMediaStore(context).isDng(latest)
                    context.contentResolver.query(latest, arrayOf("_display_name", "_size", "date_added"), null, null, null)?.use {
                        if (!it.moveToFirst()) return@use emptyList()
                        val f = CaptureFile(latest, "", it.getString(0), it.getLong(1), it.getLong(2) * 1000)
                        listOf(if (raw) RawrCaptureMedia(null, f) else RawrCaptureMedia(f, null))
                    }.orEmpty()
                }
            }.getOrDefault(emptyList())
        }
    }
    BackHandler { if (info) info = false else close() }
    fun safely(action: () -> Unit) {
        runCatching { action() }.onFailure { Toast.makeText(context, "Could not open this action", Toast.LENGTH_SHORT).show() }
    }
    pendingDelete?.let { target ->
        DeleteConfirmation(target, cancel = { pendingDelete = null }) {
            pendingDelete = null
            // Some Android builds skip their own prompt for app-owned photos.
            if (target == shot) safely {
                val request = MediaStore.createDeleteRequest(context.contentResolver, target.files.map { it.uri })
                deletion.launch(IntentSenderRequest.Builder(request).build())
            }
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black).testTag("gallery_review")
        .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false).consume() } }) {
        if (items.isEmpty()) Text(if (entries == null) "Loading…" else "No recent captures", Modifier.align(Alignment.Center), color = Color.White)
        var mp by remember { mutableStateOf("") }
        HorizontalPager(pager, Modifier.fillMaxSize().testTag("gallery_pages"), key = { items[it].preview.uri.toString() }) { index ->
            val entry = items[index]
            val review by produceState<Review?>(null, entry) { value = loadReview(context, entry) }
            val current = review
            LaunchedEffect(current, shot) { if (shot == entry) mp = current?.mp.orEmpty() }
            Box(Modifier.fillMaxSize()) {
                val bitmap = current?.bitmap
                if (bitmap != null) ReviewImage(bitmap, entry.preview, close) { chrome = !chrome }
                else if (current != null) Text("Preview unavailable", Modifier.align(Alignment.Center), color = Color.White)
                if (chrome && info && current != null) {
                    Column(Modifier.align(Alignment.BottomCenter).padding(14.dp).fillMaxWidth()
                        .glass(RoundedCornerShape(24.dp), style = GlassStyle.Frosted, dock = true)
                        .testTag("gallery_exif").padding(16.dp)) {
                        Text(current.metadata, color = Color.White, fontSize = 13.sp, lineHeight = 20.sp)
                        Canvas(Modifier.fillMaxWidth().height(84.dp).padding(top = 10.dp)
                            .holdDetail("Luminance", "Distribution of brightness in the displayed preview, from shadows to highlights.")) {
                            val step = size.width / current.bins.size
                            val peak = sqrt(current.bins.max().coerceAtLeast(1).toFloat())
                            current.bins.forEachIndexed { i, count ->
                                val h = size.height * sqrt(count.toFloat()) / peak
                                drawRect(Color.White.copy(.85f), Offset(step * i, size.height - h), Size(step, h))
                            }
                        }
                    }
                }
            }
        }
        if (chrome) {
            Row(Modifier.align(Alignment.TopCenter).padding(10.dp).fillMaxWidth()
                .glass(CircleShape, style = GlassStyle.Frosted, dock = true).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceEvenly) {
                Tool("Back", Icons.AutoMirrored.Rounded.ArrowBack, "Return to the viewfinder.", close)
                if (shot != null) {
                    val uri = shot.preview.uri
                    Text((mp + shot.format).replace(" · ", "\n"), color = Color.White, fontSize = 11.sp,
                        lineHeight = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.weight(1f).clip(CircleShape).background(Color.White.copy(.1f))
                            .holdDetail("Format", "Paired RAW and JPEG files share one gallery page.")
                            .clickable { info = !info }.padding(vertical = 5.dp))
                    Tool("Info", Icons.Rounded.Info, "Show exposure details and the luminance histogram.") { info = !info }
                    shot.dng?.let { dng ->
                        Tool("Rextone", CaptureIcons.Rounded.Tune, "Open this RAW file in the renderer.") {
                            safely { context.startActivity(Intent(context, RendererActivity::class.java)
                                .setAction(Intent.ACTION_VIEW).setDataAndType(dng.uri, "image/x-adobe-dng")
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
                        }
                    }
                    Tool("Share", Icons.Rounded.Share, "Choose where to send this capture and its paired files.") {
                        safely {
                            val uris = ArrayList(shot.files.map { it.uri })
                            val send = Intent(if (uris.size > 1) Intent.ACTION_SEND_MULTIPLE else Intent.ACTION_SEND).apply {
                                type = "image/*"
                                if (uris.size > 1) putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                                else putExtra(Intent.EXTRA_STREAM, uri)
                                clipData = ClipData.newRawUri("Capture", uri).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(send, "Share capture"))
                        }
                    }
                    Tool("Delete", Icons.Rounded.Delete, "Review the files before requesting deletion.") {
                        pendingDelete = shot
                    }
                    Tool("Gallery", CaptureIcons.Rounded.GalleryIcon, "Open this image with another gallery app.") {
                        safely { context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, context.contentResolver.getType(uri) ?: "image/*")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Tool(name: String, icon: ImageVector, hint: String, click: () -> Unit) {
    Box(Modifier.size(40.dp, 48.dp).testTag("gallery_$name").holdDetail(name, hint)
        .clickable(onClick = click), contentAlignment = Alignment.Center) {
        Icon(icon, name, tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun ReviewImage(bitmap: Bitmap, file: CaptureFile, close: () -> Unit, toggle: () -> Unit) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val context = LocalContext.current
    var viewport by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    // Decode only the visible pixels after a gesture settles. A full 50 MP
    // ARGB bitmap would consume about 200 MB and can exceed the canvas limit.
    val region = remember(zoom, offset, viewport, file) {
        if (file.raw || zoom <= 1f || viewport.width == 0) null
        else visibleRegion(file, viewport, offset, zoom)
    }
    val detail by produceState<Pair<Region, Bitmap>?>(null, region, file) {
        value = null
        if (region != null) {
            kotlinx.coroutines.delay(110)
            value = withContext(Dispatchers.IO) {
                runCatching {
                    val source = ImageDecoder.createSource(context.contentResolver, file.uri)
                    region to ImageDecoder.decodeBitmap(source) { decoder, image, _ ->
                        val crop = android.graphics.Rect(region.crop)
                        require(crop.intersect(0, 0, image.size.width, image.size.height))
                        decoder.setCrop(crop)
                    }
                }.getOrNull()
            }
        }
    }
    Box(Modifier.fillMaxSize().testTag("gallery_photo").onSizeChanged { viewport = it }
        .pointerInput(bitmap) {
            detectTapGestures(onTap = { toggle() }, onDoubleTap = { point ->
                val fit = min(size.width.toFloat() / bitmap.width, size.height.toFloat() / bitmap.height)
                val ratio = if (file.raw) 1f else max(file.width, file.height).toFloat() / max(bitmap.width, bitmap.height)
                zoom = if (zoom > 1f) 1f else (ratio.coerceAtLeast(1f) / fit).coerceIn(1f, 8f)
                offset = constrain((point - Offset(size.width / 2f, size.height / 2f)) * (1f - zoom), bitmap, zoom, size.width, size.height)
            })
        }.pointerInput(bitmap) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var transforming = false
                var dismiss = false
                var dy = 0f
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val d = event.changes.first()
                    val delta = d.position - down.position
                    if (event.changes.size > 1 || (zoom > 1f && delta.getDistance() > viewConfiguration.touchSlop)) {
                        transforming = true
                    }
                    if (transforming) {
                        val old = zoom
                        zoom = (zoom * event.calculateZoom()).coerceIn(1f, 8f)
                        val center = event.calculateCentroid(useCurrent = false)
                        if (center != Offset.Unspecified) {
                            val focus = center - Offset(size.width / 2f, size.height / 2f)
                            offset = constrain(focus + (offset - focus) * (zoom / old) + event.calculatePan(), bitmap, zoom, size.width, size.height)
                        }
                        event.changes.forEach { it.consume() }
                    } else if (dismiss || (delta.y > viewConfiguration.touchSlop && delta.y > abs(delta.x) * 1.4f)) {
                        dismiss = true
                        dy = delta.y
                        d.consume()
                    } else if (abs(delta.x) > viewConfiguration.touchSlop) break
                } while (event.changes.any { it.pressed })
                if (!transforming && dismiss && dy > 86.dp.toPx()) close()
            }
        }) {
        Image(bitmap.asImageBitmap(), "Capture preview",
            Modifier.fillMaxSize().graphicsLayer {
                scaleX = zoom
                scaleY = zoom
                translationX = offset.x
                translationY = offset.y
            })
        detail?.takeIf { it.first == region }?.let { (area, tile) ->
            Canvas(Modifier.fillMaxSize()) {
                drawImage(tile.asImageBitmap(), dstOffset = area.origin, dstSize = area.size)
            }
        }
    }
}

private data class Region(val crop: android.graphics.Rect, val origin: IntOffset, val size: IntSize)

private fun visibleRegion(file: CaptureFile, viewport: IntSize, offset: Offset, zoom: Float): Region? {
    val quarterTurn = file.rotation % 180 != 0
    val width = if (quarterTurn) file.height else file.width
    val height = if (quarterTurn) file.width else file.height
    if (width <= 0 || height <= 0) return null
    val fit = min(viewport.width.toFloat() / width, viewport.height.toFloat() / height) * zoom
    if (fit < .45f) return null
    val left = (viewport.width - width * fit) / 2 + offset.x
    val top = (viewport.height - height * fit) / 2 + offset.y
    val crop = android.graphics.Rect(
        max(0, floor(-left / fit).toInt()), max(0, floor(-top / fit).toInt()),
        min(width, ceil((viewport.width - left) / fit).toInt()),
        min(height, ceil((viewport.height - top) / fit).toInt())
    )
    if (crop.isEmpty || crop.width().toLong() * crop.height() > 12_000_000) return null
    return Region(crop, IntOffset((left + crop.left * fit).roundToInt(), (top + crop.top * fit).roundToInt()),
        IntSize((crop.width() * fit).roundToInt(), (crop.height() * fit).roundToInt()))
}

private fun constrain(p: Offset, bitmap: Bitmap, zoom: Float, w: Int, h: Int): Offset {
    val fit = min(w.toFloat() / bitmap.width, h.toFloat() / bitmap.height) * zoom
    val x = max(0f, (bitmap.width * fit - w) / 2)
    val y = max(0f, (bitmap.height * fit - h) / 2)
    return Offset(p.x.coerceIn(-x, x), p.y.coerceIn(-y, y))
}

@Composable
internal fun DeleteConfirmation(shot: RawrCaptureMedia, cancel: () -> Unit, confirm: () -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest = cancel) {
        Column(Modifier.fillMaxWidth().background(Color(0xff141820), RoundedCornerShape(26.dp))
            .glass(RoundedCornerShape(26.dp), style = GlassStyle.Frosted)
            .testTag("confirm_delete").padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (shot.files.size == 2) "Delete both files?" else "Delete this photo?", color = Color.White, fontSize = 19.sp)
            Text("This may permanently delete the following " + if (shot.files.size == 2) "files." else "file.",
                color = Color.White, fontSize = 14.sp)
            shot.files.forEach { Text(it.name, color = Color.White.copy(.84f), fontSize = 12.sp) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Cancel", color = Color.White, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.weight(1f).testTag("delete_cancel").clip(CircleShape)
                        .background(Color.White.copy(.14f)).clickable(onClick = cancel).padding(vertical = 13.dp))
                Text("Delete", color = Color(0xffff9696), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.weight(1f).testTag("delete_confirm").clip(CircleShape)
                        .background(Color.Red.copy(.15f)).clickable(onClick = confirm).padding(vertical = 13.dp))
            }
        }
    }
}
