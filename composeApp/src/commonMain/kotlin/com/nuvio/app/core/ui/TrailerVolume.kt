package com.nuvio.app.core.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.trailer_volume
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/**
 * The volume every trailer plays at (Trailer reels, the Details board, Quick look): one level, shared and
 * remembered. Mute stays each surface's own switch, so muting one trailer never silences the others.
 */
object TrailerVolume {
    private var loaded = false
    private var stored by mutableFloatStateOf(1f)

    /** 0 to 1. A trailer that isn't muted plays at this level. */
    var level: Float
        get() {
            if (!loaded) {
                loaded = true
                stored = TrailerVolumeStorage.load()?.toFloatOrNull()?.coerceIn(0f, 1f) ?: 1f
            }
            return stored
        }
        set(value) {
            loaded = true
            stored = value.coerceIn(0f, 1f)
            TrailerVolumeStorage.save(stored.toString())
        }

    /** The next read loads the active profile's level. */
    fun onProfileChanged() {
        loaded = false
    }

    /** Turning a muted trailer back on at level 0 would stay silent: it comes back at half. */
    internal const val UnmuteFloor = 0.5f

    /** What a trailer player sets its volume to. */
    fun playerVolume(muted: Boolean): Float = if (muted) 0f else level
}

internal expect object TrailerVolumeStorage {
    fun load(): String?
    fun save(payload: String)
}

/** How far the capsule reaches past the button when open: the slider's room. */
private val SliderRoom = 120.dp

/** The track inside that room: clear of the capsule's round end, and of the speaker icon. */
private val SliderEndInset = 20.dp
private val SliderIconInset = 10.dp
private val SliderThumb = 12.dp
private const val SliderCloseDelayMs = 250L
private val SliderMotion = tween<Float>(durationMillis = 240, easing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f))

/**
 * The sound button of every trailer, with its volume slider: on hover the button's own capsule widens to the
 * left (option A, user, 24 Dec 2026) with a horizontal slider in it, louder towards the speaker, and a click
 * on the speaker mutes or unmutes. The slider sets the shared [TrailerVolume]; picking a level on a muted
 * trailer unmutes it, and dragging to the quiet end mutes it.
 *
 * It is one component for both places it lives in. The control really takes the wider space, so a plate around
 * it (the Details board's and Quick look's, shared with the expand button) widens with it, and without a plate
 * (Trailer reels) the same capsule opens by itself. Callers keep its right edge in place (`Alignment.TopEnd`),
 * and then neither the speaker nor anything to its right moves.
 *
 * The capsule keeps the button's resting colour and edge, open or closed (no hover tint: user, 12 Dec).
 */
@Composable
internal fun TrailerVolumeButton(
    muted: Boolean,
    onToggleMute: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    enabled: Boolean = true,
    tag: String? = null,
) {
    val level = TrailerVolume.level
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    var dragging by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(false) }
    // Open while the pointer is anywhere on the capsule or dragging, and closed a moment after it leaves.
    LaunchedEffect(hovered, dragging, enabled) {
        val want = enabled && (hovered || dragging)
        if (!want) delay(SliderCloseDelayMs)
        open = want
    }
    val growState = animateFloatAsState(if (open) 1f else 0f, SliderMotion, label = "trailer_volume_grow")
    val sliderShown by remember { derivedStateOf { growState.value > 0f } }
    val latestMuted by rememberUpdatedState(muted)
    val latestToggle by rememberUpdatedState(onToggleMute)
    val setLevel: (Float) -> Unit = { value ->
        val next = value.coerceIn(0f, 1f)
        TrailerVolume.level = next
        if ((next <= 0f) != latestMuted) latestToggle()
    }
    val toggle: () -> Unit = {
        if (muted && TrailerVolume.level <= 0f) TrailerVolume.level = TrailerVolume.UnmuteFloor
        onToggleMute()
    }

    Box(
        modifier
            // The button hides itself without an action; its capsule goes with it.
            .graphicsLayer { alpha = if (enabled) 1f else 0f }
            .clip(CircleShape)
            .background(RedesignColors.fill)
            .border(1.dp, RedesignColors.hairline, CircleShape)
            .hoverable(hover)
            .then(if (tag != null) Modifier.testTag("${tag}_capsule") else Modifier)
            // Only the width animates, read in layout: the button sits at the end and the slider beside it,
            // and the capsule uncovers the slider as it widens.
            .layout { measurable, _ ->
                val button = size.roundToPx()
                val full = button + SliderRoom.roundToPx()
                val width = button + (SliderRoom.toPx() * growState.value).roundToInt()
                val placeable = measurable.measure(Constraints.fixed(full, button))
                layout(width, button) { placeable.placeRelative(width - full, 0) }
            },
    ) {
        if (sliderShown) {
            TrailerVolumeSlider(
                value = if (muted) 0f else level,
                onValue = setLevel,
                onDragging = { dragging = it },
                modifier = Modifier.align(Alignment.CenterStart).width(SliderRoom).fillMaxHeight()
                    .graphicsLayer { alpha = growState.value }
                    .then(if (tag != null) Modifier.testTag("${tag}_slider") else Modifier),
            )
        }
        RedesignIconButton(
            contentDescription = contentDescription,
            onClick = if (enabled) toggle else null,
            size = size,
            // The icon stays bright while the pointer is on the slider, not only on the button.
            active = open || sliderShown,
            // The capsule is its fill and edge.
            surface = Modifier,
            modifier = Modifier.align(Alignment.CenterEnd).then(if (tag != null) Modifier.testTag(tag) else Modifier),
        ) { tint ->
            Icon(
                when {
                    muted || level <= 0f -> Icons.AutoMirrored.Rounded.VolumeOff
                    level < 0.5f -> Icons.AutoMirrored.Rounded.VolumeDown
                    else -> Icons.AutoMirrored.Rounded.VolumeUp
                },
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** The track, its filled part and the thumb. The whole height takes the pointer, not only the thin track. */
@Composable
private fun TrailerVolumeSlider(
    value: Float,
    onValue: (Float) -> Unit,
    onDragging: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(Res.string.trailer_volume)
    val latestValue by rememberUpdatedState(value)
    val latestOnValue by rememberUpdatedState(onValue)
    val latestOnDragging by rememberUpdatedState(onDragging)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    DisposableEffect(Unit) { onDispose { latestOnDragging(false) } }
    Box(
        modifier
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
                setProgress { latestOnValue(it); true }
            }
            // The wheel over the slider nudges the level and never scrolls what's behind it.
            .onPlatformPointerEvent(PointerEventType.Scroll) { event ->
                val dy = event.changes.sumOf { it.scrollDelta.y.toDouble() }.toFloat()
                if (dy != 0f) latestOnValue((latestValue - dy * 0.05f).coerceIn(0f, 1f))
                event.changes.forEach { it.consume() }
            }
            .pointerInput(rtl) {
                val start = SliderEndInset.toPx()
                val track = size.width - start - SliderIconInset.toPx()
                fun at(x: Float) = (((if (rtl) size.width - x else x) - start) / track).coerceIn(0f, 1f)
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    latestOnDragging(true)
                    try {
                        latestOnValue(at(down.position.x))
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            if (!change.pressed) break
                            latestOnValue(at(change.position.x))
                        }
                    } finally {
                        latestOnDragging(false)
                    }
                }
            }
            .padding(start = SliderEndInset, end = SliderIconInset),
        contentAlignment = Alignment.CenterStart,
    ) {
        val shown = value.coerceIn(0f, 1f)
        val track = SliderRoom - SliderEndInset - SliderIconInset
        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f)))
        Box(Modifier.width(track * shown).height(4.dp).clip(CircleShape).background(RedesignColors.textPrimary))
        Box(Modifier.offset(x = track * shown - SliderThumb / 2).size(SliderThumb).clip(CircleShape).background(RedesignColors.textPrimary))
    }
}
