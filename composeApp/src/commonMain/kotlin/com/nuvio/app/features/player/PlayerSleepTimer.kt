package com.nuvio.app.features.player

/**
 * The player's sleep timer (Player design · Settings → Sleep timer, Moments → Sleep timer · running
 * out). Session only, never saved. A minutes timer runs on the wall clock, so it also ends while
 * paused. End of this episode ends where the Up next card would appear (or at the end of the file),
 * measured on the playback position.
 */
enum class PlayerSleepTimerOption(val key: String, val minutes: Int) {
    Off("off", 0),
    EndOfEpisode("end", 0),
    Minutes15("15", 15),
    Minutes30("30", 30),
    Minutes45("45", 45),
    Minutes60("60", 60),
    Minutes90("90", 90),
    ;

    /** The option the sleep timer key moves to, back to Off after 90 min. */
    fun next(): PlayerSleepTimerOption = entries[(ordinal + 1) % entries.size]
}

enum class PlayerSleepTimerPhase(val key: String) {
    Off("off"),
    Running("running"),

    /** The last [SLEEP_TIMER_FADE_MS]: the picture dims, the sound fades, the card counts down. */
    Ending("ending"),

    /** The timer ran out and paused playback. The card offers Resume. */
    Paused("paused"),
}

const val SLEEP_TIMER_FADE_MS = 30_000L
const val SLEEP_TIMER_EXTEND_MS = 15 * 60_000L

data class PlayerSleepTimer(
    val option: PlayerSleepTimerOption = PlayerSleepTimerOption.Off,
    /** Wall clock end of a minutes timer, 0 otherwise. */
    val endsAtEpochMs: Long = 0L,
    /** The timer ran out and paused playback. */
    val fired: Boolean = false,
) {
    val active: Boolean get() = option != PlayerSleepTimerOption.Off

    /**
     * Time left, or null when off. [endPositionMs] is where End of this episode ends, null while
     * the length is not known yet.
     */
    fun remainingMs(nowEpochMs: Long, positionMs: Long, endPositionMs: Long?): Long? = when (option) {
        PlayerSleepTimerOption.Off -> null
        PlayerSleepTimerOption.EndOfEpisode -> endPositionMs?.let { (it - positionMs).coerceAtLeast(0L) }
        else -> (endsAtEpochMs - nowEpochMs).coerceAtLeast(0L)
    }

    fun phase(remainingMs: Long?): PlayerSleepTimerPhase = when {
        fired -> PlayerSleepTimerPhase.Paused
        !active || remainingMs == null -> if (active) PlayerSleepTimerPhase.Running else PlayerSleepTimerPhase.Off
        remainingMs <= SLEEP_TIMER_FADE_MS -> PlayerSleepTimerPhase.Ending
        else -> PlayerSleepTimerPhase.Running
    }

    companion object {
        fun start(option: PlayerSleepTimerOption, nowEpochMs: Long): PlayerSleepTimer = PlayerSleepTimer(
            option = option,
            endsAtEpochMs = if (option.minutes > 0) nowEpochMs + option.minutes * 60_000L else 0L,
        )

        /** +15 min on the running-out card: a fresh 15 minute timer, whatever ran before. */
        fun extended(nowEpochMs: Long): PlayerSleepTimer = PlayerSleepTimer(
            option = PlayerSleepTimerOption.Minutes15,
            endsAtEpochMs = nowEpochMs + SLEEP_TIMER_EXTEND_MS,
        )
    }
}

/**
 * Where End of this episode ends: the first position at which [showsUpNextAt] is true (the Up next
 * card, so autoplay never starts the next one), found by bisection, or the end of the file when
 * there is no next episode or the card never shows. Null while the length is unknown.
 */
fun sleepTimerEpisodeEndMs(
    durationMs: Long,
    hasNextEpisode: Boolean,
    showsUpNextAt: (positionMs: Long) -> Boolean,
): Long? {
    if (durationMs <= 0L) return null
    if (!hasNextEpisode || !showsUpNextAt(durationMs)) return durationMs
    var low = 0L
    var high = durationMs
    while (high - low > 500L) {
        val middle = low + (high - low) / 2
        if (showsUpNextAt(middle)) high = middle else low = middle
    }
    return high
}

/**
 * "Still watching?": whether the episode that just reached its end makes [episodesWithoutInput]
 * in a row with no input, and the next one should wait for the card instead of starting.
 * [askAfterEpisodes] 0 never asks.
 */
fun shouldAskStillWatching(episodesWithoutInput: Int, askAfterEpisodes: Int): Boolean =
    askAfterEpisodes > 0 && episodesWithoutInput >= askAfterEpisodes

/** [episodesWithoutInput] after [episode] reaches its end: one more, unless it was the last one counted. */
fun countEpisodeWithoutInput(episodesWithoutInput: Int, lastCounted: String?, episode: String): Int =
    if (episode == lastCounted) episodesWithoutInput else episodesWithoutInput + 1

/**
 * Tells when a fired sleep timer's pause was undone by other means (NUVIO-BUG-110). The pause
 * takes a moment to reach the engine, and a timer that fires during a seek sees the seek's own
 * buffering and restart, which the engine may play through. So a resume counts only after the
 * engine settled into the pause (paused and not loading). Until then, playing means the pause was
 * missed and is applied again.
 */
internal class FiredSleepTimerResumeWatcher {
    enum class Step { Wait, PauseAgain, Resumed }

    private var settledPause = false

    /** After a moment the pause counts as settled even if the engine still reports loading. */
    fun settle() {
        settledPause = true
    }

    fun next(isPlaying: Boolean, isLoading: Boolean): Step {
        if (!settledPause) {
            if (!isPlaying && !isLoading) settledPause = true
            return if (isPlaying) Step.PauseAgain else Step.Wait
        }
        return if (isPlaying) Step.Resumed else Step.Wait
    }
}
