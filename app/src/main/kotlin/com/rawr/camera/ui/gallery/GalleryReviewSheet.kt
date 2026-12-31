package com.rawr.camera.ui.gallery

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import com.rawr.camera.renderer.RendererActivity
import com.rawr.camera.storage.CaptureFile
import com.rawr.camera.storage.GalleryFavoritesStore
import com.rawr.camera.storage.GalleryMediaStore
import com.rawr.camera.storage.RawrCaptureMedia
import com.rawr.camera.storage.groupBursts
import com.rawr.camera.ui.CaptureColors
import com.rawr.camera.ui.CaptureMono
import com.rawr.camera.ui.GlassSelectedBorder
import com.rawr.camera.ui.GlassSelectedFill
import com.rawr.camera.ui.GlassStyle
import com.rawr.camera.ui.GlassTileBorder
import com.rawr.camera.ui.LocalCaptureHaptics
import com.rawr.camera.ui.glass
import com.rawr.camera.ui.holdDetail
import com.rawr.camera.ui.icons.Icons as CaptureIcons
import com.rawr.camera.ui.icons.rounded.Tune
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private enum class GalleryFilter(val label: String) {
    All("All"),
    Favorites("Favorites"),
    Raw("RAW")
}

private sealed interface PreviewLoadState {
    data object Loading : PreviewLoadState
    data class Ready(val bitmap: Bitmap) : PreviewLoadState
    data object Failed : PreviewLoadState
}

@Composable
internal fun GalleryReviewSheet(
    latest: Uri?,
    thumbnailBounds: Rect? = null,
    changed: () -> Unit,
    close: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalCaptureHaptics.current
    val favoritesStore = remember(context) { GalleryFavoritesStore(context) }
    val viewerPrefs = remember(context) { context.getSharedPreferences("gallery_viewer_prefs", Context.MODE_PRIVATE) }

    var revision by remember { mutableIntStateOf(0) }
    var rawEntries by remember { mutableStateOf<List<RawrCaptureMedia>?>(null) }
    var favorites by remember { mutableStateOf(favoritesStore.load()) }
    var filter by remember { mutableStateOf(GalleryFilter.All) }
    var showFilmstrip by remember { mutableStateOf(viewerPrefs.getBoolean("show_filmstrip", true)) }
    var showRawVersion by remember { mutableStateOf(false) }
    var holdCompareAlt by remember { mutableStateOf(false) }
    var chrome by remember { mutableStateOf(true) }
    var moreOpen by remember { mutableStateOf(false) }
    var depthTarget by remember { mutableStateOf<Pair<Bitmap, Uri?>?>(null) }
    var frameSheetOpen by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<RawrCaptureMedia?>(null) }
    var expandedBurst by remember { mutableStateOf<RawrCaptureMedia?>(null) }
    var zoomed by remember { mutableStateOf(false) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }

    fun hasMediaAccess(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED)

    var mediaAccessGranted by remember { mutableStateOf(hasMediaAccess()) }
    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        mediaAccessGranted = hasMediaAccess()
        revision++
    }

    // Shared-element entry/exit progress (0 = at thumbnail, 1 = fullscreen viewer)
    val openProgress = remember { Animatable(if (thumbnailBounds != null) 0f else 1f) }
    // Swipe-up Info Sheet progress (0 = fullscreen photo, 1 = photo resized top + info sheet open)
    val infoProgress = remember { Animatable(0f) }
    // Interactive swipe-down dismiss state (pixels + horizontal drift)
    val dismissDragY = remember { Animatable(0f) }
    val dismissDragX = remember { Animatable(0f) }
    var closing by remember { mutableStateOf(false) }

    val items = remember(rawEntries, favorites, filter) {
        val base = rawEntries.orEmpty()
        when (filter) {
            GalleryFilter.All -> base
            GalleryFilter.Favorites -> base.filter { GalleryFavoritesStore.keyOf(it) in favorites }
            GalleryFilter.Raw -> base.filter { it.dng != null }
        }
    }

    val pager = rememberPagerState(pageCount = { items.size })
    val activeEntry = items.getOrNull(pager.currentPage)
    val activeBurstItems = expandedBurst?.burstItems?.takeIf { it.isNotEmpty() }
    val activeShot = activeBurstItems?.firstOrNull() ?: activeEntry
    val effectiveRaw = if (holdCompareAlt) !showRawVersion else showRawVersion

    // Clear large decoded caches when leaving gallery to keep camera memory lean.
    DisposableEffect(Unit) {
        onDispose { GalleryImageCache.clear() }
    }

    LaunchedEffect(Unit) {
        if (thumbnailBounds != null) {
            openProgress.animateTo(1f, spring(dampingRatio = 0.80f, stiffness = 430f))
        }
    }

    LaunchedEffect(revision, latest) {
        rawEntries = withContext(Dispatchers.IO) {
            runCatching {
                val list = GalleryMediaStore(context).queryRecentRawrCaptures(80)
                val grouped = groupBursts(list)
                if (grouped.isNotEmpty() || latest == null) {
                    grouped
                } else {
                    val isRaw = GalleryMediaStore(context).isDng(latest)
                    context.contentResolver.query(latest, arrayOf("_display_name", "_size", "date_added"), null, null, null)?.use {
                        if (!it.moveToFirst()) return@use emptyList()
                        val displayName = it.getString(0) ?: if (isRaw) "PRISM_capture.dng" else "PRISM_capture.jpg"
                        val f = CaptureFile(latest, "", displayName, it.getLong(1), it.getLong(2) * 1000)
                        listOf(if (isRaw) RawrCaptureMedia(null, f) else RawrCaptureMedia(f, null))
                    }.orEmpty()
                }
            }.onFailure {
                Log.w("PrismGallery", "Gallery query failed", it)
            }.getOrDefault(emptyList())
        }
    }

    // Prefetch adjacent previews & filmstrip thumbs cleanly inside LRU budget.
    LaunchedEffect(pager.currentPage, items) {
        showRawVersion = false
        holdCompareAlt = false
        expandedBurst = null
        val cur = pager.currentPage
        listOf(cur - 1, cur + 1).mapNotNull { items.getOrNull(it) }.forEach { neighbor ->
            launch(Dispatchers.IO) { GalleryImageCache.loadPreview(context, neighbor.preview, 1800) }
        }
        ((cur - 4)..(cur + 4)).mapNotNull { items.getOrNull(it) }.forEach { near ->
            launch(Dispatchers.IO) { GalleryImageCache.loadThumb(context, near.preview, 140) }
        }
    }

    fun animateClose() {
        if (closing) return
        closing = true
        scope.launch {
            if (infoProgress.value > 0.01f) {
                infoProgress.animateTo(0f, spring(dampingRatio = 0.88f, stiffness = 620f))
            }
            if (thumbnailBounds != null) {
                openProgress.animateTo(0f, spring(dampingRatio = 0.90f, stiffness = 640f))
            }
            close()
        }
    }

    fun toggleInfo(open: Boolean = infoProgress.value < 0.5f) {
        scope.launch {
            haptics.selection()
            infoProgress.animateTo(
                if (open) 1f else 0f,
                spring(dampingRatio = 0.86f, stiffness = 480f)
            )
        }
    }

    BackHandler {
        when {
            moreOpen -> moreOpen = false
            expandedBurst != null -> expandedBurst = null
            infoProgress.value > 0.1f -> toggleInfo(false)
            else -> animateClose()
        }
    }

    val deletion = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        if (it.resultCode == Activity.RESULT_OK) {
            revision++
            changed()
        }
    }

    fun safely(action: () -> Unit) {
        runCatching { action() }.onFailure { Toast.makeText(context, "Could not open this action", Toast.LENGTH_SHORT).show() }
    }

    fun openRextone(target: RawrCaptureMedia) {
        target.dng?.let { dng ->
            safely {
                context.startActivity(
                    Intent(context, RendererActivity::class.java)
                        .setAction(Intent.ACTION_VIEW)
                        .setDataAndType(dng.uri, "image/x-adobe-dng")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                )
            }
        }
    }

    fun openEditor(target: RawrCaptureMedia) {
        val uri = (if (effectiveRaw) target.dng else target.jpg)?.uri ?: target.preview.uri
        safely {
            context.startActivity(
                Intent(Intent.ACTION_EDIT)
                    .setDataAndType(uri, context.contentResolver.getType(uri) ?: "image/*")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            )
        }
    }

    pendingDelete?.let { target ->
        DeleteConfirmation(target, cancel = { pendingDelete = null }) {
            pendingDelete = null
            safely {
                val request = MediaStore.createDeleteRequest(context.contentResolver, target.files.map { it.uri })
                deletion.launch(IntentSenderRequest.Builder(request).build())
            }
        }
    }

    // Active metadata parsed asynchronously for top bar + swipe-up info sheet.
    val activeFile = activeShot?.let { if (effectiveRaw && it.dng != null) it.dng else it.preview }
    val activePreviewBitmap by produceState<Bitmap?>(activeFile?.let(GalleryImageCache::peekPreview), activeFile) {
        value = if (activeFile != null) GalleryImageCache.loadPreview(context, activeFile, 2200) else null
    }
    val activeMeta by produceState<GalleryMetadata?>(null, activeShot?.id, activePreviewBitmap != null) {
        value = if (activeShot != null) GalleryMetadataParser.parse(context, activeShot, activePreviewBitmap) else null
    }

    val openP = openProgress.value
    val infoP = infoProgress.value
    val dismissFrac = (dismissDragY.value / 520f).coerceIn(0f, 1f)
    val backdropAlpha = (openP * (1f - dismissFrac * 0.72f)).coerceIn(0f, 1f)
    val chromeAlpha = ((if (chrome) 1f else 0f) * openP * (1f - dismissFrac * 1.4f)).coerceIn(0f, 1f)

    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { viewportSize = it }
            .testTag("gallery_review")
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false).consume() } }
    ) {
        // Backdrop scrim that fades cleanly with shared-element transition & swipe-down dismiss.
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = backdropAlpha)))

        // Main photo stage transformed smoothly for:
        //  (a) thumbnail shared-element entry/exit
        //  (b) interactive swipe-down dismiss
        //  (c) swipe-up info sheet smoothly repositioning/scaling photo into upper ~42%
        val stageModifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val w = size.width.coerceAtLeast(1f)
                val h = size.height.coerceAtLeast(1f)
                // Shared-element interpolation from camera thumbnail rect
                if (thumbnailBounds != null && openP < 0.999f) {
                    val tCx = thumbnailBounds.center.x
                    val tCy = thumbnailBounds.center.y
                    val targetScale = max(thumbnailBounds.width / w, thumbnailBounds.height / h).coerceIn(0.05f, 1f)
                    val s = targetScale + (1f - targetScale) * openP
                    scaleX = s
                    scaleY = s
                    translationX = (tCx - w * 0.5f) * (1f - openP)
                    translationY = (tCy - h * 0.5f) * (1f - openP)
                    shape = RoundedCornerShape(((1f - openP) * 28f).dp)
                    clip = true
                } else {
                    // Swipe-down dismiss + Swipe-up info sheet resize
                    val dScale = 1f - dismissFrac * 0.28f
                    val iScale = 1f - infoP * 0.50f
                    val s = dScale * iScale
                    scaleX = s
                    scaleY = s
                    translationX = dismissDragX.value
                    translationY = dismissDragY.value - infoP * (h * 0.29f)
                    transformOrigin = TransformOrigin(0.5f, 0.44f)
                    if (dismissFrac > 0.01f) {
                        shape = RoundedCornerShape((dismissFrac * 24f).dp)
                        clip = true
                    }
                }
            }

        Box(stageModifier) {
            if (items.isEmpty()) {
                val msg = when {
                    rawEntries == null -> "Loading…"
                    filter == GalleryFilter.Favorites -> "No favorite captures yet"
                    filter == GalleryFilter.Raw -> "No RAW captures found"
                    else -> "No recent captures"
                }
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(msg, color = Color.White.copy(alpha = 0.78f), fontSize = 14.sp)
                    if (rawEntries != null && filter == GalleryFilter.All && !mediaAccessGranted) {
                        Text(
                            text = "Grant Photos Access",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(CircleShape)
                                .glass(CircleShape, source = null, style = GlassStyle.Chrome, dock = true, elevation = 4.dp)
                                .border(0.8.dp, GlassSelectedBorder, CircleShape)
                                .clickable {
                                    val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                        arrayOf(
                                            Manifest.permission.READ_MEDIA_IMAGES,
                                            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                                        )
                                    } else {
                                        arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
                                    }
                                    mediaPermissionLauncher.launch(perms)
                                }
                                .padding(horizontal = 18.dp, vertical = 10.dp)
                        )
                    }
                }
            } else {
                HorizontalPager(
                    state = pager,
                    modifier = Modifier.fillMaxSize().testTag("gallery_pages"),
                    userScrollEnabled = !zoomed && infoP < 0.05f,
                    key = { items[it].id }
                ) { index ->
                    val entry = items[index]
                    val fileToShow = if (entry == activeEntry && effectiveRaw && entry.dng != null) entry.dng else entry.preview
                    val loadState by produceState<PreviewLoadState>(
                        initialValue = GalleryImageCache.peekPreview(fileToShow)?.let(PreviewLoadState::Ready)
                            ?: PreviewLoadState.Loading,
                        fileToShow
                    ) {
                        value = GalleryImageCache.peekPreview(fileToShow)?.let(PreviewLoadState::Ready)
                            ?: PreviewLoadState.Loading
                        val decoded = GalleryImageCache.loadPreview(context, fileToShow, 2200)
                        value = if (decoded != null) PreviewLoadState.Ready(decoded) else PreviewLoadState.Failed
                    }
                    when (val s = loadState) {
                        is PreviewLoadState.Ready -> {
                            InteractivePhotoViewport(
                                bitmap = s.bitmap,
                                file = fileToShow,
                                infoProgress = infoProgress,
                                dismissY = dismissDragY,
                                dismissX = dismissDragX,
                                onZoomChanged = { if (index == pager.currentPage) zoomed = it },
                                onSingleTap = {
                                    if (infoProgress.value > 0.1f) toggleInfo(false)
                                    else chrome = !chrome
                                },
                                onDismiss = ::animateClose
                            )
                        }
                        PreviewLoadState.Loading -> {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("Loading preview…", color = Color.White.copy(alpha = 0.50f), fontSize = 13.sp)
                            }
                        }
                        PreviewLoadState.Failed -> {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = { chrome = !chrome }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    modifier = Modifier
                                        .padding(horizontal = 28.dp)
                                        .glass(RoundedCornerShape(22.dp), source = null, style = GlassStyle.Frosted, elevation = 6.dp)
                                        .border(0.85.dp, GlassTileBorder, RoundedCornerShape(22.dp))
                                        .padding(horizontal = 22.dp, vertical = 20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "Preview unavailable",
                                        color = Color.White,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = fileToShow.name,
                                        color = Color.White.copy(alpha = 0.65f),
                                        fontSize = 11.sp,
                                        fontFamily = CaptureMono,
                                        maxLines = 1,
                                        overflow = TextOverflow.MiddleEllipsis
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        if (entry.dng != null) {
                                            Text(
                                                text = "Open in Rextone",
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(GlassSelectedFill, CircleShape)
                                                    .border(0.8.dp, GlassSelectedBorder, CircleShape)
                                                    .clickable { openRextone(entry) }
                                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                                            )
                                        }
                                        Text(
                                            text = "System Gallery",
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.14f), CircleShape)
                                                .clickable {
                                                    safely {
                                                        context.startActivity(
                                                            Intent(Intent.ACTION_VIEW)
                                                                .setDataAndType(
                                                                    fileToShow.uri,
                                                                    context.contentResolver.getType(fileToShow.uri) ?: "image/*"
                                                                )
                                                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                        )
                                                    }
                                                }
                                                .padding(horizontal = 14.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Swipe-up OriginOS-style frosted dark Titanium Info Sheet
        if (infoP > 0.005f && activeMeta != null && activeShot != null) {
            val sheetMaxHeight = with(LocalDensity.current) {
                (viewportSize.height * 0.58f).toDp().coerceAtLeast(320.dp)
            }
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(sheetMaxHeight)
                    .graphicsLayer {
                        translationY = (1f - infoP) * size.height
                        alpha = (infoP * 1.4f).coerceIn(0f, 1f)
                    }
                    .pointerInput(Unit) {
                        // Swipe down on the info sheet header/body to collapse smoothly
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var dy = 0f
                            val vt = VelocityTracker()
                            var tracking = false
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val ch = event.changes.firstOrNull { it.id == down.id } ?: break
                                val delta = ch.position.y - down.position.y
                                vt.addPosition(ch.uptimeMillis, ch.position)
                                if (ch.position.y < 120.dp.toPx() && delta > viewConfiguration.touchSlop) {
                                    tracking = true
                                }
                                if (tracking) {
                                    dy = delta.coerceAtLeast(0f)
                                    val next = (1f - dy / size.height.toFloat()).coerceIn(0f, 1f)
                                    scope.launch { infoProgress.snapTo(next) }
                                    ch.consume()
                                }
                            } while (event.changes.any { it.pressed })
                            if (tracking) {
                                val vy = vt.calculateVelocity().y
                                toggleInfo(open = vy < 700f && infoProgress.value > 0.65f)
                            }
                        }
                    }
            ) {
                GalleryInfoSheet(
                    metadata = activeMeta!!,
                    showRawVersion = effectiveRaw,
                    hasDng = activeShot.dng != null,
                    onOpenRextone = { openRextone(activeShot) },
                    onEdit = { openEditor(activeShot) },
                    onFrameExport = { frameSheetOpen = true },
                    modifier = Modifier.fillMaxSize().navigationBarsPadding()
                )
            }
        }

        // Top Bar (Titanium Liquid Glass, OriginOS-inspired)
        if (chromeAlpha > 0.01f && infoP < 0.7f) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .graphicsLayer { alpha = chromeAlpha * (1f - infoP * 1.4f).coerceIn(0f, 1f) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GlassCircleIcon(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        desc = "Back",
                        tag = "gallery_Back",
                        hint = "Return to the camera viewfinder.",
                        onClick = ::animateClose
                    )
                    Column {
                        Text(
                            text = activeMeta?.relativeDay ?: "Gallery",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        activeMeta?.timeLabel?.let { time ->
                            Text(
                                text = time + (if (filter != GalleryFilter.All) " · ${filter.label}" else ""),
                                color = Color.White.copy(alpha = 0.68f),
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                    }
                }

                if (activeShot != null) {
                    Row(
                        modifier = Modifier
                            .glass(CircleShape, source = null, style = GlassStyle.Chrome, dock = true, elevation = 6.dp)
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (activeShot.isPaired) {
                            // Single tap switches RAW/JPG; hold temporarily flips to compare!
                            Box(
                                modifier = Modifier
                                    .height(34.dp)
                                    .clip(CircleShape)
                                    .then(
                                        if (effectiveRaw) Modifier
                                            .background(GlassSelectedFill, CircleShape)
                                            .border(0.85.dp, GlassSelectedBorder, CircleShape)
                                        else Modifier.background(Color.White.copy(alpha = 0.12f), CircleShape)
                                    )
                                    .testTag("gallery_format_toggle")
                                    .pointerInput(activeShot.id) {
                                        detectTapGestures(
                                            onTap = {
                                                haptics.selection()
                                                showRawVersion = !showRawVersion
                                            },
                                            onLongPress = {
                                                haptics.longPress()
                                                holdCompareAlt = true
                                            },
                                            onPress = {
                                                tryAwaitRelease()
                                                holdCompareAlt = false
                                            }
                                        )
                                    }
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (effectiveRaw) "RAW" else "JPG",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = CaptureMono
                                )
                            }
                        } else if (activeShot.isRawOnly) {
                            Text(
                                text = "RAW",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = CaptureMono,
                                modifier = Modifier
                                    .background(GlassSelectedFill, CircleShape)
                                    .border(0.8.dp, GlassSelectedBorder, CircleShape)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        val favKey = GalleryFavoritesStore.keyOf(activeShot)
                        val isFav = favKey in favorites
                        Box(
                            Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .testTag("gallery_favorite")
                                .holdDetail("Favorite", "Mark or unmark this capture as a favorite.")
                                .clickable {
                                    haptics.detent()
                                    favorites = favoritesStore.toggle(favKey, favorites)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                "Favorite",
                                tint = if (isFav) Color(0xFFFF6B93) else Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Box(
                            Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .testTag("gallery_Info")
                                .holdDetail("Info", "Swipe up or tap for full EXIF, RGB histogram & file specs.")
                                .clickable { toggleInfo(true) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Info, "Info", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }

        // Bottom Filmstrip + OriginOS-style Floating Action Dock
        if (chromeAlpha > 0.01f && infoP < 0.25f && !zoomed && activeShot != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 12.dp)
                    .graphicsLayer { alpha = chromeAlpha * (1f - infoP * 4f).coerceIn(0f, 1f) },
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AnimatedVisibility(visible = showFilmstrip && items.size > 1, enter = fadeIn(), exit = fadeOut()) {
                    GalleryFilmstrip(
                        items = items,
                        currentIndex = pager.currentPage,
                        onSelect = { idx ->
                            scope.launch { pager.animateScrollToPage(idx) }
                        }
                    )
                }

                // Floating Dock: [Share]  [Rextone · Edit · Delete]  [More]
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    GlassCircleIcon(
                        icon = Icons.Rounded.Share,
                        desc = "Share",
                        tag = "gallery_Share",
                        hint = "Share this capture and its paired files.",
                        onClick = {
                            safely {
                                val uris = ArrayList(activeShot.files.map { it.uri })
                                val send = Intent(if (uris.size > 1) Intent.ACTION_SEND_MULTIPLE else Intent.ACTION_SEND).apply {
                                    type = "image/*"
                                    if (uris.size > 1) putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                                    else putExtra(Intent.EXTRA_STREAM, uris.first())
                                    clipData = ClipData.newRawUri("Capture", uris.first()).apply {
                                        uris.drop(1).forEach { addItem(ClipData.Item(it)) }
                                    }
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(send, "Share capture"))
                            }
                        }
                    )

                    Row(
                        modifier = Modifier
                            .glass(CircleShape, source = null, style = GlassStyle.Chrome, dock = true, elevation = 6.dp)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (activeShot.dng != null) {
                            DockIcon(CaptureIcons.Rounded.Tune, "Rextone", "gallery_Rextone", "Develop RAW in Rextone Lab.") {
                                openRextone(activeShot)
                            }
                        }
                        DockIcon(Icons.Rounded.Edit, "Edit", "gallery_Edit", "Open in photo editor.") {
                            openEditor(activeShot)
                        }
                        DockIcon(Icons.Rounded.Delete, "Delete", "gallery_Delete", "Review affected files before deleting.") {
                            pendingDelete = activeShot
                        }
                    }

                    Box {
                        GlassCircleIcon(
                            icon = Icons.Rounded.MoreVert,
                            desc = "More",
                            tag = "gallery_More",
                            hint = "Portrait Studio, frame export, Settings, copy EXIF, filmstrip, and filters.",
                            onClick = { moreOpen = !moreOpen }
                        )
                    }
                }
            }
        }
        if (moreOpen) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { moreOpen = false }
            )
        }
        AnimatedVisibility(
            visible = moreOpen,
            enter = scaleIn(
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f),
                initialScale = 0.78f,
                transformOrigin = TransformOrigin(1f, 1f)
            ) + fadeIn(tween(130)),
            exit = scaleOut(
                animationSpec = tween(115),
                targetScale = 0.84f,
                transformOrigin = TransformOrigin(1f, 1f)
            ) + fadeOut(tween(110)),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 14.dp, bottom = 84.dp)
        ) {
            val active = activeShot
            Column(
                modifier = Modifier
                    .widthIn(min = 216.dp, max = 250.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xF50E1015), RoundedCornerShape(20.dp))
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.06f))
                        ),
                        shape = RoundedCornerShape(20.dp)
                    )
                    .padding(vertical = 6.dp)
                    .testTag("gallery_more_menu")
            ) {
                GalleryMenuRow("Portrait Studio", "gallery_portrait", enabled = activePreviewBitmap != null) {
                    moreOpen = false
                    active?.let { shot ->
                        activePreviewBitmap?.let { preview -> depthTarget = preview to shot.dng?.uri }
                    }
                }
                GalleryMenuRow("Frame & Export", "gallery_frame_export") {
                    moreOpen = false
                    frameSheetOpen = true
                }
                GalleryMenuRow("Settings", "gallery_settings") {
                    moreOpen = false
                    safely {
                        context.startActivity(
                            com.rawr.camera.settings.SettingsActivity.openIntent(context, null)
                        )
                    }
                }
                Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).height(0.5.dp).background(Color.White.copy(alpha = 0.12f)))
                GalleryMenuRow("Open in System Gallery") {
                    moreOpen = false
                    active?.let { shot ->
                        val uri = activeFile?.uri ?: shot.preview.uri
                        safely {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW)
                                    .setDataAndType(uri, context.contentResolver.getType(uri) ?: "image/*")
                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            )
                        }
                    }
                }
                GalleryMenuRow("Copy Metadata") {
                    moreOpen = false
                    activeMeta?.let { meta ->
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("Prism EXIF", meta.formatClipboardSummary()))
                        Toast.makeText(context, "Metadata copied", Toast.LENGTH_SHORT).show()
                    }
                }
                GalleryMenuRow(if (showFilmstrip) "Hide Filmstrip" else "Show Filmstrip") {
                    moreOpen = false
                    showFilmstrip = !showFilmstrip
                    viewerPrefs.edit { putBoolean("show_filmstrip", showFilmstrip) }
                }
                Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).height(0.5.dp).background(Color.White.copy(alpha = 0.12f)))
                GalleryFilter.entries.forEach { option ->
                    GalleryMenuRow(
                        label = "Filter: ${option.label}" + if (filter == option) "  ✓" else "",
                        color = if (filter == option) com.rawr.camera.ui.CaptureColors.Accent else Color(0xFFF4F2EC)
                    ) {
                        moreOpen = false
                        filter = option
                    }
                }
            }
        }
        depthTarget?.let { (preview, rawUri) ->
            key(rawUri, preview) {
                GalleryDepthSheet(preview, rawUri, { revision++; changed() }) { depthTarget = null }
            }
        }
        if (frameSheetOpen && activeShot != null && activeMeta != null) {
            GalleryFrameSheet(
                shot = activeShot,
                metadata = activeMeta!!,
                onExported = {
                    revision++
                    changed()
                },
                onDismiss = { frameSheetOpen = false }
            )
        }
    }
}

@Composable
private fun GalleryMenuRow(
    label: String,
    tag: String? = null,
    enabled: Boolean = true,
    color: Color = Color(0xFFF4F2EC),
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = label,
            color = if (enabled) color else color.copy(alpha = 0.38f),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun GlassCircleIcon(
    icon: ImageVector,
    desc: String,
    tag: String,
    hint: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .glass(CircleShape, source = null, style = GlassStyle.Chrome, dock = true, elevation = 6.dp)
            .clip(CircleShape)
            .testTag(tag)
            .holdDetail(desc, hint)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, desc, tint = Color.White, modifier = Modifier.size(21.dp))
    }
}

@Composable
private fun DockIcon(
    icon: ImageVector,
    desc: String,
    tag: String,
    hint: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(46.dp, 42.dp)
            .clip(CircleShape)
            .testTag(tag)
            .holdDetail(desc, hint)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, desc, tint = Color.White, modifier = Modifier.size(21.dp))
    }
}

@Composable
private fun InteractivePhotoViewport(
    bitmap: Bitmap,
    file: CaptureFile,
    infoProgress: Animatable<Float, *>,
    dismissY: Animatable<Float, *>,
    dismissX: Animatable<Float, *>,
    onZoomChanged: (Boolean) -> Unit,
    onSingleTap: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var zoom by remember(file.uri) { mutableFloatStateOf(1f) }
    var offset by remember(file.uri) { mutableStateOf(Offset.Zero) }
    var settleJob by remember(file.uri) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val latestOnZoomChanged by rememberUpdatedState(onZoomChanged)
    val latestOnSingleTap by rememberUpdatedState(onSingleTap)
    val latestOnDismiss by rememberUpdatedState(onDismiss)

    LaunchedEffect(zoom > 1.02f) {
        latestOnZoomChanged(zoom > 1.02f)
    }

    // Authoritative raw JPEG dimensions + EXIF orientation for display-space region tiling
    val regionSource by produceState<RegionSourceInfo?>(null, file) {
        value = if (file.raw) null else GalleryImageCache.regionSourceInfo(context, file)
    }

    // Progressive crisp region decoding for JPEG zoomed > 1.25x
    val region = remember(zoom, offset, viewport, regionSource, file.raw) {
        val source = regionSource ?: return@remember null
        if (file.raw || zoom <= 1.25f || viewport.width == 0) null
        else visibleRegion(source, viewport, offset, zoom)
    }
    val detailTile by produceState<Pair<Region, Bitmap>?>(null, region, file) {
        value = null
        if (region != null) {
            delay(75)
            val decoded = GalleryImageCache.decodeRegion(context, file, region.crop, region.sampleSize)
            if (decoded != null) value = region to decoded
        }
    }

    val decay = remember { exponentialDecay<Float>(frictionMultiplier = 1.6f) }

    fun maxBounds(z: Float): Pair<Float, Float> {
        if (viewport.width == 0 || viewport.height == 0) return 0f to 0f
        val fit = min(viewport.width.toFloat() / bitmap.width, viewport.height.toFloat() / bitmap.height) * z
        return max(0f, (bitmap.width * fit - viewport.width) * 0.5f) to
            max(0f, (bitmap.height * fit - viewport.height) * 0.5f)
    }

    Box(
        Modifier
            .fillMaxSize()
            .testTag("gallery_photo")
            .onSizeChanged { viewport = it }
            .pointerInput(bitmap, file.uri) {
                detectTapGestures(
                    onTap = { latestOnSingleTap() },
                    onDoubleTap = { point ->
                        settleJob?.cancel()
                        settleJob = scope.launch {
                            val startZ = zoom
                            val startOff = offset
                            val targetZ: Float
                            val targetOff: Offset
                            if (startZ > 1.05f) {
                                targetZ = 1f
                                targetOff = Offset.Zero
                            } else {
                                val fit = min(size.width.toFloat() / bitmap.width, size.height.toFloat() / bitmap.height)
                                val sourceLong = regionSource?.let { max(it.rawWidth, it.rawHeight) } ?: max(file.width, file.height)
                                val ratio = if (file.raw) 2f else sourceLong.toFloat() / max(bitmap.width, bitmap.height)
                                targetZ = (ratio.coerceAtLeast(1.8f) / fit).coerceIn(2f, 8f)
                                val focus = point - Offset(size.width * 0.5f, size.height * 0.5f)
                                val (mx, my) = maxBounds(targetZ)
                                targetOff = Offset(
                                    (focus.x * (1f - targetZ)).coerceIn(-mx, mx),
                                    (focus.y * (1f - targetZ)).coerceIn(-my, my)
                                )
                            }
                            val anim = Animatable(0f)
                            anim.animateTo(1f, spring(0.84f, 500f)) {
                                val t = value
                                zoom = startZ + (targetZ - startZ) * t
                                offset = Offset(
                                    startOff.x + (targetOff.x - startOff.x) * t,
                                    startOff.y + (targetOff.y - startOff.y) * t
                                )
                            }
                        }
                    }
                )
            }
            .pointerInput(bitmap, file.uri) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    settleJob?.cancel()
                    val vt = VelocityTracker()
                    var mode = 0 // 0=undecided, 1=zoom/pan, 2=vertical-info, 3=vertical-dismiss
                    var hadMultiTouch = false
                    var prevPressedCount = 1
                    val startInfo = infoProgress.value
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pressedChanges = event.changes.filter { it.pressed }
                        val pressedCount = pressedChanges.size
                        if (pressedCount == 0) break
                        val primary = event.changes.firstOrNull { it.id == down.id } ?: pressedChanges.first()
                        val delta = primary.position - down.position

                        if (pressedCount >= 2) hadMultiTouch = true

                        if (mode == 0) {
                            when {
                                pressedCount >= 2 || (zoom > 1.02f && delta.getDistance() > viewConfiguration.touchSlop) -> mode = 1
                                abs(delta.y) > viewConfiguration.touchSlop && abs(delta.y) > abs(delta.x) * 1.25f -> {
                                    mode = if (startInfo > 0.05f || delta.y < 0f) 2 else 3
                                }
                                abs(delta.x) > viewConfiguration.touchSlop && zoom <= 1.02f -> break
                            }
                        }

                        when (mode) {
                            1 -> {
                                // Skip frame whenever pointer count changes (finger added/lifted) so centroid never teleports.
                                if (pressedCount == prevPressedCount) {
                                    val oldZ = zoom
                                    val zChange = event.calculateZoom()
                                    val nextZ = (oldZ * zChange).coerceIn(1f, 8f)
                                    val pan = event.calculatePan()
                                    val (mx, my) = maxBounds(nextZ)
                                    val centroid = event.calculateCentroid(useCurrent = false)
                                    val focus = if (pressedCount >= 2 && centroid != Offset.Unspecified) {
                                        centroid - Offset(size.width * 0.5f, size.height * 0.5f)
                                    } else Offset.Zero
                                    val scaleRatio = if (oldZ > 0f) nextZ / oldZ else 1f
                                    val nx = (focus.x + (offset.x - focus.x) * scaleRatio + pan.x).coerceIn(-mx, mx)
                                    val ny = (focus.y + (offset.y - focus.y) * scaleRatio + pan.y).coerceIn(-my, my)
                                    zoom = nextZ
                                    offset = Offset(nx, ny)
                                    if (pressedCount == 1 && !hadMultiTouch) {
                                        vt.addPosition(primary.uptimeMillis, primary.position)
                                    }
                                }
                                event.changes.forEach { it.consume() }
                            }
                            2 -> {
                                vt.addPosition(primary.uptimeMillis, primary.position)
                                val next = (startInfo - delta.y / (size.height * 0.48f)).coerceIn(0f, 1f)
                                scope.launch { infoProgress.snapTo(next) }
                                primary.consume()
                            }
                            3 -> {
                                vt.addPosition(primary.uptimeMillis, primary.position)
                                scope.launch {
                                    dismissY.snapTo(delta.y.coerceAtLeast(0f))
                                    dismissX.snapTo(delta.x * 0.45f)
                                }
                                primary.consume()
                            }
                        }
                        prevPressedCount = pressedCount
                    } while (true)

                    val vel = vt.calculateVelocity()
                    when (mode) {
                        1 -> {
                            // Never run inertial pan decay after a 2-finger pinch (causes random jumps on release).
                            if (!hadMultiTouch && zoom > 1.02f) {
                                val (mx, my) = maxBounds(zoom)
                                val ax = Animatable(offset.x).apply { updateBounds(-mx, mx) }
                                val ay = Animatable(offset.y).apply { updateBounds(-my, my) }
                                settleJob = scope.launch {
                                    val jx = launch {
                                        ax.animateDecay(vel.x, decay) { offset = Offset(value, offset.y) }
                                    }
                                    val jy = launch {
                                        ay.animateDecay(vel.y, decay) { offset = Offset(offset.x, value) }
                                    }
                                    jx.join()
                                    jy.join()
                                }
                            } else if (zoom <= 1.02f) {
                                zoom = 1f
                                offset = Offset.Zero
                            }
                        }
                        2 -> {
                            val open = vel.y < -600f || (vel.y < 600f && infoProgress.value > 0.35f)
                            scope.launch { infoProgress.animateTo(if (open) 1f else 0f, spring(0.86f, 480f)) }
                        }
                        3 -> {
                            if (dismissY.value > 110.dp.toPx() || vel.y > 1200f) {
                                latestOnDismiss()
                            } else {
                                scope.launch {
                                    launch { dismissY.animateTo(0f, spring(0.82f, 520f)) }
                                    launch { dismissX.animateTo(0f, spring(0.82f, 520f)) }
                                }
                            }
                        }
                    }
                }
            }
    ) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "Capture preview",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = zoom
                    scaleY = zoom
                    translationX = offset.x
                    translationY = offset.y
                }
        )
        detailTile?.takeIf { it.first == region }?.let { (area, tile) ->
            Canvas(Modifier.fillMaxSize()) {
                drawImage(tile.asImageBitmap(), dstOffset = area.origin, dstSize = area.size)
            }
        }
    }
}

private data class Region(val crop: android.graphics.Rect, val origin: IntOffset, val size: IntSize, val sampleSize: Int)

private fun visibleRegion(source: RegionSourceInfo, viewport: IntSize, offset: Offset, zoom: Float): Region? {
    val width = source.displayWidth
    val height = source.displayHeight
    if (width <= 0 || height <= 0) return null
    val fit = min(viewport.width.toFloat() / width, viewport.height.toFloat() / height) * zoom
    val left = (viewport.width - width * fit) * 0.5f + offset.x
    val top = (viewport.height - height * fit) * 0.5f + offset.y
    val crop = android.graphics.Rect(
        max(0, floor(-left / fit).toInt()),
        max(0, floor(-top / fit).toInt()),
        min(width, ceil((viewport.width - left) / fit).toInt()),
        min(height, ceil((viewport.height - top) / fit).toInt())
    )
    if (crop.isEmpty) return null
    val sample = when {
        fit < 0.25f -> 4
        fit < 0.5f -> 2
        else -> 1
    }
    if (crop.width().toLong() * crop.height() / (sample * sample) > 16_000_000L) return null
    return Region(
        crop = crop,
        origin = IntOffset((left + crop.left * fit).roundToInt(), (top + crop.top * fit).roundToInt()),
        size = IntSize((crop.width() * fit).roundToInt(), (crop.height() * fit).roundToInt()),
        sampleSize = sample
    )
}

@Composable
internal fun DeleteConfirmation(shot: RawrCaptureMedia, cancel: () -> Unit, confirm: () -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest = cancel) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xF514161D), RoundedCornerShape(26.dp))
                .glass(RoundedCornerShape(26.dp), style = GlassStyle.Frosted)
                .border(0.9.dp, GlassTileBorder, RoundedCornerShape(26.dp))
                .testTag("confirm_delete")
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (shot.files.size == 2) "Delete paired RAW + JPG?" else "Delete this photo?",
                color = Color.White,
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "This will permanently delete the following " + if (shot.files.size == 2) "files:" else "file:",
                color = Color.White.copy(alpha = 0.80f),
                fontSize = 13.sp
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White.copy(alpha = 0.06f), RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                shot.files.forEach { f ->
                    val mb = String.format(Locale.US, "%.1f MB", f.bytes / 1e6)
                    val ext = if (f.raw) "DNG" else "JPG"
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                f.name,
                                color = Color.White.copy(alpha = 0.92f),
                                fontSize = 11.sp,
                                fontFamily = CaptureMono,
                                maxLines = 1,
                                overflow = TextOverflow.MiddleEllipsis
                            )
                        }
                        Text(
                            "$ext · $mb",
                            color = Color.White.copy(alpha = 0.68f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = CaptureMono
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Cancel",
                    color = Color.White,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("delete_cancel")
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .clickable(onClick = cancel)
                        .padding(vertical = 13.dp)
                )
                Text(
                    "Delete",
                    color = Color(0xFFFF8F8F),
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("delete_confirm")
                        .clip(CircleShape)
                        .background(Color.Red.copy(alpha = 0.18f))
                        .border(0.8.dp, Color(0xFFFF6B6B).copy(alpha = 0.5f), CircleShape)
                        .clickable(onClick = confirm)
                        .padding(vertical = 13.dp)
                )
            }
        }
    }
}
