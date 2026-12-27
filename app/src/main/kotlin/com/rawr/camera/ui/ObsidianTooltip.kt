package com.rawr.camera.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.i18n.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

internal data class ControlHint(val title: String, val detail: String)

internal class ObsidianTooltipState {
    var active by mutableStateOf<ControlHint?>(null)
    var token by mutableIntStateOf(0)

    fun show(title: String, detail: String) {
        active = ControlHint(title, detail)
        token++
    }

    fun dismiss() {
        active = null
    }
}

internal val LocalObsidianTooltip = staticCompositionLocalOf<ObsidianTooltipState?> { null }

/**
 * Displays a brief floating description banner after holding still on a control for [holdMs] (2s default),
 * then consumes the release so inspecting a control's hint never triggers its click action.
 */
internal fun Modifier.holdDetail(
    title: String,
    detail: String,
    holdMs: Long = 1_200L
): Modifier = composed {
    val tooltip = LocalObsidianTooltip.current
    val haptics = LocalCaptureHaptics.current
    if (tooltip == null) {
        this
    } else {
        this.pointerInput(title, detail, holdMs, tooltip) {
            val touchSlop = maxOf(viewConfiguration.touchSlop * 2.5f, 24.dp.toPx())
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val origin = down.position
                val interrupted = withTimeoutOrNull(holdMs) {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull true
                        if (!change.pressed || event.changes.size > 1) return@withTimeoutOrNull true
                        if ((change.position - origin).getDistance() > touchSlop) return@withTimeoutOrNull true
                    }
                    @Suppress("UNREACHABLE_CODE")
                    true
                }
                if (interrupted == null) {
                    haptics.detent()
                    tooltip.show(title, detail)
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                        if (!change.pressed) break
                    }
                }
            }
        }
    }
}

@Composable
internal fun ObsidianTooltipBanner(
    state: ObsidianTooltipState,
    modifier: Modifier = Modifier
) {
    val current = state.active
    var rendered by remember { mutableStateOf<ControlHint?>(null) }
    if (current != null) rendered = current

    LaunchedEffect(state.token, current) {
        if (current != null) {
            delay(4_200L)
            state.dismiss()
        }
    }

    AnimatedVisibility(
        visible = current != null,
        modifier = modifier,
        enter = scaleIn(
            animationSpec = spring(dampingRatio = 0.80f, stiffness = 560f),
            initialScale = 0.88f
        ) + fadeIn(tween(150)),
        exit = scaleOut(
            animationSpec = tween(130),
            targetScale = 0.92f
        ) + fadeOut(tween(130))
    ) {
        val hint = current ?: rendered ?: return@AnimatedVisibility
        val interaction = remember { MutableInteractionSource() }
        Column(
            modifier = Modifier
                .widthIn(min = 190.dp, max = 330.dp)
                .glass(
                    shape = RoundedCornerShape(20.dp),
                    source = LocalGlass.current,
                    style = GlassStyle.Frosted,
                    dock = true,
                    elevation = 10.dp
                )
                .border(0.85.dp, CaptureColors.Accent.copy(alpha = 0.42f), RoundedCornerShape(20.dp))
                .clickable(interactionSource = interaction, indication = null) { state.dismiss() }
                .testTag("obsidian_tooltip")
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = tr(hint.title),
                color = CaptureColors.Accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            Text(
                text = tr(hint.detail),
                color = Color.White.copy(alpha = 0.90f),
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
    }
}
