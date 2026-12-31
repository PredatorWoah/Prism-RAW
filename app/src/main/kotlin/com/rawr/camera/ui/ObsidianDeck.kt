package com.rawr.camera.ui

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.architecture.SelectLens
import com.rawr.camera.architecture.SetDigitalZoom
import com.rawr.camera.architecture.SetFocusMode
import com.rawr.camera.architecture.SetNightMode
import com.rawr.camera.architecture.SetPortrait
import com.rawr.camera.architecture.TriggerCapture
import com.rawr.camera.i18n.tr
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.ExposureParameter
import com.rawr.camera.model.FocusMode
import com.rawr.camera.model.PhysicalLensGroup
import com.rawr.camera.model.RenderProfileQuickState
import com.rawr.camera.model.ZoomAnchor
import com.rawr.camera.model.ZoomTopology
import com.rawr.camera.model.capabilityFor
import com.rawr.camera.model.evReadout
import com.rawr.camera.model.exposureOwners
import com.rawr.camera.model.requestedCandidateIdFor
import com.rawr.camera.model.zeroEvCandidateId
import com.rawr.camera.ui.controls.LensRail
import com.rawr.camera.ui.controls.Shutter
import com.rawr.camera.ui.controls.Thumbnail
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.outlined.AspectRatio
import com.rawr.camera.ui.icons.rounded.Tune
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Right-edge floating Titanium Liquid Glass quick stack (`EV`, `Monitor`, `Looks`, `Aspect`).
 * Placed directly ABOVE the floating viewfinder island slot in [PhysicalCaptureLayout] so it
 * glides smoothly upward whenever any island opens and can never overlap a button or dial.
 */
@Composable
internal fun ObsidianQuickStack(
    state: CaptureUiState,
    profiles: RenderProfileQuickState,
    showEvButton: Boolean,
    evIslandOpen: Boolean,
    onToggleEv: () -> Unit,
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
    val evInteraction = remember { MutableInteractionSource() }
    val evPress = rememberLiquidPress(evInteraction)

    val activeLook = profiles.looks.firstOrNull { it.id == profiles.activeLookId }?.name
        ?: profiles.options.firstOrNull { it.id == profiles.selectedId }?.label
    val lookActive = !activeLook.isNullOrBlank() && activeLook != "PRISM NTRL"

    val evCap = state.capabilities.capabilityFor(ExposureParameter.Ev)
    val zeroEv = evCap.zeroEvCandidateId()
    val evModified = state.requestedCandidateIdFor(ExposureParameter.Ev) != zeroEv
    val evShort = if (evModified) state.evReadout() ?: "EV" else "EV"

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (showEvButton && ExposureParameter.Ev in state.exposureOwners()) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .liquidPressScale({ evPress.value })
                    .glass(
                        CircleShape,
                        style = GlassStyle.Chrome,
                        selected = evIslandOpen || evModified,
                        pressProgress = { evPress.value },
                        dock = true,
                        elevation = 4.dp
                    )
                    .clip(CircleShape)
                    .holdDetail("Exposure (EV)", "Pop up the floating Liquid Glass exposure dial.")
                    .testTag("obsidian_ev_toggle")
                    .semantics { contentDescription = "Exposure compensation $evShort" }
                    .clickable(interactionSource = evInteraction, indication = null, role = Role.Button) {
                        haptics.selection(); onToggleEv()
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = evShort,
                    color = if (evIslandOpen || evModified) Color.White else Color.White.copy(alpha = 0.90f),
                    style = PrismType.Micro.copy(fontSize = if (evModified) 9.5.sp else 10.5.sp, letterSpacing = 0.2.sp),
                    maxLines = 1
                )
            }
        }

        Box(
            modifier = Modifier
                .size(42.dp)
                .liquidPressScale({ monitorPress.value })
                .glass(
                    CircleShape,
                    style = GlassStyle.Chrome,
                    selected = state.monitorPanelOpen || state.activeScopes.isNotEmpty() || state.armedOverlays.isNotEmpty(),
                    pressProgress = { monitorPress.value },
                    dock = true,
                    elevation = 4.dp
                )
                .clip(CircleShape)
                .holdDetail("Monitoring Tools", "Toggle Waveform, Vectorscope, Focus Peaking, False Color & Zebra clipping aids.")
                .testTag("obsidian_monitor")
                .semantics { contentDescription = "Monitoring and overlays" }
                .clickable(interactionSource = monitorInteraction, indication = null, role = Role.Button) {
                    haptics.selection(); onMonitor()
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Tune, contentDescription = null, tint = Color.White.copy(alpha = 0.92f), modifier = Modifier.size(18.dp))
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
                    elevation = 4.dp
                )
                .clip(CircleShape)
                .holdDetail("Looks & LUTs", "Browse built-in profiles, 3D film stocks, and imported .cube LUTs.")
                .testTag("obsidian_looks")
                .semantics { contentDescription = "Looks and LUTs" }
                .clickable(interactionSource = looksInteraction, indication = null, role = Role.Button) {
                    haptics.selection(); onLooks()
                },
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
                    elevation = 4.dp
                )
                .clip(CircleShape)
                .holdDetail("Aspect Ratio", "Choose framing crop for JPEG exports (4:3, 3:2, 5:4, 1:1, 16:9, Full, Scope, XPan).")
                .testTag("obsidian_aspect")
                .semantics { contentDescription = "Aspect ratio" }
                .clickable(interactionSource = aspectInteraction, indication = null, role = Role.Button) {
                    haptics.selection(); onAspect()
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Outlined.AspectRatio, contentDescription = null, tint = Color.White.copy(alpha = 0.92f), modifier = Modifier.size(18.dp))
        }
    }
}

/**
 * Refractive Liquid Glass multi-stop zoom pill (`0.6 · 1× · 2 · 3.5 · 5 · 10`).
 * Backed by [LiquidSegmentedPill] so horizontal swipes smoothly slide the liquid-glass droplet
 * with haptic detents across optical stops instead of hijacking into the continuous ruler.
 * Double-tap opens [ObsidianZoomDial] for continuous 0.6×–20× precision zoom.
 */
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
    onToggleResolution: (() -> Unit)? = null,
    focalLengthLabels: Boolean = false
) {
    val source = LocalGlass.current
    val haptics = LocalCaptureHaptics.current
    val context = LocalContext.current
    val stops = remember(zoomAnchors) { ZoomTopology.barStops(zoomAnchors) }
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
    val activeIndex = remember(stops, totalZoom) {
        stops.indices.minByOrNull { i ->
            abs(ln(totalZoom.coerceAtLeast(0.4f)) - ln(stops[i].coerceAtLeast(0.4f)))
        } ?: 0
    }
    val activeStop = stops.getOrElse(activeIndex) { 1.0f }
    val latestOnSelect by rememberUpdatedState(onSelectZoom)
    val latestOnOpenDial by rememberUpdatedState(onOpenDial)
    val latestOnInteract by rememberUpdatedState(onZoomInteract)
    val latestOnToggleResolution by rememberUpdatedState(onToggleResolution)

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
                    .glass(CircleShape, source, style = GlassStyle.Clear, dock = true, elevation = 5.dp)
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
                        dispatch(SetDigitalZoom(1f))
                        dispatch(SelectLens(it))
                    },
                    onOpenLensSettings = editLens,
                    modifier = Modifier.widthIn(max = 372.dp).clip(CircleShape),
                    obsidian = true,
                    focalLengthLabels = focalLengthLabels
                )
            }
        } else {
            val items = stops.mapIndexed { idx, stop ->
                val isSelected = idx == activeIndex
                val isOffStop = isSelected && abs(totalZoom - activeStop) / activeStop.coerceAtLeast(0.5f) > 0.04f
                val opticalAnchor = zoomAnchors.firstOrNull { abs(it.baseZoom - stop) < 0.08f }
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
                val canToggleRes = isSelected && !isOffStop && opticalAnchor != null &&
                    opticalAnchor.group.lenses.size > 1 && onToggleResolution != null
                val hintDesc = when {
                    opticalAnchor?.isHardwareIsz == true -> "Hardware in-sensor zoom (${ZoomTopology.formatZoom(stop)}). Slide to switch stops, or double-tap for the zoom ruler."
                    opticalAnchor != null && opticalAnchor.group.lenses.size > 1 ->
                        "Optical ${ZoomTopology.formatZoom(stop)} lens. Tap when active for resolution options, slide across to switch stops, or double-tap for the zoom ruler."
                    opticalAnchor != null -> "Optical ${ZoomTopology.formatZoom(stop)} lens. Slide across to switch stops, or double-tap for the zoom ruler."
                    else -> "Honest ${ZoomTopology.formatZoom(stop)} crop from the nearest optical lens (full-frame RAW kept). Double-tap for the zoom ruler."
                }
                LiquidSegmentItem(
                    label = label,
                    testTag = stopTag,
                    contentDescription = if (opticalAnchor != null) "Zoom $label lens" else "Zoom $label",
                    hintTitle = label,
                    hintDetail = hintDesc,
                    onClick = {
                        haptics.selection()
                        if (canToggleRes) {
                            latestOnToggleResolution?.invoke()
                        } else {
                            latestOnSelect(stop)
                        }
                    }
                )
            }

            LiquidSegmentedPill(
                items = items,
                selectedIndex = activeIndex,
                modifier = Modifier
                    .widthIn(max = 372.dp)
                    .fillMaxWidth()
                    .testTag(CaptureTestTags.LENS_RAIL),
                glassStyle = GlassStyle.Clear,
                height = 38.dp,
                fontSize = 12.sp,
                activeTextColor = Color.White,
                inactiveTextColor = Color.White.copy(alpha = 0.80f),
                role = Role.Button,
                pulseOnTap = true,
                showDotDividers = true,
                onDoubleTap = {
                    haptics.detent()
                    latestOnOpenDial()
                    latestOnInteract()
                }
            )
        }
    }
}

/**
 * Compact Titanium bottom deck: ONLY Zoom Pill + 5-mode pill + Leica metallic shutter row.
 * Pro, Portrait, Stack, and Photo EV controls float smoothly ON the bottom of the viewfinder above.
 */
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
    panel: Boolean,
    uri: Uri?,
    gallery: () -> Unit,
    renderer: () -> Unit,
    more: () -> Unit,
    stackMode: Boolean,
    onSetStackMode: (Boolean) -> Unit,
    onTriggerStack: (() -> Unit)?,
    onToggleResolution: (() -> Unit)?,
    zoomDialVisible: Boolean,
    totalZoom: Float,
    isHardwareIsz: Boolean,
    zoomAnchors: List<ZoomAnchor>,
    onSelectZoom: (Float) -> Unit,
    onOpenZoomDial: () -> Unit,
    onZoomInteract: () -> Unit,
    focalLengthLabels: Boolean,
    groupLenses: Boolean,
    onThumbnailBounds: (Rect) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalCaptureHaptics.current
    val density = LocalDensity.current.density
    val smoothOut = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
    val deckVisibility by animateFloatAsState(
        targetValue = if (panel) 0f else 1f,
        animationSpec = if (panel) tween(140, easing = smoothOut) else tween(200, delayMillis = 80, easing = smoothOut),
        label = "deckVisibility"
    )
    val deckScale by animateFloatAsState(
        targetValue = if (panel) 0.94f else 1f,
        animationSpec = if (panel) tween(150, easing = smoothOut) else tween(210, delayMillis = 80, easing = smoothOut),
        label = "deckScale"
    )
    val deckOffsetY by animateFloatAsState(
        targetValue = if (panel) 10f else 0f,
        animationSpec = if (panel) tween(150, easing = smoothOut) else tween(210, delayMillis = 80, easing = smoothOut),
        label = "deckOffsetY"
    )
    val toolsInteraction = remember { MutableInteractionSource() }
    val toolsPress = rememberLiquidPress(toolsInteraction)

    val modeIndex = when {
        stackMode -> 4
        state.portraitAperture != null -> 3
        state.night != null -> 2
        pro -> 1
        else -> 0
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.45f to Color.Black.copy(alpha = 0.44f),
                    1f to Color.Black.copy(alpha = 0.78f)
                )
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (!looks) {
            Column(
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
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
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
                            onToggleResolution = onToggleResolution,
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
                                    dispatch(SetDigitalZoom(1f))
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
            }
        }

        if (!looks || panel) {
            val modeItems = listOf(
                LiquidSegmentItem(tr("Photo"), CaptureTestTags.captureMode("Photo"), hintTitle = "Photo Mode", hintDetail = "Unobstructed viewfinder with quick EV glass island.") {
                    val leavingStack = stackMode
                    haptics.selection()
                    onSetStackMode(false)
                    if (state.portraitAperture != null) dispatch(SetPortrait(null))
                    if (leavingStack) dispatch(SetFocusMode(FocusMode.Af))
                    setPro(false)
                    showPicker(false)
                },
                LiquidSegmentItem(tr("Pro"), "obsidian_pro", hintTitle = "Pro Mode", hintDetail = "Floating viewfinder glass bar for ISO, Shutter, EV, WB & MF.") {
                    val leavingStack = stackMode
                    haptics.selection()
                    onSetStackMode(false)
                    if (state.portraitAperture != null) dispatch(SetPortrait(null))
                    if (leavingStack) dispatch(SetFocusMode(FocusMode.Af))
                    setPro(true)
                    showPicker(false)
                },
                LiquidSegmentItem(tr("Night"), "obsidian_night", hintTitle = "Night Mode", hintDetail = "Merge RAW frames in low light for cleaner shadows.") {
                    val leavingStack = stackMode
                    haptics.selection()
                    onSetStackMode(false)
                    if (state.portraitAperture != null) dispatch(SetPortrait(null))
                    if (leavingStack) dispatch(SetFocusMode(FocusMode.Af))
                    setPro(false)
                    dispatch(SetNightMode(true))
                    showPicker(false)
                },
                LiquidSegmentItem(tr("Portrait"), "obsidian_portrait", hintTitle = "Portrait Mode", hintDetail = "Virtual aperture bokeh with classic 35/50/85mm framing.") {
                    val leavingStack = stackMode
                    haptics.selection()
                    onSetStackMode(false)
                    if (state.night != null) dispatch(SetNightMode(false))
                    if (leavingStack) dispatch(SetFocusMode(FocusMode.Af))
                    setPro(false)
                    if (state.portraitAperture == null) dispatch(SetPortrait(2f))
                    showPicker(false)
                },
                LiquidSegmentItem(tr("Stack"), "obsidian_stack", hintTitle = "MacroStack", hintDetail = "Focus bracketing & on-device focus stacking.") {
                    haptics.selection()
                    if (state.night != null) dispatch(SetNightMode(false))
                    if (state.portraitAperture != null) dispatch(SetPortrait(null))
                    setPro(false)
                    onSetStackMode(true)
                    showPicker(false)
                }
            )
            Box(
                modifier = Modifier.fillMaxWidth().height(42.dp).testTag(CaptureTestTags.MODE_SELECTOR),
                contentAlignment = Alignment.Center
            ) {
                LiquidSegmentedPill(
                    items = modeItems,
                    selectedIndex = modeIndex,
                    modifier = Modifier.widthIn(max = 376.dp).fillMaxWidth(),
                    glassStyle = GlassStyle.Chrome,
                    height = 40.dp,
                    fontSize = 11.sp,
                    activeTextColor = Color.White,
                    inactiveTextColor = Color.White.copy(alpha = 0.74f),
                    role = Role.Tab
                )
            }
        }

        val shutterDispatch: CaptureDispatch = if (stackMode && onTriggerStack != null) {
            { action ->
                if (action == TriggerCapture) onTriggerStack()
                else dispatch(action)
            }
        } else dispatch

        Row(
            modifier = Modifier.fillMaxWidth().height(76.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                Modifier.size(50.dp)
                    .onGloballyPositioned { onThumbnailBounds(it.boundsInWindow()) }
                    .holdDetail("Gallery & Look Lab", "Tap to open the latest photo. Long-press briefly to jump to Rextone Look Studio."),
                contentAlignment = Alignment.Center
            ) {
                Thumbnail(state, uri, gallery, Modifier.size(48.dp), onLongClick = renderer)
            }
            Box(contentAlignment = Alignment.Center) {
                Shutter(shutterDispatch, Modifier, state.selfTimerRemainingMs != null, state.longExposure)
                if (state.nightHolding) NightProgressRing(nightMeter)
            }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .liquidPressScale({ toolsPress.value })
                    .glass(CircleShape, style = GlassStyle.Chrome, pressProgress = { toolsPress.value }, dock = true, elevation = 5.dp)
                    .clip(CircleShape)
                    .holdDetail("All Camera Tools", "Open the Control Center for quick tools, exposure, image, memory and appearance.")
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
