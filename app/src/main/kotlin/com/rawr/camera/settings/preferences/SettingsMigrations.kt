package com.rawr.camera.settings.preferences

import com.rawr.camera.model.ImageToneState
import com.rawr.camera.settings.model.BuiltInLooks
import com.rawr.camera.settings.model.CaptureSharpeningLevel
import com.rawr.camera.settings.model.DenoiseConfig
import com.rawr.camera.settings.model.LookSettings
import com.rawr.camera.settings.model.SettingsValues
import com.rawr.camera.settings.model.activeSavedLook

/** Migrates only values that actually existed in the v11 preference file. */
internal fun migrateV11ColorControls(
    tone: ImageToneState,
    defaults: ImageToneState,
    hasPersistedSaturation: Boolean,
    hasPersistedVibrance: Boolean
): ImageToneState = tone.copy(
    saturation =
        if (hasPersistedSaturation) {
            ((tone.saturation - 1f) * 100f).coerceIn(-100f, 100f)
        } else {
            defaults.saturation
        },
    vibrance =
        if (hasPersistedVibrance) {
            (tone.vibrance * 100f).coerceIn(-100f, 100f)
        } else {
            defaults.vibrance
        }
)

/** Seed the new independent video selection from the legacy shared selection. */
internal fun migrateV33RenderProfiles(values: com.rawr.camera.settings.model.SettingsValues) = values.copy(
    videoColorRenderProfile = values.colorRenderProfile,
    videoUserLutProfileId = values.selectedUserLutProfileId
)

/** Lens shading correction is on by default for photo and video; existing installs adopt it once. */
internal fun migrateV37LensShadingDefaults(values: com.rawr.camera.settings.model.SettingsValues) = values.copy(
    photoLensShadingEnabled = true,
    videoLensShadingEnabled = true
)

/** Existing installs adopt Wavelet denoise, Medium sharpening, and clean recalibrated/neutral look bases once. */
internal fun migrateV38PrismQualityAndLooks(values: SettingsValues): SettingsValues {
    val nextDenoise = if (values.photoDenoise is DenoiseConfig.Off) DenoiseConfig.Wavelet() else values.photoDenoise
    val nextSharpening =
        if (values.photoCaptureSharpeningLevel == CaptureSharpeningLevel.Low) CaptureSharpeningLevel.Medium
        else values.photoCaptureSharpeningLevel
    val currentLook = values.look
    val nextLook = when {
        currentLook?.lookLutId != null && values.activeSavedLook()?.builtIn != false ->
            LookSettings(lookLutId = currentLook.lookLutId, lookLutStrength = currentLook.lookLutStrength)
        currentLook != null && values.activeLookId != null ->
            BuiltInLooks.byId(values.activeLookId)?.look ?: currentLook
        else -> currentLook
    }
    return values.copy(
        photoDenoise = nextDenoise,
        photoCaptureSharpeningLevel = nextSharpening,
        look = nextLook
    )
}
