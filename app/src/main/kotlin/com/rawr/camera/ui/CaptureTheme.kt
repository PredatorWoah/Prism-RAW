package com.rawr.camera.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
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
    val primaryContainer = lerp(PrismSurface.Plate, palette.start, 0.22f)
    val secondaryContainer = lerp(PrismSurface.Plate, palette.end, 0.16f)
    val onSecondaryContainer = lerp(palette.accent, Color.White, 0.55f)
    MaterialTheme(
        colorScheme =
            darkColorScheme(
                background = PrismSurface.Void,
                surface = PrismSurface.Well,
                primary = CaptureColors.Accent,
                onPrimary = Color.Black,
                onSecondary = Color.Black,
                tertiary = palette.middle,
                surfaceTint = Color.Transparent,
                primaryContainer = primaryContainer,
                onPrimaryContainer = CaptureColors.Accent,
                secondaryContainer = secondaryContainer,
                onSecondaryContainer = onSecondaryContainer,
                surfaceVariant = PrismSurface.High,
                onSurfaceVariant = Color(0xFFCECDD1),
                surfaceContainerHigh = PrismSurface.High,
                surfaceContainerHighest = PrismSurface.Raised,
                outline = Color(0xFF7D8291),
                secondary = CaptureColors.AccentSoft,
                surfaceContainerLow = Color(0xFF0C0E13),
                surfaceContainer = PrismSurface.Plate,
                outlineVariant = Color(0xFF282D3A),
                onBackground = PrismSurface.InkPrimary,
                onSurface = PrismSurface.InkPrimary
            ),
        shapes = Shapes(
            small = RoundedCornerShape(14.dp),
            medium = RoundedCornerShape(20.dp),
            large = RoundedCornerShape(26.dp)
        ),
        typography =
            Typography(
                labelSmall = PrismType.Micro,
                labelMedium = PrismType.Caption,
                labelLarge = PrismType.Label,
                bodySmall = PrismType.Caption,
                bodyMedium = PrismType.Body,
                titleMedium = PrismType.Title,
                titleLarge = PrismType.Headline
            ),
        content = { ExposeTestTags(content) }
    )
}
