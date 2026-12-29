package com.rawr.camera.ui.drawers

import com.rawr.camera.ui.GlassStyle
import com.rawr.camera.ui.glass
import com.rawr.camera.ui.LocalGlass
import com.rawr.camera.ui.captureClickable
import com.rawr.camera.ui.holdDetail

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ScrollState
import com.rawr.camera.model.ControlSlot
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import com.rawr.camera.ui.TrayFontScaleCap
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.ui.unit.Density
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.dp
import com.rawr.camera.architecture.*
import com.rawr.camera.model.*
import com.rawr.camera.settings.model.AntiFlicker
import com.rawr.camera.settings.model.HighlightProtection
import com.rawr.camera.settings.model.RawrAeSpeed
import com.rawr.camera.settings.model.RawrBalance
import com.rawr.camera.settings.model.RawrDigitalGain
import com.rawr.camera.settings.model.RawrShutterLimit
import com.rawr.camera.settings.model.RawrMetering
import com.rawr.camera.settings.model.RawrNightLook
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.rawr.camera.ui.CaptureButton
import com.rawr.camera.ui.CaptureColors
import com.rawr.camera.ui.CaptureTestTags
import com.rawr.camera.ui.CaptureText
import com.rawr.camera.ui.GlassSelectedBorder
import com.rawr.camera.ui.GlassSelectedFill
import com.rawr.camera.ui.GlassTileBorder
import com.rawr.camera.ui.LabelColor
import com.rawr.camera.ui.MutedLabelColor
import com.rawr.camera.ui.TileColor
import com.rawr.camera.ui.TileShape
import com.rawr.camera.ui.controls.DrawerBaseHeight
import com.rawr.camera.ui.controls.whiteBalanceChoices
import com.rawr.camera.ui.verticalSwipe

@Composable
internal fun PanelShell(
    title: String,
    tag: String,
    onClose: () -> Unit,
    modifier: Modifier,
    /** Null for a floating palette; a drawer squares the edge it comes in from and swipes back out that way. */
    edge: DrawerEdge? = null,
    closeTag: String = CaptureTestTags.panelItem("close_${tag.substringAfterLast('_')}"),
    handle: (@Composable () -> Unit)? = null,
    titleContent: @Composable () -> Unit = { CaptureText(title, size = 15, modifier = Modifier.padding(start = 2.dp)) },
    content: @Composable ColumnScope.() -> Unit
) {
    val top = if (edge == DrawerEdge.Top) 0.dp else 22.dp
    val bottom = if (edge == DrawerEdge.Bottom) 0.dp else 22.dp
    val shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
    Column(
        modifier.testTag(tag).glass(shape, LocalGlass.current, style = GlassStyle.Frosted, dock = true, elevation = 10.dp)
            .pointerInput(Unit) { detectTapGestures(onTap = {}) }
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        handle?.invoke()
        Row(
            Modifier.fillMaxWidth().then(
                if (edge != null) Modifier.verticalSwipe(down = edge == DrawerEdge.Bottom, onSwipe = onClose) else Modifier
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(Modifier.weight(1f)) { titleContent() }
            CaptureButton(
                tag = closeTag,
                description = "Close ${title.lowercase()}",
                modifier = Modifier
                    .size(38.dp)
                    .background(TileColor, CircleShape)
                    .border(0.75.dp, GlassTileBorder, CircleShape)
                    .holdDetail("Close", "Dismiss the current panel or drawer."),
                onClick = onClose
            ) {
                Icon(Icons.Outlined.Close, null, Modifier.size(17.dp), tint = LabelColor)
            }
        }
        content()
    }
}

/** What the drawer pages need from the screen. */
internal class DrawerContext(
    val state: CaptureUiState,
    val dispatch: CaptureDispatch,
    val quick: ViewfinderQuickState,
    val onQuickEvent: (CaptureQuickEvent) -> Unit,
    val videoLocked: Boolean,
    val renderProfiles: RenderProfileQuickState,
    val onSelectRenderProfile: (RenderProfileSelection) -> Unit,
    val filmQuick: FilmSimQuickState?,
    val onFilmEvent: (CaptureFilmEvent) -> Unit,
    /** Hold in the Look page: true while the preview shows the look without the user's changes. */
    val onCompareLook: (Boolean) -> Unit,
    val onSelectExposureMode: (ExposureMode) -> Unit,
    val onOpenMonitoring: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onOpenRenderer: () -> Unit,
    /** Opens Rextone on the look in use. */
    val onOpenRextone: () -> Unit = {},
    /** The slot picked in the Customize page, if any. */
    val editSlot: ControlSlot?,
    val onEditSlot: (ControlSlot?) -> Unit,
    val onClose: () -> Unit,
    /** Undo and redo for the look's controls, kept while the drawer is closed. */
    val lookHistory: LookHistory,
    /** The MEM places and what applies them. */
    val mem: MemSession
) {
    /** Look and Customize are locked while recording, so a drawer with nothing else in it has nothing to offer. */
    fun usable(pages: List<DrawerPage>): Boolean =
        pages.any { (it != DrawerPage.Look && it != DrawerPage.Customize) || !videoLocked }
}

/** How long after a drawer opens its Customize page is built, when the user has not gone there: after the slide. */
private const val CustomizeBuildDelayMs = 300L

/** Height of the bottom drawer, and of the Look page wherever it sits: the shutter controls it covers. */
internal val LookPageHeight = DrawerBaseHeight

/** The shell around a drawer's page: its padding, the handle, the tab row and the page dots. */
internal val BottomDrawerChrome = 16.dp + 20.dp + 48.dp + 18.dp

/**
 * The bottom drawer is taller than the controls it covers: tall enough for the Look page's deepest look with its
 * actions row (and a little more), which also lifts every cell off the screen's bottom edge and shows more rows of
 * the scrolling pages.
 */
internal val BottomDrawerHeight = BottomDrawerChrome + LookPageFullContentHeight + 24.dp


/** The user can drag the bottom drawer between the height of the controls it covers and most of the screen. */
internal val BottomDrawerMinHeight = LookPageHeight

/** What the drag handle of a resizable drawer tells the screen. */
internal class DrawerResize(val onDrag: (Dp) -> Unit, val onEnd: () -> Unit, val onReset: () -> Unit)

/** The grip at the top of the bottom drawer: drag it up for a taller drawer and down for a shorter one. */
@Composable
private fun DrawerHandle(resize: DrawerResize) {
    val density = LocalDensity.current
    // The gesture outlives recompositions, so it reaches the screen's callbacks through this.
    val latest by androidx.compose.runtime.rememberUpdatedState(resize)
    Box(
        Modifier.fillMaxWidth().height(20.dp).testTag(CaptureTestTags.BOTTOM_DRAWER_HANDLE)
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { latest.onReset() }) }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = { latest.onEnd() }, onDragCancel = { latest.onEnd() },
                    onVerticalDrag = { change, dy -> change.consume(); latest.onDrag(with(density) { dy.toDp() }) }
                )
            }
            .semantics { contentDescription = "Drawer height. Drag to resize, double tap to reset." },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(width = 40.dp, height = 4.dp).background(MutedLabelColor, RoundedCornerShape(2.dp)))
    }
}

/** The tab strip of a drawer: one tab per page; [activePage] is the index of the page showing. */
@Composable
internal fun DrawerTabs(pages: List<DrawerPage>, activePage: Int, onPage: (Int) -> Unit) {
    // Tabs are navigation chips: the tray's font cap applies, and a strip that still does not fit scrolls sideways.
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, minOf(density.fontScale, TrayFontScaleCap))) {
        val scroll = rememberScrollState()
        // Keep the active tab in view, which matters for the last one (Customize) on a narrow screen.
        LaunchedEffect(activePage, scroll.maxValue) {
            if (activePage == pages.lastIndex) scroll.animateScrollTo(scroll.maxValue)
            else if (activePage == 0) scroll.animateScrollTo(0)
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
            val tabShape = RoundedCornerShape(13.dp)
            pages.forEachIndexed { index, page ->
                val active = index == activePage
                val title = if (page == DrawerPage.Tools) "Quick" else page.label
                CaptureButton(
                    tag = CaptureTestTags.panelItem("page_${page.id}"),
                    description = "$title page",
                    active = active,
                    role = Role.Tab,
                    modifier = Modifier
                        .height(36.dp)
                        .widthIn(min = 40.dp)
                        .then(
                            if (active) Modifier
                                .background(GlassSelectedFill, tabShape)
                                .border(0.8.dp, GlassSelectedBorder, tabShape)
                            else Modifier
                                .background(Color.White.copy(alpha = 0.05f), tabShape)
                                .border(0.6.dp, Color.White.copy(alpha = 0.12f), tabShape)
                        )
                        .holdDetail(page.label, drawerPageHint(page)),
                    onClick = { onPage(index) }
                ) {
                    CaptureText(
                        title, if (active) LabelColor else MutedLabelColor,
                        modifier = Modifier.padding(horizontal = 5.dp), size = 12, emphasized = active
                    )
                }
            }
        }
    }
}

/**
 * One of the two capture drawers, holding the pages the user put in it. Several pages get tabs and swipe
 * sideways; a drawer with only the Look page is the Look editor itself. The top drawer is as tall as its tallest
 * page, so swiping never resizes it; the bottom drawer is the height of the controls it covers.
 */
@Composable
internal fun CaptureDrawer(
    edge: DrawerEdge,
    pages: List<DrawerPage>,
    context: DrawerContext,
    initialPage: DrawerPage?,
    onPageChange: (DrawerPage) -> Unit,
    modifier: Modifier,
    /** How much taller than the other pages the Customize page may grow: it is a long list, and the tray below stays in view. */
    customizeExtra: Dp = 0.dp,
    /** The tallest the drawer may be while another page shows; the Customize page adds [customizeExtra] to it. */
    maxHeight: Dp = Dp.Unspecified,
    /** Told how far the drawer has swiped to the Customize page (0..1), so the screen under it can move in step. */
    customizeProgress: androidx.compose.runtime.MutableFloatState? = null,
    /**
     * Where the drawer keeps the height of its tallest page between openings. With it known the drawer opens on the page
     * showing and builds the others once it has slid in; the first opening builds them all to measure them.
     */
    heights: MutableMap<String, Int>? = null,
    /** The bottom drawer's drag handle, when the screen lets the user resize it. */
    resize: DrawerResize? = null
) {
    if (pages == listOf(DrawerPage.Look)) {
        LookPage(context, embedded = false, modifier = modifier.then(if (edge == DrawerEdge.Top) Modifier.height(LookPageHeight) else Modifier))
        return
    }
    val start = pages.indexOf(initialPage).coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = start) { pages.size }
    val scope = rememberCoroutineScope()
    LaunchedEffect(pager, pages) { snapshotFlow { pager.settledPage }.collect { pages.getOrNull(it)?.let(onPageChange) } }
    val title = if (edge == DrawerEdge.Top) "Top drawer" else "Bottom drawer"
    val fixedHeight = edge == DrawerEdge.Bottom
    // Swiping to Customize grows the drawer, swiping back shrinks it, in step with the finger.
    val customizeAt = pages.indexOf(DrawerPage.Customize)
    val grow = when {
        fixedHeight || customizeAt < 0 -> 0f
        pages.size == 1 -> 1f
        else -> (pager.currentPage + pager.currentPageOffsetFraction - (customizeAt - 1)).coerceIn(0f, 1f)
    }
    if (customizeProgress != null) {
        SideEffect { customizeProgress.floatValue = grow }
        DisposableEffect(Unit) { onDispose { customizeProgress.floatValue = 0f } }
    }
    PanelShell(
        title,
        if (edge == DrawerEdge.Top) CaptureTestTags.TOP_DRAWER else CaptureTestTags.BOTTOM_DRAWER,
        context.onClose,
        if (maxHeight.isSpecified) modifier.heightIn(max = maxHeight + customizeExtra * grow) else modifier,
        edge = edge,
        closeTag = CaptureTestTags.panelItem(if (edge == DrawerEdge.Top) "close_drawer" else "close_bottom_drawer"),
        handle = if (edge == DrawerEdge.Bottom && resize != null) { { DrawerHandle(resize) } } else null,
        titleContent = {
            DrawerTabs(
                pages = pages,
                activePage = pager.targetPage,
                onPage = { index ->
                    // Settled pages are reported when the scroll ends; a tab tap is known at once, which lets the
                    // Customize page start editing as the drawer scrolls to it.
                    pages.getOrNull(index)?.let(onPageChange)
                    scope.launch { pager.animateScrollToPage(index) }
                }
            )
        }
    ) {
        val density = LocalDensity.current
        val heightKey = "${pages.joinToString { it.id }}@${density.density}x${density.fontScale}"
        var tallest by remember { mutableIntStateOf(if (fixedHeight) 0 else heights?.get(heightKey) ?: 0) }
        // The other pages are only needed to measure the drawer, so once that is known they wait for the slide to end.
        var othersBuilt by remember { mutableStateOf(tallest == 0) }
        LaunchedEffect(Unit) { if (!othersBuilt) { delay(CustomizeBuildDelayMs); othersBuilt = true } }
        val noteHeight = { size: Int ->
            if (!fixedHeight && size > tallest) {
                tallest = size
                heights?.put(heightKey, size)
            }
        }
        HorizontalPager(
            pager,
            Modifier.fillMaxWidth().then(
                when {
                    fixedHeight -> Modifier.weight(1f)
                    tallest > 0 -> Modifier.weight(1f, fill = false).height(with(density) { tallest.toDp() } + customizeExtra * grow)
                    else -> Modifier.weight(1f, fill = false)
                }
            ),
            // Keyed by page, so moving a page into this drawer does not slide the one being looked at out from under it.
            key = { pages.getOrNull(it)?.id ?: it },
            beyondViewportPageCount = if (othersBuilt) pages.lastIndex else 0,
            verticalAlignment = Alignment.Top
        ) { index ->
            val page = pages[index]
            if (page == DrawerPage.Customize) {
                // The editor scrolls inside itself and fills the height the other pages set, so it never resizes the
                // drawer; with nothing else to measure (the other pages moved away) it takes a fixed height.
                Column(
                    Modifier.fillMaxWidth().testTag(CaptureTestTags.EDIT_PANEL)
                        .then(if (tallest > 0 || fixedHeight) Modifier.fillMaxHeight() else Modifier.height(280.dp + customizeExtra))
                        .verticalScroll(remember(context.editSlot) { ScrollState(0) }),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // The longest page to build, and it never sets the drawer's height, so it is built once the drawer has
                    // finished sliding open (or as soon as it is asked for) instead of in the frame that opens it.
                    var built by remember { mutableStateOf(false) }
                    val wanted = pager.targetPage == index
                    LaunchedEffect(wanted) { if (!wanted) delay(CustomizeBuildDelayMs); built = true }
                    if (built || wanted) CustomizeContent(
                        context.state.captureMode, context.quick.arrangement, context.editSlot,
                        onChange = { context.onQuickEvent(CaptureQuickEvent.SetArrangement(it)) },
                        onDeselect = { context.onEditSlot(null) }
                    )
                }
            } else if (page == DrawerPage.Look) {
                // The Look editor does not scroll, so it gets the height all its rows need (the top drawer grows to it).
                LookPage(
                    context, embedded = true,
                    modifier = Modifier.fillMaxWidth().then(if (fixedHeight) Modifier.fillMaxHeight() else Modifier.height(LookPageFullContentHeight))
                        .onSizeChanged { noteHeight(it.height) }
                )
            } else {
                Column(
                    Modifier.fillMaxWidth().onSizeChanged { noteHeight(it.height) }
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) { DrawerPageContent(page, context) }
            }
        }
        PageDots(pages.size, pager.targetPage)
    }
}

@Composable
internal fun DrawerPageContent(page: DrawerPage, context: DrawerContext) {
    val state = context.state
    when (page) {
        DrawerPage.Exposure -> QuickExposurePage(
            state, context.dispatch, context.quick, context.onQuickEvent, context.onSelectExposureMode
        )
        DrawerPage.Image -> QuickImagePage(context.quick, context.onQuickEvent, photo = true)
        DrawerPage.Tools -> QuickToolsPage(
            state, context.dispatch, context.videoLocked, context.onOpenMonitoring, context.onOpenSettings,
            context.onOpenRenderer, context.onOpenRextone,
            minimal = context.quick.arrangement.minimal,
            onToggleMinimal = {
                context.onQuickEvent(CaptureQuickEvent.SetArrangement(context.quick.arrangement.copy(minimal = !context.quick.arrangement.minimal)))
            }
        )
        DrawerPage.Mem -> MemPage(context)
        DrawerPage.Look, DrawerPage.Customize -> Unit
    }
}

@Composable
private fun LookPage(context: DrawerContext, embedded: Boolean, modifier: Modifier) {
    LookControls(
        state = context.state,
        dispatch = context.dispatch,
        renderProfiles = context.renderProfiles.copy(locked = context.renderProfiles.locked || context.videoLocked),
        onSelectRenderProfile = context.onSelectRenderProfile,
        filmQuick = context.filmQuick,
        onFilmEvent = context.onFilmEvent,
        videoMode = context.state.captureMode == CaptureMode.Video,
        onCompare = context.onCompareLook,
        onClose = context.onClose,
        embedded = embedded,
        modifier = modifier,
        history = context.lookHistory,
        onOpenRextone = context.onOpenRextone
    )
}

/** The current page is a short bar, the others are dots; also tells you the drawer slides sideways. */
@Composable
private fun PageDots(count: Int, current: Int) {
    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp).testTag(CaptureTestTags.panelItem("page_dots"))
            .clearAndSetSemantics { },
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(count) { index ->
            val active = index == current
            val width by animateDpAsState(if (active) 14.dp else 4.dp, label = "pageDot")
            Box(
                Modifier.size(width = width, height = 4.dp)
                    .background(if (active) CaptureColors.Accent else Color.White.copy(alpha = 0.28f), RoundedCornerShape(2.dp))
            )
        }
    }
}

@Composable
private fun QuickExposurePage(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    quick: ViewfinderQuickState,
    onQuickEvent: (CaptureQuickEvent) -> Unit,
    onSelectExposureMode: (ExposureMode) -> Unit
) {
    // Every row is always present, only dimmed when it does not apply, so nothing here changes the drawer's height.
    // Direct choice of the exposure mode the tray button only cycles through.
    val modes = listOf(ExposureMode.Auto, ExposureMode.Manual, ExposureMode.ShutterPriority, ExposureMode.IsoPriority)
    SegmentedRow(
        "mode", "Mode", listOf("Auto", "Manual", "Shutter", "ISO"), modes.indexOf(state.exposureControl.mode), true,
        optionEnabled = { modes[it] in state.capabilities.supportedExposureModes },
        hintDetail = "Switch between full Auto, full Manual, Shutter Priority, or ISO Priority exposure."
    ) { onSelectExposureMode(modes[it]) }
    SegmentedRow(
        "ae_mode", "AE mode", listOf("Prism RAW", "Device"), if (quick.rawrAeEnabled) 0 else 1, !quick.locked,
        hintDetail = "Choose Prism RAW's custom raw-preserving AE engine or Android's built-in hardware AE."
    ) { if ((it == 0) != quick.rawrAeEnabled) onQuickEvent(CaptureQuickEvent.ToggleRawrAe) }
    // Each auto exposure shows its own settings, the same ones as Settings > Auto Exposure. The pager keeps the
    // height of the tallest state, so switching never resizes the drawer.
    if (quick.rawrAeEnabled) RawrAeRows(quick, onQuickEvent) else DeviceAeRows(quick, onQuickEvent)
    SegmentedRow(
        "anti_flicker", "Anti-flicker", AntiFlicker.entries.map { it.label }, quick.antiFlicker.ordinal, !quick.locked,
        hintDetail = "Snap shutter speeds to 50 Hz or 60 Hz mains intervals to eliminate LED/fluorescent banding."
    ) { onQuickEvent(CaptureQuickEvent.SetAntiFlicker(AntiFlicker.entries[it])) }
    // Photo: the flash for stills (auto and on fire it for one fresh frame, torch keeps the LED lit so merge keeps
    // working). Video: the torch. A lens without a flash ignores both.
    val flashModes = com.rawr.camera.settings.model.FlashMode.entries
    SegmentedRow(
        "flash", "Flash", flashModes.map { it.label }, state.flashMode.ordinal, true,
        hintDetail = "Cycle stills flash between Off, Auto, On, or continuous Torch."
    ) { dispatch(SetFlashMode(flashModes[it])) }
}

@Composable
private fun RawrAeRows(quick: ViewfinderQuickState, onQuickEvent: (CaptureQuickEvent) -> Unit) {
    val ae = quick.rawrAe
    val enabled = !quick.locked
    fun set(value: com.rawr.camera.settings.model.RawrAeSettings) = onQuickEvent(CaptureQuickEvent.SetRawrAe(value))
    SegmentedRow(
        "metering", "Metering", listOf("Matrix", "Centre", "Avg", "HL", "E+.5", "E+1"), ae.metering.ordinal, enabled,
        hintDetail = "How Prism AE weights brightness across the frame: full scene, center bias, average, highlight-safe, or Auto-ETTR."
    ) { onQuickEvent(CaptureQuickEvent.SetMetering(RawrMetering.entries[it])) }
    SegmentedRow(
        "night_look", "Night look", RawrNightLook.entries.map { it.label }, ae.nightLook.ordinal, enabled,
        hintDetail = "Low-light exposure target controlling whether night scenes preserve natural dark mood or lift shadows."
    ) { set(ae.copy(nightLook = RawrNightLook.entries[it])) }
    ScrubCell(
        tag = CaptureTestTags.panelItem("slowest_shutter"), label = "Slowest shutter",
        displayValue = RawrShutterLimit.label(RawrShutterLimit.positionOf(ae.maxShutterNs)),
        value = RawrShutterLimit.positionOf(ae.maxShutterNs).toFloat(), defaultValue = 0f,
        minimum = 0f, maximum = RawrShutterLimit.MAX_POSITION.toFloat(), step = 1f, enabled = enabled,
        onScrub = { set(ae.copy(maxShutterNs = RawrShutterLimit.nsAt(it.roundToInt()))) },
        onReset = { set(ae.copy(maxShutterNs = RawrShutterLimit.AUTO_NS)) },
        onFinished = {},
        modifier = Modifier.fillMaxWidth().holdDetail("Slowest Shutter", "Cap how long Auto Exposure can drag the shutter before raising ISO.")
    )
    SegmentedRow(
        "balance", "Shutter / ISO balance", RawrBalance.entries.map { it.label }, ae.balance.ordinal, enabled,
        stacked = true,
        hintDetail = "Bias Auto Exposure toward faster shutter speeds or lower ISO noise."
    ) { set(ae.copy(balance = RawrBalance.entries[it])) }
    SegmentedRow(
        "digital_gain", "Digital gain",
        RawrDigitalGain.entries.map { it.label.removeSuffix(" EV").replace("Maximum", "Max") },
        ae.digitalGain.ordinal, enabled, stacked = true,
        hintDetail = "Maximum digital brightness boost allowed after analog sensor ISO saturates."
    ) { set(ae.copy(digitalGain = RawrDigitalGain.entries[it])) }
    SegmentedRow(
        "adaptation", "Adaptation speed", RawrAeSpeed.entries.map { it.label }, ae.speed.ordinal, enabled,
        hintDetail = "How quickly Auto Exposure responds to sudden lighting changes."
    ) { set(ae.copy(speed = RawrAeSpeed.entries[it])) }
}

@Composable
private fun DeviceAeRows(quick: ViewfinderQuickState, onQuickEvent: (CaptureQuickEvent) -> Unit) {
    val device = quick.deviceAe
    val enabled = !quick.locked
    // Optimistic until probed so a supporting camera never flashes disabled.
    val hardware = com.rawr.camera.settings.ui.LocalLensHardware.current
    val prioritySupported by produceState(true, hardware) { value = hardware.aePrioritySupported() }
    val capabilities = remember { com.rawr.camera.settings.model.SettingsCatalog.capabilities() }
    val fps = capabilities.autoMinFpsChoices
    val gains = capabilities.maxPostGainChoices
    SegmentedRow(
        "min_fps", "Auto minimum FPS", fps.map { it.label.removeSuffix(" fps") },
        fps.indexOfFirst { it.id == device.autoMinFpsId }, enabled, stacked = true,
        hintDetail = "Lowest sensor frame rate device AE may use in dim light, capping longest auto shutter speed."
    ) { onQuickEvent(CaptureQuickEvent.SetAutoMinFps(fps[it].id)) }
    SegmentedRow(
        "boost_limit", "Boost limit", gains.map { it.label }, gains.indexOfFirst { it.id == device.maxPostGainId }, enabled,
        hintDetail = "Maximum post-raw brightness boost Android camera HAL may apply."
    ) { onQuickEvent(CaptureQuickEvent.SetMaxPostGain(gains[it].id)) }
    SegmentedRow(
        "above_limit", "Above the limit", HighlightProtection.entries.map { it.label },
        device.highlightProtection.ordinal, enabled && device.boostLimited,
        hintDetail = "Control how bright highlights are protected when exposure hits the boost limit."
    ) { onQuickEvent(CaptureQuickEvent.SetHighlightProtection(HighlightProtection.entries[it])) }
    SegmentedRow(
        "shutter_iso_lock", "Locking shutter / ISO", listOf("Priority", "Manual"),
        if (device.aePriorityDisabled || !prioritySupported) 1 else 0, enabled && prioritySupported,
        hintDetail = "Priority lets AE vary the unlocked axis when fixing only shutter or ISO; Manual freezes both."
    ) { onQuickEvent(CaptureQuickEvent.SetAePriorityDisabled(it == 1)) }
}

@Composable
private fun QuickImagePage(quick: ViewfinderQuickState, onQuickEvent: (CaptureQuickEvent) -> Unit, photo: Boolean) {
    val highlight = quick.highlight
    val tuning = highlight.mode == HighlightQuickMode.Opposed
    // The tuning sliders sit inside the Highlights card, so it is clear what they belong to.
    Column(
        Modifier.fillMaxWidth()
            .background(TileColor, TileShape)
            .border(0.75.dp, GlassTileBorder, TileShape)
    ) {
        SegmentedRow(
            "highlights", "Highlights", listOf("Off", "Prop", "Opposed"), highlight.mode.ordinal, !quick.locked,
            contained = true,
            hintDetail = "Recover clipped bright highlights proportionally or with opposing tone-curve rolloff."
        ) { onQuickEvent(CaptureQuickEvent.SetHighlightMode(HighlightQuickMode.entries[it])) }
        Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(1.dp).background(Color.White.copy(alpha = 0.10f)))
        // Same ranges and steps as the Settings sliders.
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val inner = Color.White.copy(alpha = 0.10f)
            ScrubCell(
                tag = CaptureTestTags.panelItem("highlight_threshold"), label = "Threshold",
                displayValue = "%.2f".format(java.util.Locale.US, highlight.threshold), value = highlight.threshold,
                defaultValue = HIGHLIGHT_THRESHOLD_DEFAULT, minimum = .5f, maximum = 2f, step = .05f,
                enabled = !quick.locked && tuning,
                onScrub = { onQuickEvent(CaptureQuickEvent.SetHighlightThreshold(it)) },
                onReset = { onQuickEvent(CaptureQuickEvent.SetHighlightThreshold(HIGHLIGHT_THRESHOLD_DEFAULT)) },
                onFinished = {},
                modifier = Modifier.weight(1f).holdDetail("Highlight Threshold", "Brightness point where opposed highlight compression starts rolling off."),
                container = inner
            )
            ScrubCell(
                tag = CaptureTestTags.panelItem("highlight_compression"), label = "Compression",
                displayValue = highlight.compression.toInt().toString(), value = highlight.compression,
                defaultValue = highlight.compressionDefault, minimum = 0f, maximum = 300f, step = 5f,
                enabled = !quick.locked && tuning,
                onScrub = { onQuickEvent(CaptureQuickEvent.SetHighlightCompression(it)) },
                onReset = { onQuickEvent(CaptureQuickEvent.SetHighlightCompression(highlight.compressionDefault)) },
                onFinished = {},
                modifier = Modifier.weight(1f).holdDetail("Highlight Compression", "Strength of highlight recovery above the threshold."),
                container = inner
            )
        }
    }
    // With the look engine on, Local tone is a switch in the look, not here.
    if (quick.localTone == null) {
        val ranges = com.rawr.camera.settings.model.AutoKeyExposure.entries
        SegmentedRow(
            "dynamic_range", "Dynamic range", listOf("Off", "Low", "Medium", "Strong"), quick.dynamicRange.ordinal, !quick.locked,
            hintDetail = "Adaptive local tone mapping to lift shadows without washing out contrast."
        ) { onQuickEvent(CaptureQuickEvent.SetDynamicRange(ranges[it])) }
    }
    val levels = com.rawr.camera.settings.model.CaptureSharpeningLevel.entries
    SegmentedRow(
        "sharpening", "Capture sharpening", listOf("Off", "Low", "Med", "Sharp", "Max"),
        quick.captureSharpening?.let { levels.indexOf(it) + 1 } ?: 0, !quick.locked && photo,
        hintDetail = "Fine micro-contrast and detail deconvolution applied during JPEG rendering."
    ) { onQuickEvent(CaptureQuickEvent.SetCaptureSharpening(if (it == 0) null else levels[it - 1])) }
    SegmentedRow(
        "denoise", "Denoise", listOf("Off", "On"), if (quick.denoise) 1 else 0, !quick.locked,
        hintDetail = "Toggle multi-frame and spatial chroma/luma noise reduction during processing."
    ) { onQuickEvent(CaptureQuickEvent.SetDenoise(it == 1)) }
}

@Composable
private fun QuickToolsPage(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    videoLocked: Boolean,
    onOpenMonitoring: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenRenderer: () -> Unit,
    onOpenRextone: () -> Unit,
    minimal: Boolean,
    onToggleMinimal: () -> Unit
) {
    val gridLabel = when (state.grid) {
        GridMode.Off -> "Off"
        GridMode.Thirds -> "3 × 3"
        GridMode.FourByFour -> "4 × 4"
        GridMode.Cross -> "Cross"
        GridMode.GoldenRatio -> "Phi"
        GridMode.Diagonals -> "Diag"
        GridMode.GoldenSpiral -> "Spiral"
    }
    val scopeLabel = when {
        ScopeType.Waveform in state.activeScopes -> "Waveform"
        ScopeType.Vectorscope in state.activeScopes -> "Vectorscope"
        else -> "Scopes off"
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        QuickTile(
            "grid", "Grid", Modifier.weight(1f), detail = gridLabel, showsChoice = true,
            hintDetail = "Cycle viewfinder composition overlays: Off, Rule of Thirds, 4×4, or Center Cross."
        ) {
            dispatch(SetCaptureGrid(GridMode.entries[(state.grid.ordinal + 1) % GridMode.entries.size]))
        }
        QuickTile(
            "monitor", "Monitoring", Modifier.weight(1f), detail = scopeLabel, showsChoice = true,
            hintDetail = "Open live Waveform, Vectorscope, Focus Peaking, Zebras, and False Color.",
            onClick = onOpenMonitoring
        )
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        QuickTile(
            "renderer", "Renderer", Modifier.weight(1f), enabled = !videoLocked,
            hintDetail = "Inspect or switch the active color & tone rendering pipeline.",
            onClick = onOpenRenderer
        )
        QuickTile(
            "settings", "Settings", Modifier.weight(1f), enabled = !videoLocked,
            hintDetail = "Open full camera, lens, storage, and sensor calibration settings.",
            onClick = onOpenSettings
        )
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        QuickTile(
            "minimal", "Minimal controls", Modifier.weight(1f), active = minimal,
            detail = if (minimal) "On" else "Off",
            hintDetail = "Hide extra viewfinder readouts and sliders for an unobstructed live frame.",
            onClick = onToggleMinimal
        )
        QuickTile("rextone", "Rextone Lab", Modifier.weight(1f), enabled = !videoLocked,
            hintDetail = "Edit the tone and color of your active look.", onClick = onOpenRextone)
    }
}

private fun drawerPageHint(page: DrawerPage): String = when (page) {
    DrawerPage.Exposure -> "Metering, Night look, Shutter/ISO balance, flash, and anti-flicker."
    DrawerPage.Image -> "Highlight protection, dynamic range, sharpening, and denoise."
    DrawerPage.Tools -> "Framing grids, live scopes, minimal UI toggle, and full settings."
    DrawerPage.Mem -> "Save and recall up to three complete exposure and look presets."
    DrawerPage.Look -> "Browse film presets and tune look highlights, color, and contrast."
    DrawerPage.Customize -> "Rearrange tray controls, drawer pages, glow accent, and screen layout."
}

/**
 * A label with its choices as one segmented row; the selected choice is lifted, the rest stay flat.
 * [stacked] puts the label above the choices so a long list gets the full width.
 */
@Composable
internal fun SegmentedRow(
    id: String,
    label: String,
    options: List<String>,
    selected: Int,
    enabled: Boolean,
    contained: Boolean = false,
    stacked: Boolean = false,
    labelWidth: androidx.compose.ui.unit.Dp = 96.dp,
    optionEnabled: (Int) -> Boolean = { true },
    /** What a screen reader says for each option, when the short text on screen is not enough. */
    optionDescriptions: List<String>? = null,
    hintTitle: String? = label,
    hintDetail: String? = null,
    onSelect: (Int) -> Unit
) {
    val choices: @Composable (Modifier) -> Unit = { modifier ->
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            options.forEachIndexed { index, option ->
                val active = index == selected
                val segShape = RoundedCornerShape(10.dp)
                CaptureButton(
                    tag = CaptureTestTags.panelItem("${id}_${option.lowercase().replace(Regex("[^a-z0-9]+"), "_")}"),
                    description = optionDescriptions?.getOrNull(index) ?: "$label $option",
                    active = active,
                    role = Role.RadioButton,
                    enabled = enabled && optionEnabled(index),
                    modifier = Modifier.weight(1f).heightIn(min = 36.dp)
                        .then(
                            if (active) Modifier
                                .background(GlassSelectedFill, segShape)
                                .border(0.8.dp, GlassSelectedBorder, segShape)
                            else Modifier
                        ),
                    onClick = { onSelect(index) }
                ) {
                    CaptureText(
                        option,
                        if (active) LabelColor else MutedLabelColor,
                        size = 11,
                        emphasized = active,
                        fit = true,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
        }
    }
    val useStacked = stacked || options.size >= 5 || label.length > 13 ||
        (options.size >= 4 && options.any { it.length >= 5 }) ||
        (options.size >= 3 && options.any { it.length >= 8 })
    val frame = Modifier.fillMaxWidth()
        .then(
            if (contained) Modifier
            else Modifier
                .background(TileColor, TileShape)
                .border(0.75.dp, GlassTileBorder, TileShape)
        )
        .then(if (hintTitle != null && hintDetail != null) Modifier.holdDetail(hintTitle, hintDetail) else Modifier)
        .alpha(if (enabled) 1f else .4f)
    if (useStacked) {
        Column(frame.padding(horizontal = 10.dp, vertical = 8.dp)) {
            CaptureText(
                label, MutedLabelColor,
                size = 11, maxLines = 1, emphasized = true, fit = true,
                modifier = Modifier.padding(start = 2.dp)
            )
            Spacer(Modifier.height(6.dp))
            choices(Modifier.fillMaxWidth())
        }
    } else {
        Row(
            frame.padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CaptureText(
                label, LabelColor,
                modifier = Modifier.width(maxOf(labelWidth, 104.dp)),
                size = 12, maxLines = 1, emphasized = true, fit = true
            )
            choices(Modifier.weight(1f))
        }
    }
}

@Composable
internal fun WhiteBalancePalette(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    onClose: () -> Unit,
    modifier: Modifier
) {
    PanelShell("White balance", CaptureTestTags.WB_PANEL, onClose, modifier) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 262.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Arms the next viewfinder tap to neutralise that area and switch to Manual, then closes the palette.
            QuickTile(
                "wb_pick", if (state.whiteBalancePickArmed) "Pick: tap the view" else "Pick neutral",
                Modifier.fillMaxWidth().holdDetail("Pick Neutral", "Arm neutral pipette, then tap any gray/white area on the viewfinder."),
                active = state.whiteBalancePickArmed, enabled = state.capabilities.manualWhiteBalanceSupported
            ) { dispatch(ToggleWhiteBalancePick) }
            for (row in whiteBalanceChoices(state.capabilities.supportedWhiteBalanceModes).chunked(2)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { mode ->
                        QuickTile(
                            "wb_mode_${mode.name}", mode.label,
                            Modifier.weight(1f).holdDetail("WB · ${mode.label}", "Apply ${mode.label} white balance preset."),
                            active = mode == state.whiteBalanceMode,
                            enabled = mode != WhiteBalanceMode.ManualTempTint || state.capabilities.manualWhiteBalanceSupported
                        ) {
                            dispatch(SetWhiteBalanceMode(mode))
                            onClose()
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** The aspect ratios of the current capture mode, grouped; a choice applies and closes the palette. */
@Composable
internal fun AspectPalette(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    onClose: () -> Unit,
    modifier: Modifier
) {
    class Choice(val id: String, val label: String, val group: String, val apply: () -> Unit)
    val choices = com.rawr.camera.model.PhotoAspect.entries.map { a ->
        Choice(a.id, a.shortLabel, a.group) { dispatch(com.rawr.camera.architecture.SetPhotoAspect(a)) }
    }
    val groups = com.rawr.camera.model.PhotoAspect.groups
    val selected = state.photoAspect.id
    PanelShell("Photo aspect ratio", CaptureTestTags.ASPECT_PANEL, onClose, modifier) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 262.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            for (group in groups) {
                val items = choices.filter { it.group == group }
                if (items.isEmpty()) continue
                CaptureText(group, MutedLabelColor, size = 11, modifier = Modifier.padding(start = 2.dp, top = 2.dp))
                for (row in items.chunked(3)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        row.forEach { choice ->
                            QuickTile(
                                "aspect_${choice.id}",
                                choice.label,
                                Modifier.weight(1f).holdDetail(
                                    "Aspect ${choice.label}",
                                    "Crop JPEG output aspect ratio to ${choice.label} (RAW DNG keeps full sensor)."
                                ),
                                active = choice.id == selected
                            ) {
                                choice.apply()
                                onClose()
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MonitoringPalette(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    onClose: () -> Unit,
    modifier: Modifier,
    quick: ViewfinderQuickState = ViewfinderQuickState(),
    onQuickEvent: (CaptureQuickEvent) -> Unit = {}
) {
    PanelShell("Monitoring", CaptureTestTags.MONITOR_PANEL, onClose, modifier) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // Scope and its style are one control: Off / Luma / RGB / Parade, so the style is never detached from the waveform.
            val waveformOn = ScopeType.Waveform in state.activeScopes
            SegmentedRow(
                "waveform", "Waveform", listOf("Off", "Luma", "RGB", "Parade"),
                if (!waveformOn) 0 else when (state.waveformMode) {
                    WaveformMode.Luma -> 1
                    WaveformMode.RgbOverlay -> 2
                    WaveformMode.RgbParade -> 3
                }, true,
                hintTitle = "Waveform Monitor",
                hintDetail = "Live luminance or RGB channel trace showing clipping and shadow headroom."
            ) { choice ->
                if ((choice != 0) != waveformOn) dispatch(ToggleScope(ScopeType.Waveform))
                val wanted = when (choice) {
                    2 -> WaveformMode.RgbOverlay
                    3 -> WaveformMode.RgbParade
                    else -> WaveformMode.Luma
                }
                if (choice != 0 && wanted != state.waveformMode) dispatch(SetWaveformMode(wanted))
            }
            SegmentedRow(
                "vectorscope", "Vectorscope", listOf("Off", "On"),
                if (ScopeType.Vectorscope in state.activeScopes) 1 else 0, true,
                hintDetail = "Circular chroma plot showing color hue accuracy and saturation balance."
            ) { choice ->
                if ((choice == 1) != (ScopeType.Vectorscope in state.activeScopes)) dispatch(ToggleScope(ScopeType.Vectorscope))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                QuickTile(
                    "peaking", "Peaking",
                    Modifier.weight(1f).holdDetail("Focus Peaking", "Highlight sharpest high-contrast in-focus edges live on the viewfinder."),
                    active = OverlayMode.Peaking in state.armedOverlays
                ) {
                    dispatch(ToggleOverlayArmed(OverlayMode.Peaking))
                }
                QuickTile(
                    "raw_highlights", "Raw highlights",
                    Modifier.weight(1f).holdDetail("RAW Highlights (Zebra)", "Stripe pixels clipping in the raw sensor channel before tone mapping."),
                    active = OverlayMode.RawHighlights in state.armedOverlays
                ) {
                    dispatch(ToggleOverlayArmed(OverlayMode.RawHighlights))
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                com.rawr.camera.settings.model.FocusPeakingColor.entries.forEach { pc ->
                    val activeColor = quick.focusPeakingColor == pc
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .then(
                                if (activeColor) Modifier
                                    .background(GlassSelectedFill, androidx.compose.foundation.shape.CircleShape)
                                    .border(0.9.dp, GlassSelectedBorder, androidx.compose.foundation.shape.CircleShape)
                                else Modifier
                                    .background(TileColor, androidx.compose.foundation.shape.CircleShape)
                                    .border(0.75.dp, GlassTileBorder, androidx.compose.foundation.shape.CircleShape)
                            )
                            .testTag("peaking_color_${pc.name.lowercase()}")
                            .holdDetail("Peaking ${pc.label}", "Switch focus peaking edge highlight color to ${pc.label}.")
                            .captureClickable(shape = androidx.compose.foundation.shape.CircleShape) {
                                onQuickEvent(CaptureQuickEvent.SetFocusPeakingColor(pc))
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                Modifier
                                    .size(8.dp)
                                    .background(Color(pc.argb), androidx.compose.foundation.shape.CircleShape)
                                    .border(0.5.dp, Color.Black.copy(alpha = 0.4f), androidx.compose.foundation.shape.CircleShape)
                            )
                            CaptureText(pc.label, Color.White, size = 10, emphasized = activeColor, maxLines = 1)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                QuickTile(
                    "tonemap_shadows", "Tonemap shadows",
                    Modifier.weight(1f).holdDetail("Shadow Clipping", "Highlight crushed shadow areas after tone mapping."),
                    active = OverlayMode.TonemapShadows in state.armedOverlays
                ) {
                    dispatch(ToggleOverlayArmed(OverlayMode.TonemapShadows))
                }
                QuickTile(
                    "false_color", "False color",
                    Modifier.weight(1f).holdDetail("False Color", "IRE luminance false-color exposure map across the preview."),
                    active = state.falseColorManual
                ) {
                    dispatch(ToggleFalseColor)
                }
            }
        }
    }
}

@Composable
internal fun QuickTile(
    id: String,
    label: String,
    modifier: Modifier = Modifier,
    active: Boolean? = null,
    enabled: Boolean = true,
    detail: String? = null,
    showsChoice: Boolean = false,
    onChoice: (() -> Unit)? = null,
    hintTitle: String? = label,
    hintDetail: String? = null,
    onClick: () -> Unit
) {
    val selected = active == true
    CaptureButton(
        tag = CaptureTestTags.panelItem(id),
        description = if (detail == null) label else "$label, $detail",
        active = active,
        enabled = enabled,
        modifier = modifier
            .heightIn(min = 50.dp)
            .then(
                if (selected) Modifier
                    .background(GlassSelectedFill, TileShape)
                    .border(0.9.dp, GlassSelectedBorder, TileShape)
                else Modifier
                    .background(TileColor, TileShape)
                    .border(0.75.dp, GlassTileBorder, TileShape)
            )
            .then(if (hintTitle != null && hintDetail != null) Modifier.holdDetail(hintTitle, hintDetail) else Modifier),
        onClick = onClick
    ) {
        Column(
            Modifier.align(Alignment.CenterStart).padding(start = 12.dp, end = if (onChoice != null) 48.dp else if (showsChoice) 22.dp else 12.dp, top = 8.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            CaptureText(label, if (enabled) LabelColor else MutedLabelColor, size = 12, maxLines = 1, emphasized = true, fit = true)
            if (detail != null) CaptureText(detail, MutedLabelColor, size = 11, maxLines = 2, fit = true,
                textAlign = androidx.compose.ui.text.style.TextAlign.Start)
        }
        if (onChoice != null) {
            CaptureButton(
                tag = CaptureTestTags.panelItem("${id}_options"),
                description = "$label options",
                modifier = Modifier.align(Alignment.CenterEnd).size(48.dp),
                enabled = enabled,
                onClick = onChoice
            ) { ChoiceChevron(enabled, Modifier.size(8.dp)) }
        } else if (showsChoice) {
            ChoiceChevron(enabled, Modifier.align(Alignment.CenterEnd).padding(end = 9.dp).size(8.dp))
        }
    }
}

@Composable
private fun ChoiceChevron(enabled: Boolean, modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val ink = LabelColor.copy(alpha = if (enabled) .68f else .32f)
        val left = androidx.compose.ui.geometry.Offset(0f, size.height * .3f)
        val mid = androidx.compose.ui.geometry.Offset(size.width / 2, size.height * .75f)
        drawLine(ink, left, mid, 1.3.dp.toPx())
        drawLine(ink, mid, left.copy(x = size.width), 1.3.dp.toPx())
    }
}

internal enum class SliderHaptic { None, Tick, Detent }

/**
 * Same feel as the strip scrubs: a soft tick roughly every 1/40th of the range (at least five steps), and a
 * firmer detent when the thumb lands on either end or on the default value.
 */
internal class SliderHapticGate(
    private val range: ClosedFloatingPointRange<Float>,
    steps: Int,
    private val default: Float,
    private var last: Float
) {
    private val span = range.endInclusive - range.start
    private val unit = span / (steps + 1)
    private val every = maxOf(unit * 5f, span / 40f)

    private fun near(a: Float, b: Float) = kotlin.math.abs(a - b) < unit * .01f

    /** After a reset from outside the slider, so the next move compares against the new value. */
    fun sync(value: Float) { last = value }

    fun onChange(value: Float): SliderHaptic {
        val landmark = near(value, range.start) || near(value, range.endInclusive) || near(value, default)
        return when {
            landmark && !near(value, last) -> { last = value; SliderHaptic.Detent }
            kotlin.math.abs(value - last) >= every -> { last = value; SliderHaptic.Tick }
            else -> SliderHaptic.None
        }
    }
}
