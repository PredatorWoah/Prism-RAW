package com.rawr.camera.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.architecture.NightStabilityChanged
import com.rawr.camera.integration.NightStabilityTracker
import com.rawr.camera.model.CaptureUiState

@Stable
internal class NightMeter {
    var motion by mutableFloatStateOf(0f)
    var progress by mutableFloatStateOf(0f)
    var remaining by mutableIntStateOf(0)
}

@Composable
internal fun rememberNightMeter(state: CaptureUiState, visible: Boolean, dispatch: CaptureDispatch): NightMeter {
    val meter = remember { NightMeter() }
    val context = LocalContext.current
    val send by rememberUpdatedState(dispatch)
    val current by rememberUpdatedState(state)
    if (state.night != null && visible) {
        LifecycleResumeEffect(context) {
            val tracker = NightStabilityTracker(context) { braced, speed ->
                meter.motion = speed
                if (!current.nightHolding && current.night?.braced != braced)
                    send(NightStabilityChanged(braced))
            }
            tracker.start()
            onPauseOrDispose {
                tracker.stop()
                meter.motion = 0f
                if (current.night?.braced == true) send(NightStabilityChanged(false))
            }
        }
    }
    LaunchedEffect(state.nightHolding) {
        meter.progress = 0f
        if (state.nightHolding) {
            // A time estimate only. The native acquisition flags own dismissal.
            val budget = state.nightWindowMs.coerceAtLeast(1)
            val start = android.os.SystemClock.uptimeMillis()
            while (true) {
                val elapsed = android.os.SystemClock.uptimeMillis() - start
                meter.progress = (elapsed.toFloat() / budget).coerceAtMost(.98f)
                meter.remaining = ((budget - elapsed + 99) / 100).toInt().coerceAtLeast(0)
                kotlinx.coroutines.delay(32)
            }
        }
    }
    return meter
}

@Composable
internal fun NightCaptureOverlay(state: CaptureUiState, meter: NightMeter, modifier: Modifier) {
    val night = state.night ?: return
    val holding = state.nightHolding
    val accent = LocalPalette.current.accent
    Box(modifier.background(if (holding) Color.Black.copy(.38f) else Color.Transparent),
        contentAlignment = if (holding) Alignment.Center else Alignment.TopCenter) {
        Column(
            Modifier.padding(top = if (holding) 0.dp else 52.dp)
                .testTag(if (holding) "night_hold" else "night_ready")
                .glass(style = GlassStyle.Frosted, tint = Color.Black.copy(.27f))
                .padding(horizontal = if (holding) 28.dp else 14.dp, vertical = if (holding) 18.dp else 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (holding) {
                Text("HOLD STILL", color = Color.White, fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp, fontSize = 13.sp)
                val n = meter.remaining
                Text(if (n > 0) "≈ ${n / 10}.${n % 10} s" else "Finishing",
                    color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 22.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Canvas(Modifier.width(if (holding) 98.dp else 46.dp).height(18.dp)) {
                    val distance = (meter.motion / .09f).coerceIn(0f, 1f)
                    drawLine(Color.White.copy(.42f), Offset(0f, center.y), Offset(size.width, center.y), 1.dp.toPx())
                    drawLine(Color.White, Offset(center.x, 1f), Offset(center.x, size.height), 1.dp.toPx())
                    drawCircle(if (night.braced) accent else Color.White, 4.dp.toPx(),
                        Offset(center.x + distance * (center.x - 4.dp.toPx()), center.y))
                }
                Text(if (night.braced) "Braced" else "Handheld", color = Color.White, fontSize = 12.sp)
            }
        }
    }
}

@Composable
internal fun NightProgressRing(meter: NightMeter) {
    val accent = LocalPalette.current.accent
    Canvas(Modifier.size(76.dp).testTag("night_progress")) {
        drawArc(accent, -90f, 360f * meter.progress, false,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
    }
}
