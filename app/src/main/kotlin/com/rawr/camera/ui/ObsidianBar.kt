package com.rawr.camera.ui

import com.rawr.camera.i18n.tr
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.architecture.CaptureQuickEvent
import com.rawr.camera.architecture.SetExposureCandidate
import com.rawr.camera.architecture.SetExposureMode
import com.rawr.camera.architecture.SetFlashMode
import com.rawr.camera.architecture.SetFocusMode
import com.rawr.camera.architecture.SetManualFocus
import com.rawr.camera.architecture.SetOutputFormat
import com.rawr.camera.architecture.SetWhiteBalanceMode
import com.rawr.camera.architecture.ToggleMultiframe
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
import com.rawr.camera.model.capabilityFor
import com.rawr.camera.model.exposureOwners
import com.rawr.camera.model.focusDistanceLabel
import com.rawr.camera.model.physicalLensGroups
import com.rawr.camera.model.requestedCandidateIdFor
import com.rawr.camera.model.zeroEvCandidateId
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
private val Mp32Pattern = Regex("""\b32\s*MP\b|^HSELF32$""", RegexOption.IGNORE_CASE)
private val Mp50Pattern = Regex("""\b50\s*MP\b|200>50|^HUW$|^HSELF$|^[HQ]\d+(?:\.\d+)?x?$""", RegexOption.IGNORE_CASE)
private val DualGainPattern = Regex("""\b(DCG|DSG)\b|^D\d{2,3}$""", RegexOption.IGNORE_CASE)
private val CropZoomPattern = Regex("""^Z\d+$|\bISZ\b""", RegexOption.IGNORE_CASE)
private val DistinctZoomLabelPattern = Regex("""^\d+(?:\.\d+)?\s*[x×]$""", RegexOption.IGNORE_CASE)

internal fun resolutionChipLabel(lens: LensCapability, indexInGroup: Int): String = when {
    Mp200Pattern.containsMatchIn(lens.id) || Mp200Pattern.containsMatchIn(lens.displayName) -> "200 MP"
    Mp25Pattern.containsMatchIn(lens.id) || Mp25Pattern.containsMatchIn(lens.displayName) -> "25 MP"
    Mp32Pattern.containsMatchIn(lens.id) || Mp32Pattern.containsMatchIn(lens.displayName) -> "32 MP"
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
    val activeIsIsz = activeLens != null && ZoomTopology.isHardwareIszLens(activeLens)
    val sameClassLenses = group?.lenses?.filter { ZoomTopology.isHardwareIszLens(it) == activeIsIsz }.orEmpty()
    val groupedVariants = sameClassLenses.takeIf { it.size > 1 }.orEmpty()

    val (label, highlighted) = when {
        ZoomTopology.highResTier(selectedId, displayName) == 200 -> "200 MP" to true
        ZoomTopology.highResTier(selectedId, displayName) == 25 -> "25 MP" to true
        ZoomTopology.highResTier(selectedId, displayName) == 32 -> "32 MP" to true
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
            profile.contains("oneplus", ignoreCase = true) ||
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
    onStrip: (InlineStrip, Float) -> Unit,
    modifier: Modifier = Modifier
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

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val compact = maxWidth < 380.dp
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(CaptureDimens.TopBarHeight)
                .padding(horizontal = if (compact) 8.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left cluster: display-only PRISM wordmark + Flash + HL/ETTR + HDR+ glass chips.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .height(34.dp)
                        .padding(start = 2.dp, end = 3.dp)
                        .testTag("obsidian_brand"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (compact) "P" else brand,
                        color = Color.White.copy(alpha = 0.90f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        maxLines = 1
                    )
                }
                ObsidianFlashButton(state, dispatch, enabled && state.night == null)
                ObsidianHighlightChip(quick, onQuickEvent, enabled && !quick.locked, onStrip = onStrip)
                val hdr = HdrChoice.current(quick.ultraHdr, state.experimentalMultiframeEnabled)
                val hdrHighlighted = !portraitActive && hdr != HdrChoice.Off
                Box(
                    modifier = Modifier
                        .height(34.dp)
                        .widthIn(min = if (compact) 38.dp else 44.dp)
                        .glass(
                            CircleShape,
                            style = GlassStyle.Chrome,
                            selected = hdrHighlighted,
                            dock = true,
                            elevation = 3.dp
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
                            haptics.selection()
                            onStrip(InlineStrip.Hdr, hdrAnchorX)
                        }
                        .padding(horizontal = if (compact) 6.dp else 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (portraitActive) "HDR" else hdr.short,
                        color = if (hdrHighlighted) Color.White else Color.White.copy(alpha = 0.78f),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }

            // Right cluster: unified Titanium glass capsule (Resolution | Format) + Settings gear.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 5.dp)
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
                            .widthIn(min = if (compact) 42.dp else 46.dp)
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
                            .padding(horizontal = if (toggle.highlighted && !portraitActive) 8.dp else 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = when {
                                !portraitActive && state.experimentalMultiframeEnabled && !state.fullSizeCapture && !toggle.highlighted &&
                                    quick.superResolution2x -> "2× SR"
                                !portraitActive && state.experimentalMultiframeEnabled && !state.fullSizeCapture && !toggle.highlighted &&
                                    quick.multiframeRexolution -> "24 MP"
                                else -> toggle.label
                            },
                            color = if (portraitActive) Color.White.copy(alpha = 0.48f) else Color.White,
                            fontSize = 11.5.sp,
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
                            .widthIn(min = 40.dp)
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
                            .padding(horizontal = if (compact) 6.dp else 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = formatLabel,
                            color = if (portraitActive) Color.White.copy(alpha = 0.60f) else Color.White,
                            fontSize = 11.5.sp,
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
                        .glass(
                            CircleShape,
                            style = GlassStyle.Chrome,
                            pressProgress = { settingsPress.value },
                            dock = true,
                            elevation = 3.dp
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
                        tint = Color.White,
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
internal fun ObsidianHighlightChip(
    quick: ViewfinderQuickState,
    onQuickEvent: (CaptureQuickEvent) -> Unit,
    enabled: Boolean,
    onStrip: (InlineStrip, Float) -> Unit
) {
    val haptics = LocalCaptureHaptics.current
    val interaction = remember { MutableInteractionSource() }
    val press = rememberLiquidPress(interaction)
    val windowWidth = LocalWindowInfo.current.containerSize.width.toFloat().coerceAtLeast(1f)
    var hlAnchorX by remember { mutableFloatStateOf(0.28f) }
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
            .height(34.dp)
            .widthIn(min = if (ettrActive) 44.dp else 34.dp)
            .liquidPressScale({ press.value })
            .glass(
                CircleShape,
                style = GlassStyle.Chrome,
                selected = active,
                pressProgress = { press.value },
                dock = true,
                elevation = 3.dp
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
            .padding(horizontal = if (ettrActive) 7.dp else 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = chipLabel,
            color = if (active) Color.White else Color.White.copy(alpha = 0.86f),
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.4.sp,
            maxLines = 1
        )
    }
}

/** Manual adjustment tabs exposed by the floating viewfinder Pro Glass Island. */
internal enum class ProControl(val shortLabel: String, val fullLabel: String) {
    Iso("ISO", "ISO"),
    Shutter("SS", "Shutter"),
    Ev("EV", "Exposure"),
    Wb("WB", "White Balance"),
    Focus("MF", "Focus")
}

internal fun autoModeFor(mode: ExposureMode, parameter: ExposureParameter): ExposureMode = when (parameter) {
    ExposureParameter.Iso -> if (mode == ExposureMode.Manual || mode == ExposureMode.ShutterPriority)
        ExposureMode.ShutterPriority else ExposureMode.Auto
    ExposureParameter.Shutter -> if (mode == ExposureMode.Manual || mode == ExposureMode.IsoPriority)
        ExposureMode.IsoPriority else ExposureMode.Auto
    ExposureParameter.Ev -> if (mode == ExposureMode.Manual) ExposureMode.Auto else mode
}

/**
 * Cohesive floating [GlassStyle.Frosted] Pro bar that rises smoothly from the bottom of the viewfinder.
 * Combines the live `LiquidSegmentedPill` (`ISO · SS · EV · WB · MF` with moving droplet) + compact
 * Auto/Reset actions + active glowing dial with zero duplicate readouts.
 */
@Composable
internal fun ProViewfinderGlassBar(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    selectedControl: ProControl,
    onSelectControl: (ProControl) -> Unit,
    modifier: Modifier = Modifier,
    onMfScrubbingChanged: (Boolean) -> Unit = {}
) {
    val live = rememberLiveState(state)()
    val applied = live.exposureApplied
    val haptics = LocalCaptureHaptics.current
    val owners = state.exposureOwners()
    val evCap = state.capabilities.capabilityFor(ExposureParameter.Ev)
    val zeroEv = evCap.zeroEvCandidateId()

    val isoManual = state.exposureControl.mode == ExposureMode.IsoPriority || state.exposureControl.mode == ExposureMode.Manual
    val shutterManual = state.exposureControl.mode == ExposureMode.ShutterPriority || state.exposureControl.mode == ExposureMode.Manual
    val evModified = state.requestedCandidateIdFor(ExposureParameter.Ev) != zeroEv
    val wbManual = state.whiteBalanceMode != WhiteBalanceMode.Auto
    val mfManual = state.focus.mode == FocusMode.Mf
    val anyManual = isoManual || shutterManual || evModified || wbManual || mfManual

    val isAuto = when (selectedControl) {
        ProControl.Iso -> !isoManual
        ProControl.Shutter -> !shutterManual
        ProControl.Ev -> !evModified
        ProControl.Wb -> !wbManual
        ProControl.Focus -> !mfManual
    }

    val focusShort = when (live.focus.mode) {
        FocusMode.Mf -> live.focusDistanceLabel()
        FocusMode.AfLock -> "AFL"
        FocusMode.Af -> "AF"
    }
    val items = listOf(
        LiquidSegmentItem(applied.iso?.displayLabel ?: "Auto", "precision_iso", "ISO", hintTitle = "ISO", hintDetail = "Manual ISO sensitivity.") {
            if (ExposureParameter.Iso !in owners) dispatch(SetExposureMode(ExposureMode.IsoPriority))
            onSelectControl(ProControl.Iso)
        },
        LiquidSegmentItem(applied.shutter?.displayLabel ?: "Auto", "precision_shutter", "SS", hintTitle = "Shutter", hintDetail = "Manual shutter speed.") {
            if (ExposureParameter.Shutter !in owners) dispatch(SetExposureMode(ExposureMode.ShutterPriority))
            onSelectControl(ProControl.Shutter)
        },
        LiquidSegmentItem(applied.evOrMeter?.displayLabel ?: "0", "precision_ev", "EV", hintTitle = "EV", hintDetail = "Exposure compensation.") {
            onSelectControl(ProControl.Ev)
        },
        LiquidSegmentItem("${live.whiteBalanceTemperatureK}K", "precision_wb", "WB", hintTitle = "White Balance", hintDetail = "Kelvin temperature & tint.") {
            if (!state.capabilities.manualWhiteBalanceSupported) dispatch(ToggleWhiteBalancePanel)
            onSelectControl(ProControl.Wb)
        },
        LiquidSegmentItem(focusShort, "precision_mf", "MF", hintTitle = "Manual Focus", hintDetail = "Logarithmic focus ruler with peaking & loupe.") {
            onSelectControl(ProControl.Focus)
        }
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .glass(continuousShape(24.dp), source = LocalGlass.current, style = GlassStyle.Frosted, dock = true, elevation = 10.dp)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag("pro_glass_island"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LiquidSegmentedPill(
                items = items,
                selectedIndex = selectedControl.ordinal,
                modifier = Modifier.weight(1f),
                glassStyle = GlassStyle.Chrome,
                height = 42.dp,
                fontSize = 10.5.sp,
                activeTextColor = Color.White,
                inactiveTextColor = Color.White.copy(alpha = 0.76f),
                role = Role.Tab,
                onDoubleTap = { index ->
                    haptics.selection()
                    when (index) {
                        0 -> dispatch(SetExposureMode(autoModeFor(state.exposureControl.mode, ExposureParameter.Iso)))
                        1 -> dispatch(SetExposureMode(autoModeFor(state.exposureControl.mode, ExposureParameter.Shutter)))
                        2 -> {
                            dispatch(SetExposureMode(autoModeFor(state.exposureControl.mode, ExposureParameter.Ev)))
                            dispatch(SetExposureCandidate(ExposureParameter.Ev, zeroEv))
                        }
                        3 -> {
                            if (state.whiteBalancePanelOpen) dispatch(ToggleWhiteBalancePanel)
                            dispatch(SetWhiteBalanceMode(WhiteBalanceMode.Auto))
                        }
                        4 -> dispatch(SetFocusMode(FocusMode.Af))
                    }
                }
            )
            val autoLabel = when (selectedControl) {
                ProControl.Wb -> if (isAuto) "AWB" else "Auto"
                ProControl.Focus -> when (state.focus.mode) {
                    FocusMode.Af -> "AF"
                    FocusMode.AfLock -> "AFL"
                    FocusMode.Mf -> "Auto"
                }
                else -> "Auto"
            }
            GlassPillAction(
                label = autoLabel,
                selected = isAuto,
                testTag = when (selectedControl) {
                    ProControl.Wb -> "precision_auto_wb"
                    ProControl.Focus -> "precision_auto_focus"
                    else -> "precision_auto"
                },
                onClick = {
                    haptics.selection()
                    when (selectedControl) {
                        ProControl.Iso -> {
                            dispatch(SetExposureMode(autoModeFor(state.exposureControl.mode, ExposureParameter.Iso)))
                            onSelectControl(ProControl.Ev)
                        }
                        ProControl.Shutter -> {
                            dispatch(SetExposureMode(autoModeFor(state.exposureControl.mode, ExposureParameter.Shutter)))
                            onSelectControl(ProControl.Ev)
                        }
                        ProControl.Ev -> {
                            dispatch(SetExposureMode(autoModeFor(state.exposureControl.mode, ExposureParameter.Ev)))
                            dispatch(SetExposureCandidate(ExposureParameter.Ev, zeroEv))
                            onSelectControl(ProControl.Ev)
                        }
                        ProControl.Wb -> {
                            if (state.whiteBalancePanelOpen) dispatch(ToggleWhiteBalancePanel)
                            dispatch(SetWhiteBalanceMode(WhiteBalanceMode.Auto))
                        }
                        ProControl.Focus -> {
                            val next = if (state.focus.mode == FocusMode.Af) FocusMode.AfLock else FocusMode.Af
                            dispatch(SetFocusMode(next))
                        }
                    }
                }
            )
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .glass(CircleShape, source = null, style = GlassStyle.Chrome, elevation = 0.dp)
                    .testTag("precision_reset")
                    .holdDetail("Reset Pro", "Restore automatic exposure, zero EV, automatic focus and white balance.")
                    .clickable(role = Role.Button) {
                        haptics.selection()
                        dispatch(SetExposureMode(ExposureMode.Auto))
                        dispatch(SetExposureCandidate(ExposureParameter.Ev, zeroEv))
                        dispatch(SetWhiteBalanceMode(WhiteBalanceMode.Auto))
                        dispatch(SetFocusMode(FocusMode.Af))
                        onSelectControl(ProControl.Ev)
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = androidx.compose.material.icons.Icons.Rounded.Refresh,
                    contentDescription = "Reset Pro",
                    tint = Color.White.copy(alpha = if (anyManual) 1f else 0.45f),
                    modifier = Modifier.size(15.dp)
                )
            }
        }

        AnimatedContent(
            targetState = selectedControl,
            transitionSpec = {
                val dir = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                (slideInHorizontally(tween(150)) { dir * it / 8 } + fadeIn(tween(140))) togetherWith
                    (slideOutHorizontally(tween(120)) { -dir * it / 10 } + fadeOut(tween(110)))
            },
            label = "proIslandParamMorph"
        ) { param ->
            when (param) {
                ProControl.Wb -> Row(
                    modifier = Modifier.fillMaxWidth().height(CaptureDimens.ExposureControlHeight),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WhiteBalanceTemperatureRail(state, dispatch, Modifier.weight(1f).testTag("precision_kelvin"))
                    WhiteBalanceTintRail(state, dispatch, Modifier.weight(1f).testTag("precision_tint"))
                }
                ProControl.Focus -> {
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
                    Box(Modifier.fillMaxWidth().testTag("precision_mf_rail")) {
                        MfExposureScrub(state, focusDispatch, Modifier.fillMaxWidth(), onScrubbingChanged = onMfScrubbingChanged)
                    }
                }
                ProControl.Iso -> key(ExposureParameter.Iso) {
                    ExposureScrub(ExposureParameter.Iso, state, dispatch, Modifier.fillMaxWidth())
                }
                ProControl.Shutter -> key(ExposureParameter.Shutter) {
                    ExposureScrub(ExposureParameter.Shutter, state, dispatch, Modifier.fillMaxWidth())
                }
                ProControl.Ev -> key(ExposureParameter.Ev) {
                    ExposureScrub(ExposureParameter.Ev, state, dispatch, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

/**
 * Floating refractive Liquid Glass island that pops into the lower viewfinder in Photo / Night mode
 * when the user taps the EV quick pill.
 */
@Composable
internal fun PhotoEvGlassIsland(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalCaptureHaptics.current
    val evCap = state.capabilities.capabilityFor(ExposureParameter.Ev)
    val zeroEv = evCap.zeroEvCandidateId()
    val evModified = state.requestedCandidateIdFor(ExposureParameter.Ev) != zeroEv

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .glass(continuousShape(24.dp), source = LocalGlass.current, style = GlassStyle.Frosted, dock = true, elevation = 10.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("photo_ev_island"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = tr("EXPOSURE"),
                color = Color.White.copy(alpha = 0.72f),
                style = PrismType.Micro.copy(letterSpacing = 1.2.sp)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (evModified) {
                    GlassPillAction(
                        label = tr("Reset"),
                        selected = false,
                        testTag = "photo_ev_reset",
                        onClick = {
                            haptics.selection()
                            dispatch(SetExposureCandidate(ExposureParameter.Ev, zeroEv))
                        }
                    )
                }
                GlassCircleCloseButton(testTag = "photo_ev_close", onClick = { haptics.selection(); onClose() })
            }
        }
        ExposureScrub(ExposureParameter.Ev, state, dispatch, Modifier.fillMaxWidth())
    }
}

@Composable
private fun GlassPillAction(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val accent = CaptureColors.Accent
    val interaction = remember { MutableInteractionSource() }
    val press = rememberLiquidPress(interaction)
    Box(
        modifier = Modifier
            .height(28.dp)
            .widthIn(min = 52.dp)
            .liquidPressScale({ press.value })
            .glass(
                CircleShape,
                source = null,
                style = GlassStyle.Chrome,
                selected = selected,
                pressProgress = { press.value },
                elevation = 0.dp
            )
            .clip(CircleShape)
            .testTag(testTag)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) accent else Color.White.copy(alpha = 0.90f),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun GlassCircleCloseButton(testTag: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val press = rememberLiquidPress(interaction)
    Box(
        modifier = Modifier
            .size(28.dp)
            .liquidPressScale({ press.value })
            .glass(CircleShape, source = null, style = GlassStyle.Chrome, pressProgress = { press.value }, elevation = 0.dp)
            .clip(CircleShape)
            .testTag(testTag)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = androidx.compose.material.icons.Icons.Rounded.Close,
            contentDescription = "Close",
            tint = Color.White.copy(alpha = 0.88f),
            modifier = Modifier.size(15.dp)
        )
    }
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
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .fillMaxWidth()
            .glass(continuousShape(24.dp), source = LocalGlass.current, style = GlassStyle.Frosted, dock = true, elevation = 10.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("hud_strip"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = heading,
                color = Color.White.copy(alpha = 0.72f),
                style = PrismType.Micro.copy(letterSpacing = 1.0.sp)
            )
            Text(
                text = tr("Done"),
                color = accent,
                style = PrismType.Label,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { haptics.selection(); close() }
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                        .height(38.dp)
                        .clip(CircleShape)
                        .then(
                            if (selected) Modifier
                                .background(GlassSelectedFill, CircleShape)
                                .border(0.95.dp, GlassSelectedBorder, CircleShape)
                            else Modifier
                                .background(Color.White.copy(alpha = 0.08f), CircleShape)
                                .border(0.6.dp, Color.White.copy(alpha = 0.14f), CircleShape)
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
                        color = if (selected) Color.White else Color.White.copy(alpha = 0.86f),
                        style = PrismType.Label.copy(fontSize = 11.5.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
