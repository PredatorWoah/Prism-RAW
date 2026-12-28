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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.rawr.camera.ui.controls.LensRail
import com.rawr.camera.ui.controls.Shutter
import com.rawr.camera.ui.controls.Thumbnail
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.outlined.AspectRatio
import com.rawr.camera.ui.icons.rounded.Tune

@Composable
internal fun ObsidianViewfinderRow(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    groups: List<PhysicalLensGroup>,
    preferred: Map<String, String>,
    picker: Boolean,
    showPicker: (Boolean) -> Unit,
    pick: (String) -> Unit,
    editLens: (String) -> Unit,
    profiles: RenderProfileQuickState,
    onOpenLooks: () -> Unit,
    modifier: Modifier = Modifier,
    focalLengthLabels: Boolean = false
) {
    val source = LocalGlass.current
    val haptics = LocalCaptureHaptics.current
    val looksInteraction = remember { MutableInteractionSource() }
    val looksPress = rememberLiquidPress(looksInteraction)

    Row(
        modifier = modifier.widthIn(max = 380.dp)
            .glass(CircleShape, source, style = GlassStyle.Clear, dock = true, elevation = 4.dp)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (!picker) {
            val active = profiles.looks.firstOrNull { it.id == profiles.activeLookId }?.name
                ?: profiles.options.firstOrNull { it.id == profiles.selectedId }?.label
            Box(
                modifier = Modifier
                    .height(44.dp)
                    .holdDetail(
                        "Looks & LUTs",
                        "Browse built-in profiles, custom looks, and imported .cube LUTs."
                    )
                    .testTag("obsidian_looks")
                    .clickable(
                        interactionSource = looksInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = {
                            haptics.selection()
                            onOpenLooks()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier
                        .widthIn(max = if (groups.size <= 3) 148.dp else 124.dp)
                        .height(36.dp)
                        .liquidPressScale({ looksPress.value })
                        .background(Color.White.copy(alpha = 0.10f), CircleShape)
                        .border(
                            0.6.dp,
                            Brush.verticalGradient(
                                listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0.06f))
                            ),
                            CircleShape
                        )
                        .clip(CircleShape)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Canvas(Modifier.size(18.dp)) {
                        val r = size.width * .30f
                        drawCircle(Color(0xFFEF8199), r, Offset(size.width * .50f, size.height * .32f))
                        drawCircle(Color(0xCC71DAF6), r, Offset(size.width * .31f, size.height * .66f))
                        drawCircle(Color(0xCCFFCD68), r, Offset(size.width * .69f, size.height * .66f))
                    }
                    Text(
                        text = tr("Looks"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1
                    )
                    if (!active.isNullOrBlank() && active != "PRISM NTRL") {
                        val compactName = remember(active) {
                            active.removePrefix("PRISM ")
                                .removePrefix("AgX ")
                                .replace(Regex("""\s+v\d+(?:\.\d+)*$""", RegexOption.IGNORE_CASE), "")
                                .replace(Regex("""\s+Refined$""", RegexOption.IGNORE_CASE), "")
                                .trim()
                        }
                        Text(
                            text = compactName,
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Box(Modifier.width(1.dp).height(18.dp).background(Color.White.copy(.23f)))
        }
        if (groups.isNotEmpty()) {
            AnimatedContent(
                targetState = picker,
                transitionSpec = {
                    ((scaleIn(spring(0.82f, 560f), initialScale = 0.88f, transformOrigin = TransformOrigin(0.55f, 0.5f)) +
                        fadeIn(tween(140))) togetherWith
                        (scaleOut(tween(110), targetScale = 0.90f, transformOrigin = TransformOrigin(0.55f, 0.5f)) +
                            fadeOut(tween(110)))).using(SizeTransform(clip = false))
                },
                label = "lensVariantMorph"
            ) { variantOpen ->
                LensRail(
                    state = state,
                    groups = groups,
                    preferredVariants = preferred,
                    enabled = true,
                    overPreview = true,
                    pickerOpen = variantOpen,
                    onOpenPicker = { showPicker(true) },
                    onClosePicker = { showPicker(false) },
                    onPickVariant = pick,
                    onSelectLens = {
                        dispatch(com.rawr.camera.architecture.SetDigitalZoom(1f))
                        dispatch(SelectLens(it))
                    },
                    onOpenLensSettings = editLens,
                    // The liquid selection and its shadow extend past the rail during a drag.
                    // Only the scrollable variant picker needs a circular mask.
                    modifier = if (variantOpen) Modifier.widthIn(max = 480.dp).clip(CircleShape)
                        else Modifier.widthIn(max = 244.dp),
                    obsidian = true,
                    focalLengthLabels = focalLengthLabels
                )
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
    looks: Boolean,
    setLooks: (Boolean) -> Unit,
    panel: Boolean,
    profiles: RenderProfileQuickState,
    select: (com.rawr.camera.model.RenderProfileSelection) -> Unit,
    uri: Uri?,
    gallery: () -> Unit,
    renderer: () -> Unit,
    more: () -> Unit,
    monitoring: () -> Unit,
    aspect: () -> Unit,
    roomForExposure: Boolean,
    modifier: Modifier = Modifier,
    focalLengthLabels: Boolean = false,
    onThumbnailBounds: (Rect) -> Unit = {},
    zoomDialVisible: Boolean = false,
    totalZoom: Float = 1f,
    zoomAnchors: List<com.rawr.camera.model.ZoomAnchor> = emptyList(),
    onSelectZoom: (Float) -> Unit = {},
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
    val monitorInteraction = remember { MutableInteractionSource() }
    val monitorPress = rememberLiquidPress(monitorInteraction)
    val aspectInteraction = remember { MutableInteractionSource() }
    val aspectPress = rememberLiquidPress(aspectInteraction)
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
                            transformOrigin = TransformOrigin(0.28f, 0.92f)
                        ) + fadeIn(tween(170, easing = smoothOut))
                    } else {
                        scaleIn(
                            spring(dampingRatio = 0.86f, stiffness = 420f),
                            initialScale = 0.90f,
                            transformOrigin = TransformOrigin(0.5f, 0.85f)
                        ) + fadeIn(tween(170, easing = smoothOut))
                    }
                    val exit = if (initialState) {
                        scaleOut(tween(150, easing = smoothOut), targetScale = 0.82f, transformOrigin = TransformOrigin(0.28f, 0.92f)) +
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
                        val ctx = androidx.compose.ui.platform.LocalContext.current
                        val optics = remember(activeLens) { activeLens?.let { LensOpticsResolver.resolve(ctx, it) } }
                        if (zoomAnchors.isNotEmpty()) {
                            ObsidianZoomDial(
                                visible = zoomDialVisible || state.digitalZoomFactor > 1.001f,
                                totalZoom = totalZoom,
                                digitalFactor = state.digitalZoomFactor,
                                equivalentMm = optics?.equivalentFocalMm,
                                anchors = zoomAnchors,
                                onSelectZoom = onSelectZoom,
                                onInteract = onZoomInteract
                            )
                        }
                        ObsidianViewfinderRow(
                            state = state,
                            dispatch = dispatch,
                            groups = groups,
                            preferred = preferred,
                            picker = picker,
                            showPicker = showPicker,
                            pick = pick,
                            editLens = editLens,
                            profiles = profiles,
                            onOpenLooks = { setLooks(true) },
                            focalLengthLabels = focalLengthLabels
                        )
                        AnimatedContent(
                            targetState = pro,
                            transitionSpec = {
                                (scaleIn(
                                    spring(0.84f, 460f),
                                    initialScale = 0.88f,
                                    transformOrigin = TransformOrigin(0.68f, 1f)
                                ) + fadeIn(tween(160, easing = smoothOut))) togetherWith
                                    (scaleOut(
                                        tween(135, easing = smoothOut),
                                        targetScale = 0.90f,
                                        transformOrigin = TransformOrigin(0.68f, 1f)
                                    ) + fadeOut(tween(120, easing = smoothOut)))
                            },
                            modifier = Modifier.fillMaxWidth().animateContentSize(tween(190), Alignment.BottomCenter),
                            label = "proPanelMorph"
                        ) { isPro ->
                            if (isPro) {
                                PrecisionPanel(state, dispatch)
                            } else if (roomForExposure && ExposureParameter.Ev in state.exposureOwners()) {
                                ExposureScrub(ExposureParameter.Ev, state, dispatch, Modifier.fillMaxWidth().padding(horizontal = 16.dp))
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
                }
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .padding(horizontal = 12.dp)
                    .testTag(CaptureTestTags.MODE_SELECTOR),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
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
                            onClick = { haptics.selection(); monitoring() }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.size(18.dp)
                    )
                }

                LiquidSegmentedPill(
                    items = modeItems,
                    selectedIndex = if (pro) 1 else 0,
                    modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
                    glassStyle = GlassStyle.Chrome,
                    height = 48.dp,
                    fontSize = 14.sp,
                    activeTextColor = Color.White,
                    inactiveTextColor = Color.White.copy(alpha = 0.74f),
                    role = Role.Tab
                )

                Box(
                    modifier = Modifier
                        .size(44.dp)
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
                            onClick = { haptics.selection(); aspect() }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AspectRatio,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
                .padding(horizontal = 10.dp),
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
            Shutter(dispatch, Modifier, state.selfTimerRemainingMs != null, state.longExposure)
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
