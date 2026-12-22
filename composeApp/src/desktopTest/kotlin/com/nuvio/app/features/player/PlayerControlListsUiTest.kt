package com.nuvio.app.features.player

import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.streams.AddonStreamGroup
import com.nuvio.app.features.streams.StreamBehaviorHints
import com.nuvio.app.features.streams.StreamItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame

/** NUVIO-BUG-161: a position tick keeps every list of the controls; a changed input rebuilds its list. */
@OptIn(ExperimentalTestApi::class)
class PlayerControlListsUiTest {
    private val streams = (1..3).map {
        StreamItem(name = "Source $it 1080p", url = "https://example.test/$it", addonName = "Addon", addonId = "addon:a",
            behaviorHints = StreamBehaviorHints(videoSize = it * 1_610_612_736L))
    }

    private fun runtime() = PlayerScreenRuntime(PlayerScreenArgs(
        profileId = 1, title = "Lists", sourceUrl = "https://example.test/1", sourceAudioUrl = null,
        sourceHeaders = emptyMap(), sourceResponseHeaders = emptyMap(), streamType = null,
        providerName = "Addon", streamTitle = "Source 1", streamSubtitle = null, initialBingeGroup = null,
        pauseDescription = null, onBack = {}, onOpenInExternalPlayer = null, onOpenExternalUrl = null,
        modifier = Modifier, logo = null, poster = null, background = null, seasonNumber = 1, episodeNumber = 1,
        episodeTitle = null, episodeThumbnail = null, contentType = "series", videoId = "lists:1:1",
        parentMetaId = "lists", parentMetaType = "series", providerAddonId = "addon:a",
        torrentInfoHash = null, torrentFileIdx = null, torrentFilename = null, torrentTrackers = emptyList(),
        initialPositionMs = 0L, initialProgressFraction = null,
    )).apply {
        playerMetaVideos = (0..2).map { season -> MetaVideo(id = "lists:$season:1", title = "Episode", season = season, episode = 1, released = "2026-03-04") }
        sourceStreamsState = sourceStreamsState.copy(groups = listOf(
            AddonStreamGroup(addonName = "Addon", addonId = "addon:a", streams = streams),
            AddonStreamGroup(addonName = "Other", addonId = "addon:b", streams = emptyList()),
        ))
        episodeStreamsRepoState = sourceStreamsState
        subtitleTracks = listOf(SubtitleTrack(0, "3", "", "en"), SubtitleTrack(1, "4", "", null), SubtitleTrack(2, "5", "Full", "ru"))
        addonSubtitles = listOf(AddonSubtitle(id = "s1", url = "https://example.test/s1", language = "lt", display = "Release", addonName = "Subs"))
        selectedSubtitleIndex = 0
        subtitleAutoSyncState = subtitleAutoSyncState.copy(
            capturedPositionMs = 61_000L,
            cues = listOf(SubtitleSyncCue(10_000L, text = "far"), SubtitleSyncCue(60_000L, text = "near")),
        )
    }

    @Test fun positionTicksKeepTheListsAndChangedInputsRebuildThem() = runDesktopComposeUiTest(width = 400, height = 300) {
        val runtime = runtime()
        val seen = mutableListOf<PlayerControlLists>()
        setContent {
            runtime.playbackSnapshot.positionMs
            seen += runtime.rememberPlayerControlLists("All")
        }
        waitForIdle()
        val first = seen.last()

        assertEquals(listOf("", "addon:a", "addon:b"), first.sourceFilters.map { it.id })
        assertEquals(listOf(true, false, false), first.sourceItems.map { it.isCurrent })
        assertEquals(listOf("SIZE 1.5 GB", "SIZE 3.0 GB", "SIZE 4.5 GB"), first.sourceItems.map { it.formattedSize })
        assertEquals(listOf(false, false, false), first.episodeStreamItems.map { it.isCurrent })
        assertEquals(listOf("S0 E1", "S1 E1", "S2 E1"), first.episodeItems.map { it.code })
        assertEquals(listOf("Season 1", "Season 2", "Specials"), first.episodeSeasons.map { it.label })
        assertEquals("Lithuanian", first.addonSubtitles.single().languageLabel)
        assertEquals(setOf("English", "Track 2", "Full", "Lithuanian"), first.subtitles.options.map { it.title }.toSet())
        assertEquals("Release", first.subtitles.options.single { it.kind == "addon" }.metadata)
        assertEquals(listOf("near" to "1:00", "far" to "0:10"), first.autoSyncCues.map { it.text to it.timeLabel })

        for (tick in 1..4) {
            val before = seen.size
            runtime.playbackSnapshot = runtime.playbackSnapshot.copy(positionMs = tick * 250L)
            waitForIdle()
            assertNotSame(before, seen.size, "the tick did not recompose")
        }
        val ticked = seen.last()
        assertSame(first.sourceFilters, ticked.sourceFilters)
        assertSame(first.sourceItems, ticked.sourceItems)
        assertSame(first.episodeItems, ticked.episodeItems)
        assertSame(first.episodeSeasons, ticked.episodeSeasons)
        assertSame(first.episodeStreamFilters, ticked.episodeStreamFilters)
        assertSame(first.episodeStreamItems, ticked.episodeStreamItems)
        assertSame(first.addonSubtitles, ticked.addonSubtitles)
        assertSame(first.subtitles, ticked.subtitles)
        assertSame(first.autoSyncCues, ticked.autoSyncCues)

        runtime.activeSourceUrl = streams[1].url!!
        runtime.activeSourceIdentityKey = streams[1].playerSourceIdentityKey()
        runtime.activeSeasonNumber = 2
        runtime.selectedSubtitleIndex = 2
        waitForIdle()
        assertEquals(listOf(false, true, false), seen.last().sourceItems.map { it.isCurrent })
        assertEquals(listOf(false, false, true), seen.last().episodeItems.map { it.isCurrent })
        assertEquals(listOf(false, true, false), seen.last().episodeSeasons.map { it.isSelected })
        assertEquals("Full", seen.last().subtitles.options.single { it.isSelected }.title)

        runtime.selectedAddonSubtitleId = "s1"
        runtime.sourceStreamsState = runtime.sourceStreamsState.copy(groups = runtime.sourceStreamsState.groups.take(1).map { it.copy(streams = streams.take(1)) })
        waitForIdle()
        assertEquals(1, seen.last().sourceItems.size)
        assertEquals(emptyList(), seen.last().sourceFilters)
        assertEquals(true, seen.last().addonSubtitles.single().isSelected)
        assertEquals("addon", seen.last().subtitles.options.single { it.isSelected }.kind)
    }
}
