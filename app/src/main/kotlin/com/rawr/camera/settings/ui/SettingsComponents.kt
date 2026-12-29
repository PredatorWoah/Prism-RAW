package com.rawr.camera.settings.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.background
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay
import com.rawr.camera.i18n.tr
import com.rawr.camera.ui.holdDetail
import com.rawr.camera.ui.liquidPressScale
import com.rawr.camera.ui.prismGlassFillBrush
import com.rawr.camera.ui.prismTrackBrush
import com.rawr.camera.ui.rememberLiquidPress
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.rounded.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.settings.model.NumericSettingSpec
import java.util.Locale
import kotlin.math.roundToInt

internal val SettingsContentWidth = 720.dp
internal val SettingsSectionSpacing = 10.dp
internal val SettingsCardShape = RoundedCornerShape(20.dp)

/**
 * Single rhythm for every settings row. Every item in a card sits on the
 * same 16dp side / 12dp top-bottom inset, so rows, sliders, segment bars
 * and chip groups stack with even gaps; titles share bodyMedium and values share labelMedium/primary.
 * Help text lives behind an ⓘ dialog so rows stay one or two lines.
 */
internal val SettingsRowMinHeight = 56.dp
internal val SettingsRowHorizontalPadding = 16.dp
internal val SettingsRowVerticalPadding = 12.dp
internal val SettingsSliderHorizontalPadding = 16.dp
internal val SettingsSliderVerticalPadding = 12.dp

/**
 * In-memory scroll offsets per settings destination. Plain remember +
 * DisposableEffect (no SavedStateRegistry): navigate away saves, returning
 * restores. Survives recomposition and navigation; rotation resets to top.
 */
internal class SettingsScrollMemory {
    private val offsets = mutableMapOf<String, Int>()

    fun offsetFor(key: String): Int = offsets[key] ?: 0

    fun save(key: String, offset: Int) {
        offsets[key] = offset
    }
}

internal data class SettingsScrollSession(val key: String, val memory: SettingsScrollMemory)

internal val LocalSettingsScrollSession = compositionLocalOf<SettingsScrollSession?> { null }

/** True inside Rextone: rows, groups and sliders draw in the capture screen's compact style. */
internal val LocalCompactControls = compositionLocalOf { false }

/** Top padding reserved below the floating frosted Settings top bar so pages scroll underneath it. */
internal val LocalSettingsTopBarInset = compositionLocalOf { 0.dp }

/** Tag of the enclosing row or slider, so its ⓘ / −/+ / value children can derive `<tag>_info` etc. */
internal val LocalSettingsControlTag = compositionLocalOf<String?> { null }

/**
 * Automation tag for a control whose caller passed none: `settings_<kind>_<page>_<slug(name)>`, e.g.
 * `settings_row_Denoise_strength`. Explicit tags always win, so existing identifiers never change.
 */
@Composable
internal fun controlTag(kind: String, name: String, explicit: String? = null): String {
    if (explicit != null) return explicit
    val page = LocalSettingsScrollSession.current?.key?.substringAfter(':')
        ?.replace(Regex("[^A-Za-z0-9]+"), "_")?.trim('_').orEmpty().ifBlank { "page" }
    return "settings_${kind}_${page}_${SettingsTestTags.slug(name)}"
}

/**
 * Tint and scroll into view the row a settings search result asked for ([LocalSettingsHighlight]),
 * then clear the request.
 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun Modifier.settingsHighlight(title: String?): Modifier {
    val highlight = LocalSettingsHighlight.current
    val target = highlight?.title
    val on = title != null && target != null && target.equals(title, ignoreCase = true)
    val requester = remember { BringIntoViewRequester() }
    val color by animateColorAsState(
        if (on) MaterialTheme.colorScheme.primary.copy(alpha = .2f) else Color.Transparent,
        animationSpec = tween(durationMillis = 400)
    )
    LaunchedEffect(on) {
        if (on) {
            delay(150)
            requester.bringIntoView()
            delay(2600)
            if (highlight?.title.equals(title, ignoreCase = true)) highlight?.title = null
        }
    }
    return this.bringIntoViewRequester(requester).background(color)
}

@Composable
internal fun SettingsPageContainer(
    modifier: Modifier = Modifier,
    testTag: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    // Inside Rextone the page is part of a panel that scrolls itself.
    if (LocalCompactControls.current) {
        Column(
            modifier = modifier.fillMaxWidth().then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
            verticalArrangement = Arrangement.spacedBy(SettingsSectionSpacing),
            content = content
        )
        return
    }
    val session = LocalSettingsScrollSession.current
    val scrollState =
        if (session != null) {
            remember(session.key) {
                androidx.compose.foundation.ScrollState(session.memory.offsetFor(session.key))
            }.also { state ->
                androidx.compose.runtime.DisposableEffect(session.key) {
                    onDispose { session.memory.save(session.key, state.value) }
                }
            }
        } else {
            androidx.compose.foundation.rememberScrollState()
        }
    val topInset = LocalSettingsTopBarInset.current
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
                .widthIn(max = SettingsContentWidth)
                .verticalScroll(scrollState)
                .padding(start = 16.dp, end = 16.dp, top = topInset + 10.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(SettingsSectionSpacing),
        content = content
    )
}

@Composable
internal fun SettingsGroup(
    title: String? = null,
    description: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    if (LocalCompactControls.current) {
        Column(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
            if (title != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().settingsHighlight(title).padding(top = 10.dp, bottom = 2.dp)
                ) {
                    Text(
                        tr(title).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        letterSpacing = 1.2.sp
                    )
                    if (description != null) SettingsInfoButton(title, description)
                }
            }
            Column(content = content)
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (title != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.fillMaxWidth().settingsHighlight(title).padding(start = SettingsRowHorizontalPadding, top = 4.dp)
            ) {
                Box(
                    Modifier
                        .size(5.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                )
                Text(
                    tr(title).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFF4F2EC).copy(alpha = 0.72f),
                    letterSpacing = 1.4.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (description != null) SettingsInfoButton(title, description)
            }
        } else if (description != null) {
            Text(
                tr(description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = SettingsRowHorizontalPadding)
            )
        }
        Surface(
            shape = SettingsCardShape,
            color = Color(0xFF0E1015),
            border = BorderStroke(
                1.dp,
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.16f),
                        Color.White.copy(alpha = 0.05f)
                    )
                )
            ),
            tonalElevation = 0.dp
        ) {
            Column(content = content)
        }
    }
}

/** Something drawn right after a row's title (the editor's "?"); the row it wraps picks it up. */
internal val LocalTitleSuffix = androidx.compose.runtime.compositionLocalOf<(@Composable () -> Unit)?> { null }

@Composable
internal fun SettingsRow(
    title: String,
    value: String? = null,
    supportingText: String? = null,
    enabled: Boolean = true,
    testTag: String? = null,
    onClick: (() -> Unit)? = null,
    leadingIcon: ImageVector? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    val tag = controlTag("row", title, testTag)
    val compact = LocalCompactControls.current
    val hintDetail = remember(title, value, supportingText) {
        supportingText?.takeIf { it.isNotBlank() }
            ?: value?.takeIf { it.isNotBlank() }?.let { "Current setting: $it. Tap to open or adjust." }
            ?: "Configure $title."
    }
    CompositionLocalProvider(LocalSettingsControlTag provides tag) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .settingsHighlight(title)
                .holdDetail(title, hintDetail)
                .testTag(tag)
                .then(if (onClick != null && enabled) Modifier.clickable(onClick = onClick) else Modifier)
                .heightIn(min = if (compact) 40.dp else SettingsRowMinHeight)
                .padding(
                    horizontal = if (compact) 0.dp else SettingsRowHorizontalPadding,
                    vertical = if (compact) 4.dp else SettingsRowVerticalPadding
                ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(end = SettingsRowHorizontalPadding)
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    tr(title).let { if (compact) it.uppercase() else it },
                    style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium,
                    color =
                        if (enabled) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(
                                alpha = .38f
                            )
                        },
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (supportingText != null) SettingsInfoButton(title, supportingText)
                LocalTitleSuffix.current?.invoke()
            }
            if (value != null) {
                Text(
                    tr(value).let { if (compact) it.uppercase() else it },
                    style = MaterialTheme.typography.labelMedium,
                    color =
                        if (enabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                                .copy(
                                    alpha = .45f
                                )
                        },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        } else if (onClick != null) {
            Spacer(Modifier.width(12.dp))
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) .65f else .3f)
            )
        }
    }
    }
}

@Composable
internal fun SettingsSelectionRow(
    title: String,
    selected: Boolean,
    supportingText: String? = null,
    enabled: Boolean = true,
    testTag: String? = null,
    onClick: () -> Unit
) {
    val bgModifier = if (selected) Modifier.background(prismGlassFillBrush(0.60f)) else Modifier
    Box(Modifier.fillMaxWidth().then(bgModifier)) {
        SettingsRow(
            title = title,
            supportingText = supportingText,
            enabled = enabled,
            testTag = testTag,
            onClick = onClick,
            trailing = {
                SelectedCheck(selected, enabled)
            }
        )
    }
}

@Composable
internal fun SettingDivider() {
    if (LocalCompactControls.current) return
    HorizontalDivider(
        modifier = Modifier.padding(start = SettingsRowHorizontalPadding),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .36f)
    )
}

@Composable
internal fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    value: String? = null,
    supportingText: String? = null,
    enabled: Boolean = true,
    testTag: String? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    SettingsRow(
        title = title,
        value = value,
        supportingText = supportingText,
        enabled = enabled,
        testTag = testTag,
        onClick = { onCheckedChange(!checked) },
        trailing = {
            CompactSwitch(checked, onCheckedChange, enabled)
        }
    )
}

/** Typing a value whose text is not the slider position: [toText] shows the current one, [parse] gives the position or null. */
internal class SliderTextEntry(
    val prefix: String,
    val hint: String,
    val toText: (Float) -> String,
    val parse: (String) -> Float?
)

@Composable
internal fun NumericSliderRow(
    spec: NumericSettingSpec,
    value: Float,
    enabled: Boolean = true,
    onValueChange: (Float) -> Unit
) {
    StandaloneNumericSliderRow(
        identity = spec.parameter.name,
        label = spec.label,
        minimum = spec.minimum,
        maximum = spec.maximum,
        step = spec.step,
        decimals = spec.decimals,
        value = value,
        enabled = enabled,
        defaultValue = spec.defaultValue,
        valueFormatter = { formatNumericValue(spec, it) },
        dimDisabledText = false,
        onValueChange = onValueChange
    )
}

@Composable
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
internal fun StandaloneNumericSliderRow(
    identity: String,
    label: String,
    supportingText: String? = null,
    minimum: Float,
    maximum: Float,
    step: Float,
    decimals: Int,
    value: Float,
    enabled: Boolean = true,
    defaultValue: Float? = null,
    unit: String = "",
    valueFormatter: ((Float) -> String)? = null,
    dimDisabledText: Boolean = true,
    /** How to type a value when the number shown is not the slider's own position (e.g. a shutter 1/x); null = type the number. */
    textEntry: SliderTextEntry? = null,
    /** Explicit test tag; null derives one from the page and label. */
    testTag: String? = null,
    /** Colours the track runs through, left to right, instead of the plain fill (compact style only). */
    trackColors: List<Color>? = null,
    onValueChange: (Float) -> Unit
) {
    require(maximum > minimum && step > 0f)
    val stepCount = ((maximum - minimum) / step).roundToInt().coerceAtLeast(1)
    val haptics = LocalSettingsHaptics.current

    fun stepIndex(v: Float): Int = ((v.coerceIn(minimum, maximum) - minimum) / step).roundToInt()
    val currentStepIndex = stepIndex(value)
    // Compare on the step grid so float noise never reads as "changed".
    val modified = defaultValue != null && currentStepIndex != stepIndex(defaultValue)
    var entry by remember(identity) { mutableStateOf<String?>(null) }
    fun snapped(v: Float) = (minimum + stepIndex(v) * step).coerceIn(minimum, maximum)
    var lastHapticStep by remember(identity) { mutableIntStateOf(currentStepIndex) }
    LaunchedEffect(currentStepIndex) { lastHapticStep = currentStepIndex }
    val tag = controlTag("slider", label, testTag)
    val compact = LocalCompactControls.current
    val hintDetail = remember(label, supportingText, defaultValue) {
        supportingText?.takeIf { it.isNotBlank() }
            ?: if (defaultValue != null) "Drag to adjust $label. Double-tap the label to reset."
            else "Drag to adjust $label."
    }

    CompositionLocalProvider(LocalSettingsControlTag provides tag) {
    Column(
        Modifier.fillMaxWidth()
            .settingsHighlight(label)
            .holdDetail(label, hintDetail)
            .testTag(tag)
            .padding(
                start = if (compact) 0.dp else SettingsSliderHorizontalPadding,
                end = if (compact) 0.dp else SettingsSliderHorizontalPadding,
                top = if (compact) 3.dp else SettingsSliderVerticalPadding,
                // The 20dp thumb sits centred in the 32dp track, so 6dp here
                // reads as the same 12dp gap as above the label.
                bottom = if (compact) 0.dp else SettingsSliderVerticalPadding - 6.dp
            )
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    tr(label).let { if (compact) it.uppercase() else it },
                    style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium,
                    color =
                        if (enabled || !dimDisabledText) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(
                                alpha = .38f
                            )
                        },
                    modifier =
                        Modifier.weight(1f, fill = false).testTag("${tag}_label").combinedClickable(
                            enabled = enabled && defaultValue != null,
                            onClick = {},
                            onDoubleClick = { defaultValue?.let(onValueChange) }
                        )
                )
                if (supportingText != null) SettingsInfoButton(label, supportingText)
                LocalTitleSuffix.current?.invoke()
            }
            Spacer(Modifier.width(12.dp))
            if (modified && !compact) {
                Box(
                    Modifier.padding(end = 6.dp).size(6.dp)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 1f else .38f), CircleShape)
                )
            }
            Text(
                tr(valueFormatter?.invoke(value)
                    ?: (
                        (
                            if (decimals ==
                                0
                            ) {
                                value.roundToInt().toString()
                            } else {
                                String.format(Locale.US, "%.${decimals}f", value)
                            }
                            ) +
                            unit
                        )),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (modified) FontWeight.SemiBold else null,
                modifier = Modifier
                    .testTag("${tag}_value")
                    .clickable(enabled = enabled, onClickLabel = "Enter $label") {
                        entry = textEntry?.toText?.invoke(value)
                            ?: if (decimals == 0) value.roundToInt().toString()
                            else String.format(Locale.US, "%.${decimals}f", value)
                    },
                color =
                    if (!enabled && dimDisabledText) {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .45f)
                    } else if (modified || defaultValue == null) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            SettingsSliderTrack(
                label = label,
                value = value,
                minimum = minimum,
                maximum = maximum,
                defaultValue = defaultValue,
                enabled = enabled,
                trackColors = trackColors,
                modifier = Modifier.weight(1f).height(if (compact) 22.dp else 32.dp).testTag("${tag}_track")
            ) { candidate ->
                val nextStep = stepIndex(candidate)
                if (nextStep != lastHapticStep) {
                    haptics.sliderTick()
                    lastHapticStep = nextStep
                }
                onValueChange((minimum + nextStep * step).coerceIn(minimum, maximum))
            }
            SliderNudge("−", compact, enabled && currentStepIndex > 0, modifier = Modifier.testTag("${tag}_minus")) {
                haptics.sliderTick()
                onValueChange((minimum + (currentStepIndex - 1) * step).coerceIn(minimum, maximum))
            }
            SliderNudge("+", compact, enabled && currentStepIndex < stepCount, modifier = Modifier.testTag("${tag}_plus")) {
                haptics.sliderTick()
                onValueChange((minimum + (currentStepIndex + 1) * step).coerceIn(minimum, maximum))
            }
        }
    }
    }
    entry?.let { text ->
        val parsed = textEntry?.parse?.invoke(text)
            ?: if (textEntry != null) null else text.replace(',', '.').toFloatOrNull()?.takeIf { it.isFinite() }
        SettingsGlassDialog(
            onDismissRequest = { entry = null },
            title = { Text(tr(label)) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { entry = it },
                    singleLine = true,
                    isError = text.isNotEmpty() && parsed == null,
                    prefix = textEntry?.prefix?.let { { Text(tr(it)) } },
                    supportingText = {
                        Text(tr(textEntry?.hint ?: (String.format(Locale.US, "%.${decimals}f – %.${decimals}f", minimum, maximum) + unit)))
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = if (textEntry != null) KeyboardType.Number else KeyboardType.Decimal)
                )
            },
            confirmButton = {
                SettingsGlassButton(
                    text = "Set",
                    tone = GlassButtonTone.Primary,
                    compact = true,
                    enabled = parsed != null,
                    onClick = { parsed?.let { onValueChange(snapped(it)) }; entry = null }
                )
            },
            dismissButton = {
                if (defaultValue != null) {
                    SettingsGlassButton(
                        text = "Reset",
                        tone = GlassButtonTone.Default,
                        compact = true,
                        onClick = { onValueChange(defaultValue); entry = null }
                    )
                }
            }
        )
    }
}

/**
 * Single-Canvas slider (same drawing as the Renderer editor). Material's
 * Slider lays out thumb, track and tick children per row, which makes
 * slider-heavy pages stutter while scrolling.
 */
@Composable
private fun SettingsSliderTrack(
    label: String,
    value: Float,
    minimum: Float,
    maximum: Float,
    defaultValue: Float?,
    enabled: Boolean,
    modifier: Modifier,
    trackColors: List<Color>? = null,
    onValueChange: (Float) -> Unit
) {
    val latestChange by rememberUpdatedState(onValueChange)
    val compact = LocalCompactControls.current
    val active = MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 1f else .38f)
    val inactive = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) .3f else .15f)
    val trackBrush = prismTrackBrush(if (enabled) 1f else 0.38f)
    val defaultMark = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) .6f else .25f)
    Canvas(
        modifier
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(minimum, maximum), minimum..maximum)
                if (enabled) setProgress { latestChange(it); true } else disabled()
            }
            .pointerInput(enabled, minimum, maximum) {
                if (!enabled) return@pointerInput
                val inset = 2.dp.toPx()
                fun at(x: Float) =
                    minimum + ((x - inset) / (size.width - inset * 2).coerceAtLeast(1f)).coerceIn(0f, 1f) *
                        (maximum - minimum)
                detectTapGestures { latestChange(at(it.x)) }
            }
            .pointerInput(enabled, minimum, maximum) {
                if (!enabled) return@pointerInput
                val inset = 2.dp.toPx()
                fun at(x: Float) =
                    minimum + ((x - inset) / (size.width - inset * 2).coerceAtLeast(1f)).coerceIn(0f, 1f) *
                        (maximum - minimum)
                // Fine adjustment: while the finger is held away from the track (up or down), the same sideways travel
                // moves the value a quarter (past 48 dp) or a twentieth (past 120 dp) as far, as in a video scrubber.
                // Each change of speed rebases on the current value, so the thumb never jumps.
                var lastX = 0f
                var current = 0f
                fun speed(y: Float): Float {
                    val away = kotlin.math.abs(y - size.height / 2f) / density
                    return if (away > 120f) 0.05f else if (away > 48f) 0.25f else 1f
                }
                detectHorizontalDragGestures(onDragStart = {
                    lastX = it.x
                    current = at(it.x)
                    latestChange(current)
                }) { change, _ ->
                    change.consume()
                    val span = (size.width - inset * 2).coerceAtLeast(1f)
                    current = (current + (change.position.x - lastX) / span * (maximum - minimum) * speed(change.position.y))
                        .coerceIn(minimum, maximum)
                    lastX = change.position.x
                    latestChange(current)
                }
            }
    ) {
        val inset = 2.dp.toPx()
        val y = size.height / 2
        val x = inset + ((value - minimum) / (maximum - minimum)).coerceIn(0f, 1f) * (size.width - inset * 2)
        val compactTrack = compact
        val stroke = if (compactTrack) 2.dp.toPx() else 4.dp.toPx()
        val colours = trackColors?.takeIf { compactTrack && it.size >= 2 }
        if (colours != null) {
            val track = androidx.compose.ui.graphics.Brush.horizontalGradient(colours, startX = inset, endX = size.width - inset)
            drawLine(track, Offset(inset, y), Offset(size.width - inset, y), 4.dp.toPx(), StrokeCap.Round, alpha = if (enabled) 1f else .4f)
        } else {
            drawLine(inactive, Offset(inset, y), Offset(size.width - inset, y), stroke, StrokeCap.Round)
            drawLine(trackBrush, Offset(inset, y), Offset(x, y), stroke, StrokeCap.Round)
        }
        if (defaultValue != null) {
            val dx = inset + ((defaultValue - minimum) / (maximum - minimum)).coerceIn(0f, 1f) * (size.width - inset * 2)
            drawLine(defaultMark, Offset(dx, y - 7.dp.toPx()), Offset(dx, y + 7.dp.toPx()), 1.5.dp.toPx())
        }
        if (colours != null) {
            drawCircle(Color.Black.copy(alpha = .55f), 7.5.dp.toPx(), Offset(x, y))
            drawCircle(Color.White, 6.dp.toPx(), Offset(x, y))
        } else if (compactTrack) {
            drawCircle(active, 5.dp.toPx(), Offset(x, y))
        } else {
            drawRoundRect(
                Color.White,
                topLeft = Offset(x - 2.dp.toPx(), y - 10.dp.toPx()),
                size = Size(4.dp.toPx(), 20.dp.toPx()),
                cornerRadius = CornerRadius(2.dp.toPx())
            )
        }
    }
}

/** One-step fine adjustment beside a slider, rendered as a circular Liquid Glass stepper button. */
@Composable
private fun SliderNudge(
    symbol: String,
    compact: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    SettingsGlassIconButton(
        onClick = onClick,
        enabled = enabled,
        size = if (compact) 24.dp else 30.dp,
        tone = GlassButtonTone.Subtle,
        modifier = modifier
    ) {
        Text(
            tr(symbol),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = LocalContentColor.current
        )
    }
}

/** Apple iOS 26 stretching capsule switch; the enclosing row or switch owns its interaction cleanly. */
@Composable
internal fun CompactSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, enabled: Boolean = true) {
    val compact = LocalCompactControls.current
    val tagMod = LocalSettingsControlTag.current?.let { Modifier.testTag("${it}_switch") } ?: Modifier
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        Box(
            Modifier.size(if (compact) 46.dp else 56.dp, 28.dp),
            contentAlignment = Alignment.Center
        ) {
            IosSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
                compact = compact,
                modifier = tagMod
            )
        }
    }
}

/** Single-choice marker: a glowing Liquid Glass check badge on the selected row. */
@Composable
internal fun SelectedCheck(selected: Boolean, enabled: Boolean = true) {
    GlassCheckBadge(selected = selected, enabled = enabled)
}

/** Small Liquid Glass ⓘ badge that shows a row's help text in a frosted glass dialog. */
@Composable
internal fun SettingsInfoButton(title: String, text: String) {
    var open by remember { mutableStateOf(false) }
    val tag = LocalSettingsControlTag.current ?: controlTag("row", title)
    val interaction = remember { MutableInteractionSource() }
    val press = rememberLiquidPress(interaction)
    Box(
        modifier = Modifier
            .padding(horizontal = 6.dp)
            .size(20.dp)
            .liquidPressScale({ press.value }, maxScale = 1.08f)
            .lightweightGlass(CircleShape, fillColor = Color(0xCC22242B), pressProgress = { press.value })
            .testTag("${tag}_info")
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClickLabel = "About $title"
            ) { open = true },
        contentAlignment = Alignment.Center
    ) {
        Text(
            "i",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White.copy(alpha = 0.84f)
        )
    }
    if (open) {
        SettingsGlassDialog(
            onDismissRequest = { open = false },
            title = { Text(tr(title)) },
            text = { Text(tr(text)) },
            confirmButton = {
                SettingsGlassButton(
                    text = "OK",
                    tone = GlassButtonTone.Primary,
                    compact = true,
                    onClick = { open = false }
                )
            }
        )
    }
}

internal fun numericStepIndex(spec: NumericSettingSpec, value: Float): Int =
    ((value.coerceIn(spec.minimum, spec.maximum) - spec.minimum) / spec.step).roundToInt()

internal fun formatNumericValue(spec: NumericSettingSpec, value: Float): String {
    val number =
        if (spec.decimals == 0) {
            value.roundToInt().toString()
        } else {
            String.format(Locale.US, "%.${spec.decimals}f", value)
        }
    val prefix = if (spec.minimum < 0f && value > 0f) "+" else ""
    return prefix + number + spec.unit
}

@Composable
internal fun <T> CompactChoiceRow(values: List<T>, selected: T, label: (T) -> String, onSelected: (T) -> Unit) {
    CompactSegments(
        labels = values.map(label),
        isSelected = { values[it] == selected },
        onClick = { onSelected(values[it]) }
    )
}

/**
 * 28dp joined segment bar in the Renderer's boxed style: thin outline,
 * tinted fill + accent text on selected segments. Stands in for Material
 * segmented buttons, chips and button rows, which run 36-40dp tall.
 */
/**
 * Liquid Glass segmented bar: capsule smoked-glass track with either a spring-animated
 * sliding refractive selection pill (single-select) or glowing glass toggles (multi-select).
 */
@Composable
internal fun CompactSegments(
    labels: List<String>,
    isSelected: (Int) -> Boolean,
    onClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    multiSelect: Boolean = false
) {
    if (labels.isEmpty()) return
    val compact = LocalCompactControls.current
    val palette = com.rawr.camera.ui.LocalPalette.current
    val tag = controlTag("seg", labels.joinToString("_"))
    val haptics = LocalSettingsHaptics.current
    val count = labels.size
    val selectedIndex = labels.indices.firstOrNull { isSelected(it) } ?: -1
    val thumbPos by animateFloatAsState(
        targetValue = selectedIndex.coerceAtLeast(0).toFloat(),
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 660f),
        label = "compactSegThumb"
    )
    val barHeight = if (compact) 32.dp else 38.dp
    val horizontalPad = if (compact) 0.dp else SettingsSliderHorizontalPadding
    val verticalPad = if (compact) 6.dp else SettingsSliderVerticalPadding

    Row(
        modifier
            .testTag(tag)
            .fillMaxWidth()
            .padding(horizontal = horizontalPad, vertical = verticalPad)
            .height(barHeight)
            .lightweightGlass(
                shape = CircleShape,
                fillColor = Color(0xCC111216),
                enabled = enabled
            )
            .then(
                if (!multiSelect && selectedIndex >= 0) {
                    Modifier.drawBehind {
                        val inset = 3.dp.toPx()
                        val cellW = (size.width - inset * 2f) / count
                        val pillH = size.height - inset * 2f
                        val pillLeft = inset + cellW * thumbPos
                        val corner = CornerRadius(pillH * 0.5f)
                        val pillSize = Size(cellW, pillH)
                        val alphaScale = if (enabled) 1f else 0.45f
                        drawRoundRect(
                            brush = Brush.linearGradient(
                                listOf(
                                    palette.start.copy(alpha = 0.30f * alphaScale),
                                    palette.middle.copy(alpha = 0.21f * alphaScale),
                                    palette.end.copy(alpha = 0.26f * alphaScale)
                                ),
                                start = Offset(pillLeft, inset),
                                end = Offset(pillLeft + cellW, inset + pillH)
                            ),
                            topLeft = Offset(pillLeft, inset),
                            size = pillSize,
                            cornerRadius = corner
                        )
                        drawRoundRect(
                            brush = Brush.linearGradient(
                                listOf(
                                    palette.start.copy(alpha = 0.92f * alphaScale),
                                    palette.middle.copy(alpha = 0.80f * alphaScale),
                                    palette.end.copy(alpha = 0.88f * alphaScale)
                                ),
                                start = Offset(pillLeft, inset),
                                end = Offset(pillLeft + cellW, inset + pillH)
                            ),
                            topLeft = Offset(pillLeft, inset),
                            size = pillSize,
                            cornerRadius = corner,
                            style = Stroke(width = 1.0.dp.toPx())
                        )
                    }
                } else {
                    Modifier
                }
            )
            .padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (multiSelect) Arrangement.spacedBy(4.dp) else Arrangement.Start
    ) {
        labels.forEachIndexed { index, text ->
            val selected = isSelected(index)
            CompactSegmentCell(
                text = text,
                selected = selected,
                enabled = enabled,
                paintOwnPill = multiSelect,
                modifier = Modifier.weight(1f).testTag("${tag}_${SettingsTestTags.slug(text)}")
            ) {
                haptics.detent()
                onClick(index)
            }
        }
    }
}

/** Standalone Liquid Glass capsule pill for wrapped chip groups (film stocks, presets). */
@Composable
internal fun CompactPill(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val haptics = LocalSettingsHaptics.current
    val interaction = remember { MutableInteractionSource() }
    val press = rememberLiquidPress(interaction)
    Box(
        modifier = modifier
            .testTag(controlTag("pill", text))
            .height(if (LocalCompactControls.current) 28.dp else 32.dp)
            .liquidPressScale({ press.value }, maxScale = 1.05f)
            .lightweightGlass(
                shape = CircleShape,
                fillColor = Color(0xCC1A1B21),
                prismSelected = selected,
                pressProgress = { press.value }
            )
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = {
                    haptics.detent()
                    onClick()
                }
            )
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            tr(text),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.86f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CompactSegmentCell(
    text: String,
    selected: Boolean,
    enabled: Boolean,
    paintOwnPill: Boolean,
    modifier: Modifier,
    horizontalPadding: Dp = 6.dp,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pillModifier = if (paintOwnPill && selected) {
        Modifier.lightweightGlass(
            shape = CircleShape,
            prismSelected = true,
            enabled = enabled
        )
    } else {
        Modifier.clip(CircleShape)
    }
    Box(
        modifier
            .fillMaxHeight()
            .then(pillModifier)
            .selectable(
                selected = selected,
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .padding(horizontal = horizontalPadding),
        contentAlignment = Alignment.Center
    ) {
        Text(
            tr(text),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = when {
                !enabled -> Color.White.copy(alpha = 0.36f)
                selected -> Color.White
                else -> Color.White.copy(alpha = 0.78f)
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun ToggleSubmenuRow(
    title: String,
    checked: Boolean,
    supportingText: String? = null,
    value: String? = null,
    enabled: Boolean = true,
    testTag: String? = null,
    onOpen: () -> Unit,
    onCheckedChange: (Boolean) -> Unit
) {
    // Android Wireless-debugging pattern: row tap navigates, switch tap toggles.
    // Switch consumes its own gesture so the row navigation does not fire.
    SettingsRow(
        title = title,
        value = value,
        supportingText = supportingText,
        enabled = enabled,
        testTag = testTag,
        onClick = onOpen,
        trailing = {
            CompactSwitch(checked, onCheckedChange, enabled)
        }
    )
}

@Composable
internal fun CapabilityUnavailableText(feature: String) {
    Text(
        "${tr(feature)}: ${tr("not on this camera (setting kept)")}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = SettingsRowHorizontalPadding, vertical = SettingsSliderVerticalPadding)
    )
}

/**
 * MD3 multi-select segmented on/off toggle for one processing stage.
 * Photo and Video check independently: either, both, or neither can be on.
 * Strength sliders live in separate Photo/Video groups below; each group is
 * enabled only while its segment is checked.
 */
@Composable
internal fun PhotoVideoTargetSelector(
    photoOn: Boolean,
    videoOn: Boolean,
    onPhotoChange: (Boolean) -> Unit,
    onVideoChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    CompactSegments(
        labels = listOf(if (photoOn) "✓ Photo" else "Photo", if (videoOn) "✓ Video" else "Video"),
        isSelected = { if (it == 0) photoOn else videoOn },
        onClick = { if (it == 0) onPhotoChange(!photoOn) else onVideoChange(!videoOn) },
        modifier = modifier,
        multiSelect = true
    )
}

/** One-line summary of a Photo/Video enable pair for hub rows. */
internal fun photoVideoSummary(photoOn: Boolean, videoOn: Boolean): String = when {
    photoOn && videoOn -> "Photo + Video"
    photoOn -> "Photo only"
    videoOn -> "Video only"
    else -> "Off"
}

/**
 * MD3 single-choice segmented row for tiny discrete lists (2-4 short
 * options, inline). Replaces radio rows where the options fit side by side.
 */
@Composable
internal fun SegmentedOptionRow(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    CompactSegments(options, { it == selected }, onSelect, modifier, enabled)
}

/**
 * One-line choice: title left, current value + ⌄ right; tap opens a menu.
 * [optionText] puts a one-line explanation under each menu option.
 */
@Composable
internal fun <T> DropdownChoiceRow(
    title: String,
    selected: T,
    values: List<T>,
    label: (T) -> String,
    enabled: Boolean = true,
    supportingText: String? = null,
    optionText: ((T) -> String?)? = null,
    testTag: String? = null,
    onSelect: (T) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val compact = LocalCompactControls.current
    SettingsRow(
        title,
        supportingText = supportingText,
        enabled = enabled,
        testTag = testTag,
        onClick = { expanded = true },
        trailing = {
            // Menu anchors to the glass selection pill, opening cleanly below/above the trailing edge.
            Box {
                GlassSelectionPill(
                    label = tr(label(selected)).let { if (compact) it.uppercase() else it },
                    enabled = enabled,
                    compact = compact,
                    expanded = expanded && enabled
                )
                GlassDropdownMenu(
                    expanded = expanded && enabled,
                    onDismissRequest = { expanded = false },
                    options = values.map { value ->
                        GlassMenuOption(
                            value = value,
                            label = tr(label(value)),
                            supportingText = optionText?.invoke(value)?.let(::tr),
                            selected = value == selected
                        )
                    },
                    onSelect = { value ->
                        onSelect(value)
                        expanded = false
                    }
                )
            }
        }
    )
}
