package com.rawr.camera.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.rawr.camera.architecture.*
import com.rawr.camera.model.*
import com.rawr.camera.ui.controls.*
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.outlined.Settings
import com.rawr.camera.ui.icons.rounded.Tune
import com.rawr.camera.i18n.tr

@Composable
internal fun ObsidianBar(
    state: CaptureUiState, dispatch: CaptureDispatch, enabled: Boolean,
    onSettings: () -> Unit, onFullControls: () -> Unit, onLens: (String) -> Unit
) {
    val selected = state.selectedLensId
    val profile = state.capabilities.cameraProfileId
    val pair = when (selected) {
        "H1x", "1x" -> listOf("1x", "H1x")
        "H3.5x", "3.5x" -> listOf("3.5x", "H3.5x")
        else -> emptyList()
    }.takeIf { it.isNotEmpty() && it.all { id -> state.capabilities.lenses.any { lens -> lens.id == id } } }
    val format = CaptureOutputFormat.from(state.dngEnabled, state.jpegEnabled, state.capabilities.dngOnly)
    Row(Modifier.fillMaxWidth().height(CaptureDimens.TopBarHeight).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Column(Modifier.testTag("obsidian_all_controls").clickable(enabled, role = Role.Button, onClickLabel = "Full controls", onClick = onFullControls)
            .padding(horizontal = 5.dp), verticalArrangement = Arrangement.Center) {
            Text("R A W R", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, lineHeight = 16.sp)
            Text("Controls  ›", color = Color.LightGray, fontSize = 10.sp, lineHeight = 13.sp)
        }
        FlashTopBarButton(state, dispatch, enabled, null)
        val high = selected.startsWith("H")
        val resolution = when {
            pair != null && high -> "50 MP"
            pair != null -> "12.5 MP"
            selected == "UW" && profile.contains("vivo", true) -> "12.5 MP"
            else -> selected
        }
        BarPill("obsidian_resolution", resolution, enabled && pair != null) {
            pair?.let { onLens(if (high) it.first() else it.last()) }
        }
        BarPill(CaptureTestTags.TOPBAR_JPEG, when (format) {
            CaptureOutputFormat.Dng -> "RAW"
            CaptureOutputFormat.DngAndJpeg -> "RAW + JPG"
            CaptureOutputFormat.Jpeg -> "JPG"
        }, enabled && !state.capabilities.dngOnly) { dispatch(CycleOutputFormat) }
        IconButton(onClick = onSettings, enabled = enabled, modifier = Modifier.testTag(CaptureTestTags.TOPBAR_SETTINGS)) {
            Icon(Icons.Outlined.Settings, "Open Settings", tint = Color.White)
        }
    }
}

@Composable
private fun BarPill(tag: String, value: String, enabled: Boolean, action: () -> Unit) {
    Box(Modifier.height(46.dp).widthIn(min = 48.dp, max = 104.dp).testTag(tag)
        .clickable(enabled, role = Role.Button, onClick = action), contentAlignment = Alignment.Center) {
        Text(value + if (enabled) " ▾" else "", color = Color.White, fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.glass(CircleShape).padding(horizontal = 10.dp, vertical = 5.dp))
    }
}

@Composable
internal fun PrecisionPanel(state: CaptureUiState, dispatch: CaptureDispatch) {
    var param by rememberSaveable { mutableStateOf(ExposureParameter.Ev) }
    var wb by rememberSaveable { mutableStateOf(false) }
    val live = state.withLiveReadouts()
    val applied = live.exposureApplied
    val owners = state.exposureOwners()
    val active = if (param in owners) param else owners.first()
    val accent = CaptureColors.Accent
    Column(Modifier.fillMaxWidth().glass(source = LocalGlass.current).padding(horizontal = 8.dp, vertical = 5.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            @Composable
            fun Key(name: String, label: String, on: Boolean, action: () -> Unit) {
                Box(Modifier.weight(1f).height(40.dp).testTag("precision_" + name)
                    .semantics { selected = on }.clickable(role = Role.Button, onClick = action),
                    contentAlignment = Alignment.Center) {
                    Text(label, color = if (on) Color.Black else Color.White, fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.background(if (on) accent else Color.Transparent, CircleShape)
                            .padding(vertical = 4.dp, horizontal = 5.dp))
                }
            }
            fun choose(p: ExposureParameter, mode: ExposureMode) {
                wb = false
                if (p !in owners || p == ExposureParameter.Ev) dispatch(SetExposureMode(mode))
                param = p
            }
            Key("iso", "ISO " + (applied.iso?.displayLabel ?: "A"), !wb && active == ExposureParameter.Iso) {
                choose(ExposureParameter.Iso, ExposureMode.IsoPriority)
            }
            Key("shutter", applied.shutter?.displayLabel ?: "Shutter", !wb && active == ExposureParameter.Shutter) {
                choose(ExposureParameter.Shutter, ExposureMode.ShutterPriority)
            }
            Key("ev", "EV " + (applied.evOrMeter?.displayLabel ?: "0"), !wb && active == ExposureParameter.Ev) {
                choose(ExposureParameter.Ev, ExposureMode.Auto)
            }
            Key("wb", "WB " + live.whiteBalanceTemperatureK + "K", wb) {
                if (wb || !state.capabilities.manualWhiteBalanceSupported) dispatch(ToggleWhiteBalancePanel)
                else wb = true
            }
        }
        if (wb) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (state.whiteBalanceMode == WhiteBalanceMode.Auto) "AWB" else "Auto",
                    color = accent, fontSize = 12.sp, modifier = Modifier.testTag("precision_auto_wb")
                    .clickable { dispatch(SetWhiteBalanceMode(WhiteBalanceMode.Auto)) }.padding(8.dp))
                WhiteBalanceTemperatureRail(state, dispatch, Modifier.weight(1f).testTag("precision_kelvin"))
                WhiteBalanceTintRail(state, dispatch, Modifier.weight(1f).testTag("precision_tint"))
            }
        } else key(active) {
            ExposureScrub(active, state, dispatch, Modifier.fillMaxWidth())
        }
    }
}
