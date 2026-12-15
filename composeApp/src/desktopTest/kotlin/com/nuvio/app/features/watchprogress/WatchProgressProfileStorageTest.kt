package com.nuvio.app.features.watchprogress

import com.nuvio.app.core.storage.DesktopStorage
import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties
import kotlin.io.path.isRegularFile
import kotlin.io.path.name
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-145: saving one profile's watch progress writes only that profile's file, and the move
 * from the single shared file loses nothing and is safe to run twice. Uses the real desktop
 * WatchProgressStorage in the isolated test home. Store saves run on a background writer
 * (NUVIO-BUG-135), so the test flushes before it looks at a file on disk, and after it writes the
 * shared file the way an older build's own process would.
 */
class WatchProgressProfileStorageTest {
    private fun entry(i: Int) = WatchProgressEntry(
        contentType = "series",
        parentMetaId = "tt${1_000_000 + i / 10}",
        parentMetaType = "series",
        videoId = "tt${1_000_000 + i / 10}:${1 + i % 3}:${1 + i % 10}",
        title = "Some Show Title $i",
        poster = "https://image.example/w500/abcdefghijklmnopqrstuv$i.jpg",
        background = "https://image.example/original/abcdefghijklmnopqrstuv$i.jpg",
        seasonNumber = 1 + i % 3,
        episodeNumber = 1 + i % 10,
        episodeTitle = "Episode title number $i",
        lastPositionMs = 1_234_000L + i,
        durationMs = 2_700_000L,
        lastUpdatedEpochMs = 1_765_000_000_000L + i,
        lastStreamTitle = "Some.Show.S01E01.1080p.WEB-DL.DDP5.1.H.264-GROUP",
    )

    private fun payload(count: Int, cursor: Long = 0L) = WatchProgressCodec.encodePayload(
        entries = (0 until count).map(::entry),
        lastSuccessfulPushEpochMs = 0L,
        deltaCursorEventId = cursor,
        deltaInitialized = true,
    )

    private data class FileState(val size: Long, val modifiedNanos: Long)

    private fun storeFiles(): Map<Path, FileState> = Files.list(DesktopStorage.rootDir).use { files ->
        files.filter { it.isRegularFile() && it.name.endsWith(".properties") }
            .toList()
            .associateWith { path ->
                FileState(Files.size(path), Files.getLastModifiedTime(path).to(java.util.concurrent.TimeUnit.NANOSECONDS))
            }
    }

    private fun keysOnDisk(path: Path): Set<String> =
        Properties().apply { Files.newInputStream(path).use(::load) }.stringPropertyNames()

    @Test
    fun savingOneProfile_writesOnlyThatProfilesProgress() {
        val profiles = listOf(71, 72, 73)
        profiles.forEach { WatchProgressStorage.savePayload(it, payload(2_000)) }
        DesktopStorage.flush()
        val before = storeFiles()

        // A longer value than before, so a rewrite shows in the file size on any file clock.
        val start = System.nanoTime()
        WatchProgressStorage.savePayload(71, payload(2_000, cursor = 123_456_789L))
        val saveMs = (System.nanoTime() - start) / 1_000_000.0
        DesktopStorage.flush()

        val written = storeFiles().filter { (path, state) -> before[path] != state }
        val bytesWritten = written.values.sumOf(FileState::size)
        println(
            "WatchProgressProfileStorageTest entriesPerProfile=2000 profiles=${profiles.size} " +
                "bytesWrittenPerSave=$bytesWritten saveMs=${"%.1f".format(saveMs)} files=${written.keys.map { it.name }}",
        )
        assertTrue(written.isNotEmpty(), "the save wrote no file")
        written.keys.forEach { path ->
            val otherProfiles = keysOnDisk(path).intersect(setOf("watch_progress_72", "watch_progress_73"))
            assertTrue(otherProfiles.isEmpty(), "saving profile 71 rewrote $otherProfiles in ${path.name}")
        }
        assertEquals(payload(2_000, cursor = 123_456_789L), WatchProgressStorage.loadPayload(71))
        assertEquals(payload(2_000), WatchProgressStorage.loadPayload(72))
    }

    @Test
    fun progressInTheSharedFile_movesToTheProfileFileWithoutLoss_andTwiceIsSafe() {
        val shared = DesktopStorage.store("nuvio_watch_progress")
        shared.putString("watch_progress_74", payload(3))
        shared.putString("watch_progress_75", payload(4))
        DesktopStorage.flush()

        assertEquals(payload(3), WatchProgressStorage.loadPayload(74))
        DesktopStorage.flush()
        val profileFile = DesktopStorage.rootDir.resolve("nuvio_watch_progress_74.properties")
        assertTrue(Files.exists(profileFile), "profile 74 has no file of its own after the move")
        assertEquals(payload(3), DesktopStorage.Store(profileFile).getString("watch_progress_74"))
        assertEquals(payload(3), shared.getString("watch_progress_74"), "the shared copy is kept")

        // Running the move again changes nothing.
        assertEquals(payload(3), WatchProgressStorage.loadPayload(74))

        // After a save the profile's own file wins, and the other profile still moves on its own load.
        WatchProgressStorage.savePayload(74, payload(5))
        assertEquals(payload(5), WatchProgressStorage.loadPayload(74))
        assertEquals(payload(4), WatchProgressStorage.loadPayload(75))
    }

    @Test
    fun progressAnOlderBuildSavesAfterTheMove_isMergedIn() {
        val shared = DesktopStorage.store("nuvio_watch_progress")
        fun at(i: Int, updated: Long) = entry(i).copy(lastUpdatedEpochMs = updated)
        fun stored(vararg entries: WatchProgressEntry, dirty: Set<String> = emptySet()) =
            WatchProgressCodec.encodePayload(
                entries = entries.toList(),
                lastSuccessfulPushEpochMs = 0L,
                deltaCursorEventId = 9L,
                deltaInitialized = true,
                dirtyProgressKeys = dirty,
            )
        shared.putString("watch_progress_76", stored(at(1, 100L)))
        DesktopStorage.flush()
        WatchProgressStorage.loadPayload(76)
        // This build saves newer progress for title 1 and a new title 2.
        WatchProgressStorage.savePayload(76, stored(at(1, 500L), at(2, 200L)))
        // An older build on the same data folder then saves title 1 (older) and a new title 3.
        val olderBuildValue = stored(at(1, 300L), at(3, 400L), dirty = setOf(at(3, 400L).resolvedProgressKey()))
        shared.putString("watch_progress_76", olderBuildValue)
        DesktopStorage.flush()

        val mergedValue = WatchProgressStorage.loadPayload(76).orEmpty()
        val merged = WatchProgressCodec.decodePayload(mergedValue)

        assertEquals(
            mapOf(at(1, 0L).resolvedProgressKey() to 500L, at(2, 0L).resolvedProgressKey() to 200L, at(3, 0L).resolvedProgressKey() to 400L),
            merged.entries.associate { it.resolvedProgressKey() to it.lastUpdatedEpochMs },
        )
        assertEquals(setOf(at(3, 400L).resolvedProgressKey()), merged.dirtyProgressKeys)
        assertEquals(false, merged.deltaInitialized, "either side may lack changes: the next refresh pulls in full")
        assertEquals(olderBuildValue, shared.getString("watch_progress_76"), "the shared copy is kept")

        // Loading again merges nothing new, and a later save of this build wins.
        assertEquals(mergedValue, WatchProgressStorage.loadPayload(76))
        WatchProgressStorage.savePayload(76, stored(at(1, 900L)))
        assertEquals(stored(at(1, 900L)), WatchProgressStorage.loadPayload(76))
    }
}
