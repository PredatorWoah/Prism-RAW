package com.rawr.camera.ui.controls

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Recording retains its solid signal color. Photo uses a recessed metal release. */
internal val ShutterRed = Color(0xFFFF3B30)
internal val ShutterFace = Color(0xFFF5F5F7)

/** Machined obsidian outer ring plate that fills [diameter]; [tint] highlights recording state. */
@Composable
internal fun ShutterRingGlyph(diameter: Dp, tint: Color? = null, pressProgress: Float = 0f) {
    val p = pressProgress.coerceIn(0f, 1f)
    Canvas(Modifier.size(diameter)) {
        val radius = size.minDimension / 2f
        val stroke = 1.5.dp.toPx()
        drawCircle(Brush.sweepGradient(listOf(
            lerp(Color(0xff59606a), Color(0xff3d424a), p),
            Color(0xff16181d),
            lerp(Color(0xff969ca3), Color(0xff676c74), p),
            Color(0xff373941),
            lerp(Color(0xfff5f7fb), Color(0xffb3b8c0), p),
            Color(0xff4b4e55),
            Color(0xff17191f),
            lerp(Color(0xff59606a), Color(0xff3d424a), p)
        )), radius)
        drawCircle(Color(0xff121318), radius - 3.dp.toPx())
        drawCircle(Color.Black, radius - 5.dp.toPx(), style = Stroke(2.dp.toPx()))
        drawCircle(tint ?: Color.White.copy(.25f + p * .06f), radius - stroke * .5f, style = Stroke(stroke))
    }
}

@Composable
internal fun ShutterFaceGlyph(diameter: Dp, color: Color, centerDot: Color? = null, pressProgress: Float = 0f) {
    val p = pressProgress.coerceIn(0f, 1f)
    Canvas(Modifier.size(diameter)) {
        val r = size.minDimension * .5f
        if (centerDot == null) {
            drawCircle(lerp(color, Color.Black, p * 0.28f), r)
            return@Canvas
        }
        val darkSteel = Color(0xff6d727b)
        val midDark = Color(0xff4a4e56)
        val deepRim = Color(0xff23252b)
        drawCircle(
            Brush.verticalGradient(
                listOf(lerp(Color.White, Color(0xff989da6), p), lerp(Color(0xff555960), deepRim, p))
            ),
            r
        )
        drawCircle(
            Brush.sweepGradient(listOf(
                lerp(Color(0xffaeb1b6), darkSteel, p),
                lerp(color, Color(0xff999ea8), p),
                lerp(Color(0xffc0c3ca), midDark, p),
                lerp(Color(0xff84888d), deepRim, p),
                lerp(Color(0xffd4d7da), darkSteel, p),
                lerp(Color.White, Color(0xff8d929b), p),
                lerp(Color(0xffc4c7cd), midDark, p),
                lerp(Color(0xff8b9098), deepRim, p),
                lerp(Color(0xffaeb1b6), darkSteel, p)
            )),
            r - 1.4.dp.toPx()
        )
        // Fine concentric lathe marks darken subtly under finger shadow.
        val pitch = .73.dp.toPx()
        val groove = Stroke(.28.dp.toPx())
        for (i in 8 until ((r - 2.dp.toPx()) / pitch).toInt()) {
            drawCircle(Color.Black.copy(.11f + p * .12f), i * pitch, style = groove)
            drawCircle(Color.White.copy(.22f * (1f - p * .55f)), (i + .5f) * pitch, style = groove)
        }
        if (p > 0.001f) {
            // Depressed plunger overall shading + recessed collar shadow around edge.
            drawCircle(Color.Black.copy(alpha = 0.34f * p), r - 1.2.dp.toPx())
            drawCircle(
                Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to Color.Transparent,
                        0.68f to Color.Black.copy(alpha = 0.14f * p),
                        1.0f to Color.Black.copy(alpha = 0.56f * p)
                    ),
                    radius = r
                ),
                r
            )
        }
        // Classic inset Leica red enamel dot darkens realistically when pressed.
        drawCircle(lerp(Color.White.copy(.65f), Color(0xff6b7079), p), 5.25.dp.toPx())
        drawCircle(lerp(Color(0xff8a161b), Color(0xff4a090d), p), 4.9.dp.toPx())
        drawCircle(
            Brush.verticalGradient(
                listOf(
                    lerp(centerDot, Color(0xFF9C1616), p * 0.72f),
                    lerp(Color(0xffd92323), Color(0xff720f12), p * 0.76f)
                )
            ),
            4.5.dp.toPx()
        )
    }
}

@Composable
internal fun RecordCoreGlyph(diameter: Dp) = ShutterFaceGlyph(diameter, ShutterRed)
