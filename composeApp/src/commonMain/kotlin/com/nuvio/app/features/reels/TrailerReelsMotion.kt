package com.nuvio.app.features.reels

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sign

// ---------------------------------------------------------------- the move between reels

/** How one reel hands over to the next (Home design "Reel · moving to the next"). */
internal enum class ReelTransitionStyle {
    /** The video slides up, scales to 96 % and fades, the next rises; the rail moves at 0.6× and crossfades. */
    Layered,

    /** The fallback the user may ask for: both reels slide together at full size, rails with them. */
    PlainSlide,
}

/**
 * THE switch for the move between reels. Change it to [ReelTransitionStyle.PlainSlide] for a plain
 * vertical slide; nothing else needs to change.
 */
internal val ReelTransition: ReelTransitionStyle = ReelTransitionStyle.Layered

/** 360 ms, eased like the hero carousel's no-bounce spring settling (fast start, long soft landing). */
internal const val ReelMoveMillis = 360
internal val ReelMoveEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/** Opacity of the next reel peeking under the current one ("Reel · playing"). */
internal const val ReelPeekAlpha = 0.42f

/** Where a layer is drawn: [translationY] in px, [alpha], [scale] (top-centre origin). */
internal data class ReelLayer(val translationY: Float, val alpha: Float, val scale: Float = 1f)

/**
 * The video tile of a reel [offset] reels away from the feed's position (0 is the current reel, 1 the
 * peek under it, -1 the one that left upwards); [distance] is one reel's step in px.
 */
internal fun reelVideoLayer(offset: Float, distance: Float, style: ReelTransitionStyle = ReelTransition): ReelLayer {
    val o = offset.coerceIn(-1f, 1f)
    val incomingAlpha = 1f - (1f - ReelPeekAlpha) * o.coerceAtLeast(0f)
    return when (style) {
        ReelTransitionStyle.Layered -> if (o <= 0f) {
            ReelLayer(
                translationY = o * distance,
                alpha = (1f + 1.6f * o).coerceIn(0f, 1f),
                scale = 1f - 0.04f * (-o * 2.5f).coerceAtMost(1f),
            )
        } else {
            ReelLayer(o * distance, incomingAlpha)
        }
        ReelTransitionStyle.PlainSlide -> ReelLayer(o * distance, if (o <= 0f) 1f else incomingAlpha)
    }
}

/** The rail beside a reel [offset] reels away; it is clipped to the video's row, so only the moving pair shows. */
internal fun reelRailLayer(offset: Float, distance: Float, style: ReelTransitionStyle = ReelTransition): ReelLayer {
    val o = offset.coerceIn(-1f, 1f)
    return when (style) {
        ReelTransitionStyle.Layered -> ReelLayer(
            translationY = o * distance * 0.6f,
            alpha = if (o <= 0f) (1f + 1.875f * o).coerceIn(0f, 1f) else (1f - o.pow(1.5f)).coerceIn(0f, 1f),
        )
        ReelTransitionStyle.PlainSlide -> ReelLayer(o * distance, if (abs(o) >= 1f) 0f else 1f)
    }
}

// ---------------------------------------------------------------- the feed's position

/** A reel in this visit's feed: the film and, for the daily mix, its place in today's feed. */
@Serializable
internal data class ReelItem(
    val candidate: ReelCandidate,
    /** Index in today's saved feed; null for the featured title. */
    val dailyIndex: Int?,
    /** The featured title and Start over play even trailers already seen. */
    val allowSeen: Boolean = false,
)

/**
 * Where the feed is. [index] is the reel moved to (the reel count is the end card), [position] the
 * animated place, and [settledIndex] the reel the motion last came to rest on: a trailer starts only
 * there. Every move bumps [generation], so work started for an earlier reel can tell it is stale.
 */
@Stable
internal class ReelsFeedState(private val scope: CoroutineScope) {
    val reels = mutableStateListOf<ReelItem>()
    var index by mutableIntStateOf(0)
        private set
    var settledIndex by mutableIntStateOf(0)
        private set
    var generation by mutableIntStateOf(0)
        private set
    private val motion = Animatable(0f)
    private var moveJob: Job? = null

    /** True from a move until its motion comes to rest (state, so playback waits for it). */
    var isMoving by mutableStateOf(false)
        private set

    val position: Float get() = motion.value
    val atEnd: Boolean get() = index >= reels.size
    val current: ReelItem? get() = reels.getOrNull(index)

    /** The reel playback may use: settled and still the one moved to. */
    val playable: ReelItem? get() = if (!isMoving && settledIndex == index) reels.getOrNull(index) else null

    /** Moves [delta] reels (clamped to the first reel and the end card). False when nothing moved. */
    fun move(delta: Int): Boolean {
        val target = (index + delta).coerceIn(0, reels.size)
        if (target == index) return false
        index = target
        generation++
        val myGeneration = generation
        moveJob?.cancel()
        isMoving = true
        moveJob = scope.launch {
            motion.animateTo(target.toFloat(), tween(ReelMoveMillis, easing = ReelMoveEasing))
            if (generation == myGeneration) {
                settledIndex = target
                isMoving = false
            }
        }
        return true
    }

    /** Places the feed on [target] at once (opening, Start over). */
    fun jumpTo(target: Int) {
        moveJob?.cancel()
        moveJob = null
        isMoving = false
        index = target.coerceIn(0, reels.size)
        settledIndex = index
        generation++
        scope.launch { motion.snapTo(index.toFloat()) }
    }

    /** Takes [at] out of the feed (a film with no playable trailer found ahead of time). */
    fun drop(at: Int) {
        if (at !in reels.indices) return
        reels.removeAt(at)
        if (at < index) {
            index--
            settledIndex = index
            generation++
            scope.launch { motion.snapTo(index.toFloat()) }
        } else if (at == index) {
            settledIndex = index
            generation++
        }
    }
}

// ---------------------------------------------------------------- the wheel

/**
 * One wheel or trackpad gesture moves exactly one reel. A gesture is a burst of scroll events with no
 * pause longer than [quietMillis] (a trackpad's momentum included), or until a new native contact
 * begins. Its axis locks in the first [lockDistance] units, as the Back swipe's does: a sideways
 * gesture is left alone (it belongs to Back), a vertical one is always the feed's.
 */
internal class ReelWheelGesture(
    private val quietMillis: Long = 220,
    private val threshold: Float = 0.5f,
    private val lockDistance: Float = 0.3f,
) {
    private enum class Axis { Vertical, Horizontal }

    private var lastTime: Long? = null
    private var axis: Axis? = null
    private var x = 0f
    private var y = 0f
    private var fired = false

    /** What to do with one scroll event: [move] (+1 next, -1 previous, or 0), and whether the feed [consumes] it. */
    data class Result(val move: Int, val consumes: Boolean)

    fun onScroll(delta: Offset, timeMillis: Long): Result {
        val last = lastTime
        if (last == null || timeMillis - last > quietMillis) reset()
        lastTime = timeMillis
        x += delta.x
        y += delta.y
        if (axis == null && abs(x) + abs(y) >= lockDistance) {
            axis = if (abs(y) >= abs(x)) Axis.Vertical else Axis.Horizontal
        }
        if (axis == Axis.Horizontal) return Result(0, consumes = false)
        if (axis == Axis.Vertical && !fired && abs(y) >= threshold) {
            fired = true
            return Result(sign(y).toInt(), consumes = true)
        }
        return Result(0, consumes = true)
    }

    /**
     * A new finger contact on the trackpad starts a new gesture, even during the last one's momentum
     * (the native phase, as history Back reads it). Momentum events never pause long enough for the
     * quiet gap, so without this a second flick soon after the first did nothing.
     */
    fun onContactBegan() {
        reset()
        lastTime = null
    }

    private fun reset() {
        axis = null
        x = 0f
        y = 0f
        fired = false
    }
}
