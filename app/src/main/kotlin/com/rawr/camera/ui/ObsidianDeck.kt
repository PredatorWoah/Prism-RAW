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
import com.rawr.camera.ui.icons.outlined.AspectRatio
import com.rawr.camera.ui.icons.rounded.Tune
import com.rawr.camera.i18n.tr

@Composable
internal fun ObsidianDeck(
    state: CaptureUiState, dispatch: CaptureDispatch,
    groups: List<PhysicalLensGroup>, preferred: Map<String, String>, picker: Boolean,
    showPicker: (Boolean) -> Unit, pick: (String) -> Unit, editLens: (String) -> Unit,
    pro: Boolean, setPro: (Boolean) -> Unit, looks: Boolean, setLooks: (Boolean) -> Unit, panel: Boolean,
    profiles: RenderProfileQuickState, select: (RenderProfileSelection) -> Unit,
    uri: android.net.Uri?, gallery: () -> Unit, renderer: () -> Unit,
    more: () -> Unit, monitoring: () -> Unit, aspect: () -> Unit, modifier: Modifier
) {
    val source = LocalGlass.current
    val accent = CaptureColors.Accent
    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!panel && looks) {
            ObsidianLooks(profiles, select) { setLooks(false) }
        } else if (!panel) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!picker) {
                    val active = profiles.looks.firstOrNull { it.id == profiles.activeLookId }?.name
                        ?: profiles.options.firstOrNull { it.id == profiles.selectedId }?.label
                    Row(Modifier.widthIn(max = 148.dp).height(40.dp).glass(CircleShape, source)
                        .testTag("obsidian_looks").clickable { setLooks(true) }.padding(horizontal = 13.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("◇  " + tr("Looks"), fontSize = 13.sp, color = Color.White)
                        if (!active.isNullOrBlank()) Text(" · " + active.removePrefix("RAWR ").removePrefix("AgX "), fontSize = 12.sp, color = Color.White,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.weight(1f))
                }
                if (groups.isNotEmpty()) LensRail(state, groups, preferred, true, false, picker,
                    { showPicker(true) }, { showPicker(false) }, pick, { dispatch(SelectLens(it)) }, editLens,
                    Modifier.widthIn(max = if (picker) 480.dp else 178.dp).glass(CircleShape, source), obsidian = true)
            }
            if (pro) PrecisionPanel(state, dispatch) else Spacer(Modifier.height(34.dp))
        }
        if (!looks || panel) Row(Modifier.fillMaxWidth().height(43.dp).testTag(CaptureTestTags.MODE_SELECTOR),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceEvenly) {
            @Composable
            fun Mode(name: String, tag: String, active: Boolean, action: () -> Unit) {
                Box(Modifier.testTag(tag).height(42.dp).widthIn(min = 68.dp)
                    .semantics { selected = active }.clickable(role = Role.Tab, onClick = action),
                    contentAlignment = Alignment.Center) {
                    Text(tr(name), color = if (active) accent else Color.White, fontSize = 16.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                }
            }
            IconButton(onClick = monitoring, modifier = Modifier.testTag("obsidian_monitor")) {
                Icon(com.rawr.camera.ui.icons.Icons.Rounded.Tune, "Monitoring and overlays", tint = Color.LightGray)
            }
            Mode("Photo", CaptureTestTags.captureMode("Photo"), !pro) { setPro(false) }
            Mode("Pro", "obsidian_pro", pro) { setPro(true) }
            Mode("Video", CaptureTestTags.captureMode("Video"), false) {
                dispatch(CloseTopBarPanels)
                dispatch(SetCaptureMode(CaptureMode.Video))
            }
            IconButton(onClick = aspect, modifier = Modifier.testTag("obsidian_aspect")) {
                Icon(Icons.Outlined.AspectRatio, "Aspect ratio", tint = Color.LightGray)
            }
        }
        Row(Modifier.fillMaxWidth().height(86.dp).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                Thumbnail(state, uri, gallery, Modifier.size(48.dp), onLongClick = renderer)
            }
            Shutter(dispatch, Modifier, state.selfTimerRemainingMs != null, state.longExposure)
            Box(Modifier.size(52.dp).glass(CircleShape, source).testTag("obsidian_tools")
                .clickable(role = Role.Button, onClickLabel = "All camera controls", onClick = more),
                contentAlignment = Alignment.Center) {
                Text("•••", color = Color.White, fontSize = 19.sp, letterSpacing = 2.sp)
            }
        }
    }
}
