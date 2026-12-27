package com.rawr.camera.settings.ui

import com.rawr.camera.i18n.tr
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.rawr.camera.settings.model.LensColourMatrix
import com.rawr.camera.settings.model.LensImage
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.rounded.DeleteOutline
import com.rawr.camera.ui.icons.rounded.DragHandle
import sh.calvin.reorderable.ReorderableColumn
import kotlin.math.roundToInt

/** One summary on the settings page; profile selection and management share a compact picker. */
@Composable
internal fun LensDcpProfiles(
    image: LensImage,
    importing: Boolean,
    error: String?,
    onSelect: (String?) -> Unit,
    onRemove: (String) -> Unit,
    onImport: () -> Unit,
    onMove: (Int, Int) -> Unit = { _, _ -> },
    onSort: (Boolean) -> Unit = {},
    onColourMatrix: (LensColourMatrix) -> Unit = {},
    onAwbTintOffset: (Int) -> Unit = {}
) {
    var open by remember { mutableStateOf(false) }
    val haptics = LocalSettingsHaptics.current
    SettingsGroup(title = "Colour") {
        DropdownChoiceRow(
            title = "Colour matrix",
            selected = image.colourMatrix,
            values = LensColourMatrix.entries,
            label = { it.label },
            enabled = image.dcp == null,
            supportingText = if (image.dcp == null)
                "Which matrix turns the camera's colours into sRGB for photos and the viewfinder."
            else "Not used while a DCP profile is selected: the profile's own matrices apply.",
            optionText = { it.detail },
            testTag = lensEditorTag("colourMatrix"),
            onSelect = onColourMatrix
        )
        SettingDivider()
        StandaloneNumericSliderRow(
            identity = lensEditorTag("awbTintOffset"),
            label = "AWB Tint Offset",
            supportingText = "Fine-tune green ↔ magenta white balance tint for this lens to match the 1× sensor. RAW DNG pixels stay untouched.",
            minimum = -15f,
            maximum = 15f,
            step = 1f,
            decimals = 0,
            value = image.awbTintOffset.toFloat(),
            defaultValue = 0f,
            valueFormatter = { v ->
                val n = v.roundToInt()
                when {
                    n > 0 -> "+$n M"
                    n < 0 -> "$n G"
                    else -> "Neutral"
                }
            },
            onValueChange = { onAwbTintOffset(it.roundToInt().coerceIn(-15, 15)) }
        )
        SettingDivider()
        SettingsRow(
            title = if (importing) "Importing profile…" else "DCP profile",
            value = image.dcp?.name ?: "None",
            supportingText = "Applies the profile’s colour and tone before your selected look; embeds it in DNG files",
            enabled = !importing,
            testTag = lensEditorTag("dcp"),
            onClick = { open = true }
        )
        error?.let {
            Text(tr(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = SettingsRowHorizontalPadding, vertical = 12.dp))
        }
    }
    if (open) {
        SettingsGlassDialog(
            modifier = Modifier.testTag(lensEditorTag("dcpPicker")),
            onDismissRequest = { open = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("DCP profiles"), modifier = Modifier.weight(1f))
                    Box {
                        var sorting by remember { mutableStateOf(false) }
                        SettingsGlassButton(
                            text = "Sort",
                            tone = GlassButtonTone.Subtle,
                            compact = true,
                            enabled = image.availableDcps.size > 1,
                            modifier = Modifier.testTag(lensEditorTag("dcpSort")),
                            onClick = { sorting = true }
                        )
                        GlassActionDropdownMenu(
                            expanded = sorting,
                            onDismissRequest = { sorting = false },
                            actions = listOf(
                                "Name (A–Z)" to { onSort(false) },
                                "Name (Z–A)" to { onSort(true) }
                            ),
                            tags = listOf(lensEditorTag("dcpSortAscending"), lensEditorTag("dcpSortDescending"))
                        )
                    }
                }
            },
            text = {
                Column(Modifier.fillMaxWidth().heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()).selectableGroup()) {
                    DcpChoice("None", image.dcp == null, lensEditorTag("dcpDefault"),
                        onSelect = { onSelect(null) })
                    ReorderableColumn(
                        list = image.availableDcps,
                        onSettle = onMove,
                        onMove = { haptics.detent() }
                    ) { index, profile, _ ->
                        key(profile.file) {
                            ReorderableItem {
                                DcpChoice(profile.name, image.dcp?.file == profile.file, lensEditorTag("dcp_${profile.file}"),
                                    onSelect = { onSelect(profile.file) },
                                    modifier = Modifier.semantics {
                                        customActions = buildList {
                                            if (index > 0) add(CustomAccessibilityAction("Move up") { onMove(index, index - 1); true })
                                            if (index < image.availableDcps.lastIndex)
                                                add(CustomAccessibilityAction("Move down") { onMove(index, index + 1); true })
                                        }
                                    },
                                    trailing = {
                                        SettingsGlassIconButton(
                                            onClick = { onRemove(profile.file) },
                                            size = 34.dp,
                                            tone = GlassButtonTone.Destructive,
                                            modifier = Modifier.testTag(lensEditorTag("removeDcp_${profile.file}"))
                                        ) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove ${profile.name}", modifier = Modifier.size(16.dp))
                                        }
                                        IconButton(onClick = {}, modifier = Modifier.size(40.dp).draggableHandle()
                                            .testTag(lensEditorTag("moveDcp_${profile.file}"))) {
                                            Icon(
                                                Icons.Rounded.DragHandle,
                                                contentDescription = "Reorder ${profile.name}",
                                                tint = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.62f)
                                            )
                                        }
                                    })
                            }
                        }
                    }
                }
            },
            confirmButton = {
                SettingsGlassButton(
                    text = "Done",
                    tone = GlassButtonTone.Primary,
                    compact = true,
                    modifier = Modifier.testTag(lensEditorTag("dcpDone")),
                    onClick = { open = false }
                )
            },
            dismissButton = {
                SettingsGlassButton(
                    text = "Import DCP",
                    tone = GlassButtonTone.Default,
                    compact = true,
                    modifier = Modifier.testTag(lensEditorTag("dcpImport")),
                    onClick = { open = false; onImport() }
                )
            }
        )
    }
}

@Composable
private fun DcpChoice(
    name: String,
    selected: Boolean,
    tag: String,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {}
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 52.dp).testTag(tag)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GlassCheckBadge(selected = selected)
        Text(tr(name), style = MaterialTheme.typography.bodyMedium,
            color = if (selected) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.White,
            modifier = Modifier.weight(1f).padding(start = 12.dp, top = 8.dp, bottom = 8.dp))
        trailing()
    }
}
