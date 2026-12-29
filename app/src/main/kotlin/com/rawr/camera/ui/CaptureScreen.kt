package com.rawr.camera.ui

import androidx.compose.material3.MaterialTheme
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.architecture.CaptureFilmEvent
import com.rawr.camera.architecture.CaptureQuickEvent
import com.rawr.camera.model.ViewfinderQuickState
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.FilmSimQuickState
import com.rawr.camera.model.RenderProfileQuickState
import com.rawr.camera.model.monitorProjection
import com.rawr.camera.ui.viewfinder.ExposureMonitor

@Composable
fun CaptureScreen(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    modifier: Modifier = Modifier,
    preview: CapturePreview = CapturePreview(),
    renderProfiles: RenderProfileQuickState = RenderProfileQuickState(),
    onSelectRenderProfile: (com.rawr.camera.model.RenderProfileSelection) -> Unit = {},
    onOpenSettings: () -> Unit = {},
    latestImageUri: Uri? = null,
    onGalleryChanged: () -> Unit = {},
    onOpenRenderer: () -> Unit = {},
    onOpenFilmSimSettings: () -> Unit = {},
    onOpenRextone: () -> Unit = {},
    onOpenMultiframeSettings: () -> Unit = {},
    onOpenLensSettings: (String) -> Unit = {},
    filmQuick: FilmSimQuickState? = null,
    onFilmEvent: (CaptureFilmEvent) -> Unit = {},
    quick: ViewfinderQuickState = ViewfinderQuickState(),
    onQuickEvent: (CaptureQuickEvent) -> Unit = {},
    onIdlePowerSaveChanged: (Boolean) -> Unit = {},
    focusStackState: com.rawr.camera.macrostack.FocusStackState = com.rawr.camera.macrostack.FocusStackState.Idle,
    onStartFocusStack: (com.rawr.camera.macrostack.FocusStackPlan) -> Unit = {},
    onCancelFocusStack: () -> Unit = {},
    onDismissFocusStackStatus: () -> Unit = {}
) {
    val haptics = rememberCaptureHaptics()
    val palette = quick.arrangement.palette()
    val accent = palette.accent
    val reflection = androidx.compose.runtime.remember { GlassCamera() }
    CaptureScaleProvider {
    CompositionLocalProvider(
        LocalGlass provides reflection,
        LocalControlSurfaceStyle provides state.controlSurfaceStyle,
        LocalCaptureHaptics provides haptics,
        LocalCaptureAccent provides accent,
        LocalPalette provides palette,
        LocalGlowStyle provides quick.arrangement.glowStyle
    ) {
        CaptureStateHaptics(state)
        // Material parts of the screen (menus, switches) use the chosen accent too.
        MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(primary = accent, secondary = CaptureColors.AccentSoft)) {
        Surface(modifier.fillMaxSize(), color = Color.Black) {
            PhysicalCaptureLayout(
                state = state,
                dispatch = dispatch,
                preview = preview,
                renderProfiles = renderProfiles,
                onSelectRenderProfile = onSelectRenderProfile,
                onOpenSettings = onOpenSettings,
                latestImageUri = latestImageUri,
                onGalleryChanged = onGalleryChanged,
                onOpenRenderer = onOpenRenderer,
                onOpenFilmSimSettings = onOpenFilmSimSettings,
                onOpenRextone = onOpenRextone,
                onOpenMultiframeSettings = onOpenMultiframeSettings,
                onOpenLensSettings = onOpenLensSettings,
                filmQuick = filmQuick,
                onFilmEvent = onFilmEvent,
                quick = quick,
                onQuickEvent = onQuickEvent,
                onIdlePowerSaveChanged = onIdlePowerSaveChanged,
                focusStackState = focusStackState,
                onStartFocusStack = onStartFocusStack,
                onCancelFocusStack = onCancelFocusStack,
                onDismissFocusStackStatus = onDismissFocusStackStatus,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
            )
        }
        }
    }
    }
}
