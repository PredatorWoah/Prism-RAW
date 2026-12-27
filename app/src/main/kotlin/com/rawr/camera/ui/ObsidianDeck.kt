package com.rawr.camera.ui

import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.model.ExposureParameter
import com.rawr.camera.architecture.SelectLens
import com.rawr.camera.model.exposureOwners
import com.rawr.camera.i18n.tr
import com.rawr.camera.ui.controls.ExposureScrub
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.PhysicalLensGroup
import com.rawr.camera.model.RenderProfileQuickState
import com.rawr.camera.ui.controls.LensRail
import com.rawr.camera.ui.controls.Shutter
import com.rawr.camera.ui.controls.Thumbnail
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.outlined.AspectRatio
import com.rawr.camera.ui.icons.rounded.Tune

@Composable
internal fun ObsidianViewfinderRow(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    groups: List<PhysicalLensGroup>,
    preferred: Map<String, String>,
    picker: Boolean,
    showPicker: (Boolean) -> Unit,
    pick: (String) -> Unit,
    editLens: (String) -> Unit,
    profiles: RenderProfileQuickState,
    onOpenLooks: () -> Unit,
    modifier: Modifier = Modifier
) {
    val source = LocalGlass.current
    val haptics = LocalCaptureHaptics.current
    val looksInteraction = remember { MutableInteractionSource() }
    val looksPress = rememberLiquidPress(looksInteraction)

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!picker) {
            val active = profiles.looks.firstOrNull { it.id == profiles.activeLookId }?.name
                ?: profiles.options.firstOrNull { it.id == profiles.selectedId }?.label
            Box(
                modifier = Modifier
                    .height(44.dp)
                    .testTag("obsidian_looks")
                    .clickable(
                        interactionSource = looksInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = {
                            haptics.selection()
                            onOpenLooks()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier
                        .widthIn(max = 152.dp)
                        .height(36.dp)
                        .liquidPressScale({ looksPress.value })
                        .glass(CircleShape, source, style = GlassStyle.Clear, pressProgress = { looksPress.value }, elevation = 6.dp)
                        .clip(CircleShape)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Canvas(Modifier.size(13.dp)) {
                        val w = size.width
                        val h = size.height
                        val diamond = Path().apply {
                            moveTo(w * 0.5f, h * 0.08f)
                            lineTo(w * 0.92f, h * 0.5f)
                            lineTo(w * 0.5f, h * 0.92f)
                            lineTo(w * 0.08f, h * 0.5f)
                            close()
                        }
                        drawPath(diamond, Color.White, style = Stroke(width = 1.4.dp.toPx(), join = StrokeJoin.Round))
                    }
                    Text(
                        text = tr("Looks"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1
                    )
                    if (!active.isNullOrBlank()) {
                        Text(
                            text = active.removePrefix("RAWR ").removePrefix("AgX "),
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
        } else {
            Spacer(Modifier.weight(1f))
        }
        if (groups.isNotEmpty()) {
            LensRail(
                state = state,
                groups = groups,
                preferredVariants = preferred,
                enabled = true,
                overPreview = true,
                pickerOpen = picker,
                onOpenPicker = { showPicker(true) },
                onClosePicker = { showPicker(false) },
                onPickVariant = pick,
                onSelectLens = { dispatch(SelectLens(it)) },
                onOpenLensSettings = editLens,
                modifier = Modifier
                    .widthIn(max = if (picker) 480.dp else 216.dp)
                    .glass(CircleShape, source, style = GlassStyle.Clear, elevation = 6.dp)
                    .clip(CircleShape),
                obsidian = true
            )
        }
    }
}

@Composable
internal fun ObsidianDeck(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    groups: List<PhysicalLensGroup>,
    preferred: Map<String, String>,
    picker: Boolean,
    showPicker: (Boolean) -> Unit,
    pick: (String) -> Unit,
    editLens: (String) -> Unit,
    pro: Boolean,
    setPro: (Boolean) -> Unit,
    looks: Boolean,
    setLooks: (Boolean) -> Unit,
    panel: Boolean,
    profiles: RenderProfileQuickState,
    select: (com.rawr.camera.model.RenderProfileSelection) -> Unit,
    uri: Uri?,
    gallery: () -> Unit,
    renderer: () -> Unit,
    more: () -> Unit,
    monitoring: () -> Unit,
    aspect: () -> Unit,
    roomForExposure: Boolean,
    modifier: Modifier = Modifier
) {
    val accent = CaptureColors.Accent
    val haptics = LocalCaptureHaptics.current
    val monitorInteraction = remember { MutableInteractionSource() }
    val monitorPress = rememberLiquidPress(monitorInteraction)
    val aspectInteraction = remember { MutableInteractionSource() }
    val aspectPress = rememberLiquidPress(aspectInteraction)
    val toolsInteraction = remember { MutableInteractionSource() }
    val toolsPress = rememberLiquidPress(toolsInteraction)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!panel && looks) {
            ObsidianLooks(profiles, select) { setLooks(false) }
        } else if (!panel && pro) {
            ObsidianViewfinderRow(
                state = state,
                dispatch = dispatch,
                groups = groups,
                preferred = preferred,
                picker = picker,
                showPicker = showPicker,
                pick = pick,
                editLens = editLens,
                profiles = profiles,
                onOpenLooks = { setLooks(true) }
            )
            PrecisionPanel(state, dispatch)
        } else if (!panel && !picker && roomForExposure && ExposureParameter.Ev in state.exposureOwners()) {
            ExposureScrub(ExposureParameter.Ev, state, dispatch, Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        }

        if (!looks || panel) {
            val modeItems = listOf(
                LiquidSegmentItem(tr("Photo"), CaptureTestTags.captureMode("Photo")) {
                    haptics.selection()
                    setPro(false)
                },
                LiquidSegmentItem(tr("Pro"), "obsidian_pro") {
                    haptics.selection()
                    setPro(true)
                }
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag(CaptureTestTags.MODE_SELECTOR),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .liquidPressScale({ monitorPress.value })
                        .glass(CircleShape, style = GlassStyle.Chrome, pressProgress = { monitorPress.value }, elevation = 3.dp)
                        .clip(CircleShape)
                        .testTag("obsidian_monitor")
                        .semantics { contentDescription = "Monitoring and overlays" }
                        .clickable(
                            interactionSource = monitorInteraction,
                            indication = null,
                            role = Role.Button,
                            onClick = { haptics.selection(); monitoring() }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.size(18.dp)
                    )
                }

                LiquidSegmentedPill(
                    items = modeItems,
                    selectedIndex = if (pro) 1 else 0,
                    modifier = Modifier.width(184.dp),
                    glassStyle = GlassStyle.Chrome,
                    height = 48.dp,
                    fontSize = 15.sp,
                    activeTextColor = accent,
                    inactiveTextColor = Color.White.copy(alpha = 0.78f),
                    role = Role.Tab
                )

                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .liquidPressScale({ aspectPress.value })
                        .glass(CircleShape, style = GlassStyle.Chrome, pressProgress = { aspectPress.value }, elevation = 3.dp)
                        .clip(CircleShape)
                        .testTag("obsidian_aspect")
                        .semantics { contentDescription = "Aspect ratio" }
                        .clickable(
                            interactionSource = aspectInteraction,
                            indication = null,
                            role = Role.Button,
                            onClick = { haptics.selection(); aspect() }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AspectRatio,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(Modifier.size(50.dp), contentAlignment = Alignment.Center) {
                Thumbnail(state, uri, gallery, Modifier.size(48.dp), onLongClick = renderer)
            }
            Shutter(dispatch, Modifier, state.selfTimerRemainingMs != null, state.longExposure)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .liquidPressScale({ toolsPress.value })
                    .glass(CircleShape, style = GlassStyle.Chrome, pressProgress = { toolsPress.value }, elevation = 4.dp)
                    .clip(CircleShape)
                    .testTag("obsidian_tools")
                    .clickable(
                        interactionSource = toolsInteraction,
                        indication = null,
                        role = Role.Button,
                        onClickLabel = "All camera controls",
                        onClick = { haptics.selection(); more() }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.size(22.dp)) {
                    val r = 2.dp.toPx()
                    val cy = size.height * 0.5f
                    val cx = size.width * 0.5f
                    val step = 6.5.dp.toPx()
                    drawCircle(Color.White, r, Offset(cx - step, cy))
                    drawCircle(Color.White, r, Offset(cx, cy))
                    drawCircle(Color.White, r, Offset(cx + step, cy))
                }
            }
        }
    }
}
