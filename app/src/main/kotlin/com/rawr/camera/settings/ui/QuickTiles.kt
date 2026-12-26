package com.rawr.camera.settings.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import com.rawr.camera.i18n.tr
import com.rawr.camera.model.GridMode
import com.rawr.camera.model.OverlayMode
import com.rawr.camera.settings.architecture.*
import com.rawr.camera.settings.model.*
import com.rawr.camera.ui.glass

@Composable
internal fun QuickTiles(state: SettingsUiState, dispatch: SettingsDispatch) {
    val v = state.values
    val grid = v.gridMode != GridMode.Off
    val zebra = OverlayMode.RawHighlights in v.armedOverlays
    val delay = v.selfTimer
    val shape = RoundedCornerShape(19.dp)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        listOf("Grid" to grid, "Level" to v.levelMeterEnabled, "Zebra" to zebra,
            "Timer" to (delay != SelfTimer.Off)).forEach { (name, active) ->
            val ink = if (active) Color.Black else Color.White
            Column(Modifier.weight(1f).heightIn(min = 78.dp)
                .then(if (active) Modifier.background(MaterialTheme.colorScheme.primary, shape) else Modifier.glass(shape))
                .testTag("settings_quick_" + name.lowercase()).semantics { selected = active }
                .clickable(role = Role.Button) {
                    dispatch.invoke(when (name) {
                        "Grid" -> SetGridMode(if (grid) GridMode.Off else GridMode.Thirds)
                        "Level" -> SetLevelMeter(!v.levelMeterEnabled)
                        "Zebra" -> SetZebra(!zebra)
                        else -> SetSelfTimer(SelfTimer.entries[(delay.ordinal + 1) % SelfTimer.entries.size])
                    })
                }.padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Canvas(Modifier.size(26.dp)) {
                    val w = size.width
                    val pen = 1.8.dp.toPx()
                    fun line(x: Float, y: Float, a: Float, b: Float) =
                        drawLine(ink, Offset(w*x,w*y), Offset(w*a,w*b), pen, StrokeCap.Round)
                    when (name) {
                        "Grid" -> for (p in listOf(.33f,.67f)) {
                            line(.05f,p,.95f,p)
                            line(p,.05f,p,.95f)
                        }
                        "Level" -> {
                            drawRoundRect(ink, Offset(.04f*w,.29f*w), Size(.92f*w,.42f*w), CornerRadius(w*.16f), Stroke(pen))
                            drawCircle(ink, w*.08f)
                        }
                        "Zebra" -> for (i in 0..4) {
                            val t = i*.35f
                            line(.1f+maxOf(0f,t-.8f), .1f+minOf(t+.1f,.8f), .1f+minOf(t+.1f,.8f), .1f+maxOf(0f,t-.8f))
                        }
                        else -> {
                            drawCircle(ink,w*.36f,Offset(.5f*w,.57f*w),style=Stroke(pen))
                            line(.5f,.57f,.68f,.4f)
                            line(.39f,.055f,.61f,.055f)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(tr(if (name == "Timer" && active) delay.label else name), color = ink, fontSize = 13.sp)
            }
        }
    }
}
