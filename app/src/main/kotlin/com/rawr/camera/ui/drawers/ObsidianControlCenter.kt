package com.rawr.camera.ui.drawers

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rawr.camera.architecture.*
import com.rawr.camera.model.*
import com.rawr.camera.settings.model.SelfTimer
import com.rawr.camera.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val tabs = listOf(DrawerPage.Tools, DrawerPage.Exposure, DrawerPage.Image, DrawerPage.Mem, DrawerPage.Customize)

@Composable
internal fun ObsidianControlCenter(
    c: DrawerContext, multiframe: () -> Unit, film: () -> Unit, aspect: () -> Unit,
    diagnostics: () -> Unit = {},
    maxSheetHeight: Dp = 400.dp
) {
    val pager = rememberPagerState { tabs.size }
    val scope = rememberCoroutineScope()
    val reveal = remember { Animatable(1f) }
    var navigation by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var undo by remember { mutableStateOf<ControlArrangement?>(null) }
    var warmed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(220)
        warmed = true
    }
    val smoothOut = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
    val shape = RoundedCornerShape(PrismRadius.Xl)
    Column(
        Modifier.padding(horizontal = PrismSpace.Sm, vertical = PrismSpace.Xs).widthIn(max = 540.dp).fillMaxWidth()
            .height(maxSheetHeight)
            .testTag("obsidian_control_center")
            .background(PrismSurface.Sheet, shape)
            .border(width = PrismBorder.Width, brush = PrismBorder.Sheet, shape = shape)
            .clip(shape).padding(PrismSpace.Md),
        verticalArrangement = Arrangement.spacedBy(PrismSpace.Sm)
    ) {
        Row(
            Modifier.fillMaxWidth().verticalSwipe(down = false, onSwipe = c.onClose),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.weight(1f)) {
                DrawerTabs(tabs, pager.currentPage) { target ->
                    // Tab taps jump straight to their page so glass bounds stay fixed and responsive.
                    navigation?.cancel()
                    navigation = scope.launch {
                        pager.scrollToPage(target)
                        reveal.snapTo(.78f)
                        reveal.animateTo(1f, tween(115, easing = smoothOut))
                    }
                }
            }
            Box(
                modifier = Modifier
                    .size(PrismSize.ControlSm)
                    .background(PrismSurface.Plate, PrismRadius.Full)
                    .border(width = PrismBorder.Width, brush = PrismBorder.Subtle, shape = PrismRadius.Full)
                    .clip(PrismRadius.Full)
                    .testTag(CaptureTestTags.panelItem("close_drawer"))
                    .holdDetail("Close", "Return to the camera without changing your settings.")
                    .clickable(onClick = c.onClose),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Close,
                    "Close controls",
                    tint = PrismSurface.InkPrimary,
                    modifier = Modifier.size(PrismSize.IconSm)
                )
            }
        }
        // Capped fixed-height sheet: every tab scrolls vertically inside this viewport without resizing
        // the glass surface or invalidating its optical shader cache during tab switches.
        HorizontalPager(
            state = pager,
            key = { tabs[it].id },
            beyondViewportPageCount = if (warmed) 1 else 0,
            verticalAlignment = Alignment.Top,
            pageSpacing = 16.dp,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val fadePx = PrismSpace.Xl.toPx()
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.Black, Color.Transparent),
                            startY = size.height - fadePx,
                            endY = size.height
                        ),
                        blendMode = BlendMode.DstIn
                    )
                }
        ) { index ->
            Column(
                Modifier.fillMaxSize().then(
                    if (reveal.value < 0.999f) Modifier.graphicsLayer {
                        alpha = reveal.value
                        translationY = (1f - alpha) * PrismSpace.Xs.toPx()
                    } else Modifier
                ).verticalScroll(rememberScrollState()).testTag("center_" + tabs[index].id)
                    .padding(top = PrismSpace.Xxs, bottom = PrismSpace.Lg),
                verticalArrangement = Arrangement.spacedBy(PrismSpace.Xs)
            ) {
                when (val tab = tabs[index]) {
                    DrawerPage.Tools -> QuickHub(c, multiframe, film, aspect, diagnostics)
                    DrawerPage.Customize -> Appearance(c, undo) { undo = it }
                    DrawerPage.Image -> {
                        DrawerPageContent(tab, c)
                        c.quick.localTone?.let { tone ->
                            SegmentedRow("local_tone", "Local tone", listOf("Off", "On"), if (tone.on) 1 else 0,
                                !c.quick.locked, hintDetail = "Adjust contrast locally using the active look.") {
                                c.onQuickEvent(CaptureQuickEvent.SetLocalTone(it == 1))
                            }
                        }
                        val lens = c.state.selectedLensId
                        val dcp = c.quick.dcps.firstOrNull { it.lensId == lens }
                        val profiles = dcp?.profiles.orEmpty()
                        val names = listOf("Camera default") + profiles.map { it.name }
                        var expanded by remember(lens) { mutableStateOf(false) }
                        val selected = profiles.indexOfFirst { it.file == dcp?.selectedFile } + 1
                        QuickTile("dcp", "DCP profile", Modifier.fillMaxWidth(), showsChoice = true, enabled = !c.quick.locked,
                            detail = if (profiles.isEmpty()) "No imported profiles" else names[selected],
                            hintDetail = "Choose lens color calibration. Import profiles under Lens settings.") {
                            expanded = !expanded
                        }
                        if (expanded) names.forEachIndexed { i, name ->
                            QuickTile("dcp_$i", name, Modifier.fillMaxWidth(), active = selected == i,
                                hintDetail = "Apply this color profile to the active lens.") {
                                c.onQuickEvent(CaptureQuickEvent.SelectDcp(lens, profiles.getOrNull(i - 1)?.file))
                                expanded = false
                            }
                        }
                    }
                    else -> DrawerPageContent(tab, c)
                }
            }
        }
        Box(
            Modifier.fillMaxWidth().padding(top = PrismSpace.Xs).verticalSwipe(down = false, onSwipe = c.onClose),
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.size(width = PrismSpace.Xl, height = PrismSpace.Xxs).background(PrismBorder.GrabHandle, PrismRadius.Full))
        }
    }
}

@Composable
private fun QuickHub(
    c: DrawerContext,
    multiframe: () -> Unit,
    film: () -> Unit,
    aspect: () -> Unit,
    diagnostics: () -> Unit
) {
    val s = c.state
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        QuickTile("multiframe", "Multiframe", Modifier.weight(1f), active = s.experimentalMultiframeEnabled,
            detail = s.multiframeAlgorithm.label, showsChoice = true,
            onChoice = { c.onClose(); multiframe() },
            hintDetail = "Tap to toggle merging. Tap the arrow to choose the merge engine.") { c.dispatch(ToggleMultiframe) }
        QuickTile("film_sim", "Film Sim", Modifier.weight(1f), active = s.filmSimEnabled,
            detail = if (s.filmSimEnabled) "On" else "Off", hintDetail = "Switch film simulation processing on or off.") { c.dispatch(ToggleFilmSim) }
    }
    val delays = SelfTimer.entries
    SegmentedRow("timer", "Timer", delays.map { it.label.replace(" ", "") }, s.selfTimer.ordinal, true,
        hintDetail = "Delay capture after pressing the shutter.") { c.dispatch(SetCaptureSelfTimer(delays[it])) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val level = c.quick.levelMeterEnabled
        QuickTile("level", "Level", Modifier.weight(1f), active = level, detail = if (level) "On" else "Off",
            hintDetail = "Show the horizon guide to keep the camera straight.") { c.onQuickEvent(CaptureQuickEvent.SetLevelMeter(!level)) }
        QuickTile("aspect", "Aspect ratio", Modifier.weight(1f), showsChoice = true,
            hintDetail = "Choose the framing crop for your photos.", onClick = aspect)
    }
    DrawerPageContent(DrawerPage.Tools, c)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        QuickTile("merge_settings", "Merge settings", Modifier.weight(1f), showsChoice = true,
            hintDetail = "Choose Rexture and other multiframe options.") { c.onClose(); multiframe() }
        QuickTile("film_settings", "Film settings", Modifier.weight(1f),
            hintDetail = "Configure film stock and paper response.") { c.onClose(); film() }
    }
    QuickTile(
        "diagnostics", "HAL & ZSL Diagnostics", Modifier.fillMaxWidth(),
        detail = s.capabilities.cameraProfileId.ifBlank { "Live telemetry" },
        hintDetail = "Inspect active camera IDs, RAW dimensions, FPS, AF state, and live ZSL burst ring buffer."
    ) { c.onClose(); diagnostics() }
}

@Composable
private fun Appearance(c: DrawerContext, undo: ControlArrangement?, rememberUndo: (ControlArrangement?) -> Unit) {
    val a = c.quick.arrangement
    fun apply(next: ControlArrangement) {
        rememberUndo(a)
        c.onQuickEvent(CaptureQuickEvent.SetArrangement(next))
    }
    SegmentedRow("viewfinder_hud", "HUD", listOf("Off", "On"), if (a.viewfinderHud) 1 else 0, !a.minimal,
        hintDetail = "Display live exposure information above the viewfinder.") { apply(a.copy(viewfinderHud = it == 1)) }
    SegmentedRow("lens_labels", "Lens labels", listOf("Zoom", "mm"), if (a.focalLengthLabels) 1 else 0, true,
        hintDetail = "Show zoom ratios or 35 mm equivalent focal lengths.") { apply(a.copy(focalLengthLabels = it == 1)) }
    SegmentedRow("photo_dial", "Photo dial", PhotoDialMode.entries.map { it.label }, a.photoDialMode.ordinal, true,
        hintDetail = "Choose what the quick micrometer dial controls in Photo mode.") {
        apply(a.copy(photoDialMode = PhotoDialMode.entries[it]))
    }
    SegmentedRow("group_lenses", "Lenses", listOf("Grouped", "Separate"), if (a.groupLenses) 0 else 1, true,
        hintDetail = "Group resolution variants under their physical lens.") { apply(a.copy(groupLenses = it == 0)) }
    SegmentedRow("glow_style", "Glow", GlowStyle.entries.map { it.label }, a.glowStyle.ordinal, true,
        hintDetail = "Select the intensity of the accent around active controls.") { apply(a.copy(glowStyle = GlowStyle.entries[it])) }
    val stops = a.gradient
    var selectedStop by remember { mutableIntStateOf(0) }
    val index = selectedStop.coerceIn(0, stops.lastIndex.coerceAtLeast(0))
    SegmentedRow("accent_mode", "Colors", listOf("Solid", "2 stops", "3 stops"),
        if (stops.isEmpty()) 0 else stops.size - 1, true,
        hintDetail = "Use a single accent or choose a color for each end and the center.") { mode ->
        val start = stops.firstOrNull() ?: a.glow.takeUnless { it == GlowColor.Prism } ?: GlowColor.Violet
        val end = stops.lastOrNull() ?: if (start == GlowColor.Sky) GlowColor.Rose else GlowColor.Sky
        selectedStop = 0
        apply(a.copy(glow = start, gradient = when (mode) {
            1 -> listOf(start, end)
            2 -> listOf(start, stops.getOrNull(1)?.takeIf { stops.size == 3 } ?: GlowColor.Rose, end)
            else -> emptyList()
        }))
    }
    if (stops.isNotEmpty()) {
        Box(Modifier.fillMaxWidth().height(PrismSpace.Xs).background(prismTrackBrush(), PrismRadius.Full))
        Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.Xs)) {
            stops.forEachIndexed { i, stop ->
                QuickTile("stop_$i", "${i + 1} · ${stop.label}", Modifier.weight(1f), active = i == index,
                    hintDetail = "Choose a swatch below to change this color.") { selectedStop = i }
            }
        }
    }
    GlowColorRow(stops.getOrNull(index) ?: a.glow) { color ->
        if (stops.isEmpty() || color == GlowColor.Prism) {
            apply(a.copy(glow = color, gradient = emptyList()))
        } else {
            val colors = stops.toMutableList().apply { set(index, color) }.toList()
            apply(a.copy(glow = colors.first(), gradient = colors))
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        QuickTile("reset", "Reset", Modifier.weight(1f), hintDetail = "Restore default lens labels, grouping, HUD and colors.") {
            val d = ControlArrangement()
            apply(a.copy(viewfinderHud = d.viewfinderHud, focalLengthLabels = d.focalLengthLabels,
                groupLenses = d.groupLenses, glow = d.glow, gradient = emptyList(), glowStyle = d.glowStyle, minimal = false))
        }
        QuickTile("undo", "Undo", Modifier.weight(1f), enabled = undo != null, hintDetail = "Reverse your last appearance change.") {
            if (undo != null) {
                c.onQuickEvent(CaptureQuickEvent.SetArrangement(undo))
                rememberUndo(null)
            }
        }
    }
}
