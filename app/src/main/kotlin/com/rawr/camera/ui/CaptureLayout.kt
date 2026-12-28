package com.rawr.camera.ui

import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility

import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.architecture.CaptureFilmEvent
import com.rawr.camera.architecture.CaptureQuickEvent
import com.rawr.camera.architecture.CloseFocusSelector
import com.rawr.camera.architecture.CloseTopBarPanels
import com.rawr.camera.architecture.SelectLens
import com.rawr.camera.architecture.SetCaptureMode
import com.rawr.camera.architecture.SetDigitalZoom
import com.rawr.camera.architecture.SetExposureMode
import com.rawr.camera.architecture.ToggleMonitorPanel
import com.rawr.camera.architecture.ToggleWhiteBalancePanel
import com.rawr.camera.architecture.ToggleAspectPanel
import com.rawr.camera.model.ViewfinderQuickState
import com.rawr.camera.model.CaptureMode
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.FilmSimQuickState
import com.rawr.camera.model.RenderProfileQuickState
import com.rawr.camera.model.physicalLensGroups
import com.rawr.camera.model.exposureOwners
import com.rawr.camera.model.separated
import kotlin.math.roundToInt
import com.rawr.camera.model.DrawerEdge
import com.rawr.camera.model.DrawerPage
import androidx.compose.ui.zIndex

import com.rawr.camera.ui.drawers.CaptureDrawer
import com.rawr.camera.ui.drawers.DrawerContext
import com.rawr.camera.ui.drawers.MemSession
import com.rawr.camera.ui.drawers.BottomDrawerHeight
import com.rawr.camera.ui.drawers.BottomDrawerMinHeight
import com.rawr.camera.ui.drawers.DrawerResize
import com.rawr.camera.ui.drawers.LookHistory

import com.rawr.camera.ui.viewfinder.CaptureViewfinder
/**
 * Single physical capture hierarchy for every device posture. The Activity remains
 * portrait-locked; orientation changes only content rotation, gesture interpretation,
 * pointer mapping, and deterministic scope slots.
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
    onIdlePowerSaveChanged: (Boolean) -> Unit = {}
) {
    LaunchedEffect(state.captureMode) {
        if (state.captureMode == CaptureMode.Video) dispatch(SetCaptureMode(CaptureMode.Photo))
    }
    // A wide crop (16:9 and beyond) leaves the 3:4 box mostly empty, so it takes the full-bleed box.
    val wideCrop = wideAspect(state.photoAspect.num, state.photoAspect.den)
    val arrangement = quick.arrangement
    val lensGroups = remember(state.capabilities.lenses, arrangement.groupLenses) {
        physicalLensGroups(state.capabilities.lenses).let { if (arrangement.groupLenses) it else it.separated() }
    }
    val minimal = arrangement.minimal
    var gallery by rememberSaveable { mutableStateOf(false) }
    val nightMeter = rememberNightMeter(state, !gallery, dispatch)
    var thumbnailBounds by remember { mutableStateOf<Rect?>(null) }
    var inlineStrip by remember { mutableStateOf<InlineStrip?>(null) }
    var zoomDialVisible by remember { mutableStateOf(false) }
    var zoomInteractTick by remember { mutableIntStateOf(0) }
    var diagnosticsOpen by remember { mutableStateOf(false) }
    var pro by rememberSaveable { mutableStateOf(false) }
    var looks by rememberSaveable { mutableStateOf(false) }
    var openEdge by remember { mutableStateOf<DrawerEdge?>(null) }
    var lastInteractionMs by remember { mutableLongStateOf(SystemClock.uptimeMillis()) }
    // Variants swap in for the lens rail; they are not a panel, so no scrim and the top bar stays live.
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
    LaunchedEffect(idleActive) {
        onIdlePowerSaveChanged(idleActive)
    }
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
        dispatch(if (whiteBalance) ToggleWhiteBalancePanel else ToggleMonitorPanel)
    }

    fun openAspectPanel() {
        closeDrawers()
        dispatch(ToggleAspectPanel)
    }

    BackHandler(panelVisible || lensPickerOpen || state.monitorPanelOpen || state.whiteBalancePanelOpen || state.aspectPanelOpen) {
        closeDrawers()
        dispatch(CloseTopBarPanels)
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
        if (resolved.lensId != state.selectedLensId) {
            dispatch(SelectLens(resolved.lensId))
        }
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
        onSelectExposureMode = { mode ->
            dispatch(SetExposureMode(mode))
        },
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
    val blocked = panelVisible || gallery
    val touchTracker = Modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.any { it.pressed }) {
                    lastInteractionMs = SystemClock.uptimeMillis()
                }
            }
        }
    }
    BoxWithConstraints(modifier.then(touchTracker)) {
        CompositionLocalProvider(LocalObsidianTooltip provides tooltipState) {
        val activePanel = state.focus.selectorOpen || state.whiteBalancePanelOpen || state.monitorPanelOpen || state.aspectPanelOpen
        BackHandler(looks && !blocked) { looks = false }
        fun chooseLens(id: String) {
            if (state.night == null) onQuickEvent(CaptureQuickEvent.PreferLensVariant(id))
            dispatch(SetDigitalZoom(1f))
            if (state.selectedLensId != id) dispatch(SelectLens(id))
            lensPickerOpen = false
        }
        val viewfinderMaxHeight = (maxHeight - CaptureDimens.TopBarHeight - 156.dp).coerceAtLeast(1.dp)
        val viewfinderWidth = minOf(maxWidth, viewfinderMaxHeight * .75f)
        val photoFrame = DpSize(viewfinderWidth, viewfinderWidth * 4f / 3f)
        val controlCenterHeight = ((maxHeight - CaptureDimens.TopBarHeight) * 0.54f).coerceIn(320.dp, 430.dp)
        // A little taller than the bottom drawer; longer pages scroll inside it.
        // The bottom drawer: its default height gives way on a short screen, never below the controls it covers, and
        // the user can drag it between that and most of the screen. A drag shows live; letting go keeps it.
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
            // Reads the state itself, not a height captured when this was composed: drag events outrun recomposition.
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
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            // Minimal keeps the bar's height so the viewfinder never moves.
            if (minimal) Spacer(Modifier.fillMaxWidth().height(CaptureDimens.TopBarHeight))
            else ObsidianBar(
                state, quick, dispatch, onQuickEvent, !blocked, onOpenSettings, ::chooseLens,
                onStrip = { next ->
                    zoomDialVisible = false
                    inlineStrip = next.takeUnless { it == inlineStrip }
                }
            )
            Box(Modifier.fillMaxWidth().weight(1f).clipToBounds().background(Color.Black)) {
                val bodySemantics = if (blocked) Modifier.semantics { hideFromAccessibility() } else Modifier
                Box(Modifier.fillMaxSize().then(bodySemantics)) {
                    CaptureViewfinder(
                        state = state,
                        dispatch = dispatch,
                        preview = preview,
                        modifier = Modifier.viewfinderFrame(wideCrop, viewfinderWidth).align(Alignment.TopCenter),
                        slotFrame = photoFrame,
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
                        onPinchEnd = { zoomInteractTick++ }
                    )
                    if (arrangement.viewfinderHud && !minimal && !gallery &&
                        !panelVisible && tooltipState.active == null
                    ) {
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
                    if (state.night != null) {
                        NightCaptureOverlay(state, nightMeter, Modifier.fillMaxSize().zIndex(3f))
                    }
                    val roomForExposure = viewfinderMaxHeight - photoFrame.height >= 68.dp
                    val isProOpen = pro && state.night == null
                    val stackBottomPad by androidx.compose.animation.core.animateDpAsState(
                        targetValue = when {
                            isProOpen -> 346.dp
                            roomForExposure && com.rawr.camera.model.ExposureParameter.Ev in state.exposureOwners() -> 266.dp
                            else -> 212.dp
                        },
                        animationSpec = tween(190),
                        label = "quickStackPad"
                    )
                    if (!minimal && !panelVisible && !looks && !zoomDialVisible) {
                        ObsidianQuickStack(
                            state = state,
                            profiles = renderProfiles,
                            onMonitor = { openViewfinderPanel(false) },
                            onLooks = { looks = true },
                            onAspect = { openAspectPanel() },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 10.dp, bottom = stackBottomPad)
                                .zIndex(5f)
                        )
                    }
                        ObsidianDeck(
                            state, dispatch, lensGroups, quick.lensVariants, lensPickerOpen,
                            { lensPickerOpen = it }, ::chooseLens, onOpenLensSettings,
                            isProOpen, { next ->
                                if (!state.nightHolding && state.selfTimerRemainingMs == null) {
                                    if (state.night != null) dispatch(com.rawr.camera.architecture.SetNightMode(false))
                                    pro = next
                                }
                            }, nightMeter, looks, { looks = it }, activePanel,
                            renderProfiles, onSelectRenderProfile, latestImageUri,
                            { gallery = true }, onOpenRextone, { openDrawer(DrawerEdge.Top) },
                            roomForExposure = roomForExposure,
                            focalLengthLabels = arrangement.focalLengthLabels,
                            groupLenses = arrangement.groupLenses,
                            onThumbnailBounds = { thumbnailBounds = it },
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
                            modifier = Modifier.align(Alignment.BottomCenter).zIndex(4f)
                        )
                }
                LaunchedEffect(blocked, minimal, state.selectedLensId, state.captureMode) {
                    inlineStrip = null
                }
                inlineStrip?.takeUnless { blocked || minimal }?.let { strip ->
                    androidx.activity.compose.BackHandler { inlineStrip = null }
                    Box(Modifier.matchParentSize().zIndex(8f)) {
                        Box(Modifier.matchParentSize().captureClickable(shape = RectangleShape, onClick = { inlineStrip = null }))
                        HudOptionStrip(strip, state, quick, dispatch, onQuickEvent) { inlineStrip = null }
                    }
                }
                if (topOpen || diagnosticsOpen) {
                    Box(
                        Modifier.matchParentSize().background(Color.Black.copy(alpha = .22f))
                            .verticalSwipe(false) { closeDrawers() }
                            .captureClickable(
                                shape = RectangleShape,
                                onClick = { closeDrawers() }
                            )
                            .testTag(CaptureTestTags.panelItem("panel_scrim"))
                            .semantics { contentDescription = "Close capture panel" }
                    )
                }
                if (comparingLook) {
                    // So it is obvious the preview is showing the look without your changes.
                    Box(Modifier.align(Alignment.TopCenter).padding(top = 12.dp).testTag(CaptureTestTags.panelItem("look_compare_badge"))
                        .background(Color.Black.copy(alpha = .62f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) { CaptureText("Before", LabelColor, size = 12, emphasized = true, overPreview = true) }
                }
                if (bottomOpen) {
                    // Like the top drawer's scrim, but clear, so the look being edited stays visible: a tap or a
                    // swipe down anywhere above the drawer closes it.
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
                        enter = slideInVertically(tween(220)) { it },
                        exit = slideOutVertically(tween(220)) { it }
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
                androidx.compose.animation.AnimatedVisibility(
                    visible = topOpen,
                    modifier = Modifier.align(Alignment.TopCenter),
                    enter = androidx.compose.animation.fadeIn(tween(145)) + slideInVertically(tween(210)) { -it / 5 },
                    exit = androidx.compose.animation.fadeOut(tween(120)) + slideOutVertically(tween(160)) { -it / 6 }
                ) {
                    UserFontScale {
                        com.rawr.camera.ui.drawers.ObsidianControlCenter(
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
                    enter = androidx.compose.animation.fadeIn(tween(145)) + slideInVertically(tween(210)) { -it / 5 },
                    exit = androidx.compose.animation.fadeOut(tween(120)) + slideOutVertically(tween(160)) { -it / 6 }
                ) {
                    UserFontScale {
                        com.rawr.camera.ui.drawers.ObsidianDiagnosticsSheet(
                            state = state,
                            multiframeEnabled = state.experimentalMultiframeEnabled,
                            maxSheetHeight = controlCenterHeight,
                            onClose = { diagnosticsOpen = false }
                        )
                    }
                }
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

/**
 * Viewfinder box for the current mode. The Activity is portrait-locked, so a
 * landscape 16:9 recording presents as a 9:16 box; Open Gate matches the ~4:3
 * sensor and uses exactly the photo box.
 *
 * 16:9 boxes are full-bleed width and may run taller than the remaining space
 * (unbounded height, never scaled down); the overflow draws behind the shutter
 * cluster. Native presentation is aspect-fit and the idle preview is cropped
 * to the exact record rect, so the box fills with no bars and framing never
 * jumps at record start. No image work happens here — only box sizing.
 */
/** True for a crop at least as wide as 16:9; 0:0 is the uncropped frame. */
private fun wideAspect(num: Int, den: Int): Boolean = den > 0 && num * 9 >= den * 16

private fun Modifier.viewfinderFrame(videoBleed: Boolean, photoWidth: Dp): Modifier = if (videoBleed) {
    this.fillMaxWidth()
        .wrapContentHeight(Alignment.Top, unbounded = true)
        .aspectRatio(9f / 16f)
} else {
    this.width(photoWidth).aspectRatio(3f / 4f)
}
