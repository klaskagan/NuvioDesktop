package com.nuvio.app.features.reels

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nuvio.app.features.details.DesktopHeroTrailerAttempt
import com.nuvio.app.features.details.components.DesktopHeroTrailerClock
import kotlinx.coroutines.Job

/** At most this many trailer players are alive at once: the previous, the current and the next reel. */
internal const val ReelMaxDecoders = 3

/**
 * The feed indices that keep a player once a move has settled on [index]: the current reel first
 * (it starts first), then the next, then the previous. Players for every other reel are released.
 */
internal fun reelSlotWindow(index: Int, count: Int): List<Int> =
    listOf(index, index + 1, index - 1).filter { it in 0 until count }.take(ReelMaxDecoders)

/**
 * One reel's player. The current reel plays. A neighbour is opened muted, played until its first
 * frame is up, then held paused at the start ([primed]), so reaching it shows the picture at once and
 * it starts as soon as the move settles. A reel the feed left keeps its last frame, held paused.
 * Each slot has its own [clock], so the bar and keys always act on the reel on screen.
 */
@Stable
internal class ReelSlot(val tmdbId: Int, val reel: PreparedReel) {
    var attempt by mutableStateOf<DesktopHeroTrailerAttempt?>(null)

    /** The player shows a frame. */
    var ready by mutableStateOf(false)

    /** No trailer could start (or it failed while playing). */
    var blocked by mutableStateOf(false)

    /** Held paused: a neighbour waiting to be reached, or a reel the feed moved away from. */
    var primed by mutableStateOf(false)

    /** Played to the end: a fresh player replaces it once it's a neighbour, so going back replays it. */
    var ended by mutableStateOf(false)

    val clock = DesktopHeroTrailerClock()

    /** The trailer was recorded as seen (once it played as the current reel). */
    var seen = false

    /** When the move to this reel settled, for the settle-to-picture log. */
    var settledAtMs: Long? = null

    internal var job: Job? = null

    /** Back to the opening frame (the player clamps and ignores this before it knows the length). */
    fun rewind() {
        clock.seeker?.invoke(0L)
    }
}
