package com.rawr.camera.ui

import com.rawr.camera.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.architecture.CycleOutputFormat
import com.rawr.camera.architecture.SetExposureMode
import com.rawr.camera.architecture.SetFlashMode
import com.rawr.camera.architecture.SetWhiteBalanceMode
import com.rawr.camera.architecture.ToggleWhiteBalancePanel
import com.rawr.camera.model.CaptureOutputFormat
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.ExposureMode
import com.rawr.camera.model.ExposureParameter
import com.rawr.camera.model.WhiteBalanceMode
import com.rawr.camera.model.exposureOwners
import com.rawr.camera.settings.model.FlashMode
import com.rawr.camera.ui.controls.ExposureScrub
import com.rawr.camera.ui.controls.WhiteBalanceTemperatureRail
import com.rawr.camera.ui.controls.WhiteBalanceTintRail
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.outlined.FlashOn
import com.rawr.camera.ui.icons.outlined.Settings
import com.rawr.camera.ui.icons.rounded.ChevronRight

@Composable
internal fun ObsidianBar(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    enabled: Boolean,
    onSettings: () -> Unit,
    onFullControls: () -> Unit,
    onLens: (String) -> Unit
) {
    val selected = state.selectedLensId
    val profile = state.capabilities.cameraProfileId
    val pair = when (selected) {
        "H1x", "1x" -> listOf("1x", "H1x")
        "H3.5x", "3.5x" -> listOf("3.5x", "H3.5x")
        else -> emptyList()
    }.takeIf { it.isNotEmpty() && it.all { id -> state.capabilities.lenses.any { lens -> lens.id == id } } }
    val format = CaptureOutputFormat.from(state.dngEnabled, state.jpegEnabled, state.capabilities.dngOnly)
    val high = selected.startsWith("H")
    val resolution = when {
        pair != null && high -> "50 MP"
        pair != null -> "12.5 MP"
        selected == "UW" && profile.contains("vivo", true) -> "12.5 MP"
        else -> selected
    }
    val formatLabel = when (format) {
        CaptureOutputFormat.Dng -> "RAW"
        CaptureOutputFormat.DngAndJpeg -> "RAW+JPG"
        CaptureOutputFormat.Jpeg -> "JPG"
    }
    val haptics = LocalCaptureHaptics.current
    val controlsInteraction = remember { MutableInteractionSource() }
    val controlsPress = rememberLiquidPress(controlsInteraction)
    val settingsInteraction = remember { MutableInteractionSource() }
    val settingsPress = rememberLiquidPress(settingsInteraction)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(CaptureDimens.TopBarHeight)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left cluster: RAWR full-controls pill + circular flash button.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .height(34.dp)
                    .liquidPressScale({ controlsPress.value })
                    .glass(CircleShape, style = GlassStyle.Chrome, pressProgress = { controlsPress.value }, elevation = 3.dp)
                    .clip(CircleShape)
                    .testTag("obsidian_all_controls")
                    .clickable(
                        interactionSource = controlsInteraction,
                        indication = null,
                        enabled = enabled,
                        role = Role.Button,
                        onClickLabel = "Full controls",
                        onClick = { haptics.selection(); onFullControls() }
                    )
                    .padding(start = 11.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "RAWR",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp,
                    maxLines = 1
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.65f),
                    modifier = Modifier.size(14.dp)
                )
            }
            ObsidianFlashButton(state, dispatch, enabled)
        }

        // Right cluster: unified format/resolution glass capsule + circular settings button.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .height(34.dp)
                    .glass(CircleShape, style = GlassStyle.Chrome, elevation = 3.dp)
                    .clip(CircleShape),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .height(34.dp)
                        .widthIn(min = 50.dp)
                        .testTag("obsidian_resolution")
                        .clickable(enabled = enabled && pair != null, role = Role.Button) {
                            haptics.selection()
                            pair?.let { onLens(if (high) it.first() else it.last()) }
                        }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = resolution,
                        color = if (pair != null && high) CaptureColors.Accent else Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    Modifier
                        .width(0.75.dp)
                        .height(16.dp)
                        .background(Color.White.copy(alpha = 0.16f))
                )
                Box(
                    modifier = Modifier
                        .height(34.dp)
                        .widthIn(min = 48.dp)
                        .testTag(CaptureTestTags.TOPBAR_JPEG)
                        .clickable(enabled = enabled && !state.capabilities.dngOnly, role = Role.Button) {
                            haptics.selection()
                            dispatch(CycleOutputFormat)
                        }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = formatLabel,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .liquidPressScale({ settingsPress.value })
                    .glass(CircleShape, style = GlassStyle.Chrome, pressProgress = { settingsPress.value }, elevation = 3.dp)
                    .clip(CircleShape)
                    .testTag(CaptureTestTags.TOPBAR_SETTINGS)
                    .semantics { contentDescription = "Open Settings" }
                    .clickable(
                        interactionSource = settingsInteraction,
                        indication = null,
                        enabled = enabled,
                        role = Role.Button,
                        onClick = { haptics.selection(); onSettings() }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun ObsidianFlashButton(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    enabled: Boolean
) {
    val haptics = LocalCaptureHaptics.current
    val flashMode = state.flashMode
    val lit = flashMode != FlashMode.Off
    val label = flashMode.label.uppercase()
    val tint = if (lit) CaptureColors.Accent else Color.White.copy(alpha = 0.90f)
    Box(
        modifier = Modifier
            .size(34.dp)
            .glass(CircleShape, style = GlassStyle.Chrome, elevation = 3.dp)
            .clip(CircleShape)
            .testTag(CaptureTestTags.TOPBAR_FLASH)
            .semantics {
                contentDescription = "Flash $label. Tap to change. Hold for the torch."
            }
            .captureCombinedClickable(
                shape = CircleShape,
                enabled = enabled,
                role = Role.Button,
                onLongClickLabel = "Torch",
                onLongClick = {
                    haptics.longPress()
                    dispatch(SetFlashMode(flashMode.longPressed()))
                },
                onClick = {
                    haptics.selection()
                    dispatch(SetFlashMode(flashMode.tapped()))
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Outlined.FlashOn,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(17.dp)
        )
        if (flashMode == FlashMode.Auto) {
            Text(
                text = "A",
                color = CaptureColors.Accent,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = (-6).dp, y = (-4).dp)
            )
        } else if (flashMode == FlashMode.Torch) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = (-4).dp)
                    .size(4.dp)
                    .background(CaptureColors.Accent, CircleShape)
            )
        }
    }
}

@Composable
internal fun PrecisionPanel(state: CaptureUiState, dispatch: CaptureDispatch) {
    var param by rememberSaveable { mutableStateOf(state.exposureOwners().first()) }
    var wb by rememberSaveable { mutableStateOf(false) }
    val live = state.withLiveReadouts()
    val applied = live.exposureApplied
    val owners = state.exposureOwners()
    // The lens follows the user's choice while the camera confirms the new mode.
    val active = param
    val accent = CaptureColors.Accent

    fun choose(p: ExposureParameter, mode: ExposureMode) {
        wb = false
        if (state.exposureControl.mode != mode && (p !in owners || p == ExposureParameter.Ev)) {
            dispatch(SetExposureMode(mode))
        }
        param = p
    }

    val selectedIndex = when {
        wb -> 3
        active == ExposureParameter.Iso -> 0
        active == ExposureParameter.Shutter -> 1
        else -> 2
    }
    val items = listOf(
        LiquidSegmentItem(applied.iso?.displayLabel ?: "Auto", "precision_iso", "ISO") {
            choose(ExposureParameter.Iso, ExposureMode.IsoPriority)
        },
        LiquidSegmentItem(applied.shutter?.displayLabel ?: "Auto", "precision_shutter", tr("Shutter")) {
            choose(ExposureParameter.Shutter, ExposureMode.ShutterPriority)
        },
        LiquidSegmentItem(applied.evOrMeter?.displayLabel ?: "0", "precision_ev", "EV") {
            choose(ExposureParameter.Ev, ExposureMode.Auto)
        },
        LiquidSegmentItem(live.whiteBalanceTemperatureK.toString() + " K", "precision_wb", "WB") {
            if (wb || !state.capabilities.manualWhiteBalanceSupported) dispatch(ToggleWhiteBalancePanel)
            else wb = true
        }
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .glass(RoundedCornerShape(24.dp), source = LocalGlass.current, style = GlassStyle.Frosted, elevation = 8.dp)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        LiquidSegmentedPill(
            items = items,
            selectedIndex = selectedIndex,
            modifier = Modifier.fillMaxWidth(),
            height = 52.dp,
            fontSize = 13.sp,
            activeTextColor = accent,
            inactiveTextColor = Color.White.copy(alpha = 0.80f),
            role = Role.Button
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(Color.White.copy(alpha = 0.10f))
        )
        if (wb) {
            Row(Modifier.height(CaptureDimens.ExposureControlHeight), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (state.whiteBalanceMode == WhiteBalanceMode.Auto) "AWB" else "Auto",
                    color = accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .testTag("precision_auto_wb")
                        .clip(CircleShape)
                        .clickable { dispatch(SetWhiteBalanceMode(WhiteBalanceMode.Auto)) }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                )
                Spacer(Modifier.width(4.dp))
                WhiteBalanceTemperatureRail(state, dispatch, Modifier.weight(1f).testTag("precision_kelvin"))
                WhiteBalanceTintRail(state, dispatch, Modifier.weight(1f).testTag("precision_tint"))
            }
        } else {
            key(active) {
                ExposureScrub(active, state, dispatch, Modifier.fillMaxWidth())
            }
        }
    }
}
