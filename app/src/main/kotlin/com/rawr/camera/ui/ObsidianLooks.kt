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

import android.content.Context
import androidx.compose.ui.layout.ContentScale
import com.rawr.camera.settings.SettingsActivity
import com.rawr.camera.settings.model.LookTonemap
import com.rawr.camera.settings.model.SettingsSection
import kotlin.math.roundToInt

@Composable
internal fun ObsidianLooks(
    p: RenderProfileQuickState,
    select: (RenderProfileSelection) -> Unit,
    close: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("obsidian_looks", Context.MODE_PRIVATE) }
    var favorites by remember { mutableStateOf(prefs.getStringSet("favorites", emptySet()).orEmpty().toSet()) }
    var category by rememberSaveable { mutableIntStateOf(1) }
    val look = p.look
    val source = LocalGlass.current
    val options = remember(p.options, p.looks, look != null) {
        val saved = p.looks.map { RenderProfileQuickOption(RenderProfileSelection.SavedLook(it.id), it.name) }
        saved + p.options.filter { look == null || it.id is RenderProfileSelection.Imported }
    }
    val lut = look?.lookLutId ?: look?.technicalLutId?.takeIf { look.tonemap == LookTonemap.TechnicalLut }
    val current = lut?.let { RenderProfileSelection.Imported(it) }
        ?: p.activeLookId?.let { RenderProfileSelection.SavedLook(it) } ?: p.selectedId
    val sample = lookSample(source, current.key)
    val filtered = options.filter {
        when (category) {
            0 -> it.id.key in favorites
            2 -> it.id is RenderProfileSelection.Imported
            else -> true
        }
    }
    val accent = CaptureColors.Accent
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(26.dp), source).padding(horizontal = 14.dp, vertical = 7.dp)) {
        Box(Modifier.align(Alignment.CenterHorizontally).size(36.dp, 3.dp).background(Color.Gray, CircleShape))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Looks"), fontWeight = FontWeight.SemiBold, color = Color.White, fontSize = 21.sp, modifier = Modifier.weight(1f))
            val liked = current.key in favorites
            IconButton(modifier = Modifier.testTag("looks_star"), onClick = {
                favorites = if (liked) favorites - current.key else favorites + current.key
                prefs.edit().putStringSet("favorites", favorites).apply()
            }) { Text(if (liked) "♥" else "♡", fontSize = 23.sp, color = if (liked) accent else Color.White,
                modifier = Modifier.semantics { contentDescription = if (liked) "Remove favorite" else "Add favorite" }) }
            TextButton(modifier = Modifier.testTag("looks_import"), enabled = !p.locked, onClick = {
                category = 2
                context.startActivity(SettingsActivity.openIntent(context, SettingsSection.ImageTone).putExtra("import_cube", true))
            }) { Text("+ " + tr("Import"), color = Color.White) }
            IconButton(modifier = Modifier.testTag("looks_close"), onClick = close) {
                Text("×", fontSize = 25.sp, color = Color.White, modifier = Modifier.semantics { contentDescription = "Close looks" })
            }
        }
        Row(Modifier.fillMaxWidth().background(Color.Black.copy(.36f), CircleShape)) {
            listOf("Favorites", "All", "My LUTs").forEachIndexed { i, title ->
                Box(Modifier.weight(1f).height(36.dp).background(if (i == category) accent else Color.Transparent, CircleShape)
                    .testTag("looks_tab_$i").clickable(role = Role.Tab) { category = i }
                    .semantics { selected = category == i }, contentAlignment = Alignment.Center) {
                    Text(tr(title), color = if (i == category) Color.Black else Color.White, fontSize = 13.sp)
                }
            }
        }
        if (filtered.isEmpty()) Box(Modifier.fillMaxWidth().height(96.dp), contentAlignment = Alignment.Center) {
            Text(if (category == 0) "Tap ♡ to save the current look" else "Import a .cube file to get started", color = Color.LightGray)
        } else LazyRow(Modifier.fillMaxWidth().testTag("looks_list"), horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 11.dp)) {
            items(filtered, key = { it.id.key }) { option ->
                val active = option.id == current
                Column(Modifier.width(78.dp).testTag("looks_item_" + option.id.key)
                    .semantics { selected = active }.clickable(enabled = !p.locked) {
                        val id = option.id
                        select(if (look != null && id is RenderProfileSelection.Imported) {
                            RenderProfileSelection.Look(if (id.profileId in p.screenLuts) look.copy(lookLutId = id.profileId)
                                else look.copy(tonemap = LookTonemap.TechnicalLut, technicalLutId = id.profileId))
                        } else id)
                    }, horizontalAlignment = Alignment.CenterHorizontally) {
                    LookPreview(sample, option, active)
                    Text(option.label, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = if (active) accent else Color.White)
                }
            }
        }
        if (look == null && current is RenderProfileSelection.Imported) {
            var drag by remember(current) { mutableStateOf<Float?>(null) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Strength"), fontSize = 13.sp)
                Slider(drag ?: p.lutStrength, { drag = it }, Modifier.weight(1f).testTag("looks_strength"),
                    enabled = !p.locked, onValueChangeFinished = {
                        // A profile change rebakes the LUT. Do this once per gesture.
                        drag?.let { select(RenderProfileSelection.Mix(current.profileId, it)) }
                        drag = null
                    })
                Text("${((drag ?: p.lutStrength) * 100).roundToInt()}%")
            }
        } else if (look?.lookLutId != null) Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Strength"), fontSize = 13.sp)
            Slider(look.lookLutStrength, { select(RenderProfileSelection.Look(look.copy(lookLutStrength = it))) },
                Modifier.weight(1f).testTag("looks_strength"), enabled = !p.locked)
            Text("${(look.lookLutStrength * 100).roundToInt()}%")
        } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(modifier = Modifier.testTag("looks_library"), onClick = {
                context.startActivity(SettingsActivity.openIntent(context,
                    if (look == null) SettingsSection.ImageTone else SettingsSection.Looks))
            }) { Text(tr("LUT library")) }
            if (p.lookDiscarded) TextButton(modifier = Modifier.testTag("looks_undo"),
                onClick = { select(RenderProfileSelection.UndoLookDiscard) }) { Text(tr("Undo")) }
            TextButton(modifier = Modifier.testTag("looks_done"), onClick = close) { Text(tr("Done")) }
        }
    }
}
