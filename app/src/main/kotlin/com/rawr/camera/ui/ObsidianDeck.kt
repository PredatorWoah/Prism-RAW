package com.rawr.camera.ui

import com.rawr.camera.model.evReadout
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.architecture.SelectLens
import com.rawr.camera.architecture.SetExposureCandidate
import com.rawr.camera.architecture.SetExposureMode
import com.rawr.camera.i18n.tr
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.ExposureMode
import com.rawr.camera.model.ExposureParameter
import com.rawr.camera.model.PhotoDialMode
import com.rawr.camera.model.PhysicalLensGroup
import com.rawr.camera.model.RenderProfileQuickState
import com.rawr.camera.model.ZoomAnchor
import com.rawr.camera.model.ZoomTopology
import com.rawr.camera.model.capabilityFor
import com.rawr.camera.model.exposureOwners
import com.rawr.camera.model.requestedCandidateIdFor
import com.rawr.camera.model.zeroEvCandidateId
import com.rawr.camera.ui.controls.ExposureScrub
import com.rawr.camera.ui.controls.LensRail
import com.rawr.camera.ui.controls.ReferenceExposureRail
import com.rawr.camera.ui.controls.Shutter
import com.rawr.camera.ui.controls.Thumbnail
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

private enum class DeckMode { Photo, Pro, Night, Portrait, Stack }

/**
 * Machined Leica multi-stop zoom pill (`0.6 · 1× · 2 · 3.5 · 5 · 10`).
 * Uses [LiquidSegmentedPill] with a subtle velocity-stretched droplet over a
 * chamfered `#0E1015` plate so switching lenses feels physical and effortless.
 */
@Composable
internal fun ObsidianZoomPill(
    zoomAnchors: List<ZoomAnchor>,
    totalZoom: Float,
    onSelectZoom: (Float) -> Unit,
    onOpenDial: () -> Unit,
    onZoomInteract: () -> Unit,
    modifier: Modifier = Modifier,
    focalLengthLabels: Boolean = false,
    onToggleResolution: (() -> Unit)? = null
) {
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
            String.format(Locale.US, "%.1f", stop).replace('.', '_')
        }
        val canToggleRes = isSelected && !isOffStop && opticalAnchor != null &&
            opticalAnchor.group.lenses.size > 1 && onToggleResolution != null
        val hintDesc = when {
            opticalAnchor?.isHardwareIsz == true -> "Hardware in-sensor zoom stop (${ZoomTopology.formatZoom(stop)}). Slide to switch stops, or double-tap for the zoom ruler."
            opticalAnchor != null && opticalAnchor.group.lenses.size > 1 ->
                "Optical ${ZoomTopology.formatZoom(stop)} lens. Tap when active for resolution options, slide to switch stops, or double-tap for the zoom ruler."
            opticalAnchor != null -> "Optical ${ZoomTopology.formatZoom(stop)} lens. Slide across the pill to switch stops, or double-tap for the zoom ruler."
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
        modifier = modifier
            .widthIn(max = 368.dp)
            .fillMaxWidth()
            .background(Color(0xFF0E1015), CircleShape)
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.05f))
                ),
                shape = CircleShape
            )
            .testTag(CaptureTestTags.LENS_RAIL),
        glassStyle = null,
        height = 36.dp,
        fontSize = 11.sp,
        activeTextColor = Color(0xFFF5F5F7),
        inactiveTextColor = Color.White.copy(alpha = 0.72f),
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

/**
 * Unified Machined Leica Lower Rangefinder Bay (Concept 2):
 * Separated from the unobstructed viewfinder by a crisp `1 dp` specular hairline,
 * housing the contextual micrometer dial + inline LUT chip, zoom pill, tracked
 * uppercase mode underline rail, and mechanical Leica shutter row.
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
    setLooks: (Boolean) -> Unit,
    panel: Boolean,
    profiles: RenderProfileQuickState,
    uri: Uri?,
    gallery: () -> Unit,
    renderer: () -> Unit,
    more: () -> Unit,
    roomForExposure: Boolean,
    modifier: Modifier = Modifier,
    wideCrop: Boolean = false,
    focalLengthLabels: Boolean = false,
    groupLenses: Boolean = true,
    onThumbnailBounds: (Rect) -> Unit = {},
    zoomDialVisible: Boolean = false,
    totalZoom: Float = 1f,
    isHardwareIsz: Boolean = false,
    zoomAnchors: List<ZoomAnchor> = emptyList(),
    onSelectZoom: (Float) -> Unit = {},
    onOpenZoomDial: () -> Unit = {},
    onZoomInteract: () -> Unit = {},
    onMfScrubbingChanged: (Boolean) -> Unit = {},
    photoDialMode: PhotoDialMode = PhotoDialMode.Ev,
    onCyclePhotoDialMode: () -> Unit = {},
    stackMode: Boolean = false,
    onSetStackMode: (Boolean) -> Unit = {},
    stackPlan: com.rawr.camera.macrostack.FocusStackPlan = com.rawr.camera.macrostack.FocusStackPlan(),
    onStackPlanChange: (com.rawr.camera.macrostack.FocusStackPlan) -> Unit = {},
    onTriggerStack: (() -> Unit)? = null,
    onToggleResolution: (() -> Unit)? = null
) {
    val haptics = LocalCaptureHaptics.current
    val density = LocalDensity.current.density
    val smoothOut = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
    val deckVisibility by animateFloatAsState(
        targetValue = if (panel) 0f else 1f,
        animationSpec = if (panel) tween(140, easing = smoothOut) else tween(200, delayMillis = 100, easing = smoothOut),
        label = "deckVisibility"
    )
    val deckScale by animateFloatAsState(
        targetValue = if (panel) 0.96f else 1f,
        animationSpec = if (panel) tween(150, easing = smoothOut) else tween(210, delayMillis = 100, easing = smoothOut),
        label = "deckScale"
    )
    val deckOffsetY by animateFloatAsState(
        targetValue = if (panel) 8f else 0f,
        animationSpec = if (panel) tween(150, easing = smoothOut) else tween(210, delayMillis = 100, easing = smoothOut),
        label = "deckOffsetY"
    )
    val toolsInteraction = remember { MutableInteractionSource() }
    val toolsPress = rememberLiquidPress(toolsInteraction)
    val accent = CaptureColors.Accent

    val bayModifier = modifier
        .fillMaxWidth()
        .cameraBodySurface(alpha = if (wideCrop) 0.86f else 1f, darkTint = if (wideCrop) Color(0x88080A0F) else Color.Transparent)

    Column(
        modifier = bayModifier.graphicsLayer {
            alpha = deckVisibility
            scaleX = deckScale
            scaleY = deckScale
            translationY = deckOffsetY * density
        }
    ) {
        // Crisp 1 dp Leica chassis top hairline separator.
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color.White.copy(alpha = 0.10f))
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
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

            val activeLookName = remember(profiles) {
                val activeLutId = profiles.look?.lookLutId
                    ?: profiles.look?.technicalLutId?.takeIf {
                        profiles.look.tonemap == com.rawr.camera.settings.model.LookTonemap.TechnicalLut
                    }
                val activeLutOption = activeLutId?.let { id ->
                    profiles.options.firstOrNull {
                        it.id is com.rawr.camera.model.RenderProfileSelection.Imported && it.id.profileId == id
                    }
                }
                activeLutOption?.label
                    ?: profiles.looks.firstOrNull { it.id == profiles.activeLookId }?.name
                    ?: profiles.options.firstOrNull { it.id == profiles.selectedId }?.label
                    ?: "PRISM NTRL"
            }

            val inlineLookChip: @Composable () -> Unit = {
                InlineLutChip(
                    label = activeLookName,
                    active = looks,
                    onClick = { setLooks(!looks) }
                )
            }

            // Bay Rows 1 + 2: Animated contextual control area for Photo / Pro / Night / Portrait.
            val deckMode = when {
                stackMode -> DeckMode.Stack
                state.portraitAperture != null -> DeckMode.Portrait
                state.night != null -> DeckMode.Night
                pro -> DeckMode.Pro
                else -> DeckMode.Photo
            }
            AnimatedContent(
                targetState = deckMode,
                transitionSpec = {
                    (scaleIn(
                        spring(0.86f, 440f),
                        initialScale = 0.95f,
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    ) + fadeIn(tween(170, easing = smoothOut))) togetherWith
                        (scaleOut(
                            tween(130, easing = smoothOut),
                            targetScale = 0.96f,
                            transformOrigin = TransformOrigin(0.5f, 1f)
                        ) + fadeOut(tween(110, easing = smoothOut))) using
                        SizeTransform(clip = false) { _, _ -> spring(dampingRatio = 0.86f, stiffness = 440f) }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(spring(0.86f, 440f), Alignment.BottomCenter),
                label = "leicaDeckMode"
            ) { mode ->
                when (mode) {
                    DeckMode.Pro -> {
                        PrecisionPanel(
                            state,
                            dispatch,
                            onMfScrubbingChanged = onMfScrubbingChanged,
                            proLookButton = {
                                val dotColor = remember(activeLookName) { lookAccentColor(activeLookName) }
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(if (looks) accent.copy(alpha = 0.18f) else Color.Transparent, CircleShape)
                                        .holdDetail("3D Film Stock", "Open the pop-up 3D LUT drum to preview and apply film stocks or custom LUTs.")
                                        .testTag("obsidian_looks")
                                        .semantics { contentDescription = "Looks and LUTs" }
                                        .clickable(role = Role.Button) {
                                            haptics.selection()
                                            setLooks(!looks)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        Modifier
                                            .size(11.dp)
                                            .background(dotColor, CircleShape)
                                            .border(1.dp, if (looks) accent else Color.White.copy(alpha = 0.45f), CircleShape)
                                    )
                                }
                            }
                        )
                    }
                    DeckMode.Stack -> {
                        MacroStackControls(
                            state = state,
                            dispatch = dispatch,
                            plan = stackPlan,
                            onPlanChange = onStackPlanChange,
                            onMfScrubbingChanged = onMfScrubbingChanged
                        )
                    }
                    DeckMode.Portrait -> {
                        state.portraitAperture?.let { aperture ->
                            PortraitControls(
                                anchors = zoomAnchors,
                                zoom = totalZoom,
                                select = onSelectZoom,
                                aperture = aperture,
                                change = { dispatch(com.rawr.camera.architecture.SetPortrait(it)) },
                                inlineLookChip = inlineLookChip
                            )
                        }
                    }
                    DeckMode.Night -> {
                        val braced = state.night?.braced == true
                        val canEv = roomForExposure && ExposureParameter.Ev in state.exposureOwners()
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                Modifier.fillMaxWidth().height(28.dp).padding(horizontal = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        Modifier
                                            .size(6.dp)
                                            .background(if (braced) accent else Color.White.copy(alpha = 0.72f), CircleShape)
                                    )
                                    Text(
                                        text = if (braced) "BRACED" else "HANDHELD",
                                        color = if (braced) accent else Color(0xFFF5F5F7),
                                        fontFamily = CaptureMono,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.2.sp
                                    )
                                }
                                inlineLookChip()
                            }
                            if (canEv) {
                                ExposureScrub(ExposureParameter.Ev, state, dispatch, Modifier.fillMaxWidth())
                            }
                        }
                    }
                    DeckMode.Photo -> {
                        val canEv = roomForExposure && ExposureParameter.Ev in state.exposureOwners()
                        val effectiveDial = if (photoDialMode == PhotoDialMode.Ev && !canEv) {
                            if (zoomAnchors.size >= 2) PhotoDialMode.Zoom else PhotoDialMode.Off
                        } else photoDialMode
                        val zoomReadout = if (focalLengthLabels && optics?.equivalentFocalMm != null) {
                            "${(optics.equivalentFocalMm * state.digitalZoomFactor).roundToInt()}mm"
                        } else {
                            "${String.format(Locale.US, "%.1f", totalZoom)}×"
                        }
                        val evCap = state.capabilities.capabilityFor(ExposureParameter.Ev)
                        val evLive = state.evReadout() ?: "+0.0"
                        val zeroEvId = if (canEv) evCap.zeroEvCandidateId() else ""
                        val evNonZero = canEv && evCap.candidates.isNotEmpty() &&
                            state.requestedCandidateIdFor(ExposureParameter.Ev) != zeroEvId
                        val zoomNonUnit = abs(totalZoom - 1.0f) > 0.04f

                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            // Row 1: Parameter selector chip + live mono readout + AUTO/1× reset + Inline LUT chip.
                            Row(
                                Modifier.fillMaxWidth().height(28.dp).padding(horizontal = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    PhotoDialChip(effectiveDial, onCyclePhotoDialMode)
                                    if (effectiveDial == PhotoDialMode.Ev) {
                                        Text(
                                            text = evLive,
                                            modifier = Modifier.testTag("photo_ev_value"),
                                            color = Color(0xFFF5F5F7),
                                            fontFamily = CaptureMono,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                        if (evNonZero) {
                                            ResetChip("AUTO") {
                                                dispatch(SetExposureMode(ExposureMode.Auto))
                                                dispatch(SetExposureCandidate(ExposureParameter.Ev, zeroEvId))
                                            }
                                        }
                                    } else if (effectiveDial == PhotoDialMode.Zoom) {
                                        Text(
                                            text = zoomReadout,
                                            color = Color(0xFFF5F5F7),
                                            fontFamily = CaptureMono,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                        if (zoomNonUnit) {
                                            ResetChip("1×") { onSelectZoom(1.0f) }
                                        }
                                    }
                                }
                                inlineLookChip()
                            }
                            // Row 2: Full-width Leica Micrometer Well (smoothly collapses in Off mode).
                            AnimatedVisibility(
                                visible = effectiveDial != PhotoDialMode.Off,
                                enter = expandVertically(spring(0.84f, 460f)) + fadeIn(tween(150)),
                                exit = shrinkVertically(spring(0.90f, 520f)) + fadeOut(tween(120))
                            ) {
                                if (effectiveDial == PhotoDialMode.Zoom && zoomAnchors.size >= 2) {
                                    PhotoZoomScrub(
                                        totalZoom = totalZoom,
                                        anchors = zoomAnchors,
                                        equivalentMm = optics?.equivalentFocalMm,
                                        focalLengthLabels = focalLengthLabels,
                                        onSelectZoom = onSelectZoom,
                                        onInteract = onZoomInteract
                                    )
                                } else if (canEv) {
                                    ExposureScrub(ExposureParameter.Ev, state, dispatch, Modifier.fillMaxWidth())
                                }
                            }
                        }
                    }
                }
            }

            // Bay Row 3: Machined Leica Zoom Capsule (or precision zoom ruler when pinch/double-tap active).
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
                        zoomAnchors = zoomAnchors,
                        totalZoom = totalZoom,
                        onSelectZoom = onSelectZoom,
                        onOpenDial = onOpenZoomDial,
                        onZoomInteract = onZoomInteract,
                        focalLengthLabels = focalLengthLabels,
                        onToggleResolution = onToggleResolution
                    )
                } else if (groups.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 380.dp)
                            .background(Color(0xFF0E1015), CircleShape)
                            .border(
                                1.dp,
                                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.05f))),
                                CircleShape
                            )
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

            // Bay Row 4: Signature Leica Uppercase Tracked Mode Underline Rail.
            LeicaModeRail(
                selectedIndex = when {
                    stackMode -> 4
                    state.portraitAperture != null -> 3
                    state.night != null -> 2
                    pro -> 1
                    else -> 0
                },
                onSelect = { idx ->
                    haptics.selection()
                    when (idx) {
                        0 -> {
                            val leavingStack = stackMode
                            onSetStackMode(false)
                            setPro(false)
                            if (leavingStack) dispatch(com.rawr.camera.architecture.SetFocusMode(com.rawr.camera.model.FocusMode.Af))
                            showPicker(false)
                        }
                        1 -> {
                            val leavingStack = stackMode
                            onSetStackMode(false)
                            setPro(true)
                            if (leavingStack) dispatch(com.rawr.camera.architecture.SetFocusMode(com.rawr.camera.model.FocusMode.Af))
                            showPicker(false)
                        }
                        2 -> {
                            val leavingStack = stackMode
                            onSetStackMode(false)
                            dispatch(com.rawr.camera.architecture.SetNightMode(true))
                            if (leavingStack) dispatch(com.rawr.camera.architecture.SetFocusMode(com.rawr.camera.model.FocusMode.Af))
                            showPicker(false)
                        }
                        3 -> {
                            onSetStackMode(false)
                            if (state.portraitAperture == null) {
                                setPro(false)
                                dispatch(com.rawr.camera.architecture.SetPortrait(2f))
                                dispatch(com.rawr.camera.architecture.SetFocusMode(com.rawr.camera.model.FocusMode.Af))
                                showPicker(false)
                            }
                        }
                        4 -> {
                            setPro(false)
                            onSetStackMode(true)
                            dispatch(com.rawr.camera.architecture.SetFocusMode(com.rawr.camera.model.FocusMode.Mf))
                            showPicker(false)
                        }
                    }
                }
            )

            // Bay Row 5: Mechanical Leica Shutter Row.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    Modifier
                        .size(48.dp)
                        .onGloballyPositioned { onThumbnailBounds(it.boundsInWindow()) }
                        .holdDetail("Gallery & Look Lab", "Tap to open the latest photo. Long-press briefly to jump to Rextone Look Studio."),
                    contentAlignment = Alignment.Center
                ) {
                    Thumbnail(state, uri, gallery, Modifier.size(44.dp), onLongClick = renderer)
                }
                val shutterDispatch: CaptureDispatch = if (stackMode && onTriggerStack != null) {
                    { action ->
                        if (action == com.rawr.camera.architecture.TriggerCapture) onTriggerStack()
                        else dispatch(action)
                    }
                } else dispatch
                Box(contentAlignment = Alignment.Center) {
                    Shutter(shutterDispatch, Modifier, state.selfTimerRemainingMs != null, state.longExposure)
                    if (state.nightHolding) NightProgressRing(nightMeter)
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .liquidPressScale({ toolsPress.value })
                        .background(Color(0xFF0E1015), CircleShape)
                        .border(
                            width = 1.dp,
                            brush = Brush.verticalGradient(
                                listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.08f))
                            ),
                            shape = CircleShape
                        )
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
                    Canvas(Modifier.size(20.dp)) {
                        val r = 1.8.dp.toPx()
                        val cy = size.height * 0.5f
                        val cx = size.width * 0.5f
                        val step = 6.dp.toPx()
                        drawCircle(Color(0xFFF5F5F7), r, Offset(cx - step, cy))
                        drawCircle(Color(0xFFF5F5F7), r, Offset(cx, cy))
                        drawCircle(Color(0xFFF5F5F7), r, Offset(cx + step, cy))
                    }
                }
            }
        }
    }
}

@Composable
private fun LeicaModeRail(
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    val accent = CaptureColors.Accent
    val haptics = LocalCaptureHaptics.current
    val tabs = listOf(
        Triple(tr("Photo").uppercase(), CaptureTestTags.captureMode("Photo"), "Balanced computational & RAW capture."),
        Triple(tr("Pro").uppercase(), "obsidian_pro", "Manual ISO, Shutter, EV, WB & MF dials."),
        Triple(tr("Night").uppercase(), "obsidian_night", "Merge RAW frames in low light."),
        Triple(tr("Portrait").uppercase(), "obsidian_portrait", "Virtual aperture bokeh with RAW refocus."),
        Triple(tr("Stack").uppercase(), "obsidian_stack", "MacroStack focus bracketing & on-device stacking.")
    )
    val latestOnSelect by rememberUpdatedState(onSelect)
    val count = tabs.size
    var finger by remember { mutableStateOf<Float?>(null) }
    var moving by remember { mutableStateOf(false) }
    val tracking = finger != null && moving
    val target = if (tracking) finger ?: selectedIndex.toFloat() else selectedIndex.toFloat()
    val highlighted = target.roundToInt().coerceIn(0, count - 1)
    val indicatorPos by animateFloatAsState(
        targetValue = target,
        animationSpec = spring(
            dampingRatio = if (tracking) 1f else 0.78f,
            stiffness = if (tracking) 1800f else 560f
        ),
        label = "leicaModeUnderline"
    )
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .testTag(CaptureTestTags.MODE_SELECTOR)
            .pointerInput(count) {
                awaitEachGesture {
                    val down = awaitFirstDown(pass = PointerEventPass.Initial)
                    down.consume()
                    val step = size.width.toFloat() / count
                    fun slot(x: Float) = (x / step - 0.5f).coerceIn(-0.14f, count - 0.86f)
                    var active = slot(down.position.x).roundToInt().coerceIn(0, count - 1)
                    finger = active.toFloat()
                    moving = false
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            val point = change.position
                            if (change.isConsumed || event.changes.size > 1) break
                            change.consume()
                            val dx = abs(point.x - down.position.x)
                            if (dx > viewConfiguration.touchSlop) moving = true
                            if (moving) {
                                val next = slot(point.x)
                                finger = next
                                if (abs(next - active) > 0.56f) {
                                    val nearest = next.roundToInt().coerceIn(0, count - 1)
                                    if (nearest != active) haptics.detent()
                                    active = nearest
                                }
                            }
                            if (!change.pressed) {
                                val locked = moving || change.uptimeMillis - down.uptimeMillis >= 125L
                                val margin = if (locked) maxOf(size.height * 2.5f, 112.dp.toPx()) else size.height * 0.85f
                                if (point.y in -margin..size.height + margin) {
                                    latestOnSelect(active)
                                }
                                break
                            }
                        }
                    } finally {
                        moving = false
                        finger = null
                    }
                }
            }
            .selectableGroup()
    ) {
        val cellW = maxWidth / tabs.size
        val barW = 28.dp
        val density = LocalDensity.current.density
        val startOffsetPx = ((cellW - barW).value * 0.5f + cellW.value * indicatorPos) * density

        Row(Modifier.fillMaxWidth().fillMaxHeight()) {
            tabs.forEachIndexed { i, (label, tag, detail) ->
                val isSelected = i == selectedIndex
                val isLit = i == highlighted
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag(tag)
                        .selectable(
                            selected = isSelected,
                            role = Role.Tab,
                            onClick = { latestOnSelect(i) }
                        )
                        .holdDetail(label, detail),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (isLit) Color(0xFFF5F5F7) else Color.White.copy(alpha = 0.44f),
                        fontFamily = CaptureMono,
                        fontSize = 9.sp,
                        fontWeight = if (isLit) FontWeight.Bold else FontWeight.Medium,
                        letterSpacing = 1.0.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
        // Spring-sliding Leica underline bar.
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .graphicsLayer { translationX = startOffsetPx }
                .size(width = barW, height = 2.dp)
                .background(accent, CircleShape)
        )
    }
}

@Composable
private fun InlineLutChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val haptics = LocalCaptureHaptics.current
    val accent = CaptureColors.Accent
    val dotColor = remember(label) { lookAccentColor(label) }
    val shortLabel = remember(label) {
        label.removePrefix("AgX ").removePrefix("PRISM ").uppercase().take(12)
    }
    Row(
        modifier = Modifier
            .height(26.dp)
            .background(Color(0xFF0E1015), CircleShape)
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    if (active) listOf(accent.copy(alpha = 0.85f), accent.copy(alpha = 0.36f))
                    else listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.06f))
                ),
                shape = CircleShape
            )
            .clip(CircleShape)
            .holdDetail("3D Film Stock", "Open the pop-up 3D LUT drum to preview and apply film stocks or custom LUTs.")
            .testTag("obsidian_looks")
            .semantics { contentDescription = "Looks and LUTs" }
            .clickable(role = Role.Button) {
                haptics.selection()
                onClick()
            }
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            Modifier
                .size(7.dp)
                .background(dotColor, CircleShape)
        )
        Text(
            text = shortLabel,
            color = Color(0xFFF5F5F7),
            fontFamily = CaptureMono,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.6.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = if (active) "▴" else "▾",
            color = if (active) accent else Color.White.copy(alpha = 0.60f),
            fontSize = 9.sp
        )
    }
}

@Composable
private fun ResetChip(label: String, onClick: () -> Unit) {
    val haptics = LocalCaptureHaptics.current
    Box(
        modifier = Modifier
            .testTag("photo_dial_reset")
            .height(20.dp)
            .background(Color(0xFF0E1015), CircleShape)
            .border(0.85.dp, Color.White.copy(alpha = 0.16f), CircleShape)
            .clip(CircleShape)
            .clickable(role = Role.Button) {
                haptics.selection()
                onClick()
            }
            .padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.72f),
            fontFamily = CaptureMono,
            fontSize = 8.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.6.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun PhotoDialChip(mode: PhotoDialMode, onClick: () -> Unit) {
    val haptics = LocalCaptureHaptics.current
    val label = when (mode) {
        PhotoDialMode.Ev -> "EV ▾"
        PhotoDialMode.Zoom -> "ZOOM ▾"
        PhotoDialMode.Off -> "DIAL ▸"
    }
    Box(
        modifier = Modifier
            .height(24.dp)
            .background(Color(0xFF0E1015), CircleShape)
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    if (mode == PhotoDialMode.Off) listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.06f))
                    else listOf(LocalPalette.current.accent.copy(alpha = 0.65f), LocalPalette.current.accent.copy(alpha = 0.25f))
                ),
                shape = CircleShape
            )
            .clip(CircleShape)
            .holdDetail("Photo Dial", "Tap to switch the micrometer dial between EV Bias, Precision Zoom, or Hidden.")
            .testTag("photo_dial_mode")
            .clickable(role = Role.Button) {
                haptics.selection()
                onClick()
            }
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (mode == PhotoDialMode.Off) Color.White.copy(alpha = 0.72f) else LocalPalette.current.accent,
            fontSize = 9.sp,
            fontFamily = CaptureMono,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun PhotoZoomScrub(
    totalZoom: Float,
    anchors: List<ZoomAnchor>,
    equivalentMm: Int?,
    focalLengthLabels: Boolean,
    onSelectZoom: (Float) -> Unit,
    onInteract: () -> Unit
) {
    val haptics = LocalCaptureHaptics.current
    val minZoom = remember(anchors) { ZoomTopology.minZoom(anchors).coerceAtLeast(0.4f) }
    val maxZoom = remember(anchors) { ZoomTopology.maxZoom(anchors).coerceAtLeast(minZoom + 0.1f) }
    val latestZoom by rememberUpdatedState(totalZoom.coerceIn(minZoom, maxZoom))
    val latestOnSelect by rememberUpdatedState(onSelectZoom)
    val latestOnInteract by rememberUpdatedState(onInteract)

    var widthPx by remember { mutableIntStateOf(1) }
    var rawOffsetPx by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val animatedOffsetPx by animateFloatAsState(
        targetValue = if (dragging) rawOffsetPx else 0f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 680f),
        label = "photoZoomTrack"
    )
    val readout = if (focalLengthLabels && equivalentMm != null) {
        "${equivalentMm}mm"
    } else {
        "${String.format(Locale.US, "%.1f", totalZoom.coerceIn(minZoom, maxZoom))}×"
    }

    Box(
        Modifier
            .fillMaxWidth()
            .height(CaptureDimens.ExposureControlHeight)
            .testTag("photo_zoom_scrub")
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = {
                    haptics.selection()
                    latestOnSelect(1.0f)
                    latestOnInteract()
                })
            }
            .pointerInput(minZoom, maxZoom, widthPx) {
                val spanLn = ln(maxZoom / minZoom).coerceAtLeast(0.1f)
                val linePx = CaptureDimens.ExposureDetentSpacing.toPx() / 3f
                var startZoom = latestZoom
                var accumulated = 0f
                var ticks = RulerTicks(linePx)
                detectDragGestures(
                    onDragStart = {
                        dragging = true
                        startZoom = latestZoom
                        accumulated = 0f
                        rawOffsetPx = 0f
                        ticks = RulerTicks(linePx)
                        latestOnInteract()
                    },
                    onDrag = { change, drag ->
                        change.consume()
                        accumulated += drag.x
                        val fraction = accumulated / widthPx.coerceAtLeast(1).toFloat()
                        val target = (startZoom * exp(fraction * spanLn * 0.85f)).coerceIn(minZoom, maxZoom)
                        rawOffsetPx = accumulated
                        if (ticks.crossed(accumulated)) haptics.sliderTick()
                        latestOnSelect(target)
                        latestOnInteract()
                    },
                    onDragEnd = {
                        dragging = false
                        rawOffsetPx = 0f
                    },
                    onDragCancel = {
                        dragging = false
                        rawOffsetPx = 0f
                    }
                )
            }
    ) {
        ReferenceExposureRail(
            title = "ZOOM",
            current = readout,
            previous = "${String.format(Locale.US, "%.1f", minZoom)}×",
            next = "${maxZoom.roundToInt()}×",
            atMinimum = totalZoom <= minZoom + 0.02f,
            atMaximum = totalZoom >= maxZoom - 0.02f,
            trackOffsetPx = -(if (dragging) rawOffsetPx else animatedOffsetPx),
            active = dragging,
            modifier = Modifier.matchParentSize()
        )
    }
}
