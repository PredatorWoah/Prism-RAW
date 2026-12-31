package com.rawr.camera.ui

import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.graphics.TransformOrigin

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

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
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.rounded.Tune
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
    onIdlePowerSaveChanged: (Boolean) -> Unit = {},
    focusStackState: com.rawr.camera.macrostack.FocusStackState = com.rawr.camera.macrostack.FocusStackState.Idle,
    onStartFocusStack: (com.rawr.camera.macrostack.FocusStackPlan) -> Unit = {},
    onCancelFocusStack: () -> Unit = {},
    onDismissFocusStackStatus: () -> Unit = {}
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
    // Move openInlineStrip below tooltipState? No, remove early declaration and use safe inline handler below.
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
    var stackMode by rememberSaveable { mutableStateOf(false) }
    var stackPlan by remember { mutableStateOf(com.rawr.camera.macrostack.FocusStackPlan()) }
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
        glassCamera?.heavySheetOpen = topOpen || diagnosticsOpen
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
    LaunchedEffect(mfScrubbing, mfLastTick, quick.mfLoupe, pro, state.focus.mode, state.selectedLensId, state.night != null) {
        if (!pro || state.night != null || state.focus.mode != com.rawr.camera.model.FocusMode.Mf ||
            quick.mfLoupe == com.rawr.camera.settings.model.MfLoupeMode.Off
        ) {
            mfLoupeActive = false
            return@LaunchedEffect
        }
        if (mfScrubbing) {
            mfLoupeActive = true
            // Safety ceiling if a drag gesture is interrupted by the OS without firing end/cancel.
            // mfLastTick is a LaunchedEffect key, so active dragging keeps resetting this timeout.
            kotlinx.coroutines.delay(3_500L)
            mfScrubbing = false
            mfLoupeActive = false
        } else if (mfLoupeActive) {
            kotlinx.coroutines.delay(650L)
            mfLoupeActive = false
        }
    }
    LaunchedEffect(mfLoupeActive, quick.mfLoupe) {
        val factor = if (mfLoupeActive && quick.mfLoupe != com.rawr.camera.settings.model.MfLoupeMode.Off) {
            quick.mfLoupe.factor
        } else 1f
        onQuickEvent(CaptureQuickEvent.SetPreviewMagnification(factor))
    }
    DisposableEffect(Unit) {
        onDispose {
            latestOnQuickEvent(CaptureQuickEvent.SetPreviewMagnification(1f))
        }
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
    val stackShooting = focusStackState is com.rawr.camera.macrostack.FocusStackState.Shooting
    val blocked = panelVisible || gallery || stackShooting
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
    LaunchedEffect(state.selectedLensId, pro, state.night != null, state.portraitAperture != null, looks, activePanel) {
        lensPickerOpen = false
    }
        BackHandler(looks && !blocked) { looks = false }
        fun chooseLens(id: String) {
            if (state.night == null) onQuickEvent(CaptureQuickEvent.PreferLensVariant(id))
            dispatch(SetDigitalZoom(1f))
            if (state.selectedLensId != id) dispatch(SelectLens(id))
            lensPickerOpen = false
        }
        // Measure occlusion instead of intercepting drags that open the lower drawer.
        val bayTop = remember { mutableFloatStateOf(Float.POSITIVE_INFINITY) }
        val telemetryBarHeight = PrismSize.TelemetryBar
        val maxFullWidthReserve = (maxHeight - CaptureDimens.TopBarHeight - telemetryBarHeight - maxWidth * (4f / 3f)).coerceAtLeast(160.dp)
        val bayReserveHeight = if (wideCrop) 0.dp else minOf(224.dp, maxFullWidthReserve)
        val viewfinderMaxHeight = (maxHeight - CaptureDimens.TopBarHeight - telemetryBarHeight - bayReserveHeight).coerceAtLeast(1.dp)
        val viewfinderWidth = minOf(maxWidth, if (wideCrop) maxWidth else viewfinderMaxHeight * .75f)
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
        val openInlineStrip: (InlineStrip, Float) -> Unit = { next, anchor ->
            tooltipState.dismiss()
            zoomDialVisible = false
            if (inlineStrip == next) {
                inlineStrip = null
            } else {
                looks = false
                lastInlineStrip = next
                stripAnchorX = anchor
                inlineStrip = next
            }
        }
        val smoothOut = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
        Column(Modifier.fillMaxSize().cameraBodySurface(), horizontalAlignment = Alignment.CenterHorizontally) {
            // Minimal keeps the bar's height so the viewfinder never moves.
            if (minimal) Spacer(Modifier.fillMaxWidth().height(CaptureDimens.TopBarHeight))
            else ObsidianBar(
                state, quick, dispatch, onQuickEvent, !blocked, onOpenSettings,
                onStrip = openInlineStrip
            )
            // Above-frame Dynamic-Island Telemetry & Quick Instrument Strip (zero overlap on viewfinder!).
            if (!minimal && !gallery) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(telemetryBarHeight)
                        .cameraBodySurface()
                        .padding(horizontal = PrismSpace.Sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val showQuickChips = !activePanel && !looks && !panelVisible
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(PrismSpace.Xs)
                    ) {
                        if (showQuickChips) {
                            val aspectActive = state.aspectPanelOpen || state.photoAspect != com.rawr.camera.model.PhotoAspect.Native
                            Box(
                                modifier = Modifier
                                    .height(PrismSize.ChipSm)
                                    .background(PrismSurface.Well, PrismRadius.Full)
                                    .border(
                                        width = PrismBorder.Width,
                                        brush = if (aspectActive) PrismBorder.active(CaptureColors.Accent) else PrismBorder.Subtle,
                                        shape = PrismRadius.Full
                                    )
                                    .clip(PrismRadius.Full)
                                    .testTag("obsidian_aspect")
                                    .semantics { contentDescription = "Aspect ratio" }
                                    .clickable(role = Role.Button) { openAspectPanel() }
                                    .padding(horizontal = PrismSpace.Xs),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = state.photoAspect.shortLabel.uppercase(),
                                    color = if (state.aspectPanelOpen) CaptureColors.Accent else PrismSurface.InkSecondary,
                                    style = PrismType.Micro,
                                    maxLines = 1
                                )
                            }
                            ObsidianHighlightChip(quick, onQuickEvent, !blocked && !quick.locked, onStrip = openInlineStrip, compact = true)
                        }
                    }
                    if (arrangement.viewfinderHud && !panelVisible && tooltipState.active == null) {
                        ObsidianHudPill(
                            state = state,
                            modifier = Modifier.weight(1f, fill = false).padding(horizontal = PrismSpace.Xs)
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    if (showQuickChips) {
                        val monActive = state.monitorPanelOpen || state.activeScopes.isNotEmpty() || state.armedOverlays.isNotEmpty()
                        Box(
                            modifier = Modifier
                                .size(PrismSize.ControlSm)
                                .background(PrismSurface.Well, PrismRadius.Full)
                                .border(
                                    width = PrismBorder.Width,
                                    brush = if (monActive) PrismBorder.active(CaptureColors.Accent) else PrismBorder.Subtle,
                                    shape = PrismRadius.Full
                                )
                                .clip(PrismRadius.Full)
                                .holdDetail("Monitoring Tools", "Toggle Waveform, Vectorscope, Focus Peaking, False Color & Zebra clipping aids.")
                                .testTag("obsidian_monitor")
                                .semantics { contentDescription = "Monitoring and overlays" }
                                .clickable(role = Role.Button) { openViewfinderPanel(false) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = if (monActive) CaptureColors.Accent else PrismSurface.InkPrimary,
                                modifier = Modifier.size(PrismSize.IconSm)
                            )
                        }
                    } else {
                        Spacer(Modifier.size(PrismSize.ControlSm))
                    }
                }
            } else {
                Spacer(Modifier.fillMaxWidth().height(telemetryBarHeight))
            }
            Box(Modifier.fillMaxWidth().weight(1f).clipToBounds().cameraBodySurface(darkTint = Color.Black.copy(alpha = 0.28f))) {
                val bodySemantics = if (blocked) Modifier.semantics { hideFromAccessibility() } else Modifier
                Box(Modifier.fillMaxSize().then(bodySemantics)) {
                    CaptureViewfinder(
                        state = state,
                        dispatch = dispatch,
                        preview = preview,
                        modifier = Modifier.viewfinderFrame(state.photoAspect, wideCrop, viewfinderWidth).align(Alignment.TopCenter),
                        slotFrame = photoFrame,
                        bayTop = { bayTop.floatValue },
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
                    if (mfLoupeActive && quick.mfLoupe != com.rawr.camera.settings.model.MfLoupeMode.Off && !gallery && !panelVisible) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 52.dp)
                                .zIndex(6f)
                                .glass(androidx.compose.foundation.shape.CircleShape, style = GlassStyle.Frosted, selected = true, dock = true)
                                .testTag("mf_loupe_badge")
                                .captureClickable(shape = androidx.compose.foundation.shape.CircleShape) {
                                    val next = if (quick.mfLoupe == com.rawr.camera.settings.model.MfLoupeMode.X2) {
                                        com.rawr.camera.settings.model.MfLoupeMode.X4
                                    } else com.rawr.camera.settings.model.MfLoupeMode.X2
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
                    val roomForExposure = true
                    val isProOpen = pro && state.night == null
                    if (looks && !gallery && !panelVisible) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .zIndex(4f)
                                .pointerInput(Unit) {
                                    detectTapGestures(onTap = { looks = false })
                                }
                        )
                    }
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .zIndex(if (looks) 6f else 4f)
                    ) {
                        // Compact Pop-Up 3D Film-Stock Drum floating above the Lower Machined Bay!
                        MacroStackStatusBanner(
                            stackState = focusStackState,
                            onCancel = onCancelFocusStack,
                            onDismiss = onDismissFocusStackStatus,
                            modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = PrismSpace.Xs)
                        )
                        AnimatedVisibility(
                            visible = looks && !panelVisible,
                            enter = scaleIn(
                                spring(dampingRatio = 0.78f, stiffness = 440f),
                                initialScale = 0.30f,
                                transformOrigin = TransformOrigin(0.86f, 1.0f)
                            ) + slideInVertically(spring(dampingRatio = 0.80f, stiffness = 440f)) { (it * 0.32f).toInt() } +
                                fadeIn(tween(150, easing = smoothOut)),
                            exit = scaleOut(
                                tween(180, easing = smoothOut),
                                targetScale = 0.28f,
                                transformOrigin = TransformOrigin(0.86f, 1.0f)
                            ) + slideOutVertically(tween(180, easing = smoothOut)) { (it * 0.34f).toInt() } +
                                fadeOut(tween(130, easing = smoothOut)),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = PrismSpace.Sm, vertical = PrismSpace.Xs)
                        ) {
                            ObsidianLooks(renderProfiles, onSelectRenderProfile) { looks = false }
                        }
                        ObsidianDeck(
                            state, dispatch, lensGroups, quick.lensVariants, lensPickerOpen,
                            { lensPickerOpen = it }, ::chooseLens, onOpenLensSettings,
                            isProOpen, { next ->
                                if (!state.nightHolding && state.selfTimerRemainingMs == null) {
                                    if (state.night != null) dispatch(com.rawr.camera.architecture.SetNightMode(false))
                                    if (state.portraitAperture != null) dispatch(com.rawr.camera.architecture.SetPortrait(null))
                                    pro = next
                                }
                            }, nightMeter, looks, {
                                if (it) inlineStrip = null
                                looks = it
                            }, activePanel,
                            renderProfiles, latestImageUri,
                            { gallery = true }, onOpenRextone, { openDrawer(DrawerEdge.Top) },
                            roomForExposure = roomForExposure,
                            wideCrop = wideCrop,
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
                            onMfScrubbingChanged = {
                                mfScrubbing = it
                                if (it) mfLastTick++
                            },
                            photoDialMode = arrangement.photoDialMode,
                            onCyclePhotoDialMode = {
                                val next = when (arrangement.photoDialMode) {
                                    com.rawr.camera.model.PhotoDialMode.Ev -> com.rawr.camera.model.PhotoDialMode.Zoom
                                    com.rawr.camera.model.PhotoDialMode.Zoom -> com.rawr.camera.model.PhotoDialMode.Off
                                    com.rawr.camera.model.PhotoDialMode.Off -> com.rawr.camera.model.PhotoDialMode.Ev
                                }
                                onQuickEvent(CaptureQuickEvent.SetArrangement(arrangement.copy(photoDialMode = next)))
                            },
                            stackMode = stackMode,
                            onSetStackMode = { next ->
                                stackMode = next
                                if (next && state.capabilities.manualFocus.supported &&
                                    state.focus.mode != com.rawr.camera.model.FocusMode.Mf
                                ) {
                                    dispatch(com.rawr.camera.architecture.SetFocusMode(com.rawr.camera.model.FocusMode.Mf))
                                }
                            },
                            stackPlan = stackPlan,
                            onStackPlanChange = { next -> stackPlan = next },
                            onTriggerStack = { onStartFocusStack(stackPlan) },
                            onToggleResolution = {
                                if (state.night == null && state.portraitAperture == null) {
                                    openInlineStrip(InlineStrip.Resolution, 0.5f)
                                }
                            },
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
                        spring(dampingRatio = 0.78f, stiffness = 460f),
                        initialScale = 0.28f,
                        transformOrigin = TransformOrigin(stripAnchorX, 0f)
                    ) + slideInVertically(spring(dampingRatio = 0.80f, stiffness = 460f)) { -(it * 0.45f).toInt() } +
                        fadeIn(tween(150, easing = smoothOut)),
                    exit = scaleOut(
                        tween(180, easing = smoothOut),
                        targetScale = 0.28f,
                        transformOrigin = TransformOrigin(stripAnchorX, 0f)
                    ) + slideOutVertically(tween(180, easing = smoothOut)) { -(it * 0.45f).toInt() } +
                        fadeOut(tween(130, easing = smoothOut))
                ) {
                    HudOptionStrip(lastInlineStrip, state, quick, dispatch, onQuickEvent, ::chooseLens) { inlineStrip = null }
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
                    Box(Modifier.align(Alignment.TopCenter).padding(top = PrismSpace.Sm).testTag(CaptureTestTags.panelItem("look_compare_badge"))
                        .background(Color.Black.copy(alpha = .64f), RoundedCornerShape(PrismRadius.Md))
                        .padding(horizontal = PrismSpace.Sm, vertical = PrismSpace.Xs)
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

private fun Modifier.viewfinderFrame(
    aspect: com.rawr.camera.model.PhotoAspect,
    videoBleed: Boolean,
    photoWidth: Dp
): Modifier = when {
    aspect == com.rawr.camera.model.PhotoAspect.FullScreen -> this.fillMaxSize()
    videoBleed -> this.fillMaxWidth()
        .wrapContentHeight(Alignment.Top, unbounded = true)
        .aspectRatio(9f / 16f)
    else -> this.width(photoWidth).aspectRatio(3f / 4f)
}
