package com.nuvio.app.features.settings.desktop

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.State
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.settings_hide_secret
import nuvio.composeapp.generated.resources.settings_show_secret
import org.jetbrains.compose.resources.stringResource
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignMenuButton
import com.nuvio.app.core.ui.RedesignMenuOption
import com.nuvio.app.core.ui.RedesignPillButton
import com.nuvio.app.core.ui.RedesignPillGroup
import com.nuvio.app.core.ui.RedesignSwitch
import com.nuvio.app.core.ui.RedesignTileShape
import com.nuvio.app.core.ui.redesignText
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/*
 * Rows and controls of the desktop Settings redesign (design doc "Pages" frames, `row()`, `grp()`,
 * `tg()`, `seg()`, `dd()`, `slider()` and `swatches()` in the generator). Control rule: toggle for
 * on/off, segmented for 2 to 4 short options, dropdown for 5 or more, slider with a value readout.
 */

/** The frosted group behind a section's rows (`.grp`). */
internal val SettingsGroupFill = Color(0xFF18191D).copy(alpha = 0.62f)
internal val SettingsGroupLine = Color.White.copy(alpha = 0.08f)

/** One focus ring everywhere: 2 dp white at 70%, 3 dp outside the control's shape. */
/**
 * Focus that should show a ring: keyboard focus only. A mouse click also focuses a clickable, and
 * the ring then stayed on the clicked item (NUVIO-BUG-87). After a press the ring stays hidden
 * until the item loses focus, so Tab and the arrow keys still show it.
 */
@Composable
internal fun MutableInteractionSource.collectIsKeyboardFocusedAsState(): State<Boolean> {
    val focused = collectIsFocusedAsState()
    val pressedSinceFocus = remember { mutableStateOf(false) }
    LaunchedEffect(this) {
        interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> pressedSinceFocus.value = true
                is FocusInteraction.Unfocus -> pressedSinceFocus.value = false
            }
        }
    }
    return remember { derivedStateOf { focused.value && !pressedSinceFocus.value } }
}

internal fun Modifier.settingsFocusRing(focused: Boolean, corner: Dp = 12.dp): Modifier = drawBehind {
    if (!focused) return@drawBehind
    val gap = 3.dp.toPx()
    val stroke = 2.dp.toPx()
    val inset = -(gap + stroke / 2f)
    drawRoundRect(
        color = Color.White.copy(alpha = 0.7f),
        topLeft = Offset(inset, inset),
        size = Size(size.width - inset * 2, size.height - inset * 2),
        cornerRadius = CornerRadius(corner.toPx() + gap),
        style = Stroke(stroke),
    )
}

/** A section's frosted group. Rows are separated by hairlines drawn by [SettingsRow]. */
@Composable
internal fun SettingsRowGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RedesignTileShape).background(SettingsGroupFill)
            .border(1.dp, SettingsGroupLine, RedesignTileShape),
        content = content,
    )
}

/**
 * One settings row: label, optional description and a trailing control. [onClick] makes the whole
 * row the hit target (toggles). A disabled row (for example while an external player owns
 * subtitles) dims, the only case of dimming: rows that depend on another row on the page hide
 * instead ([SettingsDependentRows]).
 */
@Composable
internal fun SettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    first: Boolean = false,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    role: Role? = null,
    rowSemantics: (androidx.compose.ui.semantics.SemanticsPropertyReceiver.() -> Unit)? = null,
    tag: String? = null,
    /** Search terms to mark in the label and description (Settings search results). */
    highlight: List<String> = emptyList(),
    /** Lets Settings search move keyboard focus into its first result. */
    focusRequester: FocusRequester? = null,
    /** A logo before the label (media server providers). */
    leading: (@Composable () -> Unit)? = null,
    /** Replaces [description] (a key's row, whose line turns into what went wrong). */
    descriptionContent: (@Composable () -> Unit)? = null,
    /** Dims a row that still works: its section partly failed to load. */
    dimmed: Boolean = false,
    control: @Composable RowScope.() -> Unit = {},
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val hoverFill by animateColorAsState(
        if (hovered && onClick != null && enabled) Color.White.copy(alpha = 0.05f) else Color.Transparent,
        tween(160), label = "settings_row_hover",
    )
    val contentAlpha by animateFloatAsState(if (enabled && !dimmed) 1f else 0.45f, tween(200), label = "settings_row_alpha")
    val landing = settingsRowLanding(title)
    Column(modifier.fillMaxWidth()) {
        if (!first) Box(Modifier.fillMaxWidth().height(1.dp).background(SettingsGroupLine))
        Layout(
            content = {
                Box { leading?.invoke() }
                Column {
                    Text(settingsSearchMarked(title, highlight), style = redesignText(14.5.sp, FontWeight.Medium))
                    if (descriptionContent != null) {
                        descriptionContent()
                    } else if (description != null) {
                        Text(
                            settingsSearchMarked(description, highlight),
                            style = redesignText(12.5.sp, color = RedesignColors.textMuted, lineHeight = 17.sp),
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) { control() }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)
                .then(landing)
                .settingsFocusRing(focused, 12.dp)
                .background(hoverFill)
                .hoverable(interaction)
                .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
                .then(
                    if (onClick != null) {
                        Modifier.clickable(interactionSource = interaction, indication = null, enabled = enabled, role = role, onClick = onClick)
                    } else Modifier,
                )
                .then(rowSemantics?.let { Modifier.semantics(properties = it) } ?: Modifier)
                .then(tag?.let { Modifier.testTag(it) } ?: Modifier)
                .graphicsLayer { alpha = contentAlpha }
                .padding(horizontal = 18.dp, vertical = 11.dp),
            measurePolicy = SettingsRowMeasurePolicy,
        )
    }
}

/** Narrowest the label column may get beside its control before the control moves under it. */
internal val SettingsRowMinLabelWidth = 160.dp
private val SettingsRowGap = 16.dp
private val SettingsRowStackedGap = 10.dp

/**
 * Leading logo, label column and control on one line, centred. When a wide control (a segmented
 * group with long labels, as in Russian) would leave the label narrower than
 * [SettingsRowMinLabelWidth], the control goes under the label instead: it once squeezed the
 * label into a ~30 px column that wrapped one letter per line (NUVIO-BUG-71).
 */
private val SettingsRowMeasurePolicy = MeasurePolicy { measurables, constraints ->
    val gap = SettingsRowGap.roundToPx()
    val maxWidth = constraints.maxWidth
    val leading = measurables[0].measure(Constraints(maxWidth = maxWidth))
    val leadingSpace = if (leading.width > 0) leading.width + gap else 0
    val control = measurables[2].measure(Constraints(maxWidth = (maxWidth - leadingSpace).coerceAtLeast(0)))
    val controlSpace = if (control.width > 0) control.width + gap else 0
    val stacked = control.width > 0 && maxWidth - leadingSpace - controlSpace < SettingsRowMinLabelWidth.roundToPx()
    val labelWidth = (maxWidth - leadingSpace - if (stacked) 0 else controlSpace).coerceAtLeast(0)
    val label = measurables[1].measure(Constraints(minWidth = labelWidth, maxWidth = labelWidth))
    if (!stacked) {
        val height = maxOf(constraints.minHeight, leading.height, label.height, control.height)
        layout(maxWidth, height) {
            leading.placeRelative(0, (height - leading.height) / 2)
            label.placeRelative(leadingSpace, (height - label.height) / 2)
            control.placeRelative(maxWidth - control.width, (height - control.height) / 2)
        }
    } else {
        val top = maxOf(leading.height, label.height)
        val stackedGap = SettingsRowStackedGap.roundToPx()
        val height = maxOf(constraints.minHeight, top + stackedGap + control.height)
        layout(maxWidth, height) {
            leading.placeRelative(0, (top - leading.height) / 2)
            label.placeRelative(leadingSpace, (top - label.height) / 2)
            control.placeRelative(leadingSpace, top + stackedGap)
        }
    }
}

/**
 * A Settings search or ⌘K hit landing on this row ([LocalSettingsRowFocus], set by
 * [DesktopSettingsPageLayout]): the row brings itself into view with some room around it, then a
 * soft fill fades in and out over about 1.2 s. Nothing moves but the page's scroll.
 */
@Composable
private fun settingsRowLanding(title: String): Modifier {
    val focus = LocalSettingsRowFocus.current
    val requester = remember { BringIntoViewRequester() }
    val flash = remember { Animatable(0f) }
    val size = remember { mutableStateOf(IntSize.Zero) }
    val marginPx = with(LocalDensity.current) { 48.dp.toPx() }
    // The token clears after a few seconds: the flash runs under its own key so that can't cut it short.
    var landed by remember { mutableStateOf<SettingsRowFocusToken?>(null) }
    if (focus != null && title.trim().equals(focus.row, ignoreCase = true)) {
        LaunchedEffect(focus) {
            if (focus.claimed) return@LaunchedEffect
            focus.claimed = true
            landed = focus
        }
    }
    LaunchedEffect(landed) {
        if (landed == null) return@LaunchedEffect
        // One frame so the row is placed before it asks its list to scroll.
        withFrameNanos { }
        val (width, height) = size.value
        requester.bringIntoView(Rect(0f, -marginPx, width.toFloat(), height + marginPx))
        flash.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
        delay(400)
        flash.animateTo(0f, tween(500, easing = FastOutSlowInEasing))
    }
    return Modifier.onSizeChanged { size.value = it }.bringIntoViewRequester(requester).drawBehind {
        if (flash.value > 0f) drawRect(RedesignColors.fillStrong.copy(alpha = RedesignColors.fillStrong.alpha * flash.value))
    }
}

private val SearchMark = SpanStyle(background = Color.White.copy(alpha = 0.18f), color = Color.White)

/** [text] with every occurrence of [terms] marked, as search results show them (`<mark>`). */
internal fun settingsSearchMarked(text: String, terms: List<String>): AnnotatedString {
    if (terms.isEmpty()) return AnnotatedString(text)
    val lower = text.lowercase()
    val marked = BooleanArray(text.length)
    for (term in terms) {
        if (term.isEmpty()) continue
        var at = lower.indexOf(term)
        while (at >= 0) {
            for (i in at until (at + term.length).coerceAtMost(text.length)) marked[i] = true
            at = lower.indexOf(term, at + term.length)
        }
    }
    return buildAnnotatedString {
        var i = 0
        while (i < text.length) {
            val on = marked[i]
            var end = i
            while (end < text.length && marked[end] == on) end++
            if (on) withStyle(SearchMark) { append(text.substring(i, end)) } else append(text.substring(i, end))
            i = end
        }
    }
}

/** A toggle row: the whole row flips the switch. */
@Composable
internal fun SettingsToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    description: String? = null,
    first: Boolean = false,
    enabled: Boolean = true,
    tag: String? = null,
    highlight: List<String> = emptyList(),
    focusRequester: FocusRequester? = null,
    dimmed: Boolean = false,
) {
    SettingsRow(
        title = title,
        description = description,
        first = first,
        enabled = enabled,
        dimmed = dimmed,
        highlight = highlight,
        focusRequester = focusRequester,
        role = Role.Switch,
        onClick = { onCheckedChange(!checked) },
        rowSemantics = { toggleableState = if (checked) ToggleableState.On else ToggleableState.Off },
        tag = tag,
    ) {
        RedesignSwitch(checked)
    }
}

/**
 * Rows that only matter while [visible] (Patterns, "Dependent rows"): they expand under their parent
 * in 200 ms, collapse when it changes back, and are tinted for a second when revealed so the eye
 * finds them. Never greyed out.
 */
@Composable
internal fun SettingsDependentRows(visible: Boolean, content: @Composable ColumnScope.() -> Unit) {
    val state = remember { MutableTransitionState(visible) }
    state.targetState = visible
    val tint = remember { Animatable(0f) }
    LaunchedEffect(visible) {
        if (visible && !state.currentState) {
            tint.snapTo(1f)
            tint.animateTo(0f, tween(1000, delayMillis = 200))
        }
    }
    AnimatedVisibility(
        visibleState = state,
        enter = expandVertically(tween(200, easing = FastOutSlowInEasing)) + fadeIn(tween(200)),
        exit = shrinkVertically(tween(200, easing = FastOutSlowInEasing)) + fadeOut(tween(160)),
    ) {
        Column(
            Modifier.fillMaxWidth().drawBehind {
                if (tint.value > 0f) drawRect(Color(0xFFBFE6D4).copy(alpha = 0.06f * tint.value))
            },
            content = content,
        )
    }
}

/** Segmented control for 2 to 4 short exclusive options. */
@Composable
internal fun <T> SettingsSegmented(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    tag: String? = null,
) {
    RedesignPillGroup(
        options = options,
        selected = selected,
        label = label,
        onSelect = onSelect,
        optionTag = tag?.let { prefix -> { option: T -> "${prefix}_$option" } },
    )
}

/** Dropdown for 5 or more, or long, values. The menu opens under the pill, end aligned. */
@Composable
internal fun <T> SettingsDropdown(
    label: String,
    options: List<RedesignMenuOption<T>>,
    selected: T?,
    onSelect: (T) -> Unit,
    tag: String? = null,
) {
    Box(Modifier.widthIn(max = 220.dp)) {
        RedesignMenuButton(
            label = label,
            options = options,
            selected = selected,
            onSelect = onSelect,
            alignEnd = true,
            tag = tag,
        )
    }
}

/** A value pill that opens an editor (the font picker): looks like a dropdown. */
@Composable
internal fun SettingsValueButton(label: String, onClick: () -> Unit, tag: String? = null) {
    Box(Modifier.widthIn(max = 220.dp)) {
        RedesignPillButton(
            label = label,
            onClick = onClick,
            trailing = Icons.Rounded.KeyboardArrowDown,
            modifier = tag?.let { Modifier.testTag(it) } ?: Modifier,
        )
    }
}

@Composable
internal fun SettingsButton(
    label: String,
    onClick: () -> Unit,
    tag: String? = null,
    /** Waiting on the network: white with a spinner, and [label] is the verb (Checking…, Sending…). */
    busy: Boolean = false,
) {
    RedesignPillButton(label = label, onClick = onClick, modifier = tag?.let { Modifier.testTag(it) } ?: Modifier, primary = busy, loading = busy)
}

/**
 * The design's slider: a 140 dp, 4 dp track with a 16 dp white thumb and its value to the right.
 * Click or drag anywhere on the track. With focus, ← → (and ↓ ↑) move one [step].
 */
@Composable
internal fun SettingsSlider(
    value: Int,
    range: IntRange,
    step: Int,
    valueText: String,
    contentDescription: String,
    onValueChange: (Int) -> Unit,
    enabled: Boolean = true,
    tag: String? = null,
    /** A colour track (Custom theme's hue, saturation, brightness) drawn whole instead of the white fill. */
    trackBrush: androidx.compose.ui.graphics.Brush? = null,
    width: Dp = 140.dp,
) {
    val span = (range.last - range.first).coerceAtLeast(1)
    val latestValue by rememberUpdatedState(value)
    val latestChange by rememberUpdatedState(onValueChange)
    var widthPx by remember { mutableFloatStateOf(1f) }
    fun snapped(raw: Float): Int {
        val steps = ((raw - range.first) / step).roundToInt()
        return (range.first + steps * step).coerceIn(range.first, range.last)
    }
    fun emit(next: Int) {
        if (next != latestValue) latestChange(next)
    }
    fun fromX(x: Float) = snapped(range.first + (x / widthPx).coerceIn(0f, 1f) * span)
    val fraction = ((value - range.first).toFloat() / span).coerceIn(0f, 1f)
    val shown by animateFloatAsState(fraction, tween(90), label = "settings_slider")
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val thumb by animateDpAsState(if (focused) 18.dp else 16.dp, tween(140), label = "settings_slider_thumb")
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BoxWithConstraints(
            Modifier.width(width).height(24.dp)
                .focusable(enabled, interaction)
                .onKeyEvent { event ->
                    if (!enabled || event.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (event.key) {
                        Key.DirectionRight, Key.DirectionUp -> { emit((latestValue + step).coerceAtMost(range.last)); true }
                        Key.DirectionLeft, Key.DirectionDown -> { emit((latestValue - step).coerceAtLeast(range.first)); true }
                        else -> false
                    }
                }
                .pointerInput(enabled, range, step) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        emit(fromX(down.position.x))
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            emit(fromX(change.position.x))
                            change.consume()
                        }
                    }
                }
                .semantics {
                    this.contentDescription = contentDescription
                    stateDescription = valueText
                    progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), range.first.toFloat()..range.last.toFloat(), (span / step - 1).coerceAtLeast(0))
                    setProgress { target -> emit(snapped(target)); true }
                }
                .then(tag?.let { Modifier.testTag(it) } ?: Modifier),
            contentAlignment = Alignment.CenterStart,
        ) {
            widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val track = maxWidth
            if (trackBrush != null) {
                Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(trackBrush))
            } else {
                Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)))
                Box(Modifier.width(track * shown).height(4.dp).clip(CircleShape).background(RedesignColors.textPrimary))
            }
            Box(
                Modifier.offset(x = track * shown - thumb / 2).size(thumb)
                    .settingsFocusRing(focused, thumb / 2)
                    .clip(CircleShape).background(Color.White)
                    .then(if (trackBrush != null) Modifier.border(1.dp, Color.Black.copy(alpha = 0.35f), CircleShape) else Modifier),
            )
        }
        Text(
            valueText,
            style = redesignText(13.5.sp, FontWeight.Medium, RedesignColors.textSecondary),
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.widthIn(min = 44.dp),
        )
    }
}

/** One colour choice for [SettingsSwatches]. */
internal data class SettingsSwatch(val color: Color, val name: String)

/** Colour swatches (26 dp circles, the selected one ringed), not chips. */
@Composable
internal fun SettingsSwatches(
    swatches: List<SettingsSwatch>,
    selected: Color,
    onSelect: (Color) -> Unit,
    tag: String? = null,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        swatches.forEachIndexed { index, swatch ->
            val isSelected = swatch.color.sameRgb(selected)
            val interaction = remember { MutableInteractionSource() }
            val hovered by interaction.collectIsHoveredAsState()
            val focused by interaction.collectIsFocusedAsState()
            val ring by animateColorAsState(
                when {
                    isSelected -> RedesignColors.textPrimary
                    hovered -> Color.White.copy(alpha = 0.35f)
                    else -> Color.Transparent
                },
                tween(160), label = "swatch_ring",
            )
            Box(
                Modifier.size(28.dp)
                    .settingsFocusRing(focused, 14.dp)
                    .border(2.dp, ring, CircleShape)
                    .padding(4.dp)
                    .clip(CircleShape)
                    .background(swatch.color)
                    .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                    .hoverable(interaction)
                    .clickable(interactionSource = interaction, indication = null, role = Role.RadioButton) { onSelect(swatch.color) }
                    .semantics {
                        contentDescription = swatch.name
                        this.selected = isSelected
                    }
                    .then(tag?.let { Modifier.testTag("${it}_$index") } ?: Modifier),
            )
        }
    }
}

internal fun Color.sameRgb(other: Color): Boolean =
    (red * 255).roundToInt() == (other.red * 255).roundToInt() &&
        (green * 255).roundToInt() == (other.green * 255).roundToInt() &&
        (blue * 255).roundToInt() == (other.blue * 255).roundToInt()

/**
 * Toggle chips for multi-select (design doc Patterns, control rule): selected chips are white
 * filled like a segmented option, the rest are ghost outlines. Not status chips. Wraps onto
 * further lines, end aligned, within 340 dp.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun <T> SettingsToggleChips(
    options: List<T>,
    selected: Set<T>,
    label: (T) -> String,
    onToggle: (T, Boolean) -> Unit,
    tag: String? = null,
) {
    androidx.compose.foundation.layout.FlowRow(
        Modifier.widthIn(max = 340.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        options.forEach { option ->
            val on = option in selected
            val interaction = remember { MutableInteractionSource() }
            val hovered by interaction.collectIsHoveredAsState()
            val focused by interaction.collectIsFocusedAsState()
            val fill by animateColorAsState(
                when {
                    on -> Color(0xFFF5F6F7)
                    hovered -> Color.White.copy(alpha = 0.06f)
                    else -> Color.Transparent
                },
                tween(160), label = "toggle_chip_fill",
            )
            val textColor by animateColorAsState(if (on) Color(0xFF0B0C0E) else RedesignColors.textSecondary, tween(160), label = "toggle_chip_text")
            Box(
                Modifier.height(28.dp)
                    .settingsFocusRing(focused, 14.dp)
                    .clip(CircleShape)
                    .background(fill)
                    .border(1.dp, if (on) Color.Transparent else SettingsGroupLine.copy(alpha = 0.16f), CircleShape)
                    .hoverable(interaction)
                    .clickable(interactionSource = interaction, indication = null, role = Role.Checkbox) { onToggle(option, !on) }
                    .semantics { toggleableState = if (on) ToggleableState.On else ToggleableState.Off }
                    .then(tag?.let { Modifier.testTag("${it}_$option") } ?: Modifier)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label(option), style = redesignText(12.5.sp, if (on) FontWeight.SemiBold else FontWeight.Medium, textColor))
            }
        }
    }
}

/**
 * A text field in a settings group: a frosted, rounded box with a placeholder, the design's
 * single focus ring, and an optional monospace face for templates and URLs.
 */
@Composable
internal fun SettingsTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    monospace: Boolean = false,
    singleLine: Boolean = true,
    tag: String? = null,
    /** An API key or token: dots until the eye reveals it, as today's SettingsSecretTextField. */
    secret: Boolean = false,
    enabled: Boolean = true,
    /** Return (or the keypad's Enter) submits, as in the sign-in dialogs. */
    onSubmit: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    keyboardType: androidx.compose.ui.text.input.KeyboardType? = null,
    /** Outlines the field in the error color: its value was refused. */
    isError: Boolean = false,
) {
    val outline by animateColorAsState(
        if (isError) SettingsErrorColor.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.10f), tween(200), label = "settings_field_outline",
    )
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    var revealed by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val showLabel = stringResource(Res.string.settings_show_secret)
    val hideLabel = stringResource(Res.string.settings_hide_secret)
    val textStyle = redesignText(13.sp, color = RedesignColors.textPrimary, lineHeight = 18.sp).let {
        if (monospace) it.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace) else it
    }
    val shape = RoundedCornerShape(12.dp)
    // The frame holds the field and, for a secret, the reveal eye beside it: an eye inside the
    // field's decoration only focused the field, the click never reached it.
    Row(
        modifier
            .settingsFocusRing(focused, 12.dp)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, outline, shape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.text.BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine || secret,
            maxLines = if (singleLine || secret) 1 else 4,
            textStyle = textStyle,
            visualTransformation = if (secret && !revealed) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            keyboardOptions = when {
                secret && !revealed -> androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password)
                keyboardType != null -> androidx.compose.foundation.text.KeyboardOptions(keyboardType = keyboardType, autoCorrectEnabled = false)
                else -> androidx.compose.foundation.text.KeyboardOptions.Default
            },
            enabled = enabled,
            cursorBrush = androidx.compose.ui.graphics.SolidColor(RedesignColors.textPrimary),
            interactionSource = interaction,
            modifier = Modifier
                .weight(1f)
                .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
                .then(
                    if (onSubmit != null) {
                        Modifier.onPreviewKeyEvent { event ->
                            val enter = event.key == androidx.compose.ui.input.key.Key.Enter || event.key == androidx.compose.ui.input.key.Key.NumPadEnter
                            if (enter && event.type == androidx.compose.ui.input.key.KeyEventType.KeyDown) onSubmit()
                            enter
                        }
                    } else Modifier,
                )
                .then(tag?.let { Modifier.testTag(it) } ?: Modifier)
                .padding(start = 14.dp, end = if (secret) 4.dp else 14.dp, top = 10.dp, bottom = 10.dp),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) Text(placeholder, style = textStyle.copy(color = RedesignColors.textMuted))
                    inner()
                }
            },
        )
        if (secret) {
            Box(
                Modifier
                    .padding(end = 6.dp)
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClickLabel = if (revealed) hideLabel else showLabel) { revealed = !revealed }
                    .then(tag?.let { Modifier.testTag("${it}_reveal") } ?: Modifier),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = if (revealed) hideLabel else showLabel,
                    tint = RedesignColors.textMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
