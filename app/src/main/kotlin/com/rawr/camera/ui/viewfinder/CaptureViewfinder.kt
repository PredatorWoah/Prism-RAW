package com.rawr.camera.ui.viewfinder

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.rawr.camera.architecture.ActivateSpotAe
import com.rawr.camera.architecture.CancelSelfTimer
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.architecture.CaptureQuickEvent
import com.rawr.camera.architecture.CloseFocusSelector
import com.rawr.camera.architecture.FocusAt
import com.rawr.camera.architecture.PickWhiteBalanceAt
import com.rawr.camera.architecture.ToggleMonitorPanel
import com.rawr.camera.architecture.ToggleWhiteBalancePanel
import com.rawr.camera.architecture.ToggleAspectPanel
import com.rawr.camera.model.*
import com.rawr.camera.ui.CaptureDimens
import com.rawr.camera.ui.CapturePreview
import com.rawr.camera.ui.CaptureTestTags
import com.rawr.camera.ui.LocalCaptureHaptics
import com.rawr.camera.ui.controls.RulerPanel
import com.rawr.camera.ui.controls.DragGrip
import com.rawr.camera.ui.drawers.MonitoringPalette
import com.rawr.camera.ui.drawers.WhiteBalancePalette
import com.rawr.camera.ui.drawers.AspectPalette
import com.rawr.camera.ui.verticalSwipes

@Composable
internal fun CaptureViewfinder(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    preview: CapturePreview,
    modifier: Modifier,
    /**
     * Top-centered frame for controls and modal palettes (the photo 3:4 frame).
     * Keeps their geometry identical across modes and video resolutions when
     * the viewfinder box itself is taller. Null = this box.
     */
    slotFrame: DpSize? = null,
    quick: ViewfinderQuickState = ViewfinderQuickState(),
    showControls: Boolean = true,
    /** The parameter buttons are in the tray: the preview shows none, but taps on it still close the focus selector. */
    controlsInTray: Boolean = false,
    /** The exposure sliders, when they lie over the bottom of the viewfinder (under the scrubbers, if those show). */
    sliders: (@Composable () -> Unit)? = null,
    /** The look strip: the topmost row of what lies over the bottom of the viewfinder. */
    lookStrip: (@Composable () -> Unit)? = null,
    /** The lens row, when it lies over the bottom of the viewfinder; [lensesFirst] puts it above the controls. */
    lenses: (@Composable () -> Unit)? = null,
    lensesFirst: Boolean = true,
    /** Applied to the scrubbers, so a row dragged from here can be told apart from the image under it. */
    scrubbersModifier: Modifier = Modifier,
    /** Show the drag grip on the scrubbers (while customizing). */
    grips: Boolean = false,
    onParamScrub: ((RulerPanel) -> Unit)? = null,
    onPullProgress: ((Float?) -> Unit)? = null,
    onPullDown: (() -> Unit)? = null,
    onSwipeUp: (() -> Unit)? = null,
    onPinchZoom: ((Float) -> Unit)? = null,
    onPinchEnd: (() -> Unit)? = null,
    bayTop: () -> Float = { Float.POSITIVE_INFINITY },
    topLimit: () -> Float = { 0f },
    scopeTopInset: androidx.compose.ui.unit.Dp = 0.dp,
    overlayTopInset: androidx.compose.ui.unit.Dp = 0.dp,
    onQuickEvent: (CaptureQuickEvent) -> Unit = {},
    previewModifier: Modifier? = null,
    previewAlignment: Alignment = Alignment.Center
) {
    val haptics = LocalCaptureHaptics.current
    val outerBg = if (previewModifier != null) Color.Black else Color(0xFF263039)
    val popupOpen =
        ((showControls || controlsInTray) && state.focus.selectorOpen && !state.monitorPanelOpen &&
            !state.whiteBalancePanelOpen && !state.aspectPanelOpen) ||
            state.monitorPanelOpen || state.whiteBalancePanelOpen || state.aspectPanelOpen
    val focusOnly =
        (showControls || controlsInTray) && state.focus.selectorOpen && !state.monitorPanelOpen &&
            !state.whiteBalancePanelOpen && !state.aspectPanelOpen
    val modalOpen = state.monitorPanelOpen || state.whiteBalancePanelOpen || state.aspectPanelOpen
    Box(
        modifier
            .background(outerBg)
            .testTag(CaptureTestTags.VIEWFINDER)
            .semantics { contentDescription = "Camera viewfinder" }
            .then(
                if (!popupOpen && (onPullDown != null || onSwipeUp != null)) {
                    Modifier.verticalSwipes(onPullProgress, onPullDown, onSwipeUp)
                } else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        val frameTop = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
        val limit by rememberUpdatedState(bayTop)
        val topBound by rememberUpdatedState(topLimit)
        var viewfinderSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
        // Inner preview box scales/crops with photoAspect while keeping the outer Box full viewport
        // so AspectPalette, MonitoringPalette, WhiteBalancePalette never crop, and ScopeLayer
        // stays locked 1:1 to SurfaceView's exact swapExtent.
        Box(
            modifier = (previewModifier ?: Modifier.matchParentSize())
                .align(previewAlignment)
                .background(if (preview.nativeContent) Color.Black else Color(0xFF263039)),
            contentAlignment = Alignment.Center
        ) {
            preview.content(Modifier.matchParentSize())
            if (!preview.nativeContent) {
                MonitoringOverlay(state.armedOverlays, state.falseColorManual, Modifier.matchParentSize())
            }
            GridOverlay(state.grid, Modifier.matchParentSize(), clearCenter = quick.levelMeterEnabled, aspect = state.photoAspect)
            if (quick.levelMeterEnabled) LevelMeterOverlay(Modifier.matchParentSize())
            Box(
                Modifier
                    .matchParentSize()
                    .onGloballyPositioned { frameTop.floatValue = it.positionInRoot().y }
                    .onSizeChanged { viewfinderSize = it }
                    .then(
                        if (!popupOpen) {
                            Modifier.pointerInput(state.orientation, state.exposureControl.mode, state.whiteBalancePickArmed, state.photoAspect) {
                                fun active(offset: androidx.compose.ui.geometry.Offset): Boolean {
                                    val rootY = frameTop.floatValue + offset.y
                                    return activePhotoRect(viewfinderSize.width.toFloat(), viewfinderSize.height.toFloat(), state.photoAspect)
                                        .contains(offset) && rootY > topBound() && rootY < limit()
                                }
                                detectTapGestures(
                                    onTap = { offset ->
                                        if (active(offset)) {
                                            haptics.selection()
                                            val point = offset.toNormalized(viewfinderSize)
                                            dispatch(if (state.whiteBalancePickArmed) PickWhiteBalanceAt(point) else FocusAt(point))
                                        }
                                    },
                                    onLongPress = { offset ->
                                        if (state.exposureControl.mode == ExposureMode.Auto &&
                                            active(offset)
                                        ) {
                                            haptics.longPress()
                                            dispatch(ActivateSpotAe(offset.toNormalized(viewfinderSize)))
                                        }
                                    }
                                )
                            }
                        } else {
                            Modifier
                        }
                    )
                    .then(
                        if (!popupOpen && onPinchZoom != null) {
                            val latestPinch by rememberUpdatedState(onPinchZoom)
                            val latestPinchEnd by rememberUpdatedState(onPinchEnd)
                            Modifier.pointerInput(Unit) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                    var pinching = false
                                    do {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        val pressedCount = event.changes.count { it.pressed }
                                        if (pressedCount >= 2) {
                                            val zoomStep = event.calculateZoom()
                                            if (zoomStep.isFinite() && kotlin.math.abs(zoomStep - 1f) > 0.004f) {
                                                pinching = true
                                                latestPinch(zoomStep)
                                            }
                                            event.changes.forEach { it.consume() }
                                        } else if (pinching) {
                                            event.changes.forEach { it.consume() }
                                        }
                                    } while (event.changes.any { it.pressed })
                                    if (pinching) latestPinchEnd?.invoke()
                                }
                            }
                        } else Modifier
                    )
            )
            Box(Modifier.matchParentSize().then(if (popupOpen) Modifier else Modifier.zIndex(2f))) {
                if (preview.nativeContent) preview.faceOverlay() else FaceBoxes(state.faceDetections)
                AfTarget(state, dispatch)
                SpotAeTarget(state, dispatch)
            }
            ScopeLayer(state, dispatch, preview, topInset = scopeTopInset)
        }

        if (state.whiteBalancePickArmed) {
            Box(
                Modifier.align(Alignment.TopCenter).padding(top = overlayTopInset + 56.dp)
                    .background(Color(0x99000000), androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag(CaptureTestTags.WB_PICK_HINT)
            ) {
                com.rawr.camera.ui.CaptureText("Tap something truly white or grey (not a cream wall)", size = 12, orientation = state.orientation)
            }
        }

        // Wrapper stays a direct child so the focus-only zIndex still lifts the
        // slot above the z20 dismiss scrim, and modal palettes still cover it.
        val controlFrameModifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = overlayTopInset)
            .then(if (slotFrame != null) Modifier.size(slotFrame) else Modifier.matchParentSize())
        Box(
            controlFrameModifier
                .then(if (focusOnly) Modifier.zIndex(21f) else Modifier)
        ) {
            if (showControls || sliders != null || lenses != null || lookStrip != null) Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = CaptureDimens.ViewfinderBottomPadding)
            ) {
                @Composable
                fun LensRow() {
                    if (lenses != null) Box(Modifier.fillMaxWidth().pointerInput(Unit) { detectTapGestures(onTap = {}) }) { lenses() }
                }
                if (lookStrip != null) Box(Modifier.fillMaxWidth()) { lookStrip() }
                if (lensesFirst) LensRow()
                if (showControls) Box(Modifier.fillMaxWidth().then(scrubbersModifier)) {
                    ViewfinderBottomSlot(
                        state = state,
                        dispatch = dispatch,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = CaptureDimens.ViewfinderHorizontalPadding),
                        onParamScrub = onParamScrub
                    )
                    if (grips) DragGrip(Modifier.align(Alignment.TopCenter).offset(y = (-9).dp))
                }
                if (sliders != null) Box(
                    Modifier.fillMaxWidth().pointerInput(Unit) { detectTapGestures(onTap = {}) }
                ) { sliders() }
                if (!lensesFirst) LensRow()
            }
        }

        if (popupOpen) {
            // Focus bottom controls sit above the scrim (z21 vs z20) so they stay
            // interactive; taps on the image area still dismiss. Modal palettes
            // keep full coverage.
            Box(
                Modifier
                    .matchParentSize()
                    .zIndex(20f)
                    .pointerInput(
                        state.focus.selectorOpen,
                        state.monitorPanelOpen,
                        state.whiteBalancePanelOpen,
                        state.aspectPanelOpen
                    ) {
                        detectTapGestures(
                            onTap = {
                                if (state.focus.selectorOpen) dispatch(CloseFocusSelector)
                                if (state.monitorPanelOpen) dispatch(ToggleMonitorPanel)
                                if (state.whiteBalancePanelOpen) dispatch(ToggleWhiteBalancePanel)
                                if (state.aspectPanelOpen) dispatch(ToggleAspectPanel)
                            }
                        )
                    }
            )
        }
        // Modal palettes morph cleanly out from their trigger button corner on the deck.
        val smoothOut = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
        val modalScrimAlpha by animateFloatAsState(
            targetValue = if (modalOpen) 0.16f else 0f,
            animationSpec = tween(180, easing = smoothOut),
            label = "modalScrim"
        )
        if (modalScrimAlpha > 0.005f) {
            Box(Modifier.matchParentSize().zIndex(19f).background(Color.Black.copy(alpha = modalScrimAlpha)))
        }
        Box(controlFrameModifier.zIndex(21f)) {
            val topPaletteModifier = Modifier.align(Alignment.TopCenter)
                .padding(horizontal = 10.dp, vertical = 8.dp).widthIn(max = 380.dp).fillMaxWidth()
            val bottomPaletteModifier = Modifier.align(Alignment.BottomCenter)
                .padding(horizontal = 10.dp, vertical = 10.dp).widthIn(max = 380.dp).fillMaxWidth()
            val enterSpec = spring<Float>(dampingRatio = 0.78f, stiffness = 460f)
            val enterSlide = spring<androidx.compose.ui.unit.IntOffset>(dampingRatio = 0.80f, stiffness = 460f)
            val exitScaleSpec = tween<Float>(durationMillis = 190, easing = smoothOut)
            val exitSlideSpec = tween<androidx.compose.ui.unit.IntOffset>(durationMillis = 190, easing = smoothOut)
            val exitFade = tween<Float>(durationMillis = 140, easing = smoothOut)
            AnimatedVisibility(
                visible = state.monitorPanelOpen,
                modifier = topPaletteModifier,
                enter = scaleIn(enterSpec, initialScale = 0.22f, transformOrigin = TransformOrigin(0.94f, 0.72f)) +
                    slideInVertically(enterSlide) { (it * 0.28f).toInt() } + fadeIn(tween(150, easing = smoothOut)),
                exit = scaleOut(exitScaleSpec, targetScale = 0.22f, transformOrigin = TransformOrigin(0.94f, 0.72f)) +
                    slideOutVertically(exitSlideSpec) { (it * 0.28f).toInt() } + fadeOut(exitFade)
            ) {
                MonitoringPalette(state, dispatch, { dispatch(ToggleMonitorPanel) }, Modifier.fillMaxWidth(), quick, onQuickEvent)
            }
            AnimatedVisibility(
                visible = state.aspectPanelOpen,
                modifier = topPaletteModifier,
                enter = scaleIn(enterSpec, initialScale = 0.22f, transformOrigin = TransformOrigin(0.94f, 0.90f)) +
                    slideInVertically(enterSlide) { (it * 0.34f).toInt() } + fadeIn(tween(150, easing = smoothOut)),
                exit = scaleOut(exitScaleSpec, targetScale = 0.22f, transformOrigin = TransformOrigin(0.94f, 0.90f)) +
                    slideOutVertically(exitSlideSpec) { (it * 0.34f).toInt() } + fadeOut(exitFade)
            ) {
                AspectPalette(state, dispatch, { dispatch(ToggleAspectPanel) }, Modifier.fillMaxWidth())
            }
            AnimatedVisibility(
                visible = state.whiteBalancePanelOpen && !state.monitorPanelOpen && !state.aspectPanelOpen,
                modifier = bottomPaletteModifier,
                enter = scaleIn(enterSpec, initialScale = 0.22f, transformOrigin = TransformOrigin(0.75f, 1.05f)) +
                    slideInVertically(enterSlide) { (it * 0.42f).toInt() } + fadeIn(tween(150, easing = smoothOut)),
                exit = scaleOut(exitScaleSpec, targetScale = 0.22f, transformOrigin = TransformOrigin(0.75f, 1.05f)) +
                    slideOutVertically(exitSlideSpec) { (it * 0.48f).toInt() } + fadeOut(exitFade)
            ) {
                WhiteBalancePalette(state, dispatch, { dispatch(ToggleWhiteBalancePanel) }, Modifier.fillMaxWidth())
            }
        }
        val irisAlpha by animateFloatAsState(
            targetValue = if (state.captureFlash) 0.90f else 0f,
            animationSpec = tween(durationMillis = if (state.captureFlash) 65 else 190, easing = smoothOut),
            label = "leicaIrisAlpha"
        )
        if (irisAlpha > 0.01f) {
            androidx.compose.foundation.Canvas(Modifier.matchParentSize().zIndex(4f)) {
                val maxR = size.maxDimension * 0.78f
                val innerR = maxR * (1f - irisAlpha * 0.72f).coerceAtLeast(0.18f)
                drawRect(
                    brush = androidx.compose.ui.graphics.Brush.radialGradient(
                        0f to Color(0xFF050507).copy(alpha = irisAlpha * 0.55f),
                        (innerR / maxR).coerceIn(0.05f, 0.92f) to Color(0xFF050507).copy(alpha = irisAlpha * 0.85f),
                        1f to Color(0xFF050507).copy(alpha = irisAlpha),
                        center = center,
                        radius = maxR
                    )
                )
            }
        }
        Box(controlFrameModifier.zIndex(3f)) {
            if (state.capabilities.lensUnavailable) {
                LensUnavailableNotice(state.orientation, Modifier.align(Alignment.Center))
            } else if (state.capabilities.profileError.isNotEmpty()) {
                ProfileErrorNotice(state.capabilities.profileError, state.orientation, Modifier.align(Alignment.Center))
            }
            // One status pill for every capture wait, in one place: moving it
            // while it fades out left an empty pill behind.
            if (!state.nightHolding) CaptureStatusNotice(
                longExposure = state.longExposure,
                holdActive = state.bracketHoldActive && state.night == null,
                restoringPreview = state.restoringPreview,
                stacked = state.experimentalMultiframeEnabled && state.captureMode == CaptureMode.Photo,
                orientation = state.orientation,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 56.dp),
                fullSizeBinnedStills = state.fullSizeBinnedStills,
                fullSizeBurstsToSingle = state.fullSizeBurstsToSingle
            )
        }
        state.selfTimerRemainingMs?.let { remaining ->
            SelfTimerCountdownOverlay(
                remainingMs = remaining,
                orientation = state.orientation,
                onCancel = {
                    haptics.selection()
                    dispatch(CancelSelfTimer)
                },
                modifier = Modifier.matchParentSize().zIndex(3f)
            )
        }
    }
}

/**
 * Viewfinder bottom slot: the scrubbable ISO · SS · EV · WB · AF row, or the focus controls while the focus
 * selector is open. Anchored to the bottom of the photo 3:4 frame inside the viewfinder box, so its position is
 * identical across capture modes and video resolutions.
 */
@Composable
internal fun ViewfinderBottomSlot(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    modifier: Modifier = Modifier,
    onParamScrub: ((RulerPanel) -> Unit)? = null
) {
    Column(modifier) {
        if (state.focus.selectorOpen) {
            // Same slot, same height: the focus mode buttons and MF rail replace the row.
            FocusBottomControls(state, dispatch, Modifier.fillMaxWidth())
        } else {
            ViewfinderParamRow(
                state = state,
                dispatch = dispatch,
                modifier = Modifier.fillMaxWidth().pointerInput(Unit) {
                    // Plain taps between the buttons must not fall through to tap-to-focus.
                    detectTapGestures(onTap = {})
                },
                onScrub = onParamScrub
            )
        }
    }
}

private fun Offset.toNormalized(size: androidx.compose.ui.unit.IntSize) = NormalizedPoint(
    x = x / size.width,
    y = y / size.height
)
