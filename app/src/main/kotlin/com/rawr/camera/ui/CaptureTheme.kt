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
                background = CaptureColors.Background,
                surface = CaptureColors.Surface,
                primary = CaptureColors.Accent,
                onPrimary = Color.Black,
                onSecondary = Color.Black,
                tertiary = palette.middle,
                surfaceTint = Color.Transparent,
                primaryContainer = primaryContainer,
                onPrimaryContainer = CaptureColors.Accent,
                secondaryContainer = secondaryContainer,
                onSecondaryContainer = onSecondaryContainer,
                surfaceVariant = Color(0xFF242426),
                onSurfaceVariant = Color(0xFFCECDD1),
                surfaceContainerHigh = Color(0xFF242426),
                surfaceContainerHighest = Color(0xFF2C2C2E),
                outline = Color(0xFF858587),
                secondary = CaptureColors.AccentSoft,
                surfaceContainerLow =
                    androidx.compose.ui.graphics
                        .Color(0xFF161618),
                surfaceContainer =
                    androidx.compose.ui.graphics
                        .Color(0xFF1C1C1E),
                outlineVariant =
                    androidx.compose.ui.graphics
                        .Color(0xFF38383A),
                onBackground =
                    androidx.compose.ui.graphics
                        .Color(0xFFF4F4F4),
                onSurface =
                    androidx.compose.ui.graphics
                        .Color(0xFFF4F4F4)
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
