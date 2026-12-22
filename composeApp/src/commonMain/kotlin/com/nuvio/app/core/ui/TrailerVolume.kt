package com.nuvio.app.core.ui

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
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
import kotlin.math.ceil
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

private val SliderTrackHeight = 112.dp
private const val SliderCloseDelayMs = 260L
private const val SliderMotionMillis = 180

/**
 * A trailer's sound button with a vertical volume slider, after YouTube's Shorts control but upright, so the
 * button never moves: on hover the button's own pill grows downwards with the slider inside it (one pill,
 * the button's resting colour and edge, never a separate bubble, and no hover tint: user, 12 Dec), and a
 * click on the icon mutes or unmutes. The slider sets the shared [TrailerVolume]; picking a level on a muted
 * trailer unmutes it, and dragging to the bottom mutes it.
 *
 * The pill is one shape drawn in two slices that never overlap ([volumePillSlice]): the button is its top,
 * and a popup right under the button is the part that grows. The button is never hidden, copied or covered.
 * Drawing the whole pill in a popup over the button and hiding the button under it flickered on every hover:
 * the popup arrives a frame after it is asked for, so for two or three frames at each end either both were
 * drawn (the see-through fill 35 % brighter) or neither.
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
     * Whether the pill is open. Its lower part is a popup, so the pointer on the slider counts as having left
     * the surface under it: a surface that dims its controls when the pointer leaves keeps them up while this
     * is true (Trailer reels' controls blinked on hover without it).
     */
    onOpenChange: (Boolean) -> Unit = {},
    /**
     * How see-through the caller's fades leave the button at the moment (controls that dim or fade with their
     * tile). The popup is outside those layers and takes the same alpha from here, so the two parts of the
     * pill always match.
     */
    surroundingAlpha: () -> Float = { 1f },
) {
    val level = TrailerVolume.level
    val shown = if (muted) 0f else level
    val buttonHover = remember { MutableInteractionSource() }
    val panelHover = remember { MutableInteractionSource() }
    val buttonHovered by buttonHover.collectIsHoveredAsState()
    val panelHovered by panelHover.collectIsHoveredAsState()
    var dragging by remember { androidx.compose.runtime.mutableStateOf(false) }
    var open by remember { androidx.compose.runtime.mutableStateOf(false) }
    // The pill stays open while the pointer is on the button, on the slider or dragging, and closes a moment
    // after it leaves them all.
    LaunchedEffect(buttonHovered, panelHovered, dragging, enabled) {
        val want = enabled && (buttonHovered || panelHovered || dragging)
        if (!want) delay(SliderCloseDelayMs)
        open = want
    }
    val growState = animateFloatAsState(if (open) 1f else 0f, tween(SliderMotionMillis), label = "trailer_volume_grow")
    val grow by growState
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
    val pillShown = open || grow > 0f
    val latestOpenChange by rememberUpdatedState(onOpenChange)
    LaunchedEffect(pillShown) { latestOpenChange(pillShown) }

    val density = LocalDensity.current
    val buttonPx = with(density) { size.roundToPx() }
    val trackPx = with(density) { SliderTrackHeight.toPx() }
    // How far the pill reaches below the button, in whole pixels, so both slices agree on its foot.
    val extensionPx = { ceil(trackPx * growState.value).toInt() }

    Box(modifier) {
        RedesignIconButton(
            contentDescription = contentDescription,
            onClick = if (enabled) toggle else null,
            size = size,
            // The icon stays bright while the pointer is on the slider, not only on the button.
            active = pillShown,
            surface = Modifier.volumePillSlice(sliceTopPx = 0, pillHeightPx = { buttonPx + extensionPx() }),
            modifier = Modifier.hoverable(buttonHover).then(if (tag != null) Modifier.testTag(tag) else Modifier),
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
        if (pillShown) {
            // A popup, so the pill can grow past a tile that clips its content (Quick look, the board). It
            // starts at the button's lower edge and holds only what is below the button.
            Popup(
                alignment = Alignment.TopStart,
                offset = IntOffset(0, buttonPx),
                properties = PopupProperties(focusable = false),
            ) {
                Box(
                    Modifier
                        .graphicsLayer { alpha = surroundingAlpha() }
                        .layout { measurable, _ ->
                            val height = extensionPx()
                            val placeable = measurable.measure(Constraints.fixed(buttonPx, height))
                            layout(buttonPx, height) { placeable.place(0, 0) }
                        }
                        .volumePillSlice(sliceTopPx = buttonPx, pillHeightPx = { buttonPx + extensionPx() })
                        .hoverable(panelHover)
                        .graphicsLayer { alpha = growState.value }
                        .then(if (tag != null) Modifier.testTag("${tag}_pill") else Modifier),
                ) {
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

/**
 * One slice of the volume pill: a rounded bar as wide as the button and [pillHeightPx] tall, in the button's
 * resting fill and hairline edge. A slice draws only the part of the pill inside its own bounds, which start
 * [sliceTopPx] down the pill, so slices that sit edge to edge show one seamless pill and no pixel is filled
 * twice.
 */
private fun Modifier.volumePillSlice(sliceTopPx: Int, pillHeightPx: () -> Int): Modifier = drawBehind {
    val stroke = 1.dp.toPx()
    val radius = size.width / 2f
    val height = pillHeightPx().toFloat()
    clipRect {
        translate(top = -sliceTopPx.toFloat()) {
            drawRoundRect(RedesignColors.fill, size = Size(size.width, height), cornerRadius = CornerRadius(radius))
            drawRoundRect(
                RedesignColors.hairline,
                topLeft = Offset(stroke / 2f, stroke / 2f),
                size = Size(size.width - stroke, height - stroke),
                cornerRadius = CornerRadius(radius - stroke / 2f),
                style = Stroke(stroke),
            )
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
