package com.rawr.camera.settings.ui

import com.rawr.camera.i18n.tr
import com.rawr.camera.ui.LocalObsidianTooltip
import com.rawr.camera.ui.ObsidianTooltipBanner
import com.rawr.camera.ui.ObsidianTooltipState
import com.rawr.camera.ui.holdDetail
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.sp
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import com.rawr.camera.ui.palette
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.automirrored.rounded.ArrowBack
import com.rawr.camera.ui.icons.rounded.*
import com.rawr.camera.settings.architecture.*
import com.rawr.camera.settings.model.*

@Composable
fun SettingsRoute(
    controller: SettingsController,
    onExitSettings: () -> Unit,
    onImportLut: (String?) -> Unit = {},
    onImportGpuDriver: () -> Unit = {},
    onPickSaveDirectory: () -> Unit = {},
    onExportDiagnosticsBundle: () -> Unit = {},
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    onRequestSaveNotificationPermission: () -> Unit = {},
    lensHardware: LensHardware = LensHardware.None
) {
    val state by controller.state.collectAsStateWithLifecycle()
    val haptics = rememberSettingsHaptics()
    val palette = state.values.controlArrangement.palette()
    CompositionLocalProvider(
        com.rawr.camera.ui.LocalPalette provides palette,
        com.rawr.camera.ui.LocalCaptureAccent provides palette.accent,
        LocalSettingsHaptics provides haptics, LocalLensHardware provides lensHardware
    ) {
        com.rawr.camera.ui.CaptureTheme {
            SettingsScreen(
                state = state,
                dispatch = controller::dispatch,
                onExitSettings = onExitSettings,
                onImportLut = onImportLut,
                onImportGpuDriver = onImportGpuDriver,
                onPickSaveDirectory = onPickSaveDirectory,
                onExportDiagnosticsBundle = onExportDiagnosticsBundle,
                onExportBackup = onExportBackup,
                onImportBackup = onImportBackup,
                onRequestSaveNotificationPermission = onRequestSaveNotificationPermission
            )
        }
    }
}

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    dispatch: SettingsDispatch,
    modifier: Modifier = Modifier,
    handleBack: Boolean = true,
    embedded: Boolean = false,
    onExitSettings: () -> Unit = {},
    onImportLut: (String?) -> Unit = {},
    onImportGpuDriver: () -> Unit = {},
    onPickSaveDirectory: () -> Unit = {},
    onExportDiagnosticsBundle: () -> Unit = {},
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    onRequestSaveNotificationPermission: () -> Unit = {}
) {
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    var bank by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    var searchQuery by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf("") }

    val navigateUp = {
        if (state.presentation.destination == SettingsDestination.Home) {
            if (searchQuery.isNotEmpty()) searchQuery = "" else onExitSettings()
        } else {
            dispatch.invoke(NavigateBack)
        }
    }

    // One hierarchy for toolbar Up and Android system/predictive Back.
    BackHandler(enabled = handleBack && state.presentation.pendingReset == null, onBack = navigateUp)

    val isRextone = (state.presentation.destination as? SettingsDestination.Section)?.section == SettingsSection.Rextone
    val statusTop = if (embedded) 0.dp else WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = if (embedded) 0.dp else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val topBarContentHeight = 56.dp
    val topInset = if (isRextone) 0.dp else statusTop + topBarContentHeight
    val backdrop = remember { SettingsBackdrop() }
    val scrollMemory = remember { SettingsScrollMemory() }
    val highlight = remember { SettingsHighlight() }
    val tooltipState = remember { ObsidianTooltipState() }
    val entrance = remember { Animatable(0.96f) }
    LaunchedEffect(Unit) {
        entrance.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 460f))
    }
    val smoothOut = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }

    CompositionLocalProvider(
        LocalSettingsBackdrop provides backdrop,
        LocalSettingsTopBarInset provides topInset,
        LocalSettingsScrollSession provides
            SettingsScrollSession(settingsDestinationKey(state.presentation.destination), scrollMemory),
        LocalSettingsHighlight provides highlight,
        LocalObsidianTooltip provides tooltipState
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color(0xFF08090B))
                .graphicsLayer {
                    scaleX = entrance.value
                    scaleY = entrance.value
                    alpha = ((entrance.value - 0.92f) / 0.08f).coerceIn(0f, 1f)
                }
        ) {
            AnimatedContent(
                targetState = state.presentation.destination,
                contentKey = ::settingsDestinationKey,
                transitionSpec = {
                    val isHome = targetState == SettingsDestination.Home
                    val enter = (if (isHome) {
                        slideInHorizontally(tween(210, easing = smoothOut)) { -it / 10 } +
                            scaleIn(spring(0.88f, 480f), initialScale = 0.97f)
                    } else {
                        slideInHorizontally(tween(220, easing = smoothOut)) { it / 8 } +
                            scaleIn(spring(0.86f, 460f), initialScale = 0.96f)
                    }) + fadeIn(tween(170, easing = smoothOut))
                    val exit = (if (isHome) {
                        slideOutHorizontally(tween(170, easing = smoothOut)) { it / 10 }
                    } else {
                        slideOutHorizontally(tween(160, easing = smoothOut)) { -it / 10 }
                    }) + fadeOut(tween(130, easing = smoothOut)) + scaleOut(tween(150), targetScale = 0.97f)
                    enter togetherWith exit
                },
                label = "settingsDestMorph",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = navBottom)
            ) { destination ->
                Box(
                    Modifier
                        .fillMaxSize()
                        .testTag(settingsDestinationKey(destination)),
                    contentAlignment = Alignment.TopCenter
                ) {
                    when (destination) {
                        SettingsDestination.Home -> {
                            SettingsHome(
                                state,
                                dispatch,
                                searchQuery,
                                bank, { bank = it }, state.values.lookEngineEnabled && state.values.isLookModified()
                            ) { searchQuery = it }
                        }

                        is SettingsDestination.Section -> {
                            SettingsSectionContent(
                                state,
                                destination.section,
                                dispatch,
                                onImportLut,
                                onImportGpuDriver,
                                onPickSaveDirectory,
                                onExportDiagnosticsBundle,
                                onExportBackup,
                                onImportBackup,
                                onRequestSaveNotificationPermission
                            )
                        }

                        is SettingsDestination.ChoiceSelector -> {
                            ChoiceSelectorScreen(state, destination.kind, dispatch)
                        }

                        is SettingsDestination.FilmSimSubPage -> {
                            FilmSimSubPageScreen(state, destination.section, dispatch)
                        }

                        is SettingsDestination.FilmSimDetailPage -> {
                            FilmSimDetailScreen(state, destination.detail, dispatch)
                        }

                        is SettingsDestination.LensEditor -> {
                            LensEditorScreen(state, destination.lensName, dispatch)
                        }
                    }
                }
            }

            // Rextone has its own header with back and the look's name.
            if (!isRextone) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(2f)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xF508090B),
                                    Color(0xD908090B),
                                    Color.Transparent
                                )
                            )
                        )
                        .padding(top = statusTop)
                        .height(topBarContentHeight)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SettingsGlassIconButton(
                        onClick = {
                            if (state.presentation.destination is SettingsDestination.LensEditor && backDispatcher != null) {
                                backDispatcher.onBackPressed()
                            } else {
                                navigateUp()
                            }
                        },
                        size = 40.dp,
                        useBackdrop = false,
                        modifier = Modifier
                            .holdDetail("Back", "Return to the previous settings page or live camera viewfinder.")
                            .testTag(SettingsTestTags.TOPBAR_BACK)
                    ) {
                        androidx.compose.material3.Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = Color(0xFFF4F2EC),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    val current = (state.presentation.destination as? SettingsDestination.Section)?.section
                    val parent = banks.firstOrNull { current in it.sections }
                    Column(Modifier.weight(1f)) {
                        val prefix = parent?.title ?: if (state.presentation.destination == SettingsDestination.Home)
                            "Prism RAW" else null
                        prefix?.let {
                            Text(tr(it).uppercase(), color = com.rawr.camera.ui.LocalPalette.current.accent,
                                fontSize = 10.sp, lineHeight = 13.sp, letterSpacing = 1.5.sp, maxLines = 1)
                        }
                        Text(tr(destinationTitle(state.presentation.destination)), color = Color(0xfff5f5f7),
                            fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (parent != null && current != null) {
                        var expanded by remember(current) { androidx.compose.runtime.mutableStateOf(false) }
                        Box {
                            SettingsGlassIconButton(onClick = { expanded = true }, size = 40.dp, useBackdrop = false,
                                modifier = Modifier.testTag("settings_jump")) {
                                androidx.compose.material3.Icon(Icons.Rounded.ArrowDropDown, tr("Switch section"),
                                    tint = Color.White, modifier = Modifier.size(24.dp))
                            }
                            androidx.compose.material3.DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false },
                                containerColor = Color(0xff15171d), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp)) {
                                parent.sections.forEach { target ->
                                    androidx.compose.material3.DropdownMenuItem(
                                        modifier = Modifier.testTag("jump_${target.name}"),
                                        text = { Text(tr(target.title), color = if (target == current)
                                            com.rawr.camera.ui.LocalPalette.current.accent else Color.White) },
                                        onClick = {
                                            expanded = false
                                            if (target != current) dispatch.invoke(OpenSection(target))
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            ObsidianTooltipBanner(
                state = tooltipState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = navBottom + 20.dp, start = 16.dp, end = 16.dp)
                    .zIndex(100f)
            )
        }
    }

    state.presentation.pendingReset?.let { target -> ResetConfirmation(target, dispatch) }
}

private fun settingsDestinationKey(destination: SettingsDestination): String = when (destination) {
    SettingsDestination.Home -> "home"
    is SettingsDestination.Section -> "section:${destination.section.name}"
    is SettingsDestination.ChoiceSelector -> "selector:${destination.kind.name}"
    is SettingsDestination.FilmSimSubPage -> "filmsim:${destination.section.name}"
    is SettingsDestination.FilmSimDetailPage -> "filmdetail:${destination.detail.name}"
    is SettingsDestination.LensEditor -> "lens:${destination.lensName.orEmpty()}"
}

private fun destinationTitle(destination: SettingsDestination): String = when (destination) {
    SettingsDestination.Home -> "Settings"
    is SettingsDestination.Section -> destination.section.title
    is SettingsDestination.ChoiceSelector -> selectorTitle(destination.kind)
    is SettingsDestination.FilmSimSubPage -> destination.section.title
    is SettingsDestination.FilmSimDetailPage -> destination.detail.title
    is SettingsDestination.LensEditor -> destination.lensName?.let { "Lens $it" } ?: "New lens"
}

@Composable
private fun SettingsHome(
    state: SettingsUiState, dispatch: SettingsDispatch, searchQuery: String, bank: Int, selectBank: (Int) -> Unit, lookUnsaved: Boolean, onSearchQueryChange: (String) -> Unit
) {
    val inset = LocalSettingsTopBarInset.current
    val scroll = LocalSettingsScrollSession.current
    Column(Modifier.fillMaxSize().padding(top = inset).imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.widthIn(max = SettingsContentWidth).fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
            SettingsSearchField(searchQuery, onSearchQueryChange)
        }
        CompositionLocalProvider(LocalSettingsTopBarInset provides 0.dp) {
            if (searchQuery.isNotBlank()) {
                SettingsSearchResults(searchQuery, dispatch)
            } else {
                BankSelector(bank, selectBank)
                androidx.compose.runtime.key(bank) {
                    CompositionLocalProvider(LocalSettingsScrollSession provides scroll?.let {
                        SettingsScrollSession("bank:$bank", it.memory)
                    }) {
                        SettingsPageContainer(testTag = SettingsTestTags.SCREEN_HOME) {
                            if (bank == 0) QuickTiles(state, dispatch)
                            val entries = banks[bank].sections
                            val columns = if (androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width /
                                androidx.compose.ui.platform.LocalDensity.current.density >= 640) 3 else 2
                            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                entries.chunked(columns).forEach { row ->
                                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                        row.forEach { section ->
                                            InstrumentKey(section, state.values, lookUnsaved, Modifier.weight(1f).fillMaxHeight()) {
                                                dispatch.invoke(OpenSection(section))
                                            }
                                        }
                                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class Bank(val title: String, val sections: List<SettingsSection>)

private val banks = listOf(
    Bank("Camera", listOf(SettingsSection.Capture, SettingsSection.Lens, SettingsSection.DisplayControls,
        SettingsSection.Exposure, SettingsSection.Multiframe, SettingsSection.Monitoring,
        SettingsSection.ControlStyle, SettingsSection.Ois)),
    Bank("Color", listOf(SettingsSection.Image, SettingsSection.ImageTone, SettingsSection.Looks,
        SettingsSection.FilmSim, SettingsSection.DynamicRange, SettingsSection.Demosaic,
        SettingsSection.Denoise, SettingsSection.HighlightReconstruction, SettingsSection.Defringe,
        SettingsSection.LensShading, SettingsSection.Distortion)),
    Bank("Files", listOf(SettingsSection.Jpeg, SettingsSection.Dng, SettingsSection.Storage, SettingsSection.Backup)),
    Bank("System", listOf(SettingsSection.Language, SettingsSection.Experimental, SettingsSection.Debug,
        SettingsSection.About))
)

@Composable
private fun BankSelector(bank: Int, selectBank: (Int) -> Unit) {
    val accent = com.rawr.camera.ui.LocalPalette.current.accent
    Row(Modifier.widthIn(max = SettingsContentWidth).fillMaxWidth().padding(horizontal = 16.dp)
        .selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
        banks.forEachIndexed { index, item ->
            val active = bank == index
            val ink by androidx.compose.animation.animateColorAsState(
                if (active) accent else Color(0xffa6a9af), tween(140), label = "Bank selector")
            Column(Modifier.weight(1f).testTag("settings_bank_$index")
                .selectable(selected = active, role = androidx.compose.ui.semantics.Role.Tab) { selectBank(index) }
                .heightIn(min = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.padding(vertical = 13.dp), contentAlignment = Alignment.Center) {
                    Text(tr(item.title), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = ink)
                }
                Box(Modifier.fillMaxWidth().height(2.dp).background(if (active) ink else Color(0xff24272b)))
            }
        }
    }
}

@Composable
private fun InstrumentKey(section: SettingsSection, v: SettingsValues, modified: Boolean,
                          modifier: Modifier, open: () -> Unit) {
    val accent = com.rawr.camera.ui.LocalPalette.current.accent
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(15.dp)
    val caption = when (section) {
        SettingsSection.Capture -> if (v.dngEnabled) (if (v.jpegEnabled) "RAW + JPG" else "RAW") else "JPG"
        SettingsSection.Lens -> v.lastLensId ?: "Optics"
        SettingsSection.Image -> v.activeProfileLabel()
        SettingsSection.ImageTone -> "LUT library"
        SettingsSection.FilmSim -> if (v.filmSimEnabled) "On" else "Off"
        SettingsSection.Looks -> if (modified) "Modified" else "Presets"
        SettingsSection.Demosaic -> v.demosaicAlgorithm.name
        SettingsSection.Dng -> v.dngCompressionId.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        SettingsSection.Jpeg -> "Q ${v.imageTone.jpegQuality.toInt()}" + if (v.ultraHdrEnabled) " · Ultra HDR" else ""
        SettingsSection.Multiframe -> if (v.experimentalMultiframeEnabled) v.multiframeTuning.mergeAlgorithm.label else "Off"
        SettingsSection.Exposure -> if (v.rawrAe.enabled) "Prism RAW" else "Device"
        SettingsSection.DisplayControls -> "Dial & layout"
        SettingsSection.Monitoring -> "Scopes & alerts"
        SettingsSection.ControlStyle -> "Appearance"
        SettingsSection.Ois -> if (v.oisEnabledPreference) "On" else "Off"
        SettingsSection.Storage -> "Save location"
        SettingsSection.Backup -> "Import & export"
        SettingsSection.Language -> "App language"
        SettingsSection.Debug -> "Diagnostics"
        SettingsSection.Experimental -> "Advanced tools"
        SettingsSection.About -> "Prism RAW"
        SettingsSection.DynamicRange -> "Light & tone"
        SettingsSection.Denoise -> "Texture"
        SettingsSection.HighlightReconstruction -> "Clipping"
        SettingsSection.Defringe -> "Color edges"
        SettingsSection.LensShading -> "Falloff"
        SettingsSection.Distortion -> "Geometry"
        else -> section.title
    }
    val icon = when (section) {
        SettingsSection.Capture -> Icons.Rounded.CameraAlt
        SettingsSection.DisplayControls, SettingsSection.Monitoring -> Icons.Rounded.MonitorHeart
        SettingsSection.Dng -> Icons.Rounded.Description
        SettingsSection.Storage -> Icons.Rounded.Folder
        SettingsSection.Backup -> Icons.Rounded.Download
        SettingsSection.Language -> Icons.Rounded.Language
        SettingsSection.Experimental -> Icons.Rounded.Science
        SettingsSection.Debug -> Icons.Rounded.BugReport
        SettingsSection.About -> Icons.Rounded.Info
        SettingsSection.Lens, SettingsSection.Exposure, SettingsSection.ImageTone, SettingsSection.ControlStyle -> Icons.Rounded.Tune
        else -> Icons.Rounded.Image
    }
    Column(modifier.clip(shape).background(Brush.verticalGradient(listOf(Color(0xff1c1f26), Color(0xff101216))))
        .border(1.dp, Brush.verticalGradient(listOf(Color(0xff3b3e43), Color(0xff202126))), shape)
        .testTag(SettingsTestTags.homeEntry(section.name)).clickable(onClick = open)
        .heightIn(min = 101.dp).padding(horizontal = 13.dp, vertical = 11.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            androidx.compose.material3.Icon(icon, null, tint = accent, modifier = Modifier.size(18.dp))
            androidx.compose.material3.Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Color(0xff969ba4),
                modifier = Modifier.size(14.dp).graphicsLayer { rotationZ = 180f })
        }
        Spacer(Modifier.height(10.dp))
        Text(tr(section.title), color = Color(0xfff5f5f7), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 18.sp)
        Spacer(Modifier.height(3.dp))
        Text(tr(caption), color = Color(0xffb5b7bf), fontSize = 12.sp, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ResetConfirmation(target: ResetTarget, dispatch: SettingsDispatch) {
    SettingsGlassDialog(
        onDismissRequest = { dispatch.invoke(DismissReset) },
        title = { Text(tr(resetTitle(target))) },
        text = { Text(tr("Reset to defaults?")) },
        confirmButton = {
            SettingsGlassButton(
                text = "Reset",
                tone = GlassButtonTone.Destructive,
                compact = true,
                onClick = { dispatch.invoke(ConfirmReset(target)) }
            )
        },
        dismissButton = {
            SettingsGlassButton(
                text = "Cancel",
                tone = GlassButtonTone.Default,
                compact = true,
                onClick = { dispatch.invoke(DismissReset) }
            )
        }
    )
}

private fun resetTitle(target: ResetTarget): String = when (target) {
    ResetTarget.ExposureTonality -> "Reset Exposure & Tonality?"
    ResetTarget.Color -> "Reset Color?"
    ResetTarget.Output -> "Reset Output?"
    ResetTarget.AllImageTone -> "Reset all Image / Tone?"
}
