package com.rawr.camera.ui

import com.rawr.camera.i18n.tr
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import com.rawr.camera.architecture.CaptureQuickEvent
import com.rawr.camera.architecture.CycleOutputFormat
import com.rawr.camera.architecture.SetExposureMode
import com.rawr.camera.architecture.SetExposureCandidate
import com.rawr.camera.model.capabilityFor
import com.rawr.camera.model.zeroEvCandidateId
import androidx.compose.material.icons.rounded.Refresh
import com.rawr.camera.architecture.SetFlashMode
import com.rawr.camera.architecture.SetFocusMode
import com.rawr.camera.architecture.SetManualFocus
import com.rawr.camera.architecture.SetWhiteBalanceMode
import com.rawr.camera.architecture.ToggleWhiteBalancePanel
import com.rawr.camera.model.CaptureOutputFormat
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.ExposureMode
import com.rawr.camera.model.ExposureParameter
import com.rawr.camera.model.FocusMode
import com.rawr.camera.model.ViewfinderQuickState
import com.rawr.camera.model.WhiteBalanceMode
import com.rawr.camera.model.exposureOwners
import com.rawr.camera.model.focusDistanceLabel
import com.rawr.camera.model.physicalLensGroups
import com.rawr.camera.settings.model.FlashMode
import com.rawr.camera.settings.model.HighlightProtection
import com.rawr.camera.settings.model.RawrMetering
import com.rawr.camera.ui.controls.ExposureScrub
import com.rawr.camera.ui.controls.MfExposureScrub
import com.rawr.camera.ui.controls.WhiteBalanceTemperatureRail
import com.rawr.camera.ui.controls.WhiteBalanceTintRail
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.outlined.FlashOn
import com.rawr.camera.ui.icons.outlined.Settings

internal data class ResolutionToggleModel(
    val label: String,
    val highlighted: Boolean,
    val nextLensId: String?,
    val detail: String
)

private val Mp200Pattern = Regex("""\b200\s*MP\b|^F\d{2,3}$|^\d+(?:\.\d+)?xF$""", RegexOption.IGNORE_CASE)
private val Mp25Pattern = Regex("""50>25|\b25\s*MP\b""", RegexOption.IGNORE_CASE)
private val Mp50Pattern = Regex("""\b50\s*MP\b|200>50|^HUW$|^[HQ]\d+(?:\.\d+)?x?$""", RegexOption.IGNORE_CASE)
private val DualGainPattern = Regex("""\b(DCG|DSG)\b|^D\d{2,3}$""", RegexOption.IGNORE_CASE)
private val CropZoomPattern = Regex("""^Z\d+$|\bISZ\b""", RegexOption.IGNORE_CASE)

/**
 * Resolves the top-bar resolution/mode badge and next cycle target for any device profile
 * (vivo X300 Pro/Ultra, vivo X200 Ultra, OPPO Find X8/X9 Ultra, Xiaomi 15/17 Ultra, or generic).
 */
internal fun resolveResolutionToggle(state: CaptureUiState): ResolutionToggleModel {
    val selectedId = state.selectedLensId
    val lenses = state.capabilities.lenses
    val groups = physicalLensGroups(lenses)
    val group = groups.firstOrNull { g -> g.lenses.any { it.id == selectedId } }
    val activeLens = lenses.firstOrNull { it.id == selectedId }
    val displayName = activeLens?.displayName?.trim().orEmpty().ifBlank { selectedId }
    val profile = state.capabilities.cameraProfileId
    val groupedVariants = group?.lenses?.takeIf { it.size > 1 }.orEmpty()

    val (label, highlighted) = when {
        Mp200Pattern.containsMatchIn(selectedId) || Mp200Pattern.containsMatchIn(displayName) -> "200 MP" to true
        Mp25Pattern.containsMatchIn(selectedId) || Mp25Pattern.containsMatchIn(displayName) -> "25 MP" to true
        Mp50Pattern.containsMatchIn(selectedId) || Mp50Pattern.containsMatchIn(displayName) -> "50 MP" to true
        DualGainPattern.containsMatchIn(selectedId) || DualGainPattern.containsMatchIn(displayName) -> {
            val tag = if (selectedId.contains("DSG", ignoreCase = true) || displayName.contains("DSG", ignoreCase = true)) "DSG" else "DCG"
            tag to true
        }
        CropZoomPattern.containsMatchIn(selectedId) || CropZoomPattern.containsMatchIn(displayName) -> {
            displayName to true
        }
        groupedVariants.isNotEmpty() ||
            profile.contains("vivo", ignoreCase = true) ||
            profile.contains("oppo", ignoreCase = true) ||
            profile.contains("xiaomi", ignoreCase = true) -> "12.5 MP" to false
        else -> displayName to false
    }

    val nextId = if (groupedVariants.isNotEmpty()) {
        val idx = groupedVariants.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)
        groupedVariants[(idx + 1) % groupedVariants.size].id
    } else null

    val detail = if (nextId != null) {
        val variantList = groupedVariants.joinToString(" · ") { it.displayName }
        "Tap to cycle this camera's RAW resolution or sensor mode ($variantList)."
    } else {
        "Active resolution for the selected lens. Multi-resolution modes aren't listed on this sensor."
    }

    return ResolutionToggleModel(label, highlighted, nextId, detail)
}

@Composable
internal fun ObsidianBar(
    state: CaptureUiState,
    quick: ViewfinderQuickState,
    dispatch: CaptureDispatch,
    onQuickEvent: (CaptureQuickEvent) -> Unit,
    enabled: Boolean,
    onSettings: () -> Unit,
    onLens: (String) -> Unit,
    totalZoom: Float = 1f,
    onToggleZoomDial: (() -> Unit)? = null
) {
    val brand = androidx.compose.ui.res.stringResource(com.rawr.camera.R.string.capture_brand)
    val toggle = resolveResolutionToggle(state)
    val format = CaptureOutputFormat.from(state.dngEnabled, state.jpegEnabled, state.capabilities.dngOnly)
    val formatLabel = when (format) {
        CaptureOutputFormat.Dng -> "RAW"
        CaptureOutputFormat.DngAndJpeg -> "RAW+JPG"
        CaptureOutputFormat.Jpeg -> "JPG"
    }
    val haptics = LocalCaptureHaptics.current
    val settingsInteraction = remember { MutableInteractionSource() }
    val settingsPress = rememberLiquidPress(settingsInteraction)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(CaptureDimens.TopBarHeight)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left cluster: clean non-interactive wordmark + flash + HL highlight-protection chip.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .height(34.dp)
                    .padding(start = 2.dp, end = 4.dp)
                    .testTag("obsidian_brand"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = brand,
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.2.sp,
                    maxLines = 1
                )
            }
            ObsidianFlashButton(state, dispatch, enabled)
            ObsidianHighlightChip(quick, onQuickEvent, enabled && !quick.locked)
            if (onToggleZoomDial != null) {
                val isDigital = state.digitalZoomFactor > 1.001f
                Box(
                    modifier = Modifier
                        .height(34.dp)
                        .widthIn(min = 38.dp)
                        .then(
                            if (isDigital) Modifier
                                .background(GlassSelectedFill, CircleShape)
                                .border(0.9.dp, GlassSelectedBorder, CircleShape)
                            else Modifier.glass(CircleShape, style = GlassStyle.Chrome, dock = true, elevation = 3.dp)
                        )
                        .clip(CircleShape)
                        .holdDetail(
                            "Zoom (${com.rawr.camera.model.ZoomTopology.formatZoom(totalZoom)})",
                            "Tap to open the 0.6×–20× zoom ruler and presets. You can also pinch the viewfinder."
                        )
                        .testTag("obsidian_zoom_trigger")
                        .clickable(enabled = enabled, role = Role.Button) {
                            haptics.selection()
                            onToggleZoomDial()
                        }
                        .padding(horizontal = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = com.rawr.camera.model.ZoomTopology.formatZoom(totalZoom),
                        color = if (isDigital) Color.White else Color.White.copy(alpha = 0.88f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = CaptureMono,
                        maxLines = 1
                    )
                }
            }
        }

        // Right cluster: unified format/resolution glass capsule + circular settings button.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .height(34.dp)
                    .glass(CircleShape, style = GlassStyle.Chrome, dock = true, elevation = 3.dp)
                    .clip(CircleShape),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .height(34.dp)
                        .widthIn(min = 44.dp)
                        .then(
                            if (toggle.highlighted) {
                                Modifier
                                    .padding(2.dp)
                                    .background(GlassSelectedFill, CircleShape)
                                    .border(0.85.dp, GlassSelectedBorder, CircleShape)
                            } else {
                                Modifier
                            }
                        )
                        .holdDetail("Sensor Mode (${toggle.label})", toggle.detail)
                        .testTag("obsidian_resolution")
                        .clickable(enabled = enabled && toggle.nextLensId != null, role = Role.Button) {
                            haptics.selection()
                            toggle.nextLensId?.let(onLens)
                        }
                        .padding(horizontal = if (toggle.highlighted) 8.dp else 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = toggle.label,
                        color = Color.White,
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
                        .widthIn(min = 42.dp)
                        .holdDetail(
                            "Output Format ($formatLabel)",
                            "Tap to cycle RAW (DNG), RAW+JPG, or JPG capture output."
                        )
                        .testTag(CaptureTestTags.TOPBAR_JPEG)
                        .clickable(enabled = enabled && !state.capabilities.dngOnly, role = Role.Button) {
                            haptics.selection()
                            dispatch(CycleOutputFormat)
                        }
                        .padding(horizontal = 9.dp),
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
                    .glass(CircleShape, style = GlassStyle.Chrome, pressProgress = { settingsPress.value }, dock = true, elevation = 3.dp)
                    .clip(CircleShape)
                    .holdDetail("Settings", "Configure lenses, image pipeline, LUTs, DNG/JPEG, and storage.")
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

@OptIn(ExperimentalFoundationApi::class)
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
    val tint = if (lit) Color.White else Color.White.copy(alpha = 0.90f)
    val flashInteraction = remember { MutableInteractionSource() }
    val flashPress = rememberLiquidPress(flashInteraction)
    Box(
        modifier = Modifier
            .size(34.dp)
            .liquidPressScale({ flashPress.value })
            .glass(
                CircleShape,
                style = GlassStyle.Chrome,
                selected = lit,
                pressProgress = { flashPress.value },
                dock = true,
                elevation = 3.dp
            )
            .clip(CircleShape)
            .holdDetail("Flash ($label)", "Cycle Off, Auto and On. Hold briefly for torch.")
            .testTag(CaptureTestTags.TOPBAR_FLASH)
            .semantics {
                contentDescription = "Flash $label. Tap to change. Hold for the torch."
            }
            .combinedClickable(
                interactionSource = flashInteraction,
                indication = null,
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
private fun ObsidianHighlightChip(
    quick: ViewfinderQuickState,
    onQuickEvent: (CaptureQuickEvent) -> Unit,
    enabled: Boolean
) {
    val haptics = LocalCaptureHaptics.current
    val interaction = remember { MutableInteractionSource() }
    val press = rememberLiquidPress(interaction)
    var lastNonHighMetering by remember { mutableStateOf(RawrMetering.Matrix) }
    if (quick.rawrAeEnabled && quick.rawrAe.metering != RawrMetering.Highlight) {
        lastNonHighMetering = quick.rawrAe.metering
    }
    var lastNonHighProtection by remember { mutableStateOf(HighlightProtection.Normal) }
    if (!quick.rawrAeEnabled && quick.deviceAe.highlightProtection != HighlightProtection.High) {
        lastNonHighProtection = quick.deviceAe.highlightProtection
    }
    val active = if (quick.rawrAeEnabled) {
        quick.rawrAe.metering == RawrMetering.Highlight
    } else {
        quick.deviceAe.highlightProtection == HighlightProtection.High
    }
    Box(
        modifier = Modifier
            .size(34.dp)
            .liquidPressScale({ press.value })
            .then(
                if (active) Modifier
                    .background(GlassSelectedFill, CircleShape)
                    .border(0.9.dp, GlassSelectedBorder, CircleShape)
                else Modifier.glass(
                    CircleShape,
                    style = GlassStyle.Chrome,
                    pressProgress = { press.value },
                    dock = true,
                    elevation = 3.dp
                )
            )
            .clip(CircleShape)
            .holdDetail(
                "Highlight Protection (HL)",
                "One-tap highlight-weighted metering to prevent clipping bright skies and neon highlights."
            )
            .testTag("obsidian_hl")
            .semantics { contentDescription = if (active) "Highlight metering on" else "Highlight metering off" }
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button
            ) {
                haptics.selection()
                if (quick.rawrAeEnabled) {
                    val target = if (active) lastNonHighMetering else RawrMetering.Highlight
                    onQuickEvent(CaptureQuickEvent.SetMetering(target))
                } else {
                    val target = if (active) lastNonHighProtection else HighlightProtection.High
                    onQuickEvent(CaptureQuickEvent.SetHighlightProtection(target))
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "HL",
            color = if (active) Color.White else Color.White.copy(alpha = 0.86f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.4.sp,
            maxLines = 1
        )
    }
}

private enum class PrecisionTab { Exposure, WhiteBalance, Focus }

@Composable
internal fun PrecisionPanel(state: CaptureUiState, dispatch: CaptureDispatch) {
    var param by rememberSaveable { mutableStateOf(state.exposureOwners().first()) }
    var tab by rememberSaveable { mutableStateOf(PrecisionTab.Exposure) }
    val liveState = rememberLiveState(state)
    val owners = state.exposureOwners()
    val haptics = LocalCaptureHaptics.current
    // The lens follows the user's choice while the camera confirms the new mode.
    val active = param
    val accent = CaptureColors.Accent

    fun choose(p: ExposureParameter, mode: ExposureMode) {
        tab = PrecisionTab.Exposure
        if (state.exposureControl.mode != mode && (p !in owners || p == ExposureParameter.Ev)) {
            dispatch(SetExposureMode(mode))
        }
        param = p
    }

    val selectedIndex = when {
        tab == PrecisionTab.WhiteBalance -> 3
        tab == PrecisionTab.Focus -> 4
        active == ExposureParameter.Iso -> 0
        active == ExposureParameter.Shutter -> 1
        else -> 2
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .glass(continuousShape(24.dp), source = LocalGlass.current, style = GlassStyle.Frosted, dock = true, elevation = 8.dp)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        LivePrecisionHeader(
            state = state,
            liveState = liveState,
            selectedIndex = selectedIndex,
            tab = tab,
            onChoose = ::choose,
            onToggleWb = {
                if (tab == PrecisionTab.WhiteBalance || !state.capabilities.manualWhiteBalanceSupported) {
                    dispatch(ToggleWhiteBalancePanel)
                } else {
                    tab = PrecisionTab.WhiteBalance
                }
            },
            onOpenFocus = { tab = PrecisionTab.Focus },
            modifier = Modifier.weight(1f)
        )
        androidx.compose.material3.IconButton(
            modifier = Modifier.testTag("precision_reset")
                .holdDetail("Reset Pro", "Restore automatic exposure, zero EV, automatic focus and white balance."),
            onClick = {
                haptics.selection()
                dispatch(SetExposureMode(ExposureMode.Auto))
                val ev = state.capabilities.capabilityFor(ExposureParameter.Ev)
                if (ev.candidates.isNotEmpty()) dispatch(SetExposureCandidate(ExposureParameter.Ev, ev.zeroEvCandidateId()))
                dispatch(SetWhiteBalanceMode(WhiteBalanceMode.Auto))
                dispatch(SetFocusMode(FocusMode.Af))
                param = ExposureParameter.Ev
                tab = PrecisionTab.Exposure
            }
        ) {
            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Refresh,
                "Reset Pro", tint = Color.White, modifier = Modifier.size(20.dp))
        }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(Color.White.copy(alpha = 0.10f))
        )
        when (tab) {
            PrecisionTab.WhiteBalance -> {
                val awbInteraction = remember { MutableInteractionSource() }
                val awbPress = rememberLiquidPress(awbInteraction)
                Row(Modifier.height(CaptureDimens.ExposureControlHeight), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .height(32.dp)
                            .liquidPressScale({ awbPress.value })
                            .glass(
                                CircleShape,
                                source = null,
                                style = GlassStyle.Chrome,
                                selected = state.whiteBalanceMode == WhiteBalanceMode.Auto,
                                pressProgress = { awbPress.value },
                                elevation = 0.dp
                            )
                            .clip(CircleShape)
                            .holdDetail("Auto White Balance", "Reset white balance temperature and tint back to Automatic.")
                            .testTag("precision_auto_wb")
                            .clickable(
                                interactionSource = awbInteraction,
                                indication = null,
                                role = Role.Button
                            ) { dispatch(SetWhiteBalanceMode(WhiteBalanceMode.Auto)) }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (state.whiteBalanceMode == WhiteBalanceMode.Auto) "AWB" else "Auto",
                            color = accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    WhiteBalanceTemperatureRail(state, dispatch, Modifier.weight(1f).testTag("precision_kelvin"))
                    WhiteBalanceTintRail(state, dispatch, Modifier.weight(1f).testTag("precision_tint"))
                }
            }
            PrecisionTab.Focus -> {
                val afInteraction = remember { MutableInteractionSource() }
                val afPress = rememberLiquidPress(afInteraction)
                val latestFocusMode by rememberUpdatedState(state.focus.mode)
                val latestDispatch by rememberUpdatedState(dispatch)
                val focusDispatch: CaptureDispatch = remember {
                    { action ->
                        if (action is SetManualFocus && latestFocusMode != FocusMode.Mf) {
                            latestDispatch(SetFocusMode(FocusMode.Mf))
                        }
                        latestDispatch(action)
                    }
                }
                val afLabel = when (state.focus.mode) {
                    FocusMode.Af -> "AF"
                    FocusMode.AfLock -> "AFL"
                    FocusMode.Mf -> "Auto"
                }
                Row(Modifier.height(CaptureDimens.ExposureControlHeight), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .height(32.dp)
                            .liquidPressScale({ afPress.value })
                            .glass(
                                CircleShape,
                                source = null,
                                style = GlassStyle.Chrome,
                                selected = state.focus.mode != FocusMode.Mf,
                                pressProgress = { afPress.value },
                                elevation = 0.dp
                            )
                            .clip(CircleShape)
                            .holdDetail("Autofocus (AF)", "Return to continuous autofocus, or toggle AF Lock while in autofocus.")
                            .testTag("precision_auto_focus")
                            .clickable(
                                interactionSource = afInteraction,
                                indication = null,
                                role = Role.Button
                            ) {
                                haptics.selection()
                                val next = if (state.focus.mode == FocusMode.Af) FocusMode.AfLock else FocusMode.Af
                                dispatch(SetFocusMode(next))
                            }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = afLabel,
                            color = if (state.focus.mode == FocusMode.Mf) Color.White.copy(alpha = 0.90f) else accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Box(Modifier.weight(1f).testTag("precision_mf_rail")) {
                        MfExposureScrub(state, focusDispatch, Modifier.fillMaxWidth())
                    }
                }
            }
            PrecisionTab.Exposure -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.TextButton(
                        modifier = Modifier.height(CaptureDimens.ExposureControlHeight).testTag("precision_auto")
                            .holdDetail("Auto", "Release this exposure lock or return compensation to zero."),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp),
                        onClick = {
                            haptics.selection()
                            val mode = state.exposureControl.mode
                            val next = autoModeFor(mode, active)
                            if (mode != next) dispatch(SetExposureMode(next))
                            if (active == ExposureParameter.Ev) {
                                val ev = state.capabilities.capabilityFor(active)
                                if (ev.candidates.isNotEmpty()) dispatch(SetExposureCandidate(active, ev.zeroEvCandidateId()))
                            }
                            param = ExposureParameter.Ev
                        }
                    ) { Text(tr("Auto"), color = accent, fontSize = 13.sp, maxLines = 1) }
                    key(active) {
                        ExposureScrub(active, state, dispatch, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun LivePrecisionHeader(
    state: CaptureUiState,
    liveState: () -> CaptureUiState,
    selectedIndex: Int,
    tab: PrecisionTab,
    onChoose: (ExposureParameter, ExposureMode) -> Unit,
    onToggleWb: () -> Unit,
    onOpenFocus: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Only this compact header reads 10 Hz live AE/AF/WB readouts so the outer frosted glass and rails never recompose.
    val live = liveState()
    val applied = live.exposureApplied
    val focusLabel = when (live.focus.mode) {
        FocusMode.Mf -> live.focusDistanceLabel()
        FocusMode.AfLock -> "AFL"
        FocusMode.Af -> "AF"
    }
    val items = listOf(
        LiquidSegmentItem(
            applied.iso?.displayLabel ?: "Auto",
            "precision_iso",
            "ISO",
            hintTitle = "ISO Sensitivity",
            hintDetail = "Set ISO manually. Use Auto beside the scale to release the ISO lock."
        ) {
            onChoose(ExposureParameter.Iso, ExposureMode.IsoPriority)
        },
        LiquidSegmentItem(
            applied.shutter?.displayLabel ?: "Auto",
            "precision_shutter",
            tr("Shutter"),
            hintTitle = "Shutter Speed",
            hintDetail = "Set exposure time in Shutter Priority mode to freeze motion or capture light trails."
        ) {
            onChoose(ExposureParameter.Shutter, ExposureMode.ShutterPriority)
        },
        LiquidSegmentItem(
            applied.evOrMeter?.displayLabel ?: "0",
            "precision_ev",
            "EV",
            hintTitle = "Exposure Compensation (EV)",
            hintDetail = "Bias auto exposure brighter or darker across -3.0 to +3.0 stops."
        ) {
            onChoose(ExposureParameter.Ev, ExposureMode.Auto)
        },
        LiquidSegmentItem(
            live.whiteBalanceTemperatureK.toString() + "K",
            "precision_wb",
            "WB",
            hintTitle = "White Balance",
            hintDetail = "Adjust Kelvin temperature & green/magenta tint manually, or open preset palettes."
        ) { onToggleWb() },
        LiquidSegmentItem(
            focusLabel,
            "precision_mf",
            tr("Focus"),
            hintTitle = "Manual Focus (MF)",
            hintDetail = "Drag the focus ruler from near to infinity (∞) for manual focus, or tap AF to return to autofocus."
        ) { onOpenFocus() }
    )
    LiquidSegmentedPill(
        items = items,
        selectedIndex = selectedIndex,
        modifier = modifier,
        height = 52.dp,
        fontSize = 12.sp,
        activeTextColor = Color.White,
        inactiveTextColor = Color.White.copy(alpha = 0.74f),
        role = Role.Button
    )
}

internal fun autoModeFor(mode: ExposureMode, parameter: ExposureParameter): ExposureMode = when (parameter) {
    ExposureParameter.Iso -> if (mode == ExposureMode.Manual || mode == ExposureMode.ShutterPriority)
        ExposureMode.ShutterPriority else ExposureMode.Auto
    ExposureParameter.Shutter -> if (mode == ExposureMode.Manual || mode == ExposureMode.IsoPriority)
        ExposureMode.IsoPriority else ExposureMode.Auto
    ExposureParameter.Ev -> if (mode == ExposureMode.Manual) ExposureMode.Auto else mode
}
