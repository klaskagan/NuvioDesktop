package com.nuvio.app.core.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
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

    /** Turning a muted trailer back on at level 0 would stay silent: it comes back at half. */
    internal const val UnmuteFloor = 0.5f

    /** What a trailer player sets its volume to. */
    fun playerVolume(muted: Boolean): Float = if (muted) 0f else level
}

internal expect object TrailerVolumeStorage {
    fun load(): String?
    fun save(payload: String)
}

private val SliderTrackHeight = 112.dp
private const val SliderCloseDelayMs = 260L
private const val SliderMotionMillis = 180
private const val ButtonHandoverGrow = 0.04f

/**
 * A trailer's sound button with a vertical volume slider, after YouTube's Shorts control but upright, so the
 * button never moves: on hover the button's own pill grows downwards with the slider inside it (one pill,
 * the button's resting colour and edge, never a separate bubble, and no hover tint: user, 12 Dec), and a click on the icon mutes or unmutes. The
 * slider sets the shared [TrailerVolume]; picking a level on a muted trailer unmutes it, and dragging to the
 * bottom mutes it.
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
    /**
     * Whether the pill is open. The pill is a popup, so the pointer on it counts as having left the surface
     * under it: a surface that dims its controls when the pointer leaves keeps them up while this is true
     * (Trailer reels' controls blinked on hover without it).
     */
    onOpenChange: (Boolean) -> Unit = {},
) {
    val level = TrailerVolume.level
    val shown = if (muted) 0f else level
    val buttonHover = remember { MutableInteractionSource() }
    val panelHover = remember { MutableInteractionSource() }
    val buttonHovered by buttonHover.collectIsHoveredAsState()
    val panelHovered by panelHover.collectIsHoveredAsState()
    var dragging by remember { androidx.compose.runtime.mutableStateOf(false) }
    var open by remember { androidx.compose.runtime.mutableStateOf(false) }
    // The pill stays open while the pointer is on the button, on the pill or dragging, and closes a moment
    // after it leaves them all.
    LaunchedEffect(buttonHovered, panelHovered, dragging, enabled) {
        val want = enabled && (buttonHovered || panelHovered || dragging)
        if (!want) delay(SliderCloseDelayMs)
        open = want
    }
    val grow by animateFloatAsState(if (open) 1f else 0f, tween(SliderMotionMillis), label = "trailer_volume_grow")
    val latestMuted by rememberUpdatedState(muted)
    val latestToggle by rememberUpdatedState(onToggleMute)
    val setLevel: (Float) -> Unit = { value ->
        val next = value.coerceIn(0f, 1f)
        TrailerVolume.level = next
        if (next <= 0f && !latestMuted) latestToggle()
        if (next > 0f && latestMuted) latestToggle()
    }
    val toggle: () -> Unit = {
        if (muted && TrailerVolume.level <= 0f) TrailerVolume.level = TrailerVolume.UnmuteFloor
        onToggleMute()
    }
    val icon: @Composable (Color) -> Unit = { tint ->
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
    val pillShown = open || grow > 0f
    val latestOpenChange by rememberUpdatedState(onOpenChange)
    LaunchedEffect(pillShown) { latestOpenChange(pillShown) }

    Box(modifier) {
        RedesignIconButton(
            contentDescription = contentDescription,
            onClick = if (enabled) toggle else null,
            size = size,
            // While the open pill lies over it, the button itself steps aside so the two fills never stack.
            // It steps aside only once the pill has started to grow (the popup is on screen by then), and
            // comes back just before the pill goes: hiding it the moment the pill was asked for left a frame
            // with neither, a flicker on hover.
            modifier = Modifier.hoverable(buttonHover)
                .graphicsLayer { alpha = if (grow > ButtonHandoverGrow) 0f else 1f }
                .then(if (tag != null) Modifier.testTag(tag) else Modifier),
            content = icon,
        )
        if (pillShown) {
            // A popup, so the pill can grow past a tile that clips its content (Quick look, the board).
            Popup(alignment = Alignment.TopStart, properties = PopupProperties(focusable = false)) {
                val shape = RoundedCornerShape(size / 2)
                Column(
                    Modifier
                        .width(size).height(size + SliderTrackHeight * grow)
                        .clip(shape).background(RedesignColors.fill).border(1.dp, RedesignColors.hairline, shape)
                        .hoverable(panelHover),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.size(size).clickable(interactionSource = null, indication = null, role = Role.Button, onClick = toggle),
                        contentAlignment = Alignment.Center,
                    ) { icon(RedesignColors.textPrimary) }
                    Box(Modifier.fillMaxWidth().weight(1f).graphicsLayer { alpha = grow }) {
                        if (grow > 0.2f) {
                            TrailerVolumeSlider(
                                value = shown,
                                onValue = setLevel,
                                onDragging = { dragging = it },
                                width = size,
                                tag = tag?.let { "${it}_slider" },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun TrailerVolumeSlider(
    value: Float,
    onValue: (Float) -> Unit,
    onDragging: (Boolean) -> Unit,
    width: Dp,
    tag: String?,
) {
    val label = stringResource(Res.string.trailer_volume)
    val latestOnValue by rememberUpdatedState(onValue)
    BoxWithConstraints(
        Modifier
            .width(width).height(SliderTrackHeight)
            .padding(top = 6.dp, bottom = width / 2 - 2.dp)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
                setProgress { latestOnValue(it); true }
            }
            .then(if (tag != null) Modifier.testTag(tag) else Modifier),
        contentAlignment = Alignment.BottomCenter,
    ) {
        val trackPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        fun at(y: Float) = 1f - (y / trackPx).coerceIn(0f, 1f)
        // The wheel over the slider nudges the level and never scrolls what's behind it.
        val wheel = Modifier.onPointerEvent(PointerEventType.Scroll) { event ->
            val dy = event.changes.sumOf { it.scrollDelta.y.toDouble() }.toFloat()
            if (dy != 0f) latestOnValue((value - dy * 0.05f).coerceIn(0f, 1f))
            event.changes.forEach { it.consume() }
        }
        Box(
            Modifier.fillMaxHeight().width(width)
                .then(wheel)
                .pointerInput(trackPx) { detectTapGestures { latestOnValue(at(it.y)) } }
                .pointerInput(trackPx) {
                    detectDragGestures(
                        onDragStart = { onDragging(true); latestOnValue(at(it.y)) },
                        onDragEnd = { onDragging(false) },
                        onDragCancel = { onDragging(false) },
                    ) { change, _ -> change.consume(); latestOnValue(at(change.position.y)) }
                },
            contentAlignment = Alignment.BottomCenter,
        ) {
            // Track, the filled part from the bottom, and the thumb.
            Box(Modifier.fillMaxHeight().width(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f)))
            Box(Modifier.fillMaxHeight(value.coerceIn(0f, 1f)).width(4.dp).clip(CircleShape).background(RedesignColors.textPrimary))
            val thumb = 12.dp
            val thumbY = with(LocalDensity.current) { (trackPx * (1f - value)).roundToInt() - (thumb / 2).roundToPx() }
            Box(
                Modifier.align(Alignment.TopCenter).offset { IntOffset(0, thumbY) }
                    .size(thumb).clip(CircleShape).background(RedesignColors.textPrimary),
            )
        }
    }
}
