package com.nuvio.app.features.streams

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * NUVIO-BUG-170: the Sources sheet worked out the row of every stream again each time another
 * addon's results arrived (0.7 ms per stream, on the UI thread). The cache works out each stream
 * once; the rows shown, their order and the merged duplicates stay what the full rebuild gives.
 */
class StreamRowCacheTest {
    private val qualities = listOf("2160p", "1080p", "720p", "480p")

    private fun stream(i: Int, addon: Int = i % 5, hash: Int = i) = StreamItem(
        name = "Addon $addon\n[RD+] ${qualities[i % 4]} HDR",
        title = "Some.Show.S02E0${i % 9}.${qualities[i % 4]}.WEB-DL.DDP5.1.H.265-GROUP$hash.mkv\n👤 ${i * 7} 💾 ${(i % 40) + 1}.${i % 10} GB",
        infoHash = "%040x".format(hash),
        fileIdx = i % 3,
        addonName = "Addon $addon",
        addonId = "addon-$addon",
    )

    /** What the sheet showed before the cache: every stream worked out again, then merged. */
    private fun fullRebuild(streams: List<StreamItem>) = streams.map(::streamRowInfo).let(::mergeDuplicateStreams)

    @Test
    fun anAddonAnsweringCostsOnlyItsOwnStreams() {
        var computations = 0
        val cache = StreamRowCache { computations++; streamRowInfo(it) }
        val all = (0 until 200).map { stream(it) }
        val shown = mutableListOf<StreamItem>()

        for (answer in 1..10) {
            val added = all.subList((answer - 1) * 20, answer * 20)
            shown += added
            val before = computations
            val rows = cache.rows(shown.toList())
            assertEquals(added.size, computations - before, "answer $answer worked out streams it already had")
            assertEquals(fullRebuild(shown), rows, "answer $answer rows differ from a full rebuild")
        }
        assertEquals(200, computations)
    }

    @Test
    fun duplicatesMergeAndOrderStaysTheSameAsAFullRebuild() {
        val cache = StreamRowCache()
        // Streams 0..9 repeat as the same torrent from another addon, and one stream arrives twice.
        val first = (0 until 10).map { stream(it) }
        val copies = first.map { it.copy(addonName = "Other", addonId = "addon-other") }
        val identical = listOf(first[3], first[3])
        val lists = listOf(first, first + copies, first + copies + identical, copies + first)
        lists.forEach { assertEquals(fullRebuild(it), cache.rows(it)) }
        assertEquals(10, cache.rows(first + copies).size)
        assertEquals(2, cache.rows(first + copies).first().duplicateCount)
    }

    @Test
    fun aChangedStreamIsWorkedOutAgain() {
        var computations = 0
        val cache = StreamRowCache { computations++; streamRowInfo(it) }
        val plain = stream(1)
        val checking = plain.copy(
            debridCacheStatus = StreamDebridCacheStatus(providerId = "realdebrid", providerName = "Real-Debrid", state = StreamDebridCacheState.CHECKING),
        )
        assertEquals(fullRebuild(listOf(checking)), cache.rows(listOf(checking)))
        val cached = checking.copy(debridCacheStatus = checking.debridCacheStatus!!.copy(state = StreamDebridCacheState.CACHED))
        assertEquals(fullRebuild(listOf(cached)), cache.rows(listOf(cached)))
        assertEquals(2, computations)
        cache.rows(listOf(cached))
        assertEquals(2, computations)
    }
}
