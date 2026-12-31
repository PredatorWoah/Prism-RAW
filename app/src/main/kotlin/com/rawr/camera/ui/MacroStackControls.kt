package com.rawr.camera.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.architecture.SetFocusMode
import com.rawr.camera.architecture.SetManualFocus
import com.rawr.camera.macrostack.FocusStackPlan
import com.rawr.camera.macrostack.FocusStackState
import com.rawr.camera.macrostack.fusion.StackFusion
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.FocusMode
import com.rawr.camera.ui.controls.MfExposureScrub
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Machined Leica control bay for MacroStack focus bracketing & on-device stacking.
 */
@Composable
internal fun MacroStackControls(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    plan: FocusStackPlan,
    onPlanChange: (FocusStackPlan) -> Unit,
    onMfScrubbingChanged: (Boolean) -> Unit = {}
) {
    val haptics = LocalCaptureHaptics.current
    val accent = CaptureColors.Accent
    val latestDispatch by rememberUpdatedState(dispatch)
    val latestMode by rememberUpdatedState(state.focus.mode)
    val focusDispatch: CaptureDispatch = remember {
        { action ->
            if (action is SetManualFocus && latestMode != FocusMode.Mf) {
                latestDispatch(SetFocusMode(FocusMode.Mf))
            }
            latestDispatch(action)
        }
    }

    val nearPct = "${(plan.nearNormalized * 100f).roundToInt()}"
    val farPct = "${(plan.farNormalized * 100f).roundToInt()}"
    val frameChoices = listOf(5, 10, 15, 20)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .glass(continuousShape(24.dp), source = LocalGlass.current, style = GlassStyle.Frosted, dock = true, elevation = 10.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("macrostack_controls"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(PrismSize.ControlSm).padding(horizontal = PrismSpace.Xxs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PrismSpace.Xxs)
            ) {
                StackChip(
                    label = "Near $nearPct%",
                    highlighted = true,
                    hintTitle = "Set Near Focus",
                    hintDetail = "Lock the current manual focus position as the nearest frame of the stack.",
                    testTag = "stack_set_near"
                ) {
                    haptics.detent()
                    onPlanChange(plan.copy(nearNormalized = state.focus.mfNormalized))
                }
                StackChip(
                    label = "Far $farPct%",
                    highlighted = true,
                    hintTitle = "Set Far Focus",
                    hintDetail = "Lock the current manual focus position as the farthest frame of the stack.",
                    testTag = "stack_set_far"
                ) {
                    haptics.detent()
                    onPlanChange(plan.copy(farNormalized = state.focus.mfNormalized))
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PrismSpace.Xxs)
            ) {
                StackChip(
                    label = "${plan.frames}×",
                    highlighted = false,
                    hintTitle = "Frame Count",
                    hintDetail = "Cycle 5, 10, 15, or 20 evenly spaced focus steps.",
                    testTag = "stack_frames"
                ) {
                    haptics.selection()
                    val idx = frameChoices.indexOf(plan.frames).let { if (it < 0) 0 else (it + 1) % frameChoices.size }
                    onPlanChange(plan.copy(frames = frameChoices[idx]))
                }
                StackChip(
                    label = if (plan.method == StackFusion.Method.DEPTH_MAP) "Depth" else "Pyr",
                    highlighted = false,
                    hintTitle = "Merge Method",
                    hintDetail = "Depth = cleaner Depth Map merge; Pyr = finer Pyramid detail for hairs & overlapping edges.",
                    testTag = "stack_method"
                ) {
                    haptics.selection()
                    val next = if (plan.method == StackFusion.Method.DEPTH_MAP) StackFusion.Method.PYRAMID
                    else StackFusion.Method.DEPTH_MAP
                    onPlanChange(plan.copy(method = next))
                }
                StackChip(
                    label = if (plan.keepFrames) "Keep" else "Clean",
                    highlighted = plan.keepFrames,
                    hintTitle = "Source Frames",
                    hintDetail = "Clean deletes temporary bracket JPEGs after a successful merge. Keep preserves every frame.",
                    testTag = "stack_keep"
                ) {
                    haptics.selection()
                    onPlanChange(plan.copy(keepFrames = !plan.keepFrames))
                }
            }
        }
        Box(modifier = Modifier.fillMaxWidth()) {
            MfExposureScrub(state, focusDispatch, Modifier.fillMaxWidth(), onScrubbingChanged = onMfScrubbingChanged)
            // Subtle near–far bracket span bar along bottom edge of micrometer well.
            val start = minOf(plan.nearNormalized, plan.farNormalized).coerceIn(0f, 1f)
            val end = maxOf(plan.nearNormalized, plan.farNormalized).coerceIn(0f, 1f)
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = PrismSpace.Sm, vertical = PrismSpace.Xxs)
            ) {
                if (start > 0.01f) Box(Modifier.weight(start).height(2.dp))
                Box(
                    Modifier
                        .weight((end - start).coerceAtLeast(0.02f))
                        .height(2.dp)
                        .background(accent.copy(alpha = 0.85f), RoundedCornerShape(1.dp))
                )
                if (end < 0.99f) Box(Modifier.weight(1f - end).height(2.dp))
            }
        }
    }
}

@Composable
private fun StackChip(
    label: String,
    highlighted: Boolean,
    hintTitle: String,
    hintDetail: String,
    testTag: String,
    onClick: () -> Unit
) {
    val accent = CaptureColors.Accent
    Box(
        modifier = Modifier
            .height(28.dp)
            .clip(CircleShape)
            .then(
                if (highlighted) Modifier
                    .background(GlassSelectedFill, CircleShape)
                    .border(0.85.dp, GlassSelectedBorder, CircleShape)
                else Modifier
                    .background(Color.White.copy(alpha = 0.08f), CircleShape)
                    .border(0.6.dp, Color.White.copy(alpha = 0.14f), CircleShape)
            )
            .holdDetail(hintTitle, hintDetail)
            .testTag(testTag)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (highlighted) accent else Color.White.copy(alpha = 0.88f),
            style = PrismType.Micro,
            maxLines = 1
        )
    }
}

/** Slim floating progress / result banner shown above the bay during MacroStack shooting or fusion. */
@Composable
internal fun MacroStackStatusBanner(
    stackState: FocusStackState,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val visible = stackState !is FocusStackState.Idle
    AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        val accent = CaptureColors.Accent
        val label = when (stackState) {
            FocusStackState.Idle -> ""
            is FocusStackState.Shooting -> "SHOOTING ${stackState.done}/${stackState.total}"
            is FocusStackState.Fusing -> "${stackState.phase.name} ${(stackState.fraction * 100f).roundToInt()}%"
            is FocusStackState.Done -> {
                val sec = String.format(Locale.US, "%.1fs", stackState.elapsedMs / 1000.0)
                "STACK SAVED · ${stackState.frameCount}F · $sec"
            }
            is FocusStackState.Error -> stackState.message
        }
        val progress = when (stackState) {
            is FocusStackState.Shooting -> stackState.done.toFloat() / stackState.total.coerceAtLeast(1)
            is FocusStackState.Fusing -> stackState.fraction
            else -> null
        }
        Column(
            modifier = Modifier
                .glass(continuousShape(18.dp), source = LocalGlass.current, style = GlassStyle.Frosted, dock = true, elevation = 6.dp)
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .testTag("macrostack_status"),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PrismSpace.Xs)
            ) {
                Box(
                    Modifier
                        .size(PrismSpace.Xs)
                        .background(
                            when (stackState) {
                                is FocusStackState.Error -> CaptureColors.Danger
                                is FocusStackState.Done -> CaptureColors.Success
                                else -> accent
                            },
                            PrismRadius.Full
                        )
                )
                Text(
                    text = label,
                    color = PrismSurface.InkPrimary,
                    style = PrismType.Micro,
                    maxLines = 1
                )
                if (stackState is FocusStackState.Shooting || stackState is FocusStackState.Fusing) {
                    Text(
                        text = "CANCEL",
                        color = accent,
                        style = PrismType.Micro,
                        modifier = Modifier
                            .clip(PrismRadius.Full)
                            .clickable(role = Role.Button, onClick = onCancel)
                            .padding(horizontal = PrismSpace.Xxs, vertical = 2.dp)
                    )
                } else {
                    Text(
                        text = "OK",
                        color = PrismSurface.InkSecondary,
                        style = PrismType.Micro,
                        modifier = Modifier
                            .clip(PrismRadius.Full)
                            .clickable(role = Role.Button, onClick = onDismiss)
                            .padding(horizontal = PrismSpace.Xxs, vertical = 2.dp)
                    )
                }
            }
            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.width(180.dp).height(2.dp).clip(CircleShape),
                    color = accent,
                    trackColor = Color.White.copy(alpha = 0.16f)
                )
            }
        }
    }
}
