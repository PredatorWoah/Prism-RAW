package com.rawr.camera.ui

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.model.ExposureParameter
import com.rawr.camera.architecture.SelectLens
import com.rawr.camera.model.exposureOwners
import com.rawr.camera.i18n.tr
import com.rawr.camera.ui.controls.ExposureScrub
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.PhysicalLensGroup
import com.rawr.camera.model.RenderProfileQuickState
import com.rawr.camera.model.ZoomAnchor
import com.rawr.camera.model.ZoomTopology
import com.rawr.camera.ui.controls.LensRail
import com.rawr.camera.ui.controls.Shutter
import com.rawr.camera.ui.controls.Thumbnail
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.outlined.AspectRatio
import com.rawr.camera.ui.icons.rounded.Tune
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Right-edge floating Liquid Glass quick stack (`Monitor`, `Looks`, `Aspect`),
 * inspired by the native vivo camera layout so the zoom pill and mode bar stay clean.
 */
@Composable
internal fun ObsidianQuickStack(
    state: CaptureUiState,
    profiles: RenderProfileQuickState,
    onMonitor: () -> Unit,
    onLooks: () -> Unit,
    onAspect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalCaptureHaptics.current
    val monitorInteraction = remember { MutableInteractionSource() }
    val monitorPress = rememberLiquidPress(monitorInteraction)
    val looksInteraction = remember { MutableInteractionSource() }
    val looksPress = rememberLiquidPress(looksInteraction)
    val aspectInteraction = remember { MutableInteractionSource() }
    val aspectPress = rememberLiquidPress(aspectInteraction)
    val activeLook = profiles.looks.firstOrNull { it.id == profiles.activeLookId }?.name
        ?: profiles.options.firstOrNull { it.id == profiles.selectedId }?.label
    val lookActive = !activeLook.isNullOrBlank() && activeLook != "PRISM NTRL"

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .liquidPressScale({ monitorPress.value })
                .glass(
                    CircleShape,
                    style = GlassStyle.Chrome,
                    selected = state.monitorPanelOpen,
                    pressProgress = { monitorPress.value },
                    dock = true,
                    elevation = 3.dp
                )
                .clip(CircleShape)
                .holdDetail(
                    "Monitoring Tools",
                    "Toggle Waveform, Vectorscope, Focus Peaking, False Color & Zebra clipping aids."
                )
                .testTag("obsidian_monitor")
                .semantics { contentDescription = "Monitoring and overlays" }
                .clickable(
                    interactionSource = monitorInteraction,
                    indication = null,
                    role = Role.Button,
                    onClick = { haptics.selection(); onMonitor() }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.90f),
                modifier = Modifier.size(18.dp)
            )
        }

        Box(
            modifier = Modifier
                .size(42.dp)
                .liquidPressScale({ looksPress.value })
                .glass(
                    CircleShape,
                    style = GlassStyle.Chrome,
                    selected = lookActive,
                    pressProgress = { looksPress.value },
                    dock = true,
                    elevation = 3.dp
                )
                .clip(CircleShape)
                .holdDetail(
                    "Looks & LUTs",
                    "Browse built-in profiles, custom looks, and imported .cube LUTs."
                )
                .testTag("obsidian_looks")
                .semantics { contentDescription = "Looks and LUTs" }
                .clickable(
                    interactionSource = looksInteraction,
                    indication = null,
                    role = Role.Button,
                    onClick = { haptics.selection(); onLooks() }
                ),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.size(20.dp)) {
                val r = size.width * .30f
                drawCircle(Color(0xFFEF8199), r, Offset(size.width * .50f, size.height * .32f))
                drawCircle(Color(0xCC71DAF6), r, Offset(size.width * .31f, size.height * .66f))
                drawCircle(Color(0xCCFFCD68), r, Offset(size.width * .69f, size.height * .66f))
            }
        }

        Box(
            modifier = Modifier
                .size(42.dp)
                .liquidPressScale({ aspectPress.value })
                .glass(
                    CircleShape,
                    style = GlassStyle.Chrome,
                    selected = state.aspectPanelOpen,
                    pressProgress = { aspectPress.value },
                    dock = true,
                    elevation = 3.dp
                )
                .clip(CircleShape)
                .holdDetail(
                    "Aspect Ratio",
                    "Choose framing crop for JPEG exports (4:3, 16:9, 3:2, 1:1, and more)."
                )
                .testTag("obsidian_aspect")
                .semantics { contentDescription = "Aspect ratio" }
                .clickable(
                    interactionSource = aspectInteraction,
                    indication = null,
                    role = Role.Button,
                    onClick = { haptics.selection(); onAspect() }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.AspectRatio,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.90f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * Native-style floating multi-stop zoom pill (`0.6 · 1× · 2 · 3.5 · 5 · 10`).
 * Dynamically adapts to each phone's optical lenses and verified hardware ISZ stops.
 * Tapping an active optical stop with multiple variants (e.g. `1x`/`H1x`) opens the variant picker.
 * Dragging horizontally or long-pressing opens the `0.6×–20×` precision ruler.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ObsidianZoomPill(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    groups: List<PhysicalLensGroup>,
    preferred: Map<String, String>,
    picker: Boolean,
    showPicker: (Boolean) -> Unit,
    pick: (String) -> Unit,
    editLens: (String) -> Unit,
    zoomAnchors: List<ZoomAnchor>,
    totalZoom: Float,
    onSelectZoom: (Float) -> Unit,
    onOpenDial: () -> Unit,
    onZoomInteract: () -> Unit,
    modifier: Modifier = Modifier,
    focalLengthLabels: Boolean = false
) {
    val source = LocalGlass.current
    val haptics = LocalCaptureHaptics.current
    val context = LocalContext.current
    val stops = remember(zoomAnchors) { ZoomTopology.barStops(zoomAnchors) }
    val minZoom = remember(zoomAnchors) { ZoomTopology.minZoom(zoomAnchors) }
    val maxZoom = remember(zoomAnchors) { ZoomTopology.maxZoom(zoomAnchors) }
    val mainMm = remember(zoomAnchors, context) {
        val mainAnchor = zoomAnchors.firstOrNull { abs(it.baseZoom - 1.0f) < 0.1f } ?: zoomAnchors.firstOrNull()
        val lens = mainAnchor?.group?.lenses?.firstOrNull { it.id == mainAnchor.representativeLensId }
            ?: mainAnchor?.group?.lenses?.firstOrNull()
        lens?.let { LensOpticsResolver.resolve(context, it).equivalentFocalMm } ?: 24
    }
    val stopMmMap = remember(stops, zoomAnchors, mainMm, context) {
        stops.associateWith { stop ->
            val optical = zoomAnchors.firstOrNull { abs(it.baseZoom - stop) < 0.08f }
            val lens = optical?.group?.lenses?.firstOrNull { it.id == optical.representativeLensId }
                ?: optical?.group?.lenses?.firstOrNull()
            val opticalMm = lens?.let { LensOpticsResolver.resolve(context, it).equivalentFocalMm }
            opticalMm ?: (mainMm * stop).roundToInt()
        }
    }
    val activeStop = remember(stops, totalZoom) {
        stops.minByOrNull { abs(ln(totalZoom.coerceAtLeast(0.4f)) - ln(it.coerceAtLeast(0.4f))) } ?: 1.0f
    }
    val latestZoom by rememberUpdatedState(totalZoom)
    val latestOnSelect by rememberUpdatedState(onSelectZoom)
    val latestOnOpenDial by rememberUpdatedState(onOpenDial)
    val latestOnInteract by rememberUpdatedState(onZoomInteract)

    AnimatedContent(
        targetState = picker,
        transitionSpec = {
            ((scaleIn(spring(0.82f, 560f), initialScale = 0.88f, transformOrigin = TransformOrigin(0.5f, 0.5f)) +
                fadeIn(tween(140))) togetherWith
                (scaleOut(tween(110), targetScale = 0.90f, transformOrigin = TransformOrigin(0.5f, 0.5f)) +
                    fadeOut(tween(110)))).using(SizeTransform(clip = false))
        },
        modifier = modifier,
        label = "lensVariantMorph"
    ) { variantOpen ->
        if (variantOpen && groups.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .widthIn(max = 380.dp)
                    .glass(CircleShape, source, style = GlassStyle.Clear, dock = true, elevation = 4.dp)
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                LensRail(
                    state = state,
                    groups = groups,
                    preferredVariants = preferred,
                    enabled = true,
                    overPreview = true,
                    pickerOpen = true,
                    onOpenPicker = { showPicker(true) },
                    onClosePicker = { showPicker(false) },
                    onPickVariant = pick,
                    onSelectLens = {
                        dispatch(com.rawr.camera.architecture.SetDigitalZoom(1f))
                        dispatch(SelectLens(it))
                    },
                    onOpenLensSettings = editLens,
                    modifier = Modifier.widthIn(max = 372.dp).clip(CircleShape),
                    obsidian = true,
                    focalLengthLabels = focalLengthLabels
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .widthIn(max = 384.dp)
                    .testTag(CaptureTestTags.LENS_RAIL)
                    .glass(CircleShape, source, style = GlassStyle.Clear, dock = true, elevation = 4.dp)
                    .pointerInput(minZoom, maxZoom) {
                        detectHorizontalDragGestures(
                            onDragStart = {
                                latestOnOpenDial()
                                latestOnInteract()
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                latestOnOpenDial()
                                latestOnInteract()
                                val logMin = ln(minZoom.coerceAtLeast(0.4f))
                                val logMax = ln(maxZoom.coerceAtLeast(minZoom + 0.1f))
                                val span = (logMax - logMin).coerceAtLeast(0.01f)
                                val currentLog = ln(latestZoom.coerceIn(minZoom, maxZoom))
                                val nextLog = (currentLog - (dragAmount / size.width.toFloat()) * span).coerceIn(logMin, logMax)
                                haptics.sliderTick()
                                latestOnSelect(exp(nextLog).coerceIn(minZoom, maxZoom))
                            }
                        )
                    }
                    .padding(horizontal = 5.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                stops.forEachIndexed { idx, stop ->
                    if (idx > 0) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 1.dp)
                        ) {
                            repeat(2) {
                                Box(
                                    Modifier
                                        .size(2.2.dp)
                                        .background(Color.White.copy(alpha = 0.28f), CircleShape)
                                )
                            }
                        }
                    }
                    val isSelected = abs(stop - activeStop) < 0.01f
                    val isOffStop = isSelected && abs(totalZoom - stop) / stop.coerceAtLeast(0.5f) > 0.04f
                    val opticalAnchor = zoomAnchors.firstOrNull { abs(it.baseZoom - stop) < 0.08f }
                    val hasVariants = opticalAnchor != null && opticalAnchor.group.lenses.size > 1
                    val shownZoom = if (isOffStop) totalZoom else stop
                    val shownMm = if (isOffStop) (mainMm * totalZoom).roundToInt() else stopMmMap[stop]
                    val label = ZoomTopology.formatStopLabel(
                        stop = shownZoom,
                        active = isSelected,
                        focalMm = shownMm,
                        useFocalMm = focalLengthLabels
                    )
                    val stopTag = "zoom_stop_" + if (abs(stop - stop.roundToInt()) < 0.05f) {
                        stop.roundToInt().toString()
                    } else {
                        String.format(java.util.Locale.US, "%.1f", stop).replace('.', '_')
                    }
                    val hintDesc = when {
                        opticalAnchor?.isHardwareIsz == true -> "Hardware in-sensor zoom stop (${ZoomTopology.formatZoom(stop)}). Long-press or drag to open the zoom ruler."
                        opticalAnchor != null && hasVariants -> "Optical ${ZoomTopology.formatZoom(stop)} lens. Tap again to switch 12.5 MP / 50 MP variants, or drag for the zoom ruler."
                        opticalAnchor != null -> "Optical ${ZoomTopology.formatZoom(stop)} lens. Drag or long-press for the zoom ruler."
                        else -> "Honest ${ZoomTopology.formatZoom(stop)} crop from the nearest optical lens (full-frame RAW kept). Drag for the zoom ruler."
                    }
                    Box(
                        modifier = Modifier
                            .height(34.dp)
                            .widthIn(min = if (isSelected) 40.dp else 34.dp)
                            .clip(CircleShape)
                            .then(
                                if (isSelected) Modifier
                                    .background(GlassSelectedFill, CircleShape)
                                    .border(0.85.dp, GlassSelectedBorder, CircleShape)
                                else Modifier
                            )
                            .testTag(stopTag)
                            .holdDetail(label, hintDesc)
                            .semantics {
                                selected = isSelected
                                contentDescription = if (opticalAnchor != null) "Zoom $label lens" else "Zoom $label"
                            }
                            .combinedClickable(
                                role = Role.Button,
                                onClick = {
                                    haptics.selection()
                                    if (isSelected && !isOffStop && hasVariants && state.night == null) {
                                        showPicker(true)
                                    } else {
                                        latestOnSelect(stop)
                                    }
                                },
                                onLongClick = {
                                    haptics.detent()
                                    latestOnOpenDial()
                                    latestOnInteract()
                                }
                            )
                            .padding(horizontal = if (isSelected) 9.dp else 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (isSelected) Color.White else Color.White.copy(alpha = 0.84f),
                            fontSize = if (isSelected) 12.sp else 11.5.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ObsidianDeck(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    groups: List<PhysicalLensGroup>,
    preferred: Map<String, String>,
    picker: Boolean,
    showPicker: (Boolean) -> Unit,
    pick: (String) -> Unit,
    editLens: (String) -> Unit,
    pro: Boolean,
    setPro: (Boolean) -> Unit,
    nightMeter: NightMeter,
    looks: Boolean,
    setLooks: (Boolean) -> Unit,
    panel: Boolean,
    profiles: RenderProfileQuickState,
    select: (com.rawr.camera.model.RenderProfileSelection) -> Unit,
    uri: Uri?,
    gallery: () -> Unit,
    renderer: () -> Unit,
    more: () -> Unit,
    roomForExposure: Boolean,
    modifier: Modifier = Modifier,
    focalLengthLabels: Boolean = false,
    groupLenses: Boolean = true,
    onThumbnailBounds: (Rect) -> Unit = {},
    zoomDialVisible: Boolean = false,
    totalZoom: Float = 1f,
    isHardwareIsz: Boolean = false,
    zoomAnchors: List<ZoomAnchor> = emptyList(),
    onSelectZoom: (Float) -> Unit = {},
    onOpenZoomDial: () -> Unit = {},
    onZoomInteract: () -> Unit = {}
) {
    val haptics = LocalCaptureHaptics.current
    val density = LocalDensity.current.density
    val smoothOut = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
    val deckVisibility by animateFloatAsState(
        targetValue = if (panel) 0f else 1f,
        animationSpec = if (panel) tween(140, easing = smoothOut) else tween(200, delayMillis = 110, easing = smoothOut),
        label = "deckVisibility"
    )
    val deckScale by animateFloatAsState(
        targetValue = if (panel) 0.94f else 1f,
        animationSpec = if (panel) tween(150, easing = smoothOut) else tween(210, delayMillis = 110, easing = smoothOut),
        label = "deckScale"
    )
    val deckOffsetY by animateFloatAsState(
        targetValue = if (panel) 10f else 0f,
        animationSpec = if (panel) tween(150, easing = smoothOut) else tween(210, delayMillis = 110, easing = smoothOut),
        label = "deckOffsetY"
    )
    val toolsInteraction = remember { MutableInteractionSource() }
    val toolsPress = rememberLiquidPress(toolsInteraction)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = deckVisibility
                    scaleX = deckScale
                    scaleY = deckScale
                    translationY = deckOffsetY * density
                }
                .then(
                    if (panel) Modifier.pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent().changes.forEach { it.consume() }
                            }
                        }
                    } else Modifier
                )
        ) {
            AnimatedContent(
                targetState = looks,
                transitionSpec = {
                    val enter = if (targetState) {
                        scaleIn(
                            spring(dampingRatio = 0.84f, stiffness = 440f),
                            initialScale = 0.78f,
                            transformOrigin = TransformOrigin(0.92f, 0.85f)
                        ) + fadeIn(tween(170, easing = smoothOut))
                    } else {
                        scaleIn(
                            spring(dampingRatio = 0.86f, stiffness = 420f),
                            initialScale = 0.90f,
                            transformOrigin = TransformOrigin(0.5f, 0.85f)
                        ) + fadeIn(tween(170, easing = smoothOut))
                    }
                    val exit = if (initialState) {
                        scaleOut(tween(150, easing = smoothOut), targetScale = 0.82f, transformOrigin = TransformOrigin(0.92f, 0.85f)) +
                            fadeOut(tween(130, easing = smoothOut))
                    } else {
                        scaleOut(tween(150, easing = smoothOut), targetScale = 0.92f) +
                            fadeOut(tween(130, easing = smoothOut))
                    }
                    (enter togetherWith exit).using(
                        SizeTransform(clip = false) { _, _ -> spring(dampingRatio = 0.88f, stiffness = 420f) }
                    )
                },
                label = "looksDeckMorph"
            ) { showLooks ->
                if (showLooks) {
                    ObsidianLooks(profiles, select) { setLooks(false) }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val activeLens = state.capabilities.lenses.firstOrNull { it.id == state.selectedLensId }
                            ?: state.capabilities.lenses.firstOrNull()
                        val ctx = LocalContext.current
                        val optics = remember(activeLens) { activeLens?.let { LensOpticsResolver.resolve(ctx, it) } }
                        if (zoomAnchors.isNotEmpty()) {
                            ObsidianZoomDial(
                                visible = zoomDialVisible,
                                totalZoom = totalZoom,
                                digitalFactor = state.digitalZoomFactor,
                                equivalentMm = optics?.equivalentFocalMm,
                                anchors = zoomAnchors,
                                onSelectZoom = onSelectZoom,
                                onInteract = onZoomInteract,
                                isHardwareIsz = isHardwareIsz,
                                focalLengthLabels = focalLengthLabels
                            )
                            val useNativeZoomPill = groupLenses &&
                                zoomAnchors.size >= 2 &&
                                zoomAnchors.map { it.baseZoom }.distinct().size == zoomAnchors.size
                            if (useNativeZoomPill) {
                                ObsidianZoomPill(
                                    state = state,
                                    dispatch = dispatch,
                                    groups = groups,
                                    preferred = preferred,
                                    picker = picker,
                                    showPicker = showPicker,
                                    pick = pick,
                                    editLens = editLens,
                                    zoomAnchors = zoomAnchors,
                                    totalZoom = totalZoom,
                                    onSelectZoom = onSelectZoom,
                                    onOpenDial = onOpenZoomDial,
                                    onZoomInteract = onZoomInteract,
                                    focalLengthLabels = focalLengthLabels
                                )
                            } else if (groups.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .widthIn(max = 380.dp)
                                        .glass(CircleShape, LocalGlass.current, style = GlassStyle.Clear, dock = true, elevation = 4.dp)
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                ) {
                                    LensRail(
                                        state = state,
                                        groups = groups,
                                        preferredVariants = preferred,
                                        enabled = true,
                                        overPreview = true,
                                        pickerOpen = picker,
                                        onOpenPicker = { showPicker(true) },
                                        onClosePicker = { showPicker(false) },
                                        onPickVariant = pick,
                                        onSelectLens = {
                                            dispatch(com.rawr.camera.architecture.SetDigitalZoom(1f))
                                            dispatch(SelectLens(it))
                                        },
                                        onOpenLensSettings = editLens,
                                        modifier = if (picker) Modifier.widthIn(max = 372.dp).clip(CircleShape)
                                            else Modifier.widthIn(max = 300.dp),
                                        obsidian = true,
                                        focalLengthLabels = focalLengthLabels
                                    )
                                }
                            }
                        }
                        AnimatedContent(
                            targetState = pro,
                            transitionSpec = {
                                (scaleIn(
                                    spring(0.84f, 460f),
                                    initialScale = 0.88f,
                                    transformOrigin = TransformOrigin(0.5f, 1f)
                                ) + fadeIn(tween(160, easing = smoothOut))) togetherWith
                                    (scaleOut(
                                        tween(135, easing = smoothOut),
                                        targetScale = 0.90f,
                                        transformOrigin = TransformOrigin(0.5f, 1f)
                                    ) + fadeOut(tween(120, easing = smoothOut)))
                            },
                            modifier = Modifier.fillMaxWidth().animateContentSize(tween(190), Alignment.BottomCenter),
                            label = "proPanelMorph"
                        ) { isPro ->
                            if (isPro) {
                                PrecisionPanel(state, dispatch)
                            } else if (roomForExposure && ExposureParameter.Ev in state.exposureOwners()) {
                                ExposureScrub(ExposureParameter.Ev, state, dispatch, Modifier.fillMaxWidth().padding(horizontal = 24.dp))
                            }
                        }
                    }
                }
            }
        }

        if (!looks || panel) {
            val modeItems = listOf(
                LiquidSegmentItem(
                    tr("Photo"),
                    CaptureTestTags.captureMode("Photo"),
                    hintTitle = "Photo Mode",
                    hintDetail = "Balanced computational & RAW photo capture with quick EV scrub."
                ) {
                    haptics.selection()
                    setPro(false)
                    showPicker(false)
                },
                LiquidSegmentItem(
                    tr("Pro"),
                    "obsidian_pro",
                    hintTitle = "Pro Mode",
                    hintDetail = "Unlock manual ISO, Shutter Speed, EV compensation, Manual Focus & Kelvin White Balance dials."
                ) {
                    haptics.selection()
                    setPro(true)
                    showPicker(false)
                },
                LiquidSegmentItem(
                    tr("Night"), "obsidian_night",
                    hintTitle = "Night mode",
                    hintDetail = "Merge RAW frames in low light. Brace the phone for a longer exposure and lower ISO."
                ) {
                    haptics.selection()
                    dispatch(com.rawr.camera.architecture.SetNightMode(true))
                    showPicker(false)
                }
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .testTag(CaptureTestTags.MODE_SELECTOR),
                contentAlignment = Alignment.Center
            ) {
                LiquidSegmentedPill(
                    items = modeItems,
                    selectedIndex = if (state.night != null) 2 else if (pro) 1 else 0,
                    modifier = Modifier.widthIn(max = 296.dp).fillMaxWidth(),
                    glassStyle = GlassStyle.Chrome,
                    height = 44.dp,
                    fontSize = 14.sp,
                    activeTextColor = Color.White,
                    inactiveTextColor = Color.White.copy(alpha = 0.74f),
                    role = Role.Tab
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                Modifier
                    .size(50.dp)
                    .onGloballyPositioned { onThumbnailBounds(it.boundsInWindow()) }
                    .holdDetail("Gallery & Look Lab", "Tap to open the latest photo. Long-press briefly to jump to Rextone Look Studio."),
                contentAlignment = Alignment.Center
            ) {
                Thumbnail(state, uri, gallery, Modifier.size(48.dp), onLongClick = renderer)
            }
            Box(contentAlignment = Alignment.Center) {
                Shutter(dispatch, Modifier, state.selfTimerRemainingMs != null, state.longExposure)
                if (state.nightHolding) NightProgressRing(nightMeter)
            }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .liquidPressScale({ toolsPress.value })
                    .glass(CircleShape, style = GlassStyle.Chrome, pressProgress = { toolsPress.value }, dock = true, elevation = 4.dp)
                    .clip(CircleShape)
                    .holdDetail(
                        "All Camera Tools",
                        "Open the Control Center for quick tools, exposure, image, memory and appearance."
                    )
                    .testTag("obsidian_tools")
                    .clickable(
                        interactionSource = toolsInteraction,
                        indication = null,
                        role = Role.Button,
                        onClickLabel = "All camera controls",
                        onClick = { haptics.selection(); more() }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.size(22.dp)) {
                    val r = 2.dp.toPx()
                    val cy = size.height * 0.5f
                    val cx = size.width * 0.5f
                    val step = 6.5.dp.toPx()
                    drawCircle(Color.White, r, Offset(cx - step, cy))
                    drawCircle(Color.White, r, Offset(cx, cy))
                    drawCircle(Color.White, r, Offset(cx + step, cy))
                }
            }
        }
    }
}
