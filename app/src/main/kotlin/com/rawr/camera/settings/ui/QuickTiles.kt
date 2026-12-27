package com.rawr.camera.settings.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.i18n.tr
import com.rawr.camera.model.GridMode
import com.rawr.camera.model.OverlayMode
import com.rawr.camera.settings.architecture.SetGridMode
import com.rawr.camera.settings.architecture.SetLevelMeter
import com.rawr.camera.settings.architecture.SetSelfTimer
import com.rawr.camera.settings.architecture.SetZebra
import com.rawr.camera.settings.architecture.SettingsDispatch
import com.rawr.camera.settings.model.SelfTimer
import com.rawr.camera.settings.model.SettingsUiState
import com.rawr.camera.ui.GlassStyle
import com.rawr.camera.ui.glass
import com.rawr.camera.ui.holdDetail
import com.rawr.camera.ui.liquidPressScale
import com.rawr.camera.ui.rememberLiquidPress

@Composable
internal fun QuickTiles(state: SettingsUiState, dispatch: SettingsDispatch) {
    val v = state.values
    val grid = v.gridMode != GridMode.Off
    val zebra = OverlayMode.RawHighlights in v.armedOverlays
    val delay = v.selfTimer
    val shape = remember { RoundedCornerShape(20.dp) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(
            "Grid" to grid,
            "Level" to v.levelMeterEnabled,
            "Zebra" to zebra,
            "Timer" to (delay != SelfTimer.Off)
        ).forEach { (name, active) ->
            val ink = if (active) Color.White else Color.White.copy(alpha = 0.78f)
            val interaction = remember { MutableInteractionSource() }
            val press = rememberLiquidPress(interaction)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 78.dp)
                    .liquidPressScale({ press.value }, maxScale = 1.04f)
                    .glass(
                        shape = shape,
                        source = null,
                        style = GlassStyle.Chrome,
                        selected = active,
                        pressProgress = { press.value },
                        elevation = 0.dp
                    )
                    .clip(shape)
                    .holdDetail(name, quickTileHint(name))
                    .testTag("settings_quick_" + name.lowercase())
                    .semantics { selected = active }
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Button
                    ) {
                        dispatch.invoke(
                            when (name) {
                                "Grid" -> SetGridMode(if (grid) GridMode.Off else GridMode.Thirds)
                                "Level" -> SetLevelMeter(!v.levelMeterEnabled)
                                "Zebra" -> SetZebra(!zebra)
                                else -> SetSelfTimer(SelfTimer.entries[(delay.ordinal + 1) % SelfTimer.entries.size])
                            }
                        )
                    }
                    .padding(vertical = 11.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Canvas(Modifier.size(24.dp)) {
                    val w = size.width
                    val pen = 1.7.dp.toPx()
                    fun line(x: Float, y: Float, a: Float, b: Float) =
                        drawLine(ink, Offset(w * x, w * y), Offset(w * a, w * b), pen, StrokeCap.Round)
                    when (name) {
                        "Grid" -> for (p in listOf(.33f, .67f)) {
                            line(.06f, p, .94f, p)
                            line(p, .06f, p, .94f)
                        }
                        "Level" -> {
                            drawRoundRect(
                                ink,
                                Offset(.04f * w, .29f * w),
                                Size(.92f * w, .42f * w),
                                CornerRadius(w * .16f),
                                Stroke(pen)
                            )
                            drawCircle(ink, w * .08f)
                        }
                        "Zebra" -> for (i in 0..4) {
                            val t = i * .35f
                            line(
                                .1f + maxOf(0f, t - .8f),
                                .1f + minOf(t + .1f, .8f),
                                .1f + minOf(t + .1f, .8f),
                                .1f + maxOf(0f, t - .8f)
                            )
                        }
                        else -> {
                            drawCircle(ink, w * .36f, Offset(.5f * w, .57f * w), style = Stroke(pen))
                            line(.5f, .57f, .68f, .4f)
                            line(.39f, .055f, .61f, .055f)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = tr(if (name == "Timer" && active) delay.label else name),
                    color = ink,
                    fontSize = 12.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                )
            }
        }
    }
}

private fun quickTileHint(name: String): String = when (name) {
    "Grid" -> "Toggle the Rule of Thirds framing grid overlay on the live viewfinder."
    "Level" -> "Show or hide the electronic horizon and tilt level indicator."
    "Zebra" -> "Highlight clipped raw sensor highlights with warning stripes during framing."
    else -> "Cycle shutter self-timer countdown delay (Off, 3s, 5s, 10s)."
}
