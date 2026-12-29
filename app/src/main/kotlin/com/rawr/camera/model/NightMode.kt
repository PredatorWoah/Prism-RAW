package com.rawr.camera.model

import com.rawr.camera.settings.model.*

/** Exists only for the current camera session. Never send the derived recipe to the settings editor. */
data class NightSession(
    val previousExposure: ExposureControlState,
    val previousFlash: FlashMode,
    val previousMerge: Boolean,
    val previousLens: String,
    val previousZoom: Float,
    val braced: Boolean = false
)

internal fun SettingsValues.forNight(braced: Boolean?): SettingsValues {
    if (braced == null) return this
    return copy(
        experimentalMultiframeEnabled = true,
        multiframeTuning = multiframeTuning.copy(maxFrames = multiframeTuning.maxFrames.coerceAtLeast(6)),
        flashMode = FlashMode.Off,
        autoMinFpsId = if (braced) "fps.8" else "fps.30",
        rawrAe = rawrAe.copy(
            enabled = true,
            nightLook = RawrNightLook.Bright,
            maxShutterNs = if (braced) 125_000_000L else 33_333_333L,
            balance = if (braced) RawrBalance.LowIso else RawrBalance.Faster
        )
    )
}

internal fun CaptureUiState.nightMode(enabled: Boolean): CaptureUiState {
    if (enabled == (night != null) || captureMode != CaptureMode.Photo || bracketHoldActive || nightHolding ||
        longExposure.active || selfTimerRemainingMs != null) return this
    return if (night == null) copy(
        night = NightSession(exposureControl, flashMode, experimentalMultiframeEnabled, selectedLensId, digitalZoomFactor),
        flashMode = FlashMode.Off, experimentalMultiframeEnabled = true,
        exposureControl = exposureControl.copy(mode = ExposureMode.Auto)
    ) else copy(
        exposureControl = night.previousExposure, flashMode = night.previousFlash,
        experimentalMultiframeEnabled = night.previousMerge, digitalZoomFactor = night.previousZoom, night = null
    )
}

private val DualGainSiblingPattern = Regex("""\b(DCG|DSG)\b|^D\d{2,3}$""", RegexOption.IGNORE_CASE)

// Vivo H routes stream a preview but expose the full sensor as a single still.
// Match only a named sibling on the same physical camera, never a guessed camera ID.
internal fun standardLens(lenses: List<LensCapability>, requested: String): String {
    val group = physicalLensGroups(lenses).firstOrNull { g -> g.lenses.any { it.id == requested } }
        ?: return requested
    val lens = group.lenses.first { it.id == requested }
    val normal = sequenceOf(lens.id, lens.displayName)
        .firstOrNull { it.startsWith("H", ignoreCase = true) && it.length > 1 }
        ?.drop(1)
    if (normal != null) {
        group.lenses.firstOrNull {
            it.id.equals(normal, true) || it.displayName.equals(normal, true)
        }?.let { return it.id }
    }
    if (!ZoomTopology.isHighResLens(lens)) return requested
    return group.lenses.firstOrNull { candidate ->
        !ZoomTopology.isHighResLens(candidate) &&
            !DualGainSiblingPattern.containsMatchIn(candidate.id) &&
            !DualGainSiblingPattern.containsMatchIn(candidate.displayName)
    }?.id ?: group.lenses.firstOrNull { !ZoomTopology.isHighResLens(it) }?.id ?: group.lenses.first().id
}

internal fun nightLens(lenses: List<LensCapability>, requested: String): String =
    standardLens(lenses, requested)
