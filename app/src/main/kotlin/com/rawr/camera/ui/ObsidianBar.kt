package com.rawr.camera.ui

import com.rawr.camera.model.evReadout
import com.rawr.camera.i18n.tr
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalWindowInfo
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
import com.rawr.camera.architecture.SetOutputFormat
import com.rawr.camera.architecture.ToggleMultiframe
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
import com.rawr.camera.model.LensCapability
import com.rawr.camera.model.ViewfinderQuickState
import com.rawr.camera.model.WhiteBalanceMode
import com.rawr.camera.model.ZoomTopology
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
private val Mp25Pattern = Regex("""50>25|\b25\s*MP\b|^H\d+(?:\.\d+)?x25$""", RegexOption.IGNORE_CASE)
private val Mp50Pattern = Regex("""\b50\s*MP\b|200>50|^HUW$|^[HQ]\d+(?:\.\d+)?x?$""", RegexOption.IGNORE_CASE)
private val DualGainPattern = Regex("""\b(DCG|DSG)\b|^D\d{2,3}$""", RegexOption.IGNORE_CASE)
private val CropZoomPattern = Regex("""^Z\d+$|\bISZ\b""", RegexOption.IGNORE_CASE)
private val DistinctZoomLabelPattern = Regex("""^\d+(?:\.\d+)?\s*[x×]$""", RegexOption.IGNORE_CASE)

internal fun resolutionChipLabel(lens: LensCapability, indexInGroup: Int): String = when {
    Mp200Pattern.containsMatchIn(lens.id) || Mp200Pattern.containsMatchIn(lens.displayName) -> "200 MP"
    Mp25Pattern.containsMatchIn(lens.id) || Mp25Pattern.containsMatchIn(lens.displayName) -> "25 MP"
    Mp50Pattern.containsMatchIn(lens.id) || Mp50Pattern.containsMatchIn(lens.displayName) -> "50 MP"
    DualGainPattern.containsMatchIn(lens.id) || DualGainPattern.containsMatchIn(lens.displayName) ->
        if (lens.id.contains("DSG", true) || lens.displayName.contains("DSG", true)) "DSG" else "DCG"
    CropZoomPattern.containsMatchIn(lens.id) || CropZoomPattern.containsMatchIn(lens.displayName) ->
        lens.displayName.trim().ifBlank { lens.id }
    indexInGroup > 0 -> {
        val display = lens.displayName.trim()
        val rawId = lens.id.trim()
        when {
            DistinctZoomLabelPattern.matches(display) -> display
            DistinctZoomLabelPattern.matches(rawId) -> rawId
            else -> "12.5 MP"
        }
    }
    else -> "12.5 MP"
}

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
        ZoomTopology.highResTier(selectedId, displayName) == 200 -> "200 MP" to true
        ZoomTopology.highResTier(selectedId, displayName) == 25 -> "25 MP" to true
        ZoomTopology.highResTier(selectedId, displayName) == 50 -> "50 MP" to true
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
    onStrip: (InlineStrip, Float) -> Unit
) {
    val brand = androidx.compose.ui.res.stringResource(com.rawr.camera.R.string.capture_brand)
    val toggle = resolveResolutionToggle(state)
    val portraitActive = state.portraitAperture != null
    val format = CaptureOutputFormat.from(state.dngEnabled, state.jpegEnabled, state.capabilities.dngOnly)
    val formatLabel = if (portraitActive) "RAW" else when (format) {
        CaptureOutputFormat.Dng -> "RAW"
        CaptureOutputFormat.DngAndJpeg -> "RAW+JPG"
        CaptureOutputFormat.Jpeg -> "JPG"
    }
    val haptics = LocalCaptureHaptics.current
    val settingsInteraction = remember { MutableInteractionSource() }
    val settingsPress = rememberLiquidPress(settingsInteraction)
    val windowWidth = LocalWindowInfo.current.containerSize.width.toFloat().coerceAtLeast(1f)
    var hdrAnchorX by remember { mutableFloatStateOf(0.47f) }
    var resAnchorX by remember { mutableFloatStateOf(0.64f) }
    var fmtAnchorX by remember { mutableFloatStateOf(0.79f) }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val compactBar = maxWidth < 390.dp
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .cameraBodySurface()
                .padding(horizontal = if (compactBar) 8.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
        // Left cluster: signature Leica registration dot + tracked PRISM wordmark.
        Row(
            modifier = Modifier
                .height(32.dp)
                .padding(end = 4.dp)
                .testTag("obsidian_brand"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(
                Modifier
                    .size(9.dp)
                    .background(LocalPalette.current.accent, CircleShape)
            )
            Text(
                text = brand,
                color = Color(0xFFF5F5F7),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 2.sp,
                maxLines = 1
            )
        }

        // Right cluster: Flash · HDR+ · Unified 50MP/RAW plate · Settings Gear.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compactBar) 4.dp else 6.dp)
        ) {
            ObsidianFlashButton(state, dispatch, enabled && state.night == null)
            val hdr = HdrChoice.current(quick.ultraHdr, state.experimentalMultiframeEnabled)
            val hdrHighlighted = !portraitActive && hdr != HdrChoice.Off
            Box(
                Modifier
                    .height(28.dp)
                    .widthIn(min = if (compactBar) 36.dp else 42.dp)
                    .background(Color(0xFF0E1015), CircleShape)
                    .border(
                        width = 1.dp,
                        brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                            if (hdrHighlighted) listOf(LocalPalette.current.accent.copy(alpha = 0.72f), LocalPalette.current.accent.copy(alpha = 0.28f))
                            else listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.06f))
                        ),
                        shape = CircleShape
                    )
                    .clip(CircleShape)
                    .onGloballyPositioned { coords ->
                        hdrAnchorX = ((coords.positionInRoot().x + coords.size.width * 0.5f) / windowWidth).coerceIn(0.08f, 0.92f)
                    }
                    .testTag("obsidian_hdr")
                    .holdDetail(
                        "HDR",
                        if (portraitActive) "Portrait mode captures a single-frame RAW exposure with multiframe off."
                        else "Ultra HDR adds a JPEG gain map. HDR+ uses your selected multiframe engine."
                    )
                    .clickable(enabled = enabled && !quick.locked && state.night == null && !portraitActive) {
                        haptics.selection(); onStrip(InlineStrip.Hdr, hdrAnchorX)
                    }
                    .padding(horizontal = if (compactBar) 6.dp else 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (portraitActive) "HDR" else hdr.short,
                    color = if (!hdrHighlighted) Color.White.copy(alpha = 0.72f) else Color(0xFFF5F5F7),
                    fontSize = 10.sp,
                    fontFamily = CaptureMono,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
            Row(
                modifier = Modifier
                    .height(30.dp)
                    .background(Color(0xFF0E1015), CircleShape)
                    .border(
                        width = 1.dp,
                        brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.07f))
                        ),
                        shape = CircleShape
                    )
                    .clip(CircleShape),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .height(30.dp)
                        .widthIn(min = if (compactBar) 36.dp else 42.dp)
                        .then(
                            if (toggle.highlighted && !portraitActive) {
                                Modifier
                                    .padding(2.dp)
                                    .background(GlassSelectedFill, CircleShape)
                                    .border(0.85.dp, GlassSelectedBorder, CircleShape)
                            } else Modifier
                        )
                        .onGloballyPositioned { coords ->
                            resAnchorX = ((coords.positionInRoot().x + coords.size.width * 0.5f) / windowWidth).coerceIn(0.08f, 0.92f)
                        }
                        .holdDetail(
                            "Sensor Mode (${toggle.label})",
                            when {
                                portraitActive -> "Portrait mode uses the standard single-frame sensor mode for depth bokeh."
                                state.night == null -> toggle.detail
                                else -> "Night uses the burst-capable sensor mode."
                            }
                        )
                        .testTag("obsidian_resolution")
                        .clickable(
                            enabled = enabled && state.night == null && !portraitActive && toggle.nextLensId != null,
                            role = Role.Button
                        ) {
                            haptics.selection()
                            onStrip(InlineStrip.Resolution, resAnchorX)
                        }
                        .padding(horizontal = if (compactBar) 6.dp else 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (quick.superResolution2x && state.experimentalMultiframeEnabled &&
                            !state.fullSizeCapture && !toggle.highlighted) "2× SR" else toggle.label,
                        color = if (portraitActive) Color.White.copy(alpha = 0.45f) else Color(0xFFF5F5F7),
                        fontSize = 10.sp,
                        fontFamily = CaptureMono,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    Modifier
                        .width(0.75.dp)
                        .height(14.dp)
                        .background(Color.White.copy(alpha = 0.14f))
                )
                val rawActive = portraitActive || format != CaptureOutputFormat.Jpeg
                Box(
                    modifier = Modifier
                        .height(30.dp)
                        .widthIn(min = if (compactBar) 34.dp else 40.dp)
                        .then(
                            if (rawActive) {
                                Modifier
                                    .padding(2.5.dp)
                                    .background(Color(0xFFF5F5F7), CircleShape)
                            } else Modifier
                        )
                        .onGloballyPositioned { coords ->
                            fmtAnchorX = ((coords.positionInRoot().x + coords.size.width * 0.5f) / windowWidth).coerceIn(0.08f, 0.92f)
                        }
                        .holdDetail(
                            "Output Format ($formatLabel)",
                            if (portraitActive) "Portrait captures single-frame RAW and develops a companion bokeh JPEG when the depth model is installed."
                            else "Tap to choose RAW (DNG), RAW+JPG, or JPG capture output."
                        )
                        .testTag(CaptureTestTags.TOPBAR_JPEG)
                        .clickable(enabled = enabled && !state.capabilities.dngOnly && !portraitActive, role = Role.Button) {
                            haptics.selection()
                            onStrip(InlineStrip.Format, fmtAnchorX)
                        }
                        .padding(horizontal = if (compactBar) 6.dp else if (rawActive) 8.dp else 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = formatLabel,
                        color = if (rawActive) Color(0xFF08090B) else Color(0xFFF5F5F7),
                        fontSize = 10.sp,
                        fontFamily = CaptureMono,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .liquidPressScale({ settingsPress.value })
                    .background(Color(0xFF13161E), CircleShape)
                    .border(
                        width = 1.dp,
                        brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.12f))
                        ),
                        shape = CircleShape
                    )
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
                    tint = Color(0xFFF5F5F7),
                    modifier = Modifier.size(18.dp)
                )
            }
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
            .size(30.dp)
            .liquidPressScale({ flashPress.value })
            .background(Color(0xFF0E1015), CircleShape)
            .border(
                width = 1.dp,
                brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                    if (lit) listOf(LocalPalette.current.accent.copy(alpha = 0.72f), LocalPalette.current.accent.copy(alpha = 0.30f))
                    else listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.08f))
                ),
                shape = CircleShape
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
internal fun ObsidianHighlightChip(
    quick: ViewfinderQuickState,
    onQuickEvent: (CaptureQuickEvent) -> Unit,
    enabled: Boolean,
    onStrip: (InlineStrip, Float) -> Unit,
    compact: Boolean = false
) {
    val haptics = LocalCaptureHaptics.current
    val interaction = remember { MutableInteractionSource() }
    val press = rememberLiquidPress(interaction)
    val windowWidth = LocalWindowInfo.current.containerSize.width.toFloat().coerceAtLeast(1f)
    var hlAnchorX by remember { mutableFloatStateOf(0.20f) }
    var lastNonHighProtection by remember { mutableStateOf(HighlightProtection.Normal) }
    if (!quick.rawrAeEnabled && quick.deviceAe.highlightProtection != HighlightProtection.High) {
        lastNonHighProtection = quick.deviceAe.highlightProtection
    }
    val metering = quick.rawrAe.metering
    val ettrActive = quick.rawrAeEnabled && (metering == RawrMetering.Ettr05 || metering == RawrMetering.Ettr10)
    val active = if (quick.rawrAeEnabled) {
        metering == RawrMetering.Highlight || ettrActive
    } else {
        quick.deviceAe.highlightProtection == HighlightProtection.High
    }
    val chipLabel = if (ettrActive) "ETTR" else "HL"
    Box(
        modifier = Modifier
            .height(if (compact) 22.dp else 34.dp)
            .widthIn(min = if (compact) (if (ettrActive) 38.dp else 28.dp) else (if (ettrActive) 44.dp else 34.dp))
            .liquidPressScale({ press.value })
            .background(Color(0xFF0E1015), CircleShape)
            .border(
                width = 1.dp,
                brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                    if (active) listOf(LocalPalette.current.accent.copy(alpha = 0.75f), LocalPalette.current.accent.copy(alpha = 0.32f))
                    else listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.06f))
                ),
                shape = CircleShape
            )
            .clip(CircleShape)
            .onGloballyPositioned { coords ->
                hlAnchorX = ((coords.positionInRoot().x + coords.size.width * 0.5f) / windowWidth).coerceIn(0.08f, 0.92f)
            }
            .holdDetail(
                "Highlight & Auto-ETTR",
                "Choose Highlight Safe metering or Expose To The Right (ETTR +0.5 / +1.0 EV) for maximum highlight-safe sensor detail in DNG."
            )
            .testTag("obsidian_hl")
            .semantics {
                contentDescription = when {
                    ettrActive -> "Auto-ETTR active"
                    active -> "Highlight metering on"
                    else -> "Highlight metering off"
                }
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button
            ) {
                haptics.selection()
                if (quick.rawrAeEnabled) {
                    onStrip(InlineStrip.Highlight, hlAnchorX)
                } else {
                    val target = if (active) lastNonHighProtection else HighlightProtection.High
                    onQuickEvent(CaptureQuickEvent.SetHighlightProtection(target))
                }
            }
            .padding(horizontal = if (compact) 6.dp else if (ettrActive) 8.dp else 0.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = chipLabel,
            color = if (active) LocalPalette.current.accent else Color.White.copy(alpha = 0.80f),
            fontSize = if (compact) 9.sp else 11.sp,
            fontFamily = CaptureMono,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.3.sp,
            maxLines = 1
        )
    }
}

private enum class PrecisionTab { Exposure, WhiteBalance, Focus }

@Composable
internal fun PrecisionPanel(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    onMfScrubbingChanged: (Boolean) -> Unit = {},
    proLookButton: (@Composable () -> Unit)? = null
) {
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
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().background(Color(0xFF0E1015), CircleShape).border(
                width = 1.dp,
                brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.05f))
                ),
                shape = CircleShape
            ).padding(horizontal = 3.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
        LivePrecisionHeader(
            state = state,
            liveState = liveState,
            selectedIndex = selectedIndex,
            tab = tab,
            onChoose = ::choose,
            onAuto = { slot ->
                when (slot) {
                    3 -> {
                        if (state.whiteBalancePanelOpen) dispatch(ToggleWhiteBalancePanel)
                        dispatch(SetWhiteBalanceMode(WhiteBalanceMode.Auto))
                        tab = PrecisionTab.WhiteBalance
                    }
                    4 -> {
                        dispatch(SetFocusMode(FocusMode.Af))
                        tab = PrecisionTab.Focus
                    }
                    else -> {
                        val axis = listOf(ExposureParameter.Iso, ExposureParameter.Shutter, ExposureParameter.Ev)[slot]
                        dispatch(SetExposureMode(autoModeFor(state.exposureControl.mode, axis)))
                        if (axis == ExposureParameter.Ev) {
                            val ev = state.capabilities.capabilityFor(axis)
                            if (ev.candidates.isNotEmpty()) dispatch(SetExposureCandidate(axis, ev.zeroEvCandidateId()))
                        }
                        param = ExposureParameter.Ev
                        tab = PrecisionTab.Exposure
                    }
                }
            },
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
        proLookButton?.invoke()
        androidx.compose.material3.IconButton(
            modifier = Modifier.size(34.dp).testTag("precision_reset")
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
                "Reset Pro", tint = Color(0xFFF5F5F7), modifier = Modifier.size(17.dp))
        }
        }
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
                        MfExposureScrub(state, focusDispatch, Modifier.fillMaxWidth(), onScrubbingChanged = onMfScrubbingChanged)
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
    onAuto: (Int) -> Unit,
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
            hintDetail = "Set ISO manually. Use Auto beside the scale to release the ISO lock. Double-tap to restore Auto."
        ) {
            onChoose(ExposureParameter.Iso, ExposureMode.IsoPriority)
        },
        LiquidSegmentItem(
            applied.shutter?.displayLabel ?: "Auto",
            "precision_shutter",
            tr("Shutter"),
            hintTitle = "Shutter Speed",
            hintDetail = "Set exposure time in Shutter Priority mode to freeze motion or capture light trails. Double-tap to restore Auto."
        ) {
            onChoose(ExposureParameter.Shutter, ExposureMode.ShutterPriority)
        },
        LiquidSegmentItem(
            state.evReadout() ?: live.exposureApplied.evOrMeter?.displayLabel ?: "0",
            "precision_ev",
            "EV",
            hintTitle = "Exposure Compensation (EV)",
            hintDetail = "Bias auto exposure brighter or darker across -3.0 to +3.0 stops. Double-tap to restore Auto."
        ) {
            onChoose(ExposureParameter.Ev, ExposureMode.Auto)
        },
        LiquidSegmentItem(
            live.whiteBalanceTemperatureK.toString() + "K",
            "precision_wb",
            "WB",
            hintTitle = "White Balance",
            hintDetail = "Adjust Kelvin temperature & green/magenta tint manually, or open preset palettes. Double-tap to restore Auto."
        ) { onToggleWb() },
        LiquidSegmentItem(
            focusLabel,
            "precision_mf",
            tr("Focus"),
            hintTitle = "Manual Focus (MF)",
            hintDetail = "Drag the focus ruler from near to infinity (∞) for manual focus, or tap AF to return to autofocus. Double-tap to restore Auto."
        ) { onOpenFocus() }
    )
    LiquidSegmentedPill(
        items = items,
        selectedIndex = selectedIndex,
        onDoubleTap = onAuto,
        modifier = modifier,
        height = 42.dp,
        fontSize = 11.sp,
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

internal enum class InlineStrip { Resolution, Hdr, Format, Highlight }

internal enum class HdrChoice(val title: String, val short: String, val ultra: Boolean, val merge: Boolean) {
    Off("Off", "HDR", false, false),
    Ultra("Ultra HDR", "U HDR", true, false),
    Plus("HDR+", "HDR+", false, true),
    Both("Both", "U HDR+", true, true);

    companion object {
        fun current(ultra: Boolean, merge: Boolean) = entries.single { it.ultra == ultra && it.merge == merge }
    }
}

@Composable
internal fun HudOptionStrip(
    strip: InlineStrip,
    state: CaptureUiState,
    quick: ViewfinderQuickState,
    dispatch: CaptureDispatch,
    event: (CaptureQuickEvent) -> Unit,
    onLens: (String) -> Unit,
    close: () -> Unit
) {
    val formats = listOf(CaptureOutputFormat.Dng, CaptureOutputFormat.DngAndJpeg, CaptureOutputFormat.Jpeg)
    val highlightChoices = listOf(
        RawrMetering.Matrix to "Off",
        RawrMetering.Highlight to "HL Safe",
        RawrMetering.Ettr05 to "ETTR +0.5",
        RawrMetering.Ettr10 to "ETTR +1.0"
    )
    val resolutionGroup = remember(state.capabilities.lenses, state.selectedLensId) {
        physicalLensGroups(state.capabilities.lenses)
            .firstOrNull { g -> g.lenses.any { it.id == state.selectedLensId } }
            ?.lenses
            .orEmpty()
    }
    val heading = when (strip) {
        InlineStrip.Resolution -> "SENSOR RESOLUTION"
        InlineStrip.Hdr -> "DYNAMIC RANGE"
        InlineStrip.Format -> "OUTPUT FORMAT"
        InlineStrip.Highlight -> "HIGHLIGHT / ETTR"
    }
    val labels = when (strip) {
        InlineStrip.Resolution -> resolutionGroup.mapIndexed { idx, lens -> resolutionChipLabel(lens, idx) }
        InlineStrip.Hdr -> HdrChoice.entries.map { it.title }
        InlineStrip.Format -> listOf("RAW", "RAW+JPG", "JPG")
        InlineStrip.Highlight -> highlightChoices.map { it.second }
    }
    val active = when (strip) {
        InlineStrip.Resolution -> resolutionGroup.indexOfFirst { it.id == state.selectedLensId }.coerceAtLeast(0)
        InlineStrip.Hdr -> HdrChoice.current(quick.ultraHdr, state.experimentalMultiframeEnabled).ordinal
        InlineStrip.Format -> formats.indexOf(CaptureOutputFormat.from(state.dngEnabled, state.jpegEnabled, state.capabilities.dngOnly))
        InlineStrip.Highlight -> highlightChoices.indexOfFirst { it.first == quick.rawrAe.metering }.takeIf { it >= 0 } ?: 0
    }
    val haptics = LocalCaptureHaptics.current
    val accent = CaptureColors.Accent
    Column(
        modifier = Modifier
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .fillMaxWidth()
            .background(Color(0xF60B0D12), continuousShape(20.dp))
            .border(
                width = 1.dp,
                brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.08f))
                ),
                shape = continuousShape(20.dp)
            )
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag("hud_strip"),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = heading,
                color = Color.White.copy(alpha = 0.66f),
                fontFamily = CaptureMono,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp
            )
            Text(
                text = "DONE",
                color = accent,
                fontFamily = CaptureMono,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { haptics.selection(); close() }
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            labels.forEachIndexed { i, label ->
                val selected = active == i
                val enabled = when (strip) {
                    InlineStrip.Resolution -> state.night == null && state.portraitAperture == null && resolutionGroup.size > 1
                    InlineStrip.Hdr, InlineStrip.Highlight -> !quick.locked
                    InlineStrip.Format -> !state.capabilities.dngOnly
                }
                Box(
                    Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(CircleShape)
                        .background(
                            if (selected) Color(0xFFF5F5F7) else Color.White.copy(alpha = 0.08f),
                            CircleShape
                        )
                        .border(
                            width = 0.85.dp,
                            color = if (selected) accent else Color.White.copy(alpha = 0.14f),
                            shape = CircleShape
                        )
                        .testTag("hud_${strip.name}_$i")
                        .clickable(enabled = enabled) {
                            haptics.selection()
                            when (strip) {
                                InlineStrip.Resolution -> resolutionGroup.getOrNull(i)?.id?.let(onLens)
                                InlineStrip.Hdr -> {
                                    val next = HdrChoice.entries[i]
                                    if (quick.ultraHdr != next.ultra) event(CaptureQuickEvent.SetUltraHdr(next.ultra))
                                    if (state.experimentalMultiframeEnabled != next.merge) dispatch(ToggleMultiframe)
                                }
                                InlineStrip.Format -> dispatch(SetOutputFormat(formats[i]))
                                InlineStrip.Highlight -> event(CaptureQuickEvent.SetMetering(highlightChoices[i].first))
                            }
                            close()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (selected) Color(0xFF08090B) else Color(0xFFF5F5F7),
                        fontFamily = CaptureMono,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
