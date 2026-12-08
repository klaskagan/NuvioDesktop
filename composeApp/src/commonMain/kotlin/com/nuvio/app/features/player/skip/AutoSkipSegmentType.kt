package com.nuvio.app.features.player.skip

enum class AutoSkipSegmentType(val storedValue: String) {
    INTRO("intro"),
    RECAP("recap"),
    OUTRO("outro"),
    MOVIE_CREDITS("movie-credits");

    companion object {
        fun fromStoredValue(value: String): AutoSkipSegmentType? =
            entries.firstOrNull { it.storedValue == value }

        fun fromSkipIntervalType(type: String): AutoSkipSegmentType? = when (type.trim().lowercase()) {
            "op", "opening", "mixed-op", "intro" -> INTRO
            "recap" -> RECAP
            "ed", "ending", "mixed-ed", "outro", "credits" -> OUTRO
            "movie-credits" -> MOVIE_CREDITS
            else -> null
        }
    }
}

internal fun SkipInterval.autoSkipKey(): String =
    "$provider:$type:$startTime:$endTime"

internal fun List<SkipInterval>.autoSkipKeysCompletedBy(positionMs: Long): Set<String> {
    if (positionMs <= 0L) return emptySet()
    return asSequence()
        .filter { interval -> interval.endTime * 1000.0 <= positionMs.toDouble() }
        .mapTo(linkedSetOf()) { interval -> interval.autoSkipKey() }
}

internal fun SkipInterval.shouldAutoSkip(selectedTypes: Set<AutoSkipSegmentType>): Boolean =
    startTime.isFinite() && endTime.isFinite() && startTime >= 0 && endTime > startTime &&
        AutoSkipSegmentType.fromSkipIntervalType(type) in selectedTypes

/**
 * Whether auto-skip is going to jump past this segment. The jump and the Skip button both read
 * it, so a segment about to be skipped never shows its button first (it flashed for the frames
 * before the jump). False once the segment was skipped or the user seeked into it, so seeking
 * back into a skipped intro shows the button.
 */
internal fun SkipInterval.autoSkipPending(
    autoSkipEnabled: Boolean,
    selectedTypes: Set<AutoSkipSegmentType>,
    skippedIntervals: Set<SkipInterval>,
    skippedKeys: Set<String>,
): Boolean = autoSkipEnabled && shouldAutoSkip(selectedTypes) &&
    this !in skippedIntervals && autoSkipKey() !in skippedKeys

/**
 * Whether this segment's Skip button stays hidden: auto-skip is about to jump past it
 * ([autoSkipPending]), or that jump is landing ([landing], the segments the last auto-skip seek
 * covered, whose stale positions still arrive for a moment), or playback is still at 0:00 waiting
 * for its first seek to [startSeekPendingToMs] past this segment (a start moved past the recap and
 * intro, or a resume: the segment counts as done, but its button showed until the seek landed),
 * or playback stands in the segment's last second after it was skipped ([skippedKeys]): a start
 * moved to an intro's end lands a millisecond short of it (81.999 s for an 82 s end, WandaVision
 * S1 E9), which showed "Skip Intro" until the position crept past the end.
 */
internal fun SkipInterval.hidesSkipPrompt(
    autoSkipPending: Boolean,
    landing: Set<SkipInterval>,
    startSeekPendingToMs: Long = 0L,
    positionMs: Long = -1L,
    skippedKeys: Set<String> = emptySet(),
): Boolean = autoSkipPending || this in landing ||
    (startSeekPendingToMs > 0L && endTime * 1000.0 <= startSeekPendingToMs + START_SEEK_TOLERANCE_MS) ||
    (positionMs >= 0L && autoSkipKey() in skippedKeys && positionMs >= endTime * 1000.0 - START_SEEK_TOLERANCE_MS)

private const val START_SEEK_TOLERANCE_MS = 1_000.0

internal fun List<SkipInterval>.intervalsAtSeekPositions(fromMs: Long, toMs: Long): List<SkipInterval> =
    filter { interval ->
        AutoSkipSegmentType.fromSkipIntervalType(interval.type) != null &&
            listOf(fromMs, toMs).any { position ->
                val seconds = position / 1000.0
                seconds >= interval.startTime && seconds < interval.endTime
            }
    }

/** Where playback lands after the opening auto-skips, and the segments that jump covers. */
internal data class AutoSkipLanding(val positionMs: Long, val skipped: List<SkipInterval>)

private val OPENING_SEGMENT_TYPES = setOf(AutoSkipSegmentType.INTRO, AutoSkipSegmentType.RECAP)

/** A recap and an intro this close together are skipped as one: the seconds between are a studio card. */
private const val OPENING_SKIP_CHAIN_GAP_MS = 5_000L

/**
 * From 0:00 the first segment may begin this much later: what plays before it is a studio or
 * network logo (From S1 E2: the recap is marked from 0:07). Wider than the gap between segments,
 * which is more likely to hold a real shot.
 */
private const val OPENING_SKIP_START_LEAD_IN_MS = 10_000L

/**
 * A recap followed by an intro (or the reverse) used to be two jumps with a few seconds of
 * playback and a rebuffer between them. This follows the chain from [positionMs] and returns the
 * one position past every selected opening segment that is in reach, or null when none is.
 */
internal fun List<SkipInterval>.openingAutoSkipLanding(
    positionMs: Long,
    selectedTypes: Set<AutoSkipSegmentType>,
    durationMs: Long = 0L,
    skippedKeys: Set<String> = emptySet(),
): AutoSkipLanding? {
    var position = positionMs
    val skipped = mutableListOf<SkipInterval>()
    while (true) {
        val reachMs = if (position == 0L && skipped.isEmpty()) OPENING_SKIP_START_LEAD_IN_MS else OPENING_SKIP_CHAIN_GAP_MS
        val next = firstOrNull { interval ->
            interval !in skipped &&
                interval.autoSkipKey() !in skippedKeys &&
                AutoSkipSegmentType.fromSkipIntervalType(interval.type) in OPENING_SEGMENT_TYPES &&
                interval.shouldAutoSkip(selectedTypes) &&
                position >= (interval.startTime * 1000.0).toLong() - reachMs &&
                position < (interval.endTime * 1000.0).toLong()
        } ?: break
        val targetMs = next.internalSkipAction(this, durationMs)?.targetMs ?: break
        if (targetMs <= position) break
        skipped += next
        position = targetMs
    }
    return if (skipped.isEmpty()) null else AutoSkipLanding(position, skipped)
}
