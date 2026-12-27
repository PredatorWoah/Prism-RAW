package com.rawr.camera.ui.controls

import com.rawr.camera.ui.CaptureColors
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.rawr.camera.architecture.*
import com.rawr.camera.model.*
import kotlinx.coroutines.flow.first
import com.rawr.camera.ui.CaptureButton
import com.rawr.camera.ui.CaptureTestTags
import com.rawr.camera.ui.CaptureText
import com.rawr.camera.ui.LensOpticsResolver
import com.rawr.camera.ui.LiquidSegmentItem
import com.rawr.camera.ui.LiquidSegmentedPill
import com.rawr.camera.ui.LocalCaptureHaptics
import com.rawr.camera.ui.MutedLabelColor
import com.rawr.camera.ui.holdDetail

private val TrailingNormal = Regex("""^(\d+(?:\.\d+)?[x×])\s+Normal$""", RegexOption.IGNORE_CASE)

private val MagnificationX = Regex("""(?<=\d)x(?=\s|$)""", RegexOption.IGNORE_CASE)

private fun lensRailLabels(lenses: List<LensCapability>): Map<String, String> {
    val labels = lenses.associate { lens ->
        val compact = TrailingNormal.matchEntire(lens.displayName)?.groupValues?.get(1) ?: lens.displayName
        lens.id to compact.replace(MagnificationX, "×")
    }
    val duplicateLabels = labels.values.groupingBy(String::uppercase).eachCount()
    return lenses.associate { lens ->
        val label = labels.getValue(lens.id)
        lens.id to if (duplicateLabels[label.uppercase()] == 1) label else lens.displayName
    }
}

@Composable
internal fun LensRail(
    state: CaptureUiState,
    groups: List<PhysicalLensGroup>,
    preferredVariants: Map<String, String>,
    enabled: Boolean,
    overPreview: Boolean,
    pickerOpen: Boolean,
    onOpenPicker: () -> Unit,
    onClosePicker: () -> Unit,
    onPickVariant: (String) -> Unit,
    onSelectLens: (String) -> Unit,
    onOpenLensSettings: (String) -> Unit,
    modifier: Modifier,
    obsidian: Boolean = false,
    focalLengthLabels: Boolean = false
) {
    val profileId = state.capabilities.cameraProfileId
    val lenses = remember(groups, state.selectedLensId, profileId, preferredVariants) {
        groups.map { group -> group.representative(state.selectedLensId, profileId, preferredVariants) }
    }
    val labels = remember(lenses) { lensRailLabels(lenses) }
    val position = lenses.indexOfFirst { it.id == state.selectedLensId }.coerceAtLeast(0)
    val rail = rememberLazyListState(initialFirstVisibleItemIndex = position)
    val openGroup = if (pickerOpen) groups.firstOrNull { group -> group.lenses.any { it.id == state.selectedLensId } } else null
    if (openGroup != null) {
        LensVariantRow(
            group = openGroup,
            selectedLensId = state.selectedLensId,
            orientation = Orientation.Portrait,
            overPreview = overPreview,
            onPick = onPickVariant,
            onClose = onClosePicker,
            modifier = modifier,
            obsidian = obsidian
        )
        return
    }
    if (obsidian && lenses.size in 2..5) {
        val context = LocalContext.current
        val haptics = LocalCaptureHaptics.current
        val selectedSlot = lenses.indexOfFirst { it.id == state.selectedLensId }.coerceAtLeast(0)
        val items = lenses.mapIndexed { index, lens ->
            val group = groups[index]
            val active = lens.id == state.selectedLensId
            val zoomLabel = labels.getValue(lens.id).removePrefix("H").let { if (it == "UW") "0.6×" else it }
            val optics = remember(lens) { LensOpticsResolver.resolve(context, lens) }
            val shortLabel = LensOpticsResolver.formatLensLabel(zoomLabel, optics, focalLengthLabels)
            val variantsDetail = if (group.lenses.size > 1) {
                "Tap or slide across lenses. Tap the active lens again for ${group.lenses.joinToString(" / ") { it.displayName }} variants."
            } else {
                "Tap or slide to switch to the ${lens.displayName} lens."
            }
            LiquidSegmentItem(
                label = shortLabel,
                testTag = CaptureTestTags.lens(lens.id),
                contentDescription = "Lens ${lens.displayName}",
                hintTitle = "Lens ${lens.displayName}",
                hintDetail = variantsDetail
            ) {
                haptics.selection()
                if (!active) onSelectLens(lens.id) else if (group.lenses.size > 1) onOpenPicker()
            }
        }
        val pillWidth = (lenses.size * if (focalLengthLabels) 62 else 56).dp.coerceAtMost(244.dp)
        Box(
            modifier = modifier
                .width(pillWidth)
                .height(42.dp)
                .testTag(CaptureTestTags.LENS_RAIL),
            contentAlignment = Alignment.Center
        ) {
            LiquidSegmentedPill(
                items = items,
                selectedIndex = selectedSlot,
                modifier = Modifier.fillMaxWidth(),
                glassStyle = null,
                height = 36.dp,
                fontSize = androidx.compose.ui.unit.TextUnit(12.5f, androidx.compose.ui.unit.TextUnitType.Sp),
                activeTextColor = Color.White,
                inactiveTextColor = Color.White.copy(alpha = 0.82f),
                role = Role.RadioButton,
                pulseOnTap = true,
                enabled = enabled
            )
        }
        return
    }
    LaunchedEffect(rail, lenses, position) {
        if (rail.layoutInfo.visibleItemsInfo.none { it.index == position }) rail.scrollToItem(position)
        val item = snapshotFlow { rail.layoutInfo.visibleItemsInfo.firstOrNull { it.index == position } }
            .first { it != null } ?: return@LaunchedEffect
        val viewport = rail.layoutInfo
        val center = (viewport.viewportStartOffset + viewport.viewportEndOffset) / 2f
        rail.animateScrollBy(item.offset + item.size / 2f - center)
    }
    val rowHeight = if (obsidian) 42.dp else CameraRowHeight
    LazyRow(
        state = rail,
        modifier = modifier.height(rowHeight).testTag(CaptureTestTags.LENS_RAIL)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithCache {
                val fadeWidth = minOf(14.dp.toPx(), size.width / 2f)
                val right = size.width - fadeWidth
                val leftFade = Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), endX = fadeWidth)
                val rightFade = Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = right, endX = size.width)
                val fadeArea = Size(fadeWidth, size.height)
                onDrawWithContent {
                    drawContent()
                    if (rail.canScrollBackward) drawRect(leftFade, size = fadeArea, blendMode = BlendMode.DstIn)
                    if (rail.canScrollForward) drawRect(rightFade, topLeft = Offset(right, 0f), size = fadeArea, blendMode = BlendMode.DstIn)
                }
            },
        contentPadding = PaddingValues(horizontal = if (obsidian) 3.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (obsidian) 2.dp else 4.dp, Alignment.CenterHorizontally)
    ) {
        itemsIndexed(lenses, key = { index, _ -> groups[index].id }) { index, lens ->
            val active = lens.id == state.selectedLensId
            val tint = if (overPreview) PreviewLabelMuted else MutedLabelColor
            CaptureButton(
                tag = CaptureTestTags.lens(lens.id),
                description = "Lens ${lens.displayName}",
                active = active,
                stateLabel = if (active && pickerOpen) "Picker open" else null,
                role = Role.RadioButton,
                enabled = enabled,
                modifier = if (obsidian) {
                    Modifier.widthIn(min = 44.dp, max = 96.dp).height(rowHeight)
                } else {
                    Modifier.widthIn(min = 48.dp, max = 170.dp).height(rowHeight)
                },
                // Tapping the selected lens again opens its variants, when it has any.
                onClick = { if (!active) onSelectLens(lens.id) else if (groups[index].lenses.size > 1) onOpenPicker() },
                onHold = { onOpenLensSettings(lens.id) },
                holdLabel = "Lens settings"
            ) {
                if (obsidian) {
                    val text = labels.getValue(lens.id).removePrefix("H").let { if (it == "UW") "0.6×" else it }
                    val pillShape = androidx.compose.foundation.shape.CircleShape
                    Box(
                        Modifier.height(34.dp).widthIn(min = 38.dp)
                            .then(
                                if (active) {
                                    Modifier.background(Color.White.copy(alpha = 0.22f), pillShape)
                                        .border(
                                            0.6.dp,
                                            Brush.verticalGradient(
                                                listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.08f))
                                            ),
                                            pillShape
                                        )
                                } else Modifier
                            )
                            .padding(horizontal = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.material3.Text(
                            text = text,
                            color = if (active) CaptureColors.Accent else Color.White.copy(alpha = 0.90f),
                            fontSize = androidx.compose.ui.unit.TextUnit(if (active) 13f else 12f, androidx.compose.ui.unit.TextUnitType.Sp),
                            fontWeight = if (active) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                } else CaptureText(
                    labels.getValue(lens.id),
                    tint,
                    Orientation.Portrait,
                    Modifier.padding(horizontal = 8.dp),
                    size = 15,
                    overPreview = overPreview,
                    emphasized = active,
                    glow = if (active) CaptureColors.Accent else null
                )
            }
        }
    }
}

/** Replaces the lens rail while open: the group label (tap to go back) and that group's variants. */
@Composable
private fun LensVariantRow(
    group: PhysicalLensGroup,
    selectedLensId: String,
    orientation: Orientation,
    overPreview: Boolean,
    onPick: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier,
    obsidian: Boolean = false
) {
    val rowHeight = if (obsidian) 42.dp else CameraRowHeight
    Row(
        modifier.height(rowHeight).testTag(CaptureTestTags.LENS_VARIANTS),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (obsidian) 2.dp else 4.dp)
    ) {
        CaptureButton(
            tag = CaptureTestTags.panelItem("lens_group_close"),
            description = "Close ${group.label} lens variants",
            modifier = Modifier
                .height(rowHeight)
                .widthIn(min = if (obsidian) 42.dp else 48.dp)
                .then(if (obsidian) Modifier.holdDetail("Back to Lenses", "Return to the main lens switcher.") else Modifier),
            onClick = onClose
        ) {
            if (obsidian) {
                androidx.compose.material3.Text(
                    text = "‹ ${group.label}",
                    color = Color.White.copy(alpha = 0.80f),
                    fontSize = androidx.compose.ui.unit.TextUnit(12f, androidx.compose.ui.unit.TextUnitType.Sp),
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 8.dp),
                    maxLines = 1
                )
            } else {
                CaptureText(
                    "‹ ${group.label}",
                    if (overPreview) PreviewLabelMuted else MutedLabelColor,
                    orientation, Modifier.padding(horizontal = 6.dp), size = 12, overPreview = overPreview
                )
            }
        }
        Box(
            Modifier.size(width = 1.dp, height = 16.dp)
                .background(if (obsidian || overPreview) Color.White.copy(alpha = 0.22f) else MutedLabelColor.copy(alpha = .4f))
        )
        val variants = rememberLazyListState()
        // Only scroll when the variants overflow; short groups stay centred and fully visible.
        LaunchedEffect(variants, group) {
            snapshotFlow { variants.canScrollForward || variants.canScrollBackward }.first { it }
            variants.scrollToItem(group.lenses.indexOfFirst { it.id == selectedLensId }.coerceAtLeast(0))
        }
        LazyRow(
            Modifier.then(if (obsidian) Modifier else Modifier.weight(1f)).height(rowHeight),
            state = variants,
            contentPadding = PaddingValues(horizontal = if (obsidian) 3.dp else 0.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (obsidian) 2.dp else 4.dp, Alignment.CenterHorizontally)
        ) {
            items(group.lenses, key = { it.id }) { lens ->
                val active = lens.id == selectedLensId
                CaptureButton(
                    tag = CaptureTestTags.panelItem("lens_option_${lens.id}"),
                    description = "Lens ${lens.displayName}",
                    active = active,
                    role = Role.RadioButton,
                    modifier = Modifier
                        .widthIn(min = if (obsidian) 40.dp else 48.dp)
                        .height(rowHeight)
                        .then(
                            if (obsidian) {
                                Modifier.holdDetail(
                                    "Variant ${lens.displayName}",
                                    "Select the ${lens.displayName} capture stream for this lens."
                                )
                            } else Modifier
                        ),
                    onClick = { onPick(lens.id) }
                ) {
                    if (obsidian) {
                        val pillShape = androidx.compose.foundation.shape.CircleShape
                        Box(
                            Modifier.height(30.dp).widthIn(min = 36.dp)
                                .then(
                                    if (active) {
                                        Modifier.background(Color.White.copy(alpha = 0.22f), pillShape)
                                            .border(
                                                0.6.dp,
                                                Brush.verticalGradient(
                                                    listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.08f))
                                                ),
                                                pillShape
                                            )
                                    } else Modifier
                                )
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            androidx.compose.material3.Text(
                                text = lens.displayName,
                                color = if (active) CaptureColors.Accent else Color.White.copy(alpha = 0.90f),
                                fontSize = androidx.compose.ui.unit.TextUnit(12f, androidx.compose.ui.unit.TextUnitType.Sp),
                                fontWeight = if (active) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    } else {
                        CaptureText(
                            lens.displayName,
                            if (overPreview) PreviewLabelMuted else MutedLabelColor,
                            orientation, Modifier.padding(horizontal = 5.dp), size = 15,
                            overPreview = overPreview, emphasized = active, glow = if (active) CaptureColors.Accent else null
                        )
                    }
                }
            }
        }
    }
}
