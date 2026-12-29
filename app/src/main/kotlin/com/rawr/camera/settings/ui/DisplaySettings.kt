package com.rawr.camera.settings.ui

import androidx.compose.runtime.Composable
import com.rawr.camera.model.ControlSurfaceStyle
import com.rawr.camera.model.GridMode
import com.rawr.camera.settings.architecture.*
import com.rawr.camera.settings.model.*

@Composable
internal fun DisplayControlsSettings(state: SettingsUiState, dispatch: SettingsDispatch) {
    SettingsPageContainer(testTag = SettingsTestTags.sectionRoot("DisplayControls")) {
        SettingsGroup {
            GridModeSettingsRow(state.values.gridMode) { dispatch.invoke(SetGridMode(it)) }
            SettingDivider()
            SettingsSwitchRow(
                title = "Level meter",
                checked = state.values.levelMeterEnabled,
                supportingText = "Horizon line for tilt, a pitch gauge for up/down, and a bubble level when the camera points at the sky or ground.",
                testTag = SettingsTestTags.row("DisplayControls", "level_meter")
            ) { dispatch.invoke(SetLevelMeter(it)) }
            SettingDivider()
            SettingsRow(
                title = "Zoom Labels",
                value = if (state.values.controlArrangement.focalLengthLabels) "Focal Length (mm)" else "Zoom (1×, 2×)",
                testTag = SettingsTestTags.row("DisplayControls", "zoom_labels"),
                onClick = { dispatch.invoke(SetFocalLengthLabels(!state.values.controlArrangement.focalLengthLabels)) }
            )
            SegmentedOptionRow(
                options = listOf("1× / 2×", "mm"),
                selected = if (state.values.controlArrangement.focalLengthLabels) 1 else 0,
                onSelect = { dispatch.invoke(SetFocalLengthLabels(it == 1)) }
            )
            SettingDivider()
            SettingsRow(
                title = "Photo Dial",
                value = state.values.controlArrangement.photoDialMode.label,
                testTag = SettingsTestTags.row("DisplayControls", "photo_dial"),
                onClick = {
                    val modes = com.rawr.camera.model.PhotoDialMode.entries
                    val next = modes[(state.values.controlArrangement.photoDialMode.ordinal + 1) % modes.size]
                    dispatch.invoke(SetPhotoDialMode(next))
                }
            )
            SegmentedOptionRow(
                options = com.rawr.camera.model.PhotoDialMode.entries.map { it.label },
                selected = state.values.controlArrangement.photoDialMode.ordinal,
                onSelect = { dispatch.invoke(SetPhotoDialMode(com.rawr.camera.model.PhotoDialMode.entries[it])) }
            )
            SettingDivider()
            ViewfinderResolutionRow(state.values.viewfinderDivisor) { dispatch.invoke(SetViewfinderDivisor(it)) }
            SettingDivider()
            SettingsRow(
                "Monitoring",
                "Focus peaking behavior",
                testTag = SettingsTestTags.row("DisplayControls", "monitoring"),
                onClick = {
                    dispatch.invoke(OpenSection(SettingsSection.Monitoring))
                }
            )
            SettingDivider()
            SettingsRow(
                "Control Style",
                "Capture control surface appearance",
                testTag = SettingsTestTags.row("DisplayControls", "control_style"),
                onClick = {
                    dispatch.invoke(OpenSection(SettingsSection.ControlStyle))
                }
            )
        }
    }
}

@Composable
internal fun MonitoringSettings(state: SettingsUiState, dispatch: SettingsDispatch) {
    SettingsPageContainer(testTag = SettingsTestTags.sectionRoot("Monitoring")) {
        SettingsGroup(description = "Monitoring overlays are activated from the Capture Screen.") {
            SelectorDropdownRow(
                state,
                ChoiceSelectorKind.PeakingSensitivity,
                dispatch,
                testTag = SettingsTestTags.row("Monitoring", "peaking_sensitivity")
            )
            SettingDivider()
            DropdownChoiceRow(
                title = "Peaking Color",
                selected = state.values.focusPeakingColor,
                values = FocusPeakingColor.entries,
                label = { it.label },
                supportingText = "Color used for live focus peaking edge highlights.",
                testTag = SettingsTestTags.row("Monitoring", "peaking_color"),
                onSelect = { dispatch.invoke(SetFocusPeakingColor(it)) }
            )
            SettingDivider()
            SettingsRow(
                title = "Focus Loupe",
                value = state.values.mfLoupe.label,
                testTag = SettingsTestTags.row("Monitoring", "mf_loupe"),
                onClick = {
                    val entries = MfLoupeMode.entries
                    dispatch.invoke(SetMfLoupe(entries[(state.values.mfLoupe.ordinal + 1) % entries.size]))
                }
            )
            SegmentedOptionRow(
                options = MfLoupeMode.entries.map { it.label },
                selected = state.values.mfLoupe.ordinal,
                onSelect = { dispatch.invoke(SetMfLoupe(MfLoupeMode.entries[it])) }
            )
        }
    }
}

@Composable
internal fun ControlStyleSettings(state: SettingsUiState, dispatch: SettingsDispatch) {
    val haptics = LocalSettingsHaptics.current
    SettingsPageContainer(testTag = SettingsTestTags.sectionRoot("ControlStyle")) {
        SettingsGroup(
            description = "Changes only the visual material used by Capture Screen controls. Layout and interaction stay identical."
        ) {
            SettingsSelectionRow(
                title = "Frosted",
                selected = state.values.controlSurfaceStyle == ControlSurfaceStyle.Frosted,
                onClick = {
                    haptics.detent()
                    dispatch.invoke(SetControlSurfaceStyle(ControlSurfaceStyle.Frosted))
                }
            )
            SettingDivider()
            SettingsSelectionRow(
                title = "Basic",
                selected = state.values.controlSurfaceStyle == ControlSurfaceStyle.Basic,
                onClick = {
                    haptics.detent()
                    dispatch.invoke(SetControlSurfaceStyle(ControlSurfaceStyle.Basic))
                }
            )
        }
    }
}

@Composable
private fun GridModeSettingsRow(selected: GridMode, onSelect: (GridMode) -> Unit) {
    val labels =
        mapOf(
            GridMode.Off to "Off",
            GridMode.Thirds to "Rule of thirds",
            GridMode.FourByFour to "4 × 4",
            GridMode.Cross to "Crosshair",
            GridMode.GoldenRatio to "Golden ratio",
            GridMode.Diagonals to "Diagonals",
            GridMode.GoldenSpiral to "Golden spiral"
        )
    DropdownChoiceRow(
        title = "Grid",
        selected = selected,
        values = GridMode.entries,
        label = { labels.getValue(it) },
        onSelect = onSelect
    )
}

@Composable
private fun ViewfinderResolutionRow(divisor: Int, onSelect: (Int) -> Unit) {
    // Divisor of the preview size the viewfinder look renders at. Film sim
    // never renders above High, so Full and High look the same there.
    val labels = mapOf(1 to "Full", 2 to "High", 3 to "Balanced", 4 to "Fast")
    DropdownChoiceRow(
        title = "Viewfinder Resolution",
        selected = divisor.coerceIn(1, 4),
        values = labels.keys.toList(),
        label = { labels.getValue(it) },
        supportingText = "Lower resolution reduces GPU load and heat. Photos and video are not affected.",
        testTag = SettingsTestTags.row("DisplayControls", "viewfinder_resolution"),
        onSelect = onSelect
    )
}
