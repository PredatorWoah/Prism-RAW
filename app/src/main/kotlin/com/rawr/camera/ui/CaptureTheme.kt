package com.rawr.camera.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import com.rawr.camera.BuildConfig

/**
 * Debug and release-optimized benchmark builds publish every testTag as a `resource-id`, so adb scripts can
 * address controls by tag. Popup windows (dialogs, dropdowns) have their own root and are not covered.
 */
@Composable
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
private fun ExposeTestTags(content: @Composable () -> Unit) {
    if (BuildConfig.DEBUG || BuildConfig.BUILD_TYPE == "benchmark") {
        Box(Modifier.semantics { testTagsAsResourceId = true }) { content() }
    } else content()
}

@Composable
fun CaptureTheme(content: @Composable () -> Unit) {
    val palette = LocalPalette.current
    val primaryContainer = androidx.compose.ui.graphics.lerp(Color(0xFF14151A), palette.start, 0.22f)
    val secondaryContainer = androidx.compose.ui.graphics.lerp(Color(0xFF14151A), palette.end, 0.16f)
    val onSecondaryContainer = androidx.compose.ui.graphics.lerp(palette.accent, Color.White, 0.55f)
    MaterialTheme(
        colorScheme =
            darkColorScheme(
                background = Color(0xFF08090B),
                surface = Color(0xFF0E1015),
                primary = CaptureColors.Accent,
                onPrimary = Color.Black,
                onSecondary = Color.Black,
                tertiary = palette.middle,
                surfaceTint = Color.Transparent,
                primaryContainer = primaryContainer,
                onPrimaryContainer = CaptureColors.Accent,
                secondaryContainer = secondaryContainer,
                onSecondaryContainer = onSecondaryContainer,
                surfaceVariant = Color(0xFF181C25),
                onSurfaceVariant = Color(0xFFCECDD1),
                surfaceContainerHigh = Color(0xFF181C25),
                surfaceContainerHighest = Color(0xFF202530),
                outline = Color(0xFF7D8291),
                secondary = CaptureColors.AccentSoft,
                surfaceContainerLow = Color(0xFF0C0E13),
                surfaceContainer = Color(0xFF12151C),
                outlineVariant = Color(0xFF282D3A),
                onBackground = Color(0xFFF4F2EC),
                onSurface = Color(0xFFF4F2EC)
            ),
        shapes = androidx.compose.material3.Shapes(
            small = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
            medium = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
            large = androidx.compose.foundation.shape.RoundedCornerShape(26.dp)
        ),
        typography =
            Typography(
                labelSmall = MaterialTheme.typography.labelSmall.copy(fontFamily = CaptureMono),
                labelMedium = MaterialTheme.typography.labelMedium.copy(fontFamily = CaptureMono),
                bodySmall = MaterialTheme.typography.bodySmall.copy(fontFamily = CaptureMono)
            ),
        content = { ExposeTestTags(content) }
    )
}
