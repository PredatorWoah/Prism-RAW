package com.rawr.camera.settings.architecture

import com.rawr.camera.settings.model.*

/** Edits owned by the multiframe settings feature. */
internal fun reduceMultiframeSettings(
    state: SettingsUiState, action: SettingsApplicationAction
): SettingsUiState = when (action) {
    is SetSuperResolution2x -> state.withValues(state.values.copy(
        experimentalMultiframeEnabled = action.enabled || state.values.experimentalMultiframeEnabled,
        multiframeRexolution = !action.enabled && state.values.multiframeRexolution,
        multiframeTuning = state.values.multiframeTuning.copy(superResolution2x = action.enabled)
    ))
    is SetMultiframeRextureNativeRgb -> {
        state.withValues(state.values.copy(multiframeRextureNativeRgb = action.enabled))
    }
    is SetMultiframeRextureDetailRestore -> {
        state.withValues(state.values.copy(multiframeRextureDetailRestore = action.enabled))
    }
    is SetMultiframeRextureGrain -> {
        state.withValues(state.values.copy(multiframeRextureGrain = action.value))
    }
    is SetMultiframeRexolution -> {
        val tuning = state.values.multiframeTuning
        state.withValues(state.values.copy(
            multiframeRexolution = action.enabled,
            multiframeTuning = if (action.enabled) tuning.copy(superResolution2x = false) else tuning
        ))
    }
    is SetMultiframeRextureBracket -> {
        state.withValues(state.values.copy(multiframeRextureBracket = action.enabled))
    }
    is SetMultiframeQuadMerge -> {
        state.withValues(state.values.copy(multiframeQuadMerge = action.enabled))
    }
    is SetMultiframeCpuAlign -> {
        state.withValues(state.values.copy(multiframeCpuAlign = action.value))
    }

    is SetMultiframeBaseFrameMode -> {
        state.withValues(state.values.copy(multiframeBaseFrameMode = action.value))
    }

    is SetMultiframeNumericValue -> {
        val spec = MultiframeSpecs.forParameter(action.parameter)
        if (!spec.accepts(action.value)) {
            state
        } else {
            val values = state.values
            state.withValues(
                values.copy(
                    multiframeTuning = values.multiframeTuning.withValue(action.parameter, action.value)
                )
            )
        }
    }

    is SetMultiframeMergeAlgorithm -> {
        val values = state.values
        state.withValues(values.copy(multiframeTuning = values.multiframeTuning.copy(mergeAlgorithm = action.value)))
    }
    else -> error("Unsupported multiframe settings action: $action")
}
