package com.rawr.camera.ui

import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.architecture.CaptureFilmEvent
import com.rawr.camera.architecture.CaptureQuickEvent
import com.rawr.camera.architecture.CloseFocusSelector
import com.rawr.camera.architecture.CloseTopBarPanels
import com.rawr.camera.architecture.SelectLens
import com.rawr.camera.architecture.SetCaptureMode
import com.rawr.camera.architecture.SetDigitalZoom
import com.rawr.camera.architecture.SetExposureMode
import com.rawr.camera.architecture.SetFocusMode
import com.rawr.camera.architecture.SetNightMode
import com.rawr.camera.architecture.SetPortrait
import com.rawr.camera.architecture.ToggleAspectPanel
import com.rawr.camera.architecture.ToggleMonitorPanel
import com.rawr.camera.architecture.ToggleWhiteBalancePanel
import com.rawr.camera.macrostack.FocusStackPlan
import com.rawr.camera.macrostack.FocusStackState
import com.rawr.camera.model.CaptureMode
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.DrawerEdge
import com.rawr.camera.model.DrawerPage
import com.rawr.camera.model.FilmSimQuickState
import com.rawr.camera.model.FocusMode
import com.rawr.camera.model.PhotoAspect
import com.rawr.camera.model.RenderProfileQuickState
import com.rawr.camera.model.ViewfinderQuickState
import com.rawr.camera.model.physicalLensGroups
import com.rawr.camera.model.separated
import com.rawr.camera.settings.model.MfLoupeMode
import com.rawr.camera.ui.drawers.BottomDrawerHeight
import com.rawr.camera.ui.drawers.BottomDrawerMinHeight
import com.rawr.camera.ui.drawers.CaptureDrawer
import com.rawr.camera.ui.drawers.DrawerContext
import com.rawr.camera.ui.drawers.DrawerResize
import com.rawr.camera.ui.drawers.LookHistory
import com.rawr.camera.ui.drawers.MemSession
import com.rawr.camera.ui.drawers.ObsidianControlCenter
import com.rawr.camera.ui.drawers.ObsidianDiagnosticsSheet
import com.rawr.camera.ui.viewfinder.CaptureViewfinder
import kotlin.math.roundToInt

private sealed interface ViewfinderIsland {
    data object None : ViewfinderIsland
    data object PhotoEv : ViewfinderIsland
    data object ProBar : ViewfinderIsland
    data object Portrait : ViewfinderIsland
    data object Stack : ViewfinderIsland
}

/**
 * Full-space Titanium Liquid Glass capture hierarchy.
 * Viewfinder maximizes space and adapts cleanly to every [PhotoAspect].
 * Photo/Night keeps the viewfinder 100% unobstructed; Pro, Portrait, Stack, and Photo EV
 * float smoothly up from the bottom of the viewfinder as genuine AGSL refractive Glass Islands.
 * [ObsidianQuickStack] sits directly above the island slot so it can NEVER overlap any control.
 */
@Composable
internal fun PhysicalCaptureLayout(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    preview: CapturePreview = CapturePreview(),
    renderProfiles: RenderProfileQuickState,
    onSelectRenderProfile: (com.rawr.camera.model.RenderProfileSelection) -> Unit,
    onOpenSettings: () -> Unit,
    latestImageUri: Uri?,
    onGalleryChanged: () -> Unit,
    onOpenRenderer: () -> Unit,
    onOpenFilmSimSettings: () -> Unit,
    onOpenRextone: () -> Unit = {},
    onOpenMultiframeSettings: () -> Unit = {},
    onOpenLensSettings: (String) -> Unit = {},
    modifier: Modifier,
    filmQuick: FilmSimQuickState? = null,
    onFilmEvent: (CaptureFilmEvent) -> Unit = {},
    quick: ViewfinderQuickState = ViewfinderQuickState(),
    onQuickEvent: (CaptureQuickEvent) -> Unit = {},
    onIdlePowerSaveChanged: (Boolean) -> Unit = {},
    focusStackState: FocusStackState = FocusStackState.Idle,
    onStartFocusStack: (FocusStackPlan) -> Unit = {},
    onCancelFocusStack: () -> Unit = {},
    onDismissFocusStackStatus: () -> Unit = {}
) {
    LaunchedEffect(state.captureMode) {
        if (state.captureMode == CaptureMode.Video) dispatch(SetCaptureMode(CaptureMode.Photo))
    }
    val arrangement = quick.arrangement
    val lensGroups = remember(state.capabilities.lenses, arrangement.groupLenses) {
        physicalLensGroups(state.capabilities.lenses).let { if (arrangement.groupLenses) it else it.separated() }
    }
    val minimal = arrangement.minimal
    var gallery by rememberSaveable { mutableStateOf(false) }
    val nightMeter = rememberNightMeter(state, !gallery, dispatch)
    var thumbnailBounds by remember { mutableStateOf<Rect?>(null) }
    var inlineStrip by remember { mutableStateOf<InlineStrip?>(null) }
    var lastInlineStrip by remember { mutableStateOf(InlineStrip.Hdr) }
    var stripAnchorX by remember { mutableFloatStateOf(0.62f) }
    var zoomDialVisible by remember { mutableStateOf(false) }
    var zoomInteractTick by remember { mutableIntStateOf(0) }
    var mfScrubbing by remember { mutableStateOf(false) }
    var mfLoupeActive by remember { mutableStateOf(false) }
    var mfLastTick by remember { mutableIntStateOf(0) }
    var diagnosticsOpen by remember { mutableStateOf(false) }
    var pro by rememberSaveable { mutableStateOf(false) }
    var selectedProControl by rememberSaveable { mutableStateOf(ProControl.Ev) }
    var evIslandOpen by remember { mutableStateOf(false) }
    var stackMode by rememberSaveable { mutableStateOf(false) }
    var stackPlan by remember { mutableStateOf(FocusStackPlan()) }
    var looks by rememberSaveable { mutableStateOf(false) }
    var openEdge by remember { mutableStateOf<DrawerEdge?>(null) }
    var lastInteractionMs by remember { mutableLongStateOf(SystemClock.uptimeMillis()) }
    var lensPickerOpen by remember { mutableStateOf(false) }
    var bottomPageId by rememberSaveable { mutableStateOf<String?>(null) }
    var comparingLook by remember { mutableStateOf(false) }
    val topOpen = openEdge == DrawerEdge.Top
    val bottomOpen = openEdge == DrawerEdge.Bottom
    val panelVisible = openEdge != null || diagnosticsOpen

    fun closeDrawers() {
        openEdge = null
        diagnosticsOpen = false
        lensPickerOpen = false
    }

    fun openDrawer(edge: DrawerEdge) {
        lensPickerOpen = false
        diagnosticsOpen = false
        inlineStrip = null
        evIslandOpen = false
        dispatch(CloseTopBarPanels)
        dispatch(CloseFocusSelector)
        looks = false
        openEdge = edge
    }

    val canIdle = quick.idlePowerSave.seconds > 0 && !state.longExposure.active &&
        state.selfTimerRemainingMs == null && !state.bracketHoldActive && !state.restoringPreview && !gallery
    var idleActive by remember { mutableStateOf(false) }
    LaunchedEffect(canIdle, quick.idlePowerSave, lastInteractionMs) {
        idleActive = false
        if (canIdle) {
            kotlinx.coroutines.delay(quick.idlePowerSave.seconds * 1_000L)
            idleActive = true
        }
    }
    val glassCamera = LocalGlass.current
    SideEffect {
        glassCamera?.idlePowerSave = idleActive
        glassCamera?.paused = gallery
        glassCamera?.heavySheetOpen = topOpen || diagnosticsOpen || looks
    }
    LaunchedEffect(idleActive) { onIdlePowerSaveChanged(idleActive) }
    DisposableEffect(Unit) {
        onDispose {
            glassCamera?.idlePowerSave = false
            glassCamera?.paused = false
            glassCamera?.heavySheetOpen = false
            onIdlePowerSaveChanged(false)
        }
    }

    fun openViewfinderPanel(whiteBalance: Boolean) {
        closeDrawers()
        evIslandOpen = false
        looks = false
        dispatch(if (whiteBalance) ToggleWhiteBalancePanel else ToggleMonitorPanel)
    }

    fun openAspectPanel() {
        closeDrawers()
        evIslandOpen = false
        looks = false
        dispatch(ToggleAspectPanel)
    }

    BackHandler(panelVisible || lensPickerOpen || state.monitorPanelOpen || state.whiteBalancePanelOpen || state.aspectPanelOpen || evIslandOpen) {
        if (evIslandOpen) {
            evIslandOpen = false
        } else {
            closeDrawers()
            dispatch(CloseTopBarPanels)
        }
    }

    val lookHistory = remember { LookHistory() }
    val zoomAnchors = remember(lensGroups, state.selectedLensId, state.capabilities.cameraProfileId, quick.lensVariants) {
        com.rawr.camera.model.ZoomTopology.anchors(
            lensGroups, state.selectedLensId, state.capabilities.cameraProfileId, quick.lensVariants
        )
    }
    val currentAnchor = zoomAnchors.firstOrNull { a -> a.group.lenses.any { it.id == state.selectedLensId } }
    val totalZoom = (currentAnchor?.baseZoom ?: 1f) * state.digitalZoomFactor
    val currentIsHardwareIsz = currentAnchor?.isHardwareIsz == true && state.digitalZoomFactor <= 1.001f
    LaunchedEffect(zoomDialVisible, zoomInteractTick) {
        if (zoomDialVisible) {
            kotlinx.coroutines.delay(5_000L)
            zoomDialVisible = false
        }
    }
    fun applyTotalZoom(requested: Float) {
        val resolved = com.rawr.camera.model.ZoomTopology.resolve(requested, zoomAnchors, state.selectedLensId)
        if (resolved.lensId != state.selectedLensId) dispatch(SelectLens(resolved.lensId))
        dispatch(SetDigitalZoom(resolved.digitalFactor))
    }
    val appContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(state.capabilities.lenses) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            LensOpticsResolver.prewarm(appContext, state.capabilities.lenses)
        }
    }
    val latestDispatch by rememberUpdatedState(dispatch)
    val latestSelectLook by rememberUpdatedState(onSelectRenderProfile)
    val latestQuick by rememberUpdatedState(quick)
    val latestOnQuickEvent by rememberUpdatedState(onQuickEvent)
    val mem = remember(appContext) {
        val store = com.rawr.camera.mem.MemStore(
            source = { latestQuick.memSlots },
            commit = { latestOnQuickEvent(CaptureQuickEvent.SetMemSlots(it)) },
            storage = com.rawr.camera.mem.PrefsMemStorage(appContext)
        )
        MemSession(store, com.rawr.camera.mem.MemApplier(
            store,
            dispatch = { latestDispatch(it) },
            selectLook = { latestSelectLook(it) },
            setRawrAe = { on ->
                latestOnQuickEvent(CaptureQuickEvent.SetRawrAe(latestQuick.rawrAe.copy(enabled = on)))
            }
        ))
    }
    val drawers = DrawerContext(
        state = state,
        dispatch = dispatch,
        quick = quick,
        onQuickEvent = onQuickEvent,
        videoLocked = false,
        renderProfiles = renderProfiles,
        onSelectRenderProfile = onSelectRenderProfile,
        filmQuick = filmQuick,
        onFilmEvent = onFilmEvent,
        onCompareLook = { comparingLook = it; onQuickEvent(CaptureQuickEvent.CompareLook(it)) },
        onSelectExposureMode = { mode -> dispatch(SetExposureMode(mode)) },
        onOpenMonitoring = { openViewfinderPanel(whiteBalance = false) },
        onOpenSettings = { closeDrawers(); onOpenSettings() },
        onOpenRenderer = { closeDrawers(); onOpenRenderer() },
        onOpenRextone = { closeDrawers(); onOpenRextone() },
        editSlot = null,
        onEditSlot = {},
        onClose = { closeDrawers() },
        lookHistory = lookHistory,
        mem = mem
    )
    val loupeAllowed = (pro || stackMode) && state.night == null
    LaunchedEffect(mfScrubbing, mfLastTick, quick.mfLoupe, loupeAllowed, state.focus.mode, state.selectedLensId) {
        if (!loupeAllowed || state.focus.mode != FocusMode.Mf || quick.mfLoupe == MfLoupeMode.Off) {
            mfLoupeActive = false
            return@LaunchedEffect
        }
        if (mfScrubbing) {
            mfLoupeActive = true
            kotlinx.coroutines.delay(3_500L)
            mfScrubbing = false
            mfLoupeActive = false
        } else if (mfLoupeActive) {
            kotlinx.coroutines.delay(650L)
            mfLoupeActive = false
        }
    }
    LaunchedEffect(mfLoupeActive, quick.mfLoupe) {
        val factor = if (mfLoupeActive && quick.mfLoupe != MfLoupeMode.Off) quick.mfLoupe.factor else 1f
        onQuickEvent(CaptureQuickEvent.SetPreviewMagnification(factor))
    }
    DisposableEffect(Unit) {
        onDispose { latestOnQuickEvent(CaptureQuickEvent.SetPreviewMagnification(1f)) }
    }
    val memShown = (mem.store.mode as? com.rawr.camera.mem.MemMode.Slot)?.index?.let { mem.store.slots[it] }
        ?.let { com.rawr.camera.mem.MemApplier.matches(it, state, renderProfiles, quick.rawrAeEnabled) } == true
    LaunchedEffect(mem.store.settling, memShown) {
        if (mem.store.settling) {
            if (!memShown) kotlinx.coroutines.delay(1_500)
            mem.store.settled()
        }
    }
    val tooltipState = remember { ObsidianTooltipState() }
    val bottomPages = (listOf(DrawerPage.Look) + arrangement.bottomDrawer.filter { it != DrawerPage.Customize }).distinct()
    val stackShooting = focusStackState is FocusStackState.Shooting
    val blocked = panelVisible || gallery || stackShooting
    val touchTracker = Modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.any { it.pressed }) lastInteractionMs = SystemClock.uptimeMillis()
            }
        }
    }

    BoxWithConstraints(modifier.obsidianBackdrop().then(touchTracker)) {
        CompositionLocalProvider(LocalObsidianTooltip provides tooltipState) {
            val activePanel = state.focus.selectorOpen || state.whiteBalancePanelOpen || state.monitorPanelOpen || state.aspectPanelOpen
            LaunchedEffect(state.selectedLensId, pro, state.night != null, state.portraitAperture != null, looks, activePanel) {
                lensPickerOpen = false
            }
            LaunchedEffect(pro, stackMode, state.portraitAperture != null, state.night != null) {
                if (pro || state.portraitAperture != null || stackMode) evIslandOpen = false
            }
            BackHandler(looks && !blocked) { looks = false }
            fun chooseLens(id: String) {
                if (state.night == null) onQuickEvent(CaptureQuickEvent.PreferLensVariant(id))
                dispatch(SetDigitalZoom(1f))
                if (state.selectedLensId != id) dispatch(SelectLens(id))
                lensPickerOpen = false
            }

            val bayTop = remember { mutableFloatStateOf(Float.POSITIVE_INFINITY) }
            val topBarBottom = remember { mutableFloatStateOf(0f) }
            val bleedsTopBar = state.photoAspect.bleedsBehindTopBar()
            val viewfinderMaxHeight = (maxHeight - CaptureDimens.TopBarHeight).coerceAtLeast(1.dp)
            val controlCenterHeight = ((maxHeight - CaptureDimens.TopBarHeight - 104.dp) * 0.65f).coerceIn(300.dp, 420.dp)
            val bottomDrawerMax = maxOf(BottomDrawerMinHeight, (maxHeight - CaptureDimens.TopBarHeight - 100.dp).coerceAtMost(560.dp))
            val bottomDrawerDefault = BottomDrawerHeight.coerceAtMost(bottomDrawerMax)
            var bottomDrawerDp by remember(arrangement.bottomDrawerHeight) {
                mutableFloatStateOf(arrangement.bottomDrawerHeight.takeIf { it > 0 }?.toFloat() ?: BottomDrawerHeight.value)
            }
            val bottomDrawerHeight = bottomDrawerDp.dp.coerceIn(BottomDrawerMinHeight, bottomDrawerMax)
            val keepBottomDrawerHeight = { dp: Int ->
                if (dp != arrangement.bottomDrawerHeight) onQuickEvent(CaptureQuickEvent.SetArrangement(arrangement.copy(bottomDrawerHeight = dp)))
            }
            val bottomDrawerResize = DrawerResize(
                onDrag = { dy -> bottomDrawerDp = (bottomDrawerDp - dy.value).coerceIn(BottomDrawerMinHeight.value, bottomDrawerMax.value) },
                onEnd = {
                    val kept = bottomDrawerDp.coerceIn(BottomDrawerMinHeight.value, bottomDrawerMax.value).roundToInt()
                    keepBottomDrawerHeight(if (kept == bottomDrawerDefault.value.roundToInt()) 0 else kept)
                },
                onReset = {
                    bottomDrawerDp = BottomDrawerHeight.value
                    keepBottomDrawerHeight(0)
                }
            )
            val openInlineStrip: (InlineStrip, Float) -> Unit = { next, anchor ->
                tooltipState.dismiss()
                zoomDialVisible = false
                if (inlineStrip == next) {
                    inlineStrip = null
                } else {
                    looks = false
                    evIslandOpen = false
                    lastInlineStrip = next
                    stripAnchorX = anchor
                    inlineStrip = next
                }
            }
            val smoothOut = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
            val isProOpen = pro && state.night == null && !stackMode

            val activeIsland: ViewfinderIsland = when {
                looks || activePanel || panelVisible -> ViewfinderIsland.None
                stackMode -> ViewfinderIsland.Stack
                state.portraitAperture != null -> ViewfinderIsland.Portrait
                isProOpen -> ViewfinderIsland.ProBar
                evIslandOpen -> ViewfinderIsland.PhotoEv
                else -> ViewfinderIsland.None
            }

            Box(Modifier.fillMaxSize().clipToBounds().background(Color.Black)) {
                val bodySemantics = if (blocked) Modifier.semantics { hideFromAccessibility() } else Modifier
                CaptureViewfinder(
                    state = state,
                    dispatch = dispatch,
                    preview = preview,
                    modifier = Modifier.fillMaxSize().zIndex(if (activePanel || state.selfTimerRemainingMs != null) 8f else 0f).then(bodySemantics),
                    slotFrame = null,
                    previewModifier = if (bleedsTopBar) Modifier.fillMaxSize()
                    else Modifier.padding(top = CaptureDimens.TopBarHeight).viewfinderFrame(
                        state.photoAspect, this@BoxWithConstraints.maxWidth, viewfinderMaxHeight
                    ),
                    previewAlignment = Alignment.TopCenter,
                    topLimit = { if (bleedsTopBar) topBarBottom.floatValue else 0f },
                    bayTop = { bayTop.floatValue },
                    scopeTopInset = if (bleedsTopBar) CaptureDimens.TopBarHeight else 0.dp,
                    overlayTopInset = CaptureDimens.TopBarHeight,
                    quick = quick,
                    showControls = false,
                    controlsInTray = true,
                    onPullDown = if (!blocked) ({ openDrawer(DrawerEdge.Top) }) else null,
                    onSwipeUp = if (!blocked) ({ openDrawer(DrawerEdge.Bottom) }) else null,
                    onPinchZoom = if (!blocked && zoomAnchors.isNotEmpty()) ({ zoomStep ->
                        zoomDialVisible = true
                        zoomInteractTick++
                        applyTotalZoom(totalZoom * zoomStep)
                    }) else null,
                    onPinchEnd = { zoomInteractTick++ },
                    onQuickEvent = onQuickEvent
                )

                Box(Modifier.fillMaxSize().padding(top = CaptureDimens.TopBarHeight).clipToBounds().zIndex(1f)) {
                    Box(Modifier.fillMaxSize().then(bodySemantics)) {

                        if (arrangement.viewfinderHud && !minimal && !gallery && !panelVisible && !activePanel && tooltipState.active == null) {
                            val compactScopeTopRight = state.activeScopes.isNotEmpty() && state.expandedScope == null
                            ObsidianHudPill(
                                state = state,
                                modifier = Modifier
                                    .align(if (compactScopeTopRight) Alignment.TopStart else Alignment.TopCenter)
                                    .padding(
                                        start = if (compactScopeTopRight) 10.dp else 16.dp,
                                        end = if (compactScopeTopRight) 124.dp else 16.dp,
                                        top = 10.dp
                                    )
                                    .zIndex(2f)
                            )
                        }

                        if (mfLoupeActive && quick.mfLoupe != MfLoupeMode.Off && !gallery && !panelVisible) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 48.dp)
                                    .zIndex(6f)
                                    .glass(CircleShape, style = GlassStyle.Frosted, selected = true, dock = true)
                                    .testTag("mf_loupe_badge")
                                    .captureClickable(shape = CircleShape) {
                                        val next = if (quick.mfLoupe == MfLoupeMode.X2) MfLoupeMode.X4 else MfLoupeMode.X2
                                        onQuickEvent(CaptureQuickEvent.SetMfLoupe(next))
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CaptureText("MF LOUPE ${quick.mfLoupe.label}", Color.White, size = 11, emphasized = true, overPreview = true)
                            }
                        }

                        if (state.night != null && state.nightHolding) {
                            NightCaptureOverlay(state, nightMeter, Modifier.fillMaxSize().zIndex(3f))
                        }

                        if ((looks || evIslandOpen) && !gallery && !panelVisible && !activePanel) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .zIndex(3.5f)
                                    .pointerInput(Unit) {
                                        detectTapGestures(onTap = {
                                            looks = false
                                            evIslandOpen = false
                                        })
                                    }
                            )
                        }

                        val showEvButton = !isProOpen && state.portraitAperture == null && !stackMode

                        // Single vertical bottom column guarantees ObsidianQuickStack sits strictly ABOVE
                        // any open floating viewfinder Glass Island — mathematically ZERO overlap!
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .zIndex(if (looks || activeIsland != ViewfinderIsland.None) 6f else 4f)
                        ) {
                            if (!minimal && !panelVisible && !activePanel && !looks && !zoomDialVisible) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(end = 12.dp, bottom = 10.dp)
                                ) {
                                    ObsidianQuickStack(
                                        state = state,
                                        profiles = renderProfiles,
                                        showEvButton = showEvButton,
                                        evIslandOpen = evIslandOpen,
                                        onToggleEv = {
                                            inlineStrip = null
                                            looks = false
                                            evIslandOpen = !evIslandOpen
                                        },
                                        onMonitor = { openViewfinderPanel(false) },
                                        onLooks = {
                                            inlineStrip = null
                                            evIslandOpen = false
                                            looks = true
                                        },
                                        onAspect = { openAspectPanel() },
                                        modifier = Modifier.align(Alignment.BottomEnd)
                                    )
                                }
                            }

                            MacroStackStatusBanner(
                                stackState = focusStackState,
                                onCancel = onCancelFocusStack,
                                onDismiss = onDismissFocusStackStatus,
                                modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 6.dp)
                            )

                            androidx.compose.animation.AnimatedVisibility(
                                visible = activeIsland != ViewfinderIsland.None,
                                enter = scaleIn(
                                    spring(dampingRatio = 0.80f, stiffness = 480f),
                                    initialScale = if (activeIsland == ViewfinderIsland.PhotoEv) 0.35f else 0.88f,
                                    transformOrigin = if (activeIsland == ViewfinderIsland.PhotoEv) TransformOrigin(0.92f, 0.85f)
                                    else TransformOrigin(0.5f, 1.0f)
                                ) + slideInVertically(spring(dampingRatio = 0.82f, stiffness = 460f)) { (it * 0.36f).toInt() } +
                                    fadeIn(tween(150, easing = smoothOut)),
                                exit = scaleOut(
                                    tween(150, easing = smoothOut),
                                    targetScale = if (activeIsland == ViewfinderIsland.PhotoEv) 0.35f else 0.90f,
                                    transformOrigin = if (activeIsland == ViewfinderIsland.PhotoEv) TransformOrigin(0.92f, 0.85f)
                                    else TransformOrigin(0.5f, 1.0f)
                                ) + slideOutVertically(tween(150, easing = smoothOut)) { (it * 0.32f).toInt() } +
                                    fadeOut(tween(120, easing = smoothOut)),
                                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
                            ) {
                                AnimatedContent(
                                    targetState = activeIsland,
                                    transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(110)) },
                                    label = "viewfinderIslandMorph"
                                ) { island ->
                                    when (island) {
                                        ViewfinderIsland.PhotoEv -> PhotoEvGlassIsland(
                                            state = state,
                                            dispatch = dispatch,
                                            onClose = { evIslandOpen = false }
                                        )
                                        ViewfinderIsland.ProBar -> ProViewfinderGlassBar(
                                            state = state,
                                            dispatch = dispatch,
                                            selectedControl = selectedProControl,
                                            onSelectControl = { selectedProControl = it },
                                            onMfScrubbingChanged = {
                                                mfScrubbing = it
                                                if (it) mfLastTick++
                                            }
                                        )
                                        ViewfinderIsland.Portrait -> PortraitControls(
                                            anchors = zoomAnchors,
                                            zoom = totalZoom,
                                            select = ::applyTotalZoom,
                                            aperture = state.portraitAperture ?: 2f,
                                            change = { dispatch(SetPortrait(it)) }
                                        )
                                        ViewfinderIsland.Stack -> MacroStackControls(
                                            state = state,
                                            dispatch = dispatch,
                                            plan = stackPlan,
                                            onPlanChange = { stackPlan = it },
                                            onMfScrubbingChanged = {
                                                mfScrubbing = it
                                                if (it) mfLastTick++
                                            }
                                        )
                                        ViewfinderIsland.None -> Spacer(Modifier.height(0.dp))
                                    }
                                }
                            }

                            androidx.compose.animation.AnimatedVisibility(
                                visible = looks && !panelVisible,
                                enter = scaleIn(
                                    spring(dampingRatio = 0.78f, stiffness = 450f),
                                    initialScale = 0.28f,
                                    transformOrigin = TransformOrigin(0.92f, 0.78f)
                                ) + slideInVertically(spring(dampingRatio = 0.80f, stiffness = 450f)) { (it * 0.30f).toInt() } +
                                    fadeIn(tween(160, easing = smoothOut)),
                                exit = scaleOut(
                                    tween(170, easing = smoothOut),
                                    targetScale = 0.28f,
                                    transformOrigin = TransformOrigin(0.92f, 0.78f)
                                ) + slideOutVertically(tween(170, easing = smoothOut)) { (it * 0.30f).toInt() } +
                                    fadeOut(tween(120, easing = smoothOut)),
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                ObsidianLooks(renderProfiles, onSelectRenderProfile) { looks = false }
                            }

                            ObsidianDeck(
                                state = state,
                                dispatch = dispatch,
                                groups = lensGroups,
                                preferred = quick.lensVariants,
                                picker = lensPickerOpen,
                                showPicker = { lensPickerOpen = it },
                                pick = ::chooseLens,
                                editLens = onOpenLensSettings,
                                pro = isProOpen,
                                setPro = { next ->
                                    if (!state.nightHolding && state.selfTimerRemainingMs == null) {
                                        if (state.night != null) dispatch(SetNightMode(false))
                                        if (state.portraitAperture != null) dispatch(SetPortrait(null))
                                        pro = next
                                    }
                                },
                                nightMeter = nightMeter,
                                looks = looks,
                                panel = activePanel,
                                uri = latestImageUri,
                                gallery = { gallery = true },
                                renderer = onOpenRextone,
                                more = { openDrawer(DrawerEdge.Top) },
                                stackMode = stackMode,
                                onSetStackMode = { next ->
                                    stackMode = next
                                    if (next && state.capabilities.manualFocus.supported && state.focus.mode != FocusMode.Mf) {
                                        dispatch(SetFocusMode(FocusMode.Mf))
                                    }
                                },
                                onTriggerStack = { onStartFocusStack(stackPlan) },
                                onToggleResolution = {
                                    if (state.night == null && state.portraitAperture == null) {
                                        openInlineStrip(InlineStrip.Resolution, 0.64f)
                                    }
                                },
                                zoomDialVisible = zoomDialVisible,
                                totalZoom = totalZoom,
                                isHardwareIsz = currentIsHardwareIsz,
                                zoomAnchors = zoomAnchors,
                                onSelectZoom = { target ->
                                    zoomInteractTick++
                                    applyTotalZoom(target)
                                },
                                onOpenZoomDial = {
                                    inlineStrip = null
                                    zoomDialVisible = true
                                    zoomInteractTick++
                                },
                                onZoomInteract = { zoomInteractTick++ },
                                focalLengthLabels = arrangement.focalLengthLabels,
                                groupLenses = arrangement.groupLenses,
                                onThumbnailBounds = { thumbnailBounds = it },
                                modifier = Modifier.fillMaxWidth().onGloballyPositioned { bayTop.floatValue = it.positionInRoot().y }
                            )
                        }
                    }

                    LaunchedEffect(blocked, minimal, state.selectedLensId, state.captureMode, state.portraitAperture != null, state.night != null) {
                        inlineStrip = null
                    }
                    if (inlineStrip != null && !blocked && !minimal) {
                        BackHandler { inlineStrip = null }
                        Box(
                            Modifier
                                .matchParentSize()
                                .zIndex(3.5f)
                                .captureClickable(shape = RectangleShape, onClick = { inlineStrip = null })
                        )
                    }
                    androidx.compose.animation.AnimatedVisibility(
                        visible = inlineStrip != null && !blocked && !minimal,
                        modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().zIndex(8f),
                        enter = scaleIn(
                            spring(dampingRatio = 0.80f, stiffness = 480f),
                            initialScale = 0.28f,
                            transformOrigin = TransformOrigin(stripAnchorX, 0f)
                        ) + slideInVertically(spring(dampingRatio = 0.82f, stiffness = 480f)) { -(it * 0.42f).toInt() } +
                            fadeIn(tween(150, easing = smoothOut)),
                        exit = scaleOut(
                            tween(160, easing = smoothOut),
                            targetScale = 0.28f,
                            transformOrigin = TransformOrigin(stripAnchorX, 0f)
                        ) + slideOutVertically(tween(160, easing = smoothOut)) { -(it * 0.42f).toInt() } +
                            fadeOut(tween(120, easing = smoothOut))
                    ) {
                        HudOptionStrip(lastInlineStrip, state, quick, dispatch, onQuickEvent, ::chooseLens) { inlineStrip = null }
                    }

                    if (topOpen || diagnosticsOpen) {
                        Box(
                            Modifier.matchParentSize().background(Color.Black.copy(alpha = .24f))
                                .verticalSwipe(false) { closeDrawers() }
                                .captureClickable(shape = RectangleShape, onClick = { closeDrawers() })
                                .testTag(CaptureTestTags.panelItem("panel_scrim"))
                                .semantics { contentDescription = "Close capture panel" }
                        )
                    }
                    if (comparingLook) {
                        Box(
                            Modifier.align(Alignment.TopCenter).padding(top = 12.dp).testTag(CaptureTestTags.panelItem("look_compare_badge"))
                                .glass(RoundedCornerShape(14.dp), style = GlassStyle.Clear, dock = true)
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) { CaptureText("Before", LabelColor, size = 12, emphasized = true, overPreview = true) }
                    }
                    if (bottomOpen) {
                        Box(
                            Modifier.matchParentSize()
                                .verticalSwipe(true) { closeDrawers() }
                                .captureClickable(shape = RectangleShape, onClick = { closeDrawers() })
                                .testTag(CaptureTestTags.panelItem("bottom_scrim"))
                                .semantics { contentDescription = "Close bottom drawer" }
                        )
                    }
                    Box(Modifier.matchParentSize()) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = bottomOpen,
                            modifier = Modifier.align(Alignment.BottomCenter),
                            enter = slideInVertically(spring(0.86f, 420f)) { it } + fadeIn(tween(150)),
                            exit = slideOutVertically(tween(200)) { it } + fadeOut(tween(130))
                        ) {
                            UserFontScale {
                                CaptureDrawer(
                                    edge = DrawerEdge.Bottom,
                                    pages = bottomPages,
                                    context = drawers,
                                    initialPage = bottomPageId?.let(DrawerPage::fromId),
                                    onPageChange = { bottomPageId = it.id },
                                    modifier = Modifier.fillMaxWidth().height(bottomDrawerHeight),
                                    resize = bottomDrawerResize
                                )
                            }
                        }
                    }
                    // Origin-anchored pop-out from the bottom-right "..." Control Center button.
                    androidx.compose.animation.AnimatedVisibility(
                        visible = topOpen,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 78.dp),
                        enter = scaleIn(spring(0.80f, 460f), initialScale = 0.28f, transformOrigin = TransformOrigin(0.90f, 0.96f)) +
                            fadeIn(tween(150)) + slideInVertically(spring(0.82f, 440f)) { (it * 0.22f).toInt() },
                        exit = scaleOut(tween(160), targetScale = 0.28f, transformOrigin = TransformOrigin(0.90f, 0.96f)) +
                            fadeOut(tween(120)) + slideOutVertically(tween(160)) { (it * 0.22f).toInt() }
                    ) {
                        UserFontScale {
                            ObsidianControlCenter(
                                drawers, onOpenMultiframeSettings, onOpenFilmSimSettings, ::openAspectPanel,
                                diagnostics = {
                                    closeDrawers()
                                    diagnosticsOpen = true
                                },
                                maxSheetHeight = controlCenterHeight
                            )
                        }
                    }
                    androidx.compose.animation.AnimatedVisibility(
                        visible = diagnosticsOpen,
                        modifier = Modifier.align(Alignment.TopCenter),
                        enter = scaleIn(spring(0.82f, 460f), initialScale = 0.92f, transformOrigin = TransformOrigin(0.5f, 0f)) +
                            fadeIn(tween(150)) + slideInVertically(spring(0.84f, 440f)) { -it / 6 },
                        exit = scaleOut(tween(150), targetScale = 0.94f, transformOrigin = TransformOrigin(0.5f, 0f)) +
                            fadeOut(tween(120)) + slideOutVertically(tween(150)) { -it / 8 }
                    ) {
                        UserFontScale {
                            ObsidianDiagnosticsSheet(
                                state = state,
                                multiframeEnabled = state.experimentalMultiframeEnabled,
                                maxSheetHeight = controlCenterHeight,
                                onClose = { diagnosticsOpen = false }
                            )
                        }
                    }
                }

                // Floating top bar: sits over transparent full-bleed wide ratios with a subtle scrim,
                // or over the clean black top band for standard ratios.
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(CaptureDimens.TopBarHeight)
                        .zIndex(10f)
                        .then(
                            if (bleedsTopBar) Modifier.background(
                                Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.36f), Color.Transparent))
                            ) else Modifier
                        )
                        .pointerInput(Unit) { detectTapGestures(onTap = {}) }
                        .onGloballyPositioned { topBarBottom.floatValue = it.positionInRoot().y + it.size.height }
                ) {
                    if (!minimal) ObsidianBar(
                        state, quick, dispatch, onQuickEvent, !blocked, onOpenSettings,
                        onStrip = openInlineStrip
                    )
                }
            }
            if (gallery) com.rawr.camera.ui.gallery.GalleryReviewSheet(
                latest = latestImageUri,
                thumbnailBounds = thumbnailBounds,
                changed = onGalleryChanged
            ) { gallery = false }
            with(this@BoxWithConstraints) {
                ObsidianTooltipBanner(
                    state = tooltipState,
                    modifier = Modifier
                        .align(if (topOpen || diagnosticsOpen) Alignment.BottomCenter else Alignment.TopCenter)
                        .padding(
                            top = if (topOpen || diagnosticsOpen) 0.dp else CaptureDimens.TopBarHeight + 10.dp,
                            bottom = if (topOpen || diagnosticsOpen) 28.dp else 0.dp,
                            start = 16.dp,
                            end = 16.dp
                        )
                        .zIndex(100f)
                )
            }
        }
    }
}

private fun PhotoAspect.bleedsBehindTopBar(): Boolean =
    this == PhotoAspect.FullScreen || this == PhotoAspect.Scope || this == PhotoAspect.XPan

private fun Modifier.viewfinderFrame(
    aspect: PhotoAspect,
    maxW: Dp,
    maxH: Dp
): Modifier {
    // Native (4:3), 5:4, and 1:1 share ONE stable 3:4 SurfaceView (zero Vulkan swapchain rebuilds,
    // zero jumping, zero detached scopes, clean balanced framing above ObsidianDeck).
    // 3:2 and 16:9 use exact full-width top-aligned boxes (zero top black bars, zero pillarbox).
    // Full, 2.39, and XPan share ONE stable fillMaxSize() SurfaceView (handled by bleedsBehindTopBar).
    val ratio = when (aspect) {
        PhotoAspect.Native, PhotoAspect.FiveFour, PhotoAspect.Square -> 3f / 4f
        PhotoAspect.ThreeTwo -> 2f / 3f
        PhotoAspect.SixteenNine -> 9f / 16f
        PhotoAspect.FullScreen, PhotoAspect.Scope, PhotoAspect.XPan -> return this.fillMaxSize()
    }
    val fitW = minOf(maxW, maxH * ratio)
    return this.width(fitW).aspectRatio(ratio)
}
