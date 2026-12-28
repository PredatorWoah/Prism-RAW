package com.rawr.camera.settings.ui

import com.rawr.camera.i18n.tr
import com.rawr.camera.ui.LocalObsidianTooltip
import com.rawr.camera.ui.ObsidianTooltipBanner
import com.rawr.camera.ui.ObsidianTooltipState
import com.rawr.camera.ui.holdDetail
import com.rawr.camera.ui.obsidianBackdrop
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.graphics.vector.ImageVector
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
    val navigateUp = {
        if (state.presentation.destination == SettingsDestination.Home) {
            onExitSettings()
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
    var searchQuery by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf("") }

    CompositionLocalProvider(
        LocalSettingsBackdrop provides backdrop,
        LocalSettingsTopBarInset provides topInset,
        LocalSettingsScrollSession provides
            SettingsScrollSession(settingsDestinationKey(state.presentation.destination), scrollMemory),
        LocalSettingsHighlight provides highlight,
        LocalObsidianTooltip provides tooltipState
    ) {
        Box(modifier = modifier.fillMaxSize().obsidianBackdrop()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .recordSettingsBackdrop(backdrop)
                    .padding(bottom = navBottom)
                    .testTag(settingsDestinationKey(state.presentation.destination)),
                contentAlignment = Alignment.TopCenter
            ) {
                when (val destination = state.presentation.destination) {
                    SettingsDestination.Home -> {
                        SettingsHome(
                            state,
                            dispatch,
                            searchQuery,
                            state.values.lookEngineEnabled && state.values.isLookModified()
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

            // Rextone has its own header with back and the look's name.
            if (!isRextone) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(2f)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xE60A0A0D),
                                    Color(0xB308080A),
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
                            // Let the lens editor's BackHandler protect its unsaved draft,
                            // just as it does for the system back gesture.
                            if (state.presentation.destination is SettingsDestination.LensEditor && backDispatcher != null) {
                                backDispatcher.onBackPressed()
                            } else {
                                navigateUp()
                            }
                        },
                        size = 42.dp,
                        useBackdrop = true,
                        modifier = Modifier
                            .holdDetail("Back", "Return to the previous settings page or live camera viewfinder.")
                            .testTag(SettingsTestTags.TOPBAR_BACK)
                    ) {
                        androidx.compose.material3.Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .height(38.dp)
                            .settingsBackdropGlass(
                                shape = CircleShape,
                                tint = Color(0x9E16171C),
                                blurRadius = 18.dp
                            )
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = tr(destinationTitle(state.presentation.destination)),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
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
    state: SettingsUiState, dispatch: SettingsDispatch, searchQuery: String, lookUnsaved: Boolean, onSearchQueryChange: (String) -> Unit
) {
    val groups = listOf(
        "Camera" to listOf(
            SettingsHomeEntry(SettingsSection.Capture, Icons.Rounded.CameraAlt),
            SettingsHomeEntry(SettingsSection.Lens, Icons.Rounded.Tune),
            SettingsHomeEntry(SettingsSection.DisplayControls, Icons.Rounded.MonitorHeart)
        ),
        "Color" to listOf(
            SettingsHomeEntry(SettingsSection.Image, Icons.Rounded.Image),
            SettingsHomeEntry(SettingsSection.ImageTone, Icons.Rounded.Tune),
            SettingsHomeEntry(SettingsSection.Looks, Icons.Rounded.Image)
        ),
        "Output" to listOf(
            SettingsHomeEntry(SettingsSection.Dng, Icons.Rounded.Description),
            SettingsHomeEntry(SettingsSection.Jpeg, Icons.Rounded.Image),
            SettingsHomeEntry(SettingsSection.Storage, Icons.Rounded.Folder)
        ),
        "Advanced" to listOf(
            SettingsHomeEntry(SettingsSection.Backup, Icons.Rounded.Download),
            SettingsHomeEntry(SettingsSection.Experimental, Icons.Rounded.Science),
            SettingsHomeEntry(SettingsSection.Language, Icons.Rounded.Language),
            SettingsHomeEntry(SettingsSection.Debug, Icons.Rounded.BugReport),
            SettingsHomeEntry(SettingsSection.About, Icons.Rounded.Info)
        )
    )
    val topBarInset = LocalSettingsTopBarInset.current
    Column(Modifier.fillMaxSize().padding(top = topBarInset).imePadding()) {
        Box(Modifier.fillMaxWidth().widthIn(max = SettingsContentWidth).align(Alignment.CenterHorizontally)
            .padding(horizontal = 16.dp, vertical = 6.dp)) {
            SettingsSearchField(searchQuery, onSearchQueryChange)
        }
        CompositionLocalProvider(LocalSettingsTopBarInset provides 0.dp) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            if (searchQuery.isNotBlank()) {
                SettingsSearchResults(searchQuery, dispatch)
            } else {
                SettingsPageContainer(testTag = SettingsTestTags.SCREEN_HOME) {
                    QuickTiles(state, dispatch)
                    groups.forEach { (heading, items) ->
                        SettingsGroup(heading) {
                            items.forEachIndexed { index, entry ->
                                SettingsRow(
                                    title = if (entry.section == SettingsSection.ImageTone) "LUT library" else entry.section.title,
                                    value = when (entry.section) {
                                        SettingsSection.ImageTone -> state.values.activeProfileLabel()
                                        SettingsSection.Lens -> state.values.lastLensId
                                        SettingsSection.Capture -> when {
                                            state.values.dngEnabled && state.values.jpegEnabled -> "RAW + JPG"
                                            state.values.dngEnabled -> "RAW"
                                            else -> "JPG"
                                        }
                                        else -> null
                                    },
                                    leadingIcon = entry.icon,
                                    testTag = SettingsTestTags.homeEntry(entry.section.name),
                                    trailing = if (entry.section == SettingsSection.Image && lookUnsaved) ({ UnsavedMarker() }) else null,
                                    onClick = { dispatch.invoke(OpenSection(entry.section)) }
                                )
                                if (index != items.lastIndex) SettingDivider()
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

private data class SettingsHomeEntry(val section: SettingsSection, val icon: ImageVector)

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
