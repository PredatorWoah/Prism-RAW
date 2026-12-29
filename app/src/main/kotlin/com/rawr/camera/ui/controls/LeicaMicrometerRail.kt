package com.rawr.camera.ui.controls

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.i18n.tr
import com.rawr.camera.ui.CaptureColors
import com.rawr.camera.ui.CaptureDimens
import com.rawr.camera.ui.CaptureMono
import com.rawr.camera.ui.ViewfinderTextStyle
import kotlin.math.abs
import kotlin.math.exp

internal val LeicaWellBg = Color(0xFF0E1015)
internal val LeicaWellShape = RoundedCornerShape(14.dp)

/**
 * Machined Leica rangefinder micrometer well (`#0E1015` chamfered plate).
 * Bottom-aligned precision ticks emerge from left/right obsidian edge vignettes
 * beneath a full-height centered vertical accent needle with an Apple-style
 * moving center-peaked tick glow that breathes in on drag and gently fades at rest.
 */
@Composable
internal fun LeicaMicrometerWell(
    trackOffsetPx: Float,
    active: Boolean,
    modifier: Modifier = Modifier,
    previous: String = "",
    next: String = "",
    atMinimum: Boolean = false,
    atMaximum: Boolean = false,
    subdivisions: Int = 3
) {
    val marker = CaptureColors.Accent
    val intensity = when (com.rawr.camera.ui.LocalGlowStyle.current) {
        com.rawr.camera.model.GlowStyle.Off -> 0f
        com.rawr.camera.model.GlowStyle.Soft -> .6f
        com.rawr.camera.model.GlowStyle.Neon -> 1f
    }
    val motionGlow by animateFloatAsState(
        targetValue = if (active) intensity else 0f,
        animationSpec = tween(durationMillis = if (active) 90 else 320),
        label = "leicaDialGlow"
    )
    val textStyle = LocalTextStyle.current.merge(ViewfinderTextStyle)
    val edgeTextColor = Color.White.copy(alpha = 0.44f)

    Box(
        modifier = modifier
            .background(LeicaWellBg, LeicaWellShape)
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.05f))
                ),
                shape = LeicaWellShape
            )
            .clip(LeicaWellShape)
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val inset = 10.dp.toPx()
            val left = inset
            val right = size.width - inset
            val center = size.width * 0.5f
            val halfSpan = ((right - left) * 0.5f).coerceAtLeast(1f)
            val baselineY = size.height - 6.dp.toPx()
            val majorH = 15.dp.toPx()
            val minorH = 8.dp.toPx()
            val majorW = 1.5.dp.toPx()
            val minorW = 1.dp.toPx()
            val detent = CaptureDimens.ExposureDetentSpacing.toPx()
            val step = detent / subdivisions.coerceAtLeast(1)

            fun drawTickRange(from: Float, to: Float, skip: Boolean) {
                if (skip || to <= from) return
                var x = center + trackOffsetPx % detent
                var n = 0
                while (x > from - detent) {
                    x -= step
                    n--
                }
                while (x < to + detent) {
                    if (x in from..to) {
                        val major = n % subdivisions == 0
                        val h = if (major) majorH else minorH
                        val w = if (major) majorW else minorW
                        val normDist = (abs(x - center) / halfSpan).coerceIn(0f, 1f)
                        val centerFalloff = exp(-normDist * normDist * 4.5f)
                        val edgeFade = (1f - normDist * 0.72f).coerceIn(0.20f, 1f)
                        val baseAlpha = if (major) 0.78f else 0.44f
                        val alpha = (baseAlpha * edgeFade + motionGlow * centerFalloff * 0.34f).coerceAtMost(1f)
                        val tickColor = lerp(Color.White, marker, motionGlow * centerFalloff * 0.62f)

                        val energy = motionGlow * centerFalloff * edgeFade
                        if (energy > .005f) {
                            // Constrain each bloom to one tick pitch so adjacent marks stay distinct.
                            for (layer in 3 downTo 1) {
                                val spread = minOf(step * .42f, w * 2.3f) * layer / 3f
                                val glowW = w + spread * 2f
                                drawRoundRect(
                                    color = marker.copy(alpha = energy * (4 - layer) * if (major) .085f else .062f),
                                    topLeft = Offset(x - glowW * .5f, baselineY - h - spread),
                                    size = Size(glowW, h + 2f * spread),
                                    cornerRadius = CornerRadius(glowW * .5f)
                                )
                            }
                        }
                        drawRoundRect(
                            color = tickColor.copy(alpha = alpha),
                            topLeft = Offset(x - w * 0.5f, baselineY - h),
                            size = Size(w, h),
                            cornerRadius = CornerRadius(w * 0.5f)
                        )
                    }
                    x += step
                    n++
                }
            }

            drawTickRange(left, center - 1.dp.toPx(), skip = atMinimum)
            drawTickRange(center + 1.dp.toPx(), right, skip = atMaximum)

            // Left & right obsidian edge fades so ticks glide out of the machined well.
            val fadeW = 32.dp.toPx().coerceAtMost(size.width * 0.25f)
            drawRect(
                brush = Brush.horizontalGradient(listOf(LeicaWellBg, Color.Transparent), startX = 0f, endX = fadeW),
                topLeft = Offset.Zero,
                size = Size(fadeW, size.height)
            )
            drawRect(
                brush = Brush.horizontalGradient(
                    listOf(Color.Transparent, LeicaWellBg),
                    startX = size.width - fadeW,
                    endX = size.width
                ),
                topLeft = Offset(size.width - fadeW, 0f),
                size = Size(fadeW, size.height)
            )

            // Full-height centered vertical accent needle with luminous bloom.
            val needleW = 2.dp.toPx()
            val needleTop = 4.dp.toPx()
            val needleBottom = size.height - 4.dp.toPx()
            val needleH = (needleBottom - needleTop).coerceAtLeast(1f)
            val haloBoost = motionGlow * 1.8f
            for ((spread, baseA) in listOf(6.0f to 0.10f, 3.2f to 0.20f)) {
                val gw = needleW * spread
                drawRoundRect(
                    color = marker.copy(alpha = (baseA * haloBoost).coerceAtMost(0.46f)),
                    topLeft = Offset(center - gw * 0.5f, needleTop - 1.dp.toPx()),
                    size = Size(gw, needleH + 2.dp.toPx()),
                    cornerRadius = CornerRadius(gw * 0.5f)
                )
            }
            drawRoundRect(
                color = marker,
                topLeft = Offset(center - needleW * 0.5f, needleTop),
                size = Size(needleW, needleH),
                cornerRadius = CornerRadius(needleW * 0.5f)
            )
        }

        if (previous.isNotBlank()) {
            Text(
                text = tr(previous),
                color = edgeTextColor,
                style = textStyle,
                fontFamily = CaptureMono,
                fontSize = 8.sp,
                lineHeight = 9.sp,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
        if (next.isNotBlank()) {
            Text(
                text = tr(next),
                color = edgeTextColor,
                style = textStyle,
                fontFamily = CaptureMono,
                fontSize = 8.sp,
                lineHeight = 9.sp,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}
