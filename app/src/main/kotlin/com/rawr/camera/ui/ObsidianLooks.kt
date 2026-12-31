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
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.edit
import com.rawr.camera.i18n.tr
import com.rawr.camera.model.RenderProfileQuickOption
import com.rawr.camera.model.RenderProfileQuickState
import com.rawr.camera.model.RenderProfileSelection
import com.rawr.camera.settings.SettingsActivity
import com.rawr.camera.settings.model.LookSettings
import com.rawr.camera.settings.model.LookTonemap
import com.rawr.camera.settings.model.SettingsSection
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.rounded.Add
import com.rawr.camera.ui.icons.rounded.Close
import com.rawr.camera.ui.icons.rounded.Tune
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Fixed 3D cylindrical scrollable Looks & LUT drum floating over genuine refractive
 * [GlassStyle.Frosted] Liquid Glass with live camera preview on the centered card.
 */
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
    val previewCache = remember { mutableStateMapOf<String, ImageBitmap>() }
    LaunchedEffect(current.key, sample.value) {
        sample.value?.let { previewCache[current.key] = it }
    }
    val filtered = options.filter {
        when (category) {
            0 -> it.id.key in favorites
            2 -> it.id is RenderProfileSelection.Imported
            else -> true
        }
    }.let { list ->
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
        inactiveTrackColor = Color.White.copy(alpha = 0.22f)
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .glass(continuousShape(28.dp), source, style = GlassStyle.Frosted, dock = true, elevation = 12.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier
                .align(Alignment.CenterHorizontally)
                .size(36.dp, 4.dp)
                .background(Color.White.copy(alpha = 0.28f), CircleShape)
        )

        Row(
            modifier = Modifier.fillMaxWidth().height(34.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LiquidSegmentedPill(
                items = listOf(
                    LiquidSegmentItem(tr("Favs"), "looks_tab_0", hintTitle = "Favorite Looks", hintDetail = "Filter to looks you marked with the heart icon.") { category = 0 },
                    LiquidSegmentItem(tr("All"), "looks_tab_1", hintTitle = "All Looks", hintDetail = "Browse all built-in looks, saved presets, and imported LUTs.") { category = 1 },
                    LiquidSegmentItem(tr("LUTs"), "looks_tab_2", hintTitle = "Imported LUTs", hintDetail = "Filter specifically to .cube 3D LUT files you imported.") { category = 2 }
                ),
                selectedIndex = category,
                modifier = Modifier.weight(1f),
                glassStyle = GlassStyle.Chrome,
                height = 34.dp,
                fontSize = 11.5.sp,
                activeTextColor = Color.White,
                inactiveTextColor = Color.White.copy(alpha = 0.72f),
                role = Role.Tab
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
                    .clickable(interactionSource = starInteraction, indication = null, role = Role.Button) {
                        haptics.selection()
                        favorites = if (liked) favorites - current.key else favorites + current.key
                        prefs.edit { putStringSet("favorites", favorites) }
                    },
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
                    if (liked) drawPath(heart, accent)
                    else drawPath(heart, Color.White, style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .glass(CircleShape, source = null, style = GlassStyle.Chrome, elevation = 0.dp)
                    .clip(CircleShape)
                    .holdDetail("LUT Library", "Manage saved looks, film presets, and custom LUT pipelines.")
                    .testTag("looks_library")
                    .clickable(role = Role.Button) {
                        haptics.selection()
                        context.startActivity(
                            SettingsActivity.openIntent(context, if (look == null) SettingsSection.ImageTone else SettingsSection.Looks)
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Tune, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .liquidPressScale({ importPress.value })
                    .glass(CircleShape, source = null, style = GlassStyle.Chrome, pressProgress = { importPress.value }, elevation = 0.dp)
                    .clip(CircleShape)
                    .holdDetail("Import LUT", "Load a custom .cube 3D LUT file into your LUT library.")
                    .testTag("looks_import")
                    .clickable(interactionSource = importInteraction, indication = null, enabled = !p.locked, role = Role.Button) {
                        haptics.selection()
                        category = 2
                        context.startActivity(
                            SettingsActivity.openIntent(context, SettingsSection.ImageTone).putExtra("import_cube", true)
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .liquidPressScale({ closePress.value })
                    .glass(CircleShape, source = null, style = GlassStyle.Chrome, pressProgress = { closePress.value }, elevation = 0.dp)
                    .clip(CircleShape)
                    .holdDetail("Done", "Apply the selected look and close the 3D drum.")
                    .testTag("looks_done")
                    .semantics { contentDescription = "Close looks" }
                    .clickable(interactionSource = closeInteraction, indication = null, role = Role.Button) {
                        haptics.selection()
                        close()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Close, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
            }
        }

        if (hasStrength) {
            val strengthText = " · ${(activeStrength * 100).roundToInt()}%"
            Row(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .background(Color.White.copy(alpha = 0.10f), CircleShape)
                    .border(0.75.dp, GlassTileBorder, CircleShape)
                    .clip(CircleShape)
                    .testTag("looks_strength_toggle")
                    .holdDetail("Active Look", "Tap to toggle the inline 0–100% LUT strength bar.")
                    .clickable(role = Role.Button) {
                        haptics.selection()
                        strengthExpanded = !strengthExpanded
                    }
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = (activeLabel ?: "LUT") + strengthText,
                    color = if (strengthExpanded) accent else Color.White.copy(alpha = 0.92f),
                    style = PrismType.Micro,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().height(110.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (category == 0) "Tap the heart to favorite the current look"
                    else "Import a .cube file to get started",
                    color = Color.White.copy(alpha = 0.66f),
                    fontSize = 13.sp
                )
            }
        } else {
            val listState = rememberLazyListState()
            val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState, snapPosition = SnapPosition.Center)
            val scope = rememberCoroutineScope()
            var lastCenteredKey by remember { mutableStateOf<String?>(null) }

            fun LazyListLayoutInfo.centerOffset(): Float =
                (viewportStartOffset + viewportEndOffset) * 0.5f

            fun LazyListLayoutInfo.halfViewportSpan(): Float =
                ((viewportEndOffset - viewportStartOffset) * 0.5f).coerceAtLeast(1f)

            fun selectOption(option: RenderProfileQuickOption) {
                val id = option.id
                select(
                    if (look != null && id is RenderProfileSelection.Imported) {
                        RenderProfileSelection.Look(
                            if (id.profileId in p.screenLuts) {
                                LookSettings(
                                    lookLutId = id.profileId,
                                    lookLutStrength = if (look.lookLutId != null) look.lookLutStrength else 1f
                                )
                            } else {
                                LookSettings(
                                    tonemap = LookTonemap.TechnicalLut,
                                    technicalLutId = id.profileId
                                )
                            }
                        )
                    } else id
                )
            }

            // Center active look when opening or switching category.
            LaunchedEffect(category, filtered.size) {
                val targetIndex = filtered.indexOfFirst { it.id == current }
                if (targetIndex >= 0) {
                    lastCenteredKey = filtered[targetIndex].id.key
                    listState.scrollToItem(targetIndex)
                }
            }

            // Haptic tick crossing center + live auto-apply when the 3D drum snaps to rest.
            LaunchedEffect(listState, filtered, p.locked) {
                snapshotFlow {
                    val layout = listState.layoutInfo
                    val viewportCenter = layout.centerOffset()
                    val centered = layout.visibleItemsInfo.minByOrNull { info ->
                        abs((info.offset + info.size * 0.5f) - viewportCenter)
                    }
                    centered?.index to listState.isScrollInProgress
                }
                    .distinctUntilChanged()
                    .collect { (idx, scrolling) ->
                        if (idx == null || idx !in filtered.indices) return@collect
                        val option = filtered[idx]
                        if (scrolling && option.id.key != lastCenteredKey) {
                            lastCenteredKey = option.id.key
                            haptics.sliderTick()
                        } else if (!scrolling && !p.locked && option.id != current) {
                            lastCenteredKey = option.id.key
                            selectOption(option)
                        }
                    }
            }

            val cardWidth = 96.dp
            BoxWithConstraints(modifier = Modifier.fillMaxWidth().height(152.dp)) {
                val sidePad = ((maxWidth - cardWidth) * 0.5f).coerceAtLeast(16.dp)
                LazyRow(
                    state = listState,
                    flingBehavior = flingBehavior,
                    modifier = Modifier.fillMaxWidth().align(Alignment.Center).testTag("looks_list"),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(horizontal = sidePad, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    itemsIndexed(filtered, key = { _, it -> it.id.key }) { index, option ->
                        val active = option.id == current
                        val isCentered by remember(option.id.key) {
                            derivedStateOf {
                                val layout = listState.layoutInfo
                                val center = layout.centerOffset()
                                layout.visibleItemsInfo.minByOrNull { item ->
                                    abs((item.offset + item.size * 0.5f) - center)
                                }?.key == option.id.key
                            }
                        }
                        Column(
                            modifier = Modifier
                                .width(cardWidth)
                                .zIndex(if (isCentered) 10f else 1f)
                                .graphicsLayer {
                                    val layout = listState.layoutInfo
                                    val info = layout.visibleItemsInfo.firstOrNull { it.key == option.id.key }
                                    val norm = if (info != null && layout.viewportSize.width > 0) {
                                        val center = layout.centerOffset()
                                        val halfSpan = layout.halfViewportSpan()
                                        val itemCenter = info.offset + info.size * 0.5f
                                        ((itemCenter - center) / halfSpan).coerceIn(-1.25f, 1.25f)
                                    } else 0f
                                    val dist = abs(norm)
                                    rotationY = (-norm * 44f).coerceIn(-56f, 56f)
                                    val sc = (1.12f - dist * 0.30f).coerceIn(0.76f, 1.12f)
                                    scaleX = sc
                                    scaleY = sc
                                    translationX = -norm * dist * 12f * density
                                    alpha = (1f - dist * 0.48f).coerceIn(0.38f, 1f)
                                    cameraDistance = 10f * density
                                }
                                .holdDetail(
                                    option.label,
                                    if (hasStrength && active) "Tap again to toggle LUT strength. Hold Favorites heart to pin."
                                    else "Tap or scroll center to preview and apply ${option.label}."
                                )
                                .testTag("looks_item_" + option.id.key)
                                .semantics { selected = active }
                                .clickable(enabled = !p.locked) {
                                    haptics.selection()
                                    if (active && hasStrength) {
                                        strengthExpanded = !strengthExpanded
                                        return@clickable
                                    }
                                    lastCenteredKey = option.id.key
                                    selectOption(option)
                                    scope.launch { listState.animateScrollToItem(index) }
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            LookPreview(
                                cached = previewCache[option.id.key],
                                liveFallback = source?.thumbnail ?: sample.value,
                                option = option,
                                active = active || isCentered
                            )
                            Text(
                                text = option.label,
                                style = PrismType.Caption.copy(fontSize = 10.5.sp, lineHeight = 13.sp),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                color = if (active) accent else Color.White.copy(alpha = 0.85f)
                            )
                        }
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
                    Text(tr("Strength"), color = Color.White, style = PrismType.Label)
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
                            drag?.let { select(RenderProfileSelection.Mix(current.profileId, it)) }
                            drag = null
                        }
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("${((drag ?: p.lutStrength) * 100).roundToInt()}%", color = accent, style = PrismType.Label)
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
                    Text(tr("Strength"), color = Color.White, style = PrismType.Label)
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
                    Text("${(look.lookLutStrength * 100).roundToInt()}%", color = accent, style = PrismType.Label)
                }
            }
        }

        if (p.lookDiscarded) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .height(28.dp)
                        .glass(CircleShape, source = null, style = GlassStyle.Chrome, elevation = 0.dp)
                        .clip(CircleShape)
                        .holdDetail("Undo Discard", "Restore your previous unsaved look tweaks.")
                        .testTag("looks_undo")
                        .clickable(role = Role.Button) {
                            haptics.selection()
                            select(RenderProfileSelection.UndoLookDiscard)
                        }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(tr("Undo"), color = Color.White.copy(alpha = 0.90f), style = PrismType.Caption)
                }
            }
        }
    }
}
