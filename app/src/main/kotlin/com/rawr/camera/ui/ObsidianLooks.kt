package com.rawr.camera.ui

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import com.rawr.camera.i18n.tr
import com.rawr.camera.model.RenderProfileQuickOption
import com.rawr.camera.model.RenderProfileQuickState
import com.rawr.camera.model.RenderProfileSelection
import com.rawr.camera.settings.SettingsActivity
import com.rawr.camera.settings.model.LookTonemap
import com.rawr.camera.settings.model.SettingsSection
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.rounded.Add
import com.rawr.camera.ui.icons.rounded.Close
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
    }.let { list ->
        // Pin favorited looks to the front of the All rail for one-tap access.
        if (category == 1 && favorites.isNotEmpty()) list.sortedByDescending { it.id.key in favorites } else list
    }
    val accent = CaptureColors.Accent
    val haptics = LocalCaptureHaptics.current
    val liked = current.key in favorites
    val activeLabel = options.firstOrNull { it.id == current }?.label
    val hasStrength = (look == null && current is RenderProfileSelection.Imported) || look?.lookLutId != null
    val activeStrength = when {
        look?.lookLutId != null -> look.lookLutStrength
        current is RenderProfileSelection.Imported -> p.lutStrength
        else -> 1f
    }
    var strengthExpanded by remember(current.key) { mutableStateOf(false) }
    val starInteraction = remember { MutableInteractionSource() }
    val starPress = rememberLiquidPress(starInteraction)
    val importInteraction = remember { MutableInteractionSource() }
    val importPress = rememberLiquidPress(importInteraction)
    val closeInteraction = remember { MutableInteractionSource() }
    val closePress = rememberLiquidPress(closeInteraction)

    val sliderColors = SliderDefaults.colors(
        thumbColor = Color.White,
        activeTrackColor = Color.White,
        inactiveTrackColor = Color.White.copy(alpha = 0.20f)
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .glass(continuousShape(28.dp), source, style = GlassStyle.Frosted, dock = true, elevation = 10.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier
                .align(Alignment.CenterHorizontally)
                .size(36.dp, 4.dp)
                .background(Color.White.copy(alpha = 0.28f), CircleShape)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = tr("Looks"),
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                fontSize = 19.sp,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .liquidPressScale({ starPress.value })
                    .glass(CircleShape, source = null, style = GlassStyle.Chrome, pressProgress = { starPress.value }, elevation = 0.dp)
                    .clip(CircleShape)
                    .holdDetail("Favorite Look", "Pin or unpin the active look into your Favorites tab.")
                    .testTag("looks_star")
                    .semantics { contentDescription = if (liked) "Remove favorite" else "Add favorite" }
                    .clickable(
                        interactionSource = starInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = {
                            haptics.selection()
                            favorites = if (liked) favorites - current.key else favorites + current.key
                            prefs.edit { putStringSet("favorites", favorites) }
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.size(16.dp)) {
                    val w = size.width
                    val h = size.height
                    val heart = Path().apply {
                        moveTo(w * 0.5f, h * 0.86f)
                        cubicTo(w * 0.14f, h * 0.62f, w * 0.06f, h * 0.34f, w * 0.26f, h * 0.18f)
                        cubicTo(w * 0.38f, h * 0.09f, w * 0.48f, h * 0.17f, w * 0.5f, h * 0.27f)
                        cubicTo(w * 0.52f, h * 0.17f, w * 0.62f, h * 0.09f, w * 0.74f, h * 0.18f)
                        cubicTo(w * 0.94f, h * 0.34f, w * 0.86f, h * 0.62f, w * 0.5f, h * 0.86f)
                        this.close()
                    }
                    if (liked) {
                        drawPath(heart, accent)
                    } else {
                        drawPath(
                            heart,
                            Color.White,
                            style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .height(34.dp)
                    .liquidPressScale({ importPress.value })
                    .glass(CircleShape, source = null, style = GlassStyle.Chrome, pressProgress = { importPress.value }, elevation = 0.dp)
                    .clip(CircleShape)
                    .holdDetail("Import LUT", "Load a custom .cube 3D LUT file into your My LUTs library.")
                    .testTag("looks_import")
                    .clickable(
                        interactionSource = importInteraction,
                        indication = null,
                        enabled = !p.locked,
                        role = Role.Button
                    ) {
                        haptics.selection()
                        category = 2
                        context.startActivity(
                            SettingsActivity.openIntent(context, SettingsSection.ImageTone).putExtra("import_cube", true)
                        )
                    }
                    .padding(start = 8.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = tr("Import"),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .liquidPressScale({ closePress.value })
                    .glass(CircleShape, source = null, style = GlassStyle.Chrome, pressProgress = { closePress.value }, elevation = 0.dp)
                    .clip(CircleShape)
                    .holdDetail("Close Looks", "Hide the Looks drawer and return to capture controls.")
                    .testTag("looks_close")
                    .semantics { contentDescription = "Close looks" }
                    .clickable(
                        interactionSource = closeInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = { haptics.selection(); close() }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        if (!activeLabel.isNullOrBlank()) {
            val strengthText = if (hasStrength) " · ${(activeStrength * 100).roundToInt()}%" else ""
            Row(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .background(Color.White.copy(alpha = 0.08f), CircleShape)
                    .border(0.75.dp, GlassTileBorder, CircleShape)
                    .then(
                        if (hasStrength) Modifier
                            .clip(CircleShape)
                            .holdDetail("Active Look", "Tap to toggle the inline 0–100% LUT strength bar.")
                            .clickable(role = Role.Button) {
                                haptics.selection()
                                strengthExpanded = !strengthExpanded
                            }
                        else Modifier
                    )
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = activeLabel + strengthText,
                    color = if (strengthExpanded && hasStrength) accent else Color.White.copy(alpha = 0.88f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        LiquidSegmentedPill(
            items = listOf(
                LiquidSegmentItem(
                    tr("Favorites"),
                    "looks_tab_0",
                    hintTitle = "Favorite Looks",
                    hintDetail = "Filter to looks you marked with the heart icon."
                ) { category = 0 },
                LiquidSegmentItem(
                    tr("All"),
                    "looks_tab_1",
                    hintTitle = "All Looks",
                    hintDetail = "Browse all built-in looks, saved presets, and imported LUTs."
                ) { category = 1 },
                LiquidSegmentItem(
                    tr("My LUTs"),
                    "looks_tab_2",
                    hintTitle = "Imported LUTs",
                    hintDetail = "Filter specifically to .cube 3D LUT files you imported."
                ) { category = 2 }
            ),
            selectedIndex = category,
            modifier = Modifier.fillMaxWidth(),
            height = 44.dp,
            fontSize = 13.sp,
            activeTextColor = Color.White,
            inactiveTextColor = Color.White.copy(alpha = 0.72f),
            role = Role.Tab
        )

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(88.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (category == 0) "Tap the heart to favorite the current look"
                    else "Import a .cube file to get started",
                    color = Color.White.copy(alpha = 0.64f),
                    fontSize = 13.sp
                )
            }
        } else {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("looks_list"),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                items(filtered, key = { it.id.key }) { option ->
                    val active = option.id == current
                    Column(
                        modifier = Modifier
                            .width(78.dp)
                            .holdDetail(
                                option.label,
                                if (hasStrength && active) "Tap again to toggle LUT strength. Hold Favorites heart to pin."
                                else "Tap to preview and apply ${option.label}."
                            )
                            .testTag("looks_item_" + option.id.key)
                            .semantics { selected = active }
                            .clickable(enabled = !p.locked) {
                                haptics.selection()
                                if (active && hasStrength) {
                                    strengthExpanded = !strengthExpanded
                                    return@clickable
                                }
                                val id = option.id
                                select(
                                    if (look != null && id is RenderProfileSelection.Imported) {
                                        RenderProfileSelection.Look(
                                            if (id.profileId in p.screenLuts) look.copy(lookLutId = id.profileId)
                                            else look.copy(tonemap = LookTonemap.TechnicalLut, technicalLutId = id.profileId)
                                        )
                                    } else id
                                )
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        LookPreview(sample, option, active)
                        Text(
                            text = option.label,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (active) accent else Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = hasStrength && strengthExpanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            if (look == null && current is RenderProfileSelection.Imported) {
                var drag by remember(current) { mutableStateOf<Float?>(null) }
                var lastTick by remember(current) { mutableIntStateOf(-1) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glass(CircleShape, source = null, style = GlassStyle.Chrome, dock = true, elevation = 0.dp)
                        .holdDetail("Look Strength", "Slide to blend the LUT intensity from 0% to 100%.")
                        .padding(horizontal = 14.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(tr("Strength"), color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.width(8.dp))
                    Slider(
                        value = drag ?: p.lutStrength,
                        onValueChange = { next ->
                            drag = next
                            val pct = (next * 100).roundToInt()
                            val bucket = pct / 10
                            if (pct == 0 || pct == 50 || pct == 100) {
                                if (lastTick != pct) { haptics.detent(); lastTick = pct }
                            } else if (bucket != lastTick) {
                                haptics.sliderTick(); lastTick = bucket
                            }
                        },
                        modifier = Modifier.weight(1f).testTag("looks_strength"),
                        enabled = !p.locked,
                        colors = sliderColors,
                        onValueChangeFinished = {
                            // A profile change rebakes the LUT. Do this once per gesture.
                            drag?.let { select(RenderProfileSelection.Mix(current.profileId, it)) }
                            drag = null
                        }
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${((drag ?: p.lutStrength) * 100).roundToInt()}%",
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else if (look?.lookLutId != null) {
                var lastTick by remember(current) { mutableIntStateOf(-1) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glass(CircleShape, source = null, style = GlassStyle.Chrome, dock = true, elevation = 0.dp)
                        .holdDetail("Look Strength", "Slide to blend the LUT intensity from 0% to 100%.")
                        .padding(horizontal = 14.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(tr("Strength"), color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.width(8.dp))
                    Slider(
                        value = look.lookLutStrength,
                        onValueChange = { next ->
                            val pct = (next * 100).roundToInt()
                            val bucket = pct / 10
                            if (pct == 0 || pct == 50 || pct == 100) {
                                if (lastTick != pct) { haptics.detent(); lastTick = pct }
                            } else if (bucket != lastTick) {
                                haptics.sliderTick(); lastTick = bucket
                            }
                            select(RenderProfileSelection.Look(look.copy(lookLutStrength = next)))
                        },
                        modifier = Modifier.weight(1f).testTag("looks_strength"),
                        enabled = !p.locked,
                        colors = sliderColors
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${(look.lookLutStrength * 100).roundToInt()}%",
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        run {
            val libraryInteraction = remember { MutableInteractionSource() }
            val libraryPress = rememberLiquidPress(libraryInteraction)
            val undoInteraction = remember { MutableInteractionSource() }
            val undoPress = rememberLiquidPress(undoInteraction)
            val doneInteraction = remember { MutableInteractionSource() }
            val donePress = rememberLiquidPress(doneInteraction)
            val strengthInteraction = remember { MutableInteractionSource() }
            val strengthPress = rememberLiquidPress(strengthInteraction)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .height(32.dp)
                            .liquidPressScale({ libraryPress.value })
                            .glass(CircleShape, source = null, style = GlassStyle.Chrome, pressProgress = { libraryPress.value }, elevation = 0.dp)
                            .clip(CircleShape)
                            .holdDetail("LUT Library", "Manage saved looks, film presets, and custom LUT pipelines.")
                            .testTag("looks_library")
                            .clickable(
                                interactionSource = libraryInteraction,
                                indication = null,
                                role = Role.Button
                            ) {
                                haptics.selection()
                                context.startActivity(
                                    SettingsActivity.openIntent(
                                        context,
                                        if (look == null) SettingsSection.ImageTone else SettingsSection.Looks
                                    )
                                )
                            }
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(tr("LUT library"), color = Color.White.copy(alpha = 0.90f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                    if (hasStrength) {
                        Box(
                            modifier = Modifier
                                .height(32.dp)
                                .liquidPressScale({ strengthPress.value })
                                .glass(
                                    CircleShape,
                                    source = null,
                                    style = GlassStyle.Chrome,
                                    selected = strengthExpanded,
                                    pressProgress = { strengthPress.value },
                                    elevation = 0.dp
                                )
                                .clip(CircleShape)
                                .holdDetail("LUT Strength", "Toggle the 0–100% LUT blend strength slider.")
                                .testTag("looks_strength_toggle")
                                .clickable(
                                    interactionSource = strengthInteraction,
                                    indication = null,
                                    role = Role.Button
                                ) {
                                    haptics.selection()
                                    strengthExpanded = !strengthExpanded
                                }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${(activeStrength * 100).roundToInt()}%",
                                color = if (strengthExpanded) accent else Color.White.copy(alpha = 0.90f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    if (p.lookDiscarded) {
                        Box(
                            modifier = Modifier
                                .height(32.dp)
                                .liquidPressScale({ undoPress.value })
                                .glass(CircleShape, source = null, style = GlassStyle.Chrome, pressProgress = { undoPress.value }, elevation = 0.dp)
                                .clip(CircleShape)
                                .holdDetail("Undo Discard", "Restore your previous unsaved look tweaks.")
                                .testTag("looks_undo")
                                .clickable(
                                    interactionSource = undoInteraction,
                                    indication = null,
                                    role = Role.Button
                                ) {
                                    haptics.selection()
                                    select(RenderProfileSelection.UndoLookDiscard)
                                }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(tr("Undo"), color = Color.White.copy(alpha = 0.90f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .height(32.dp)
                        .liquidPressScale({ donePress.value })
                        .glass(CircleShape, source = null, style = GlassStyle.Chrome, pressProgress = { donePress.value }, elevation = 0.dp)
                        .clip(CircleShape)
                        .holdDetail("Done", "Apply the selected look and close the Looks drawer.")
                        .testTag("looks_done")
                        .clickable(
                            interactionSource = doneInteraction,
                            indication = null,
                            role = Role.Button
                        ) { haptics.selection(); close() }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tr("Done"),
                        color = accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
