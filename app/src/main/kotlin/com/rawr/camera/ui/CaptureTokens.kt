package com.rawr.camera.ui

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.model.GlowStyle

/**
 * The accent colour of the capture screen: what is on, selected, changed or glowing. The user picks it in
 * Customize ([com.rawr.camera.model.GlowColor]); the capture screen provides it, and screens that don't get the default.
 */
internal val LocalGlowStyle = staticCompositionLocalOf { GlowStyle.Soft }
internal val LocalCaptureAccent = staticCompositionLocalOf { PrismAccent }

internal val CaptureMono = FontFamily.Monospace

/** Strict 4/8pt spatial scale for gaps, padding, and structural rhythm. */
internal object PrismSpace {
    val Xxs = 4.dp
    val Xs = 8.dp
    val Sm = 12.dp
    val Md = 16.dp
    val Lg = 24.dp
    val Xl = 32.dp
    val Xxl = 48.dp
}

/** Consolidated corner radius scale (4 radii + Full pill). */
internal object PrismRadius {
    val Sm = 8.dp
    val Md = 12.dp
    val Lg = 16.dp
    val Xl = 24.dp
    val Full = CircleShape
}

/** Standardized component heights and icon sizes aligned to the 4/8pt grid. */
internal object PrismSize {
    val TopBar = 48.dp
    val TelemetryBar = 32.dp
    val ChipSm = 24.dp
    val ControlSm = 32.dp
    val ControlMd = 40.dp
    val ControlLg = 48.dp
    val ShutterRow = 64.dp
    val IconSm = 16.dp
    val IconMd = 20.dp
    val IconLg = 24.dp
    val SettingsTopBar = 56.dp
    val SettingsCardMinHeight = 96.dp
}

internal val PrismSpringPop = androidx.compose.animation.core.spring<Float>(dampingRatio = 0.80f, stiffness = 500f)
internal val PrismSpringSheet = androidx.compose.animation.core.spring<Float>(dampingRatio = 0.86f, stiffness = 420f)
internal val PrismSpringTap = androidx.compose.animation.core.spring<Float>(dampingRatio = 0.76f, stiffness = 560f)

/** Single Obsidian dark elevation ramp and unified ink palette. */
internal object PrismSurface {
    val Void = Color(0xFF000000)
    val Well = Color(0xFF141519)
    val Plate = Color(0xCC18191D)
    val Sheet = Color(0xD915161B)
    val CardTop = Color(0xFF1A1E27)
    val CardBottom = Color(0xFF111319)
    val High = Color(0xFF1B1C22)
    val Raised = Color(0xFF23252C)

    val InkPrimary = Color(0xFFF4F4F4)
    val InkSecondary = Color(0xB8F4F4F4)
    val InkMuted = Color(0x7AF4F4F4)
    val InkDisabled = Color(0x52F4F4F4)
    val InkOnLight = Color(0xFF08090B)

    val CardGradient: Brush = Brush.verticalGradient(listOf(CardTop, CardBottom))
}

/** Canonical 1.dp specular gradient borders (replaces ad-hoc white alphas). */
internal object PrismBorder {
    val Width = 1.dp
    val Subtle: Brush = Brush.verticalGradient(
        listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.05f))
    )
    val Plate: Brush = Brush.verticalGradient(
        listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.07f))
    )
    val Sheet: Brush = Brush.verticalGradient(
        listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.08f))
    )
    val Divider = Color.White.copy(alpha = 0.12f)
    val GrabHandle = Color.White.copy(alpha = 0.28f)

    fun active(accent: Color): Brush = Brush.verticalGradient(
        listOf(accent.copy(alpha = 0.76f), accent.copy(alpha = 0.30f))
    )
}

/** Strict 6-step type scale with explicit line-heights and tabular numerals (`tnum`). */
internal object PrismType {
    val Micro = TextStyle(
        fontFamily = CaptureMono,
        fontSize = 10.sp,
        lineHeight = 12.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.8.sp,
        fontFeatureSettings = "tnum"
    )
    val Caption = TextStyle(
        fontFamily = CaptureMono,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.2.sp,
        fontFeatureSettings = "tnum"
    )
    val Label = TextStyle(
        fontFamily = CaptureMono,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.4.sp,
        fontFeatureSettings = "tnum"
    )
    val Body = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal
    )
    val Title = TextStyle(
        fontSize = 16.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold
    )
    val Headline = TextStyle(
        fontSize = 20.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.SemiBold
    )

    val HudShadow = Shadow(
        color = Color.Black.copy(alpha = 0.55f),
        offset = Offset(0f, 1f),
        blurRadius = 3f
    )
}

internal object CaptureColors {
    val Background = Color(0xFF000000)
    val Surface = PrismSurface.Void
    val Panel = PrismSurface.CardTop
    val Accent: Color
        @Composable @ReadOnlyComposable get() = LocalCaptureAccent.current
    /** A pale tint of [Accent], for accented text that must stay easy to read. */
    val AccentSoft: Color
        @Composable @ReadOnlyComposable get() = lerp(LocalCaptureAccent.current, Color.White, .62f)
    val Danger = Color(0xFFFF6961)
    val Success = Color(0xFF65D17A)
    val KeyFill = PrismSurface.Well

    val GlassTop = Color(0xFF171A1C).copy(alpha = .42f)
    val GlassMiddle = Color(0xFF090B0D).copy(alpha = .76f)
    val GlassBottom = Color(0xFF020304).copy(alpha = .88f)
    val GlassBorderActive: Color
        @Composable @ReadOnlyComposable get() = Accent.copy(alpha = .30f)

    val Line = Color.White.copy(alpha = .085f)
    val StrongLine = Color.White.copy(alpha = .14f)
    val Muted = PrismSurface.InkMuted
}

internal object CaptureDimens {
    val TopBarHeight = PrismSize.TopBar
    val MonitorHeight = PrismSpace.Sm
    val QuickRowHeight = PrismSize.ControlSm
    val ExposureControlHeight = PrismSize.ControlMd
    val ViewfinderHorizontalPadding = PrismSpace.Sm
    val ViewfinderBottomPadding = PrismSpace.Xs
    val ControlGap = PrismSpace.Xs
    /** White STOP square inside the record ring while recording. */
    val VideoStopInner = 32.dp
    val ScopeCompactWidth = 112.dp
    val ScopeCompactHeight = 84.dp

    val ExposureMinorTickHeight = PrismSpace.Xs
    val ExposureMajorTickHeight = PrismSpace.Md
    val ExposureHorizontalInset = PrismSpace.Sm
    val ExposureCenterGap = 64.dp
    val ExposureRailCenterY = 20.dp
    val ExposureIndexTop = 2.dp
    val ExposureIndexTopEnd = 4.dp
    val ExposureIndexBottomStart = 36.dp
    val ExposureIndexBottom = 40.dp
    val ExposureDetentSpacing = PrismSpace.Lg
    val GlassControlRadius = PrismRadius.Lg

    // Viewfinder param row (ISO · SS · EV · WB · AF): value above, label below.
    val ParamRowHeight = PrismSize.ControlLg
    val ParamRowEdgeInset = PrismSpace.Xs
    val ParamColumnWeights = listOf(1f, 1f, 1f, 1.15f, 1f)
    val ParamRadius = PrismRadius.Md
    val PillHeight = PrismSize.ControlLg
    val CompactPillMinWidth = 56.dp
}
