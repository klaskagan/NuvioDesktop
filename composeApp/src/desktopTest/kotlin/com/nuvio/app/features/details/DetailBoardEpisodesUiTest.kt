package com.nuvio.app.features.details

import androidx.compose.ui.test.*
import com.nuvio.app.AppEnvironment
import com.nuvio.app.features.player.PlayerSettingsRepository
import com.nuvio.app.features.streams.StreamAutoPlayPolicy
import com.nuvio.app.features.streams.StreamsEmptyStateReason
import com.nuvio.app.features.streams.StreamsRepository
import com.nuvio.app.features.watched.WatchedRepository
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/** The board's Episodes tab: season pills, the Row / List switch, and an episode click's Quick pick. */
@OptIn(ExperimentalTestApi::class)
class DetailBoardEpisodesUiTest {
    private val fixture = MetaDetails(
        "board-episodes-fixture",
        "series",
        "Board episodes fixture",
        videos = listOf(
            MetaVideo("board-episodes-fixture:1:1", "First episode", "2024-03-01", season = 1, episode = 1),
            MetaVideo("board-episodes-fixture:1:2", "Second episode", "2024-03-08", season = 1, episode = 2),
            MetaVideo("board-episodes-fixture:2:1", "Second season premiere", "2025-03-01", season = 2, episode = 1),
            MetaVideo("board-episodes-fixture:0:1", "A special", "2024-12-24", season = 0, episode = 1),
        ),
    )

    @Test
    fun seasonPillsSwitchSeasonsAndAnEpisodeFollowsTheResumeRules() = runDesktopComposeUiTest(width = 1360, height = 900) {
        check(System.getProperty("nuvio.test.isolatedHome") == "true")
        MetaScreenSettingsRepository.ensureLoaded()
        PlayerSettingsRepository.ensureLoaded()
        val previousStyle = MetaScreenSettingsRepository.uiState.value.episodeCardStyle
        MetaDetailsRepository.clear()
        seedDetails(fixture)
        val played = mutableListOf<String>()
        val chosen = mutableListOf<String>()
        try {
            runOnIdle { MetaScreenSettingsRepository.setEpisodeCardStyle(MetaEpisodeCardStyle.Horizontal) }
            setContent {
                AppEnvironment {
                    MetaDetailsScreen(
                        "series",
                        fixture.id,
                        onBack = {},
                        onPlay = { _, videoId, _, _, _, _, _, _, _, _, _, _, _, _ -> played += videoId },
                        onPlayManually = { _, videoId, _, _, _, _, _, _, _, _, _, _, _, _ -> chosen += videoId },
                    )
                }
            }
            waitUntil(timeoutMillis = 10_000) { WatchedRepository.uiState.value.isLoaded }
            mainClock.advanceTimeBy(1_000)
            waitForIdle()

            // Pills in place of the old "Seasons" heading; Specials goes last.
            onNodeWithText("Seasons").assertDoesNotExist()
            val s1 = onNodeWithTag("detail_board_season_1").getUnclippedBoundsInRoot()
            val specials = onNodeWithTag("detail_board_season_0").getUnclippedBoundsInRoot()
            assertTrue(specials.left > s1.left)
            onNodeWithText("  0/2", useUnmergedTree = true).assertExists()

            onNodeWithTag("detail_board_season_2").performClick()
            waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Second season premiere").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("detail_board_season_1").performClick()
            waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Second episode").fetchSemanticsNodes().isNotEmpty() }

            // Row cards (Series board frame): the title sits under the still, not over it.
            val still = onNodeWithTag("detail_board_episode_still_board-episodes-fixture:1:2", useUnmergedTree = true).getUnclippedBoundsInRoot()
            val rowTitle = onNodeWithText("Second episode", useUnmergedTree = true).getUnclippedBoundsInRoot()
            assertTrue(rowTitle.top >= still.bottom, "title $rowTitle should sit under the still $still")
            onNodeWithText("S1 E2", useUnmergedTree = true).assertExists()

            // Row / List switches the card style.
            onNodeWithTag("detail_board_card_style_List").performClick()
            waitForIdle()
            assertEquals(MetaEpisodeCardStyle.List, MetaScreenSettingsRepository.uiState.value.episodeCardStyle)

            // List rows (Episodes as a list frame): "2 · Title" and a round watched button that marks it.
            onNodeWithText("2 · Second episode", useUnmergedTree = true).assertExists()
            // Flips the episode's watched state, then flips it back so the shared test profile is unchanged.
            val watchedBefore = { WatchedRepository.uiState.value.watchedKeys.count { it.contains("board-episodes-fixture") } }
            val before = watchedBefore()
            onNodeWithTag("detail_board_episode_watched_board-episodes-fixture:1:2", useUnmergedTree = true).performClick()
            waitUntil(timeoutMillis = 5_000) { watchedBefore() != before }
            onNodeWithTag("detail_board_episode_watched_board-episodes-fixture:1:2", useUnmergedTree = true).performClick()
            waitUntil(timeoutMillis = 5_000) { watchedBefore() == before }

            // An episode click: autoplay on plays it; off opens Quick pick beside the card.
            onAllNodesWithText("Second episode", substring = true)[0].performClick()
            waitForIdle()
            if (StreamAutoPlayPolicy.isEffectivelyEnabled(PlayerSettingsRepository.uiState.value)) {
                assertEquals(1, played.size)
            } else {
                onNodeWithTag("stream_quick_pick").assertExists()
                onNodeWithText("S1 E2 · Second episode", substring = true, useUnmergedTree = true).assertExists()
                assertTrue(played.isEmpty())
                val episode2 = StreamsRepository.requestToken("series", "board-episodes-fixture:1:2", 1, 2, manualSelection = true)
                waitUntil(timeoutMillis = 5_000) {
                    StreamsRepository.uiState.value.let { state ->
                        state.requestToken == episode2 && !state.isAnyLoading && state.groups.none { it.isLoading }
                    }
                }
                waitForIdle()
                if (StreamsRepository.uiState.value.emptyStateReason in setOf(
                        StreamsEmptyStateReason.NoAddonsInstalled,
                        StreamsEmptyStateReason.NoCompatibleAddons,
                    )
                ) {
                    // No addon can serve streams: the panel says so and offers no dead-end "All sources" (NUVIO-BUG-68).
                    onNodeWithTag("stream_quick_pick_no_addon").assertExists()
                    onNodeWithText("No stream addon available", substring = true, useUnmergedTree = true).assertExists()
                    onNodeWithTag("stream_quick_pick_all").assertDoesNotExist()
                    onNodeWithTag("stream_quick_pick_close").performClick()
                    waitForIdle()
                    assertTrue(chosen.isEmpty())
                } else {
                    onNodeWithTag("stream_quick_pick_all").performClick()
                    waitForIdle()
                    assertEquals(listOf("board-episodes-fixture:1:2"), chosen)
                }
                // The panel fades out holding episode 2's request. It once re-fetched the primary
                // episode (S1 E1) into the shared results, so "All sources" listed E1's files.
                mainClock.advanceTimeBy(1_000)
                waitForIdle()
                val tokenOf = { videoId: String, episode: Int ->
                    StreamsRepository.requestToken("series", videoId, 1, episode, manualSelection = true)
                }
                assertTrue(
                    StreamsRepository.uiState.value.requestToken != tokenOf("board-episodes-fixture:1:1", 1),
                    "the fade-out must not load the primary episode",
                )
            }
        } finally {
            MetaScreenSettingsRepository.setEpisodeCardStyle(previousStyle)
            MetaDetailsRepository.clear()
        }
    }

    private fun seedDetails(meta: MetaDetails) {
        val field = MetaDetailsRepository.javaClass.getDeclaredField("cachedMetaByRequestKey").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val cache = field.get(MetaDetailsRepository) as MutableMap<String, Any>
        val constructor = Class.forName("com.nuvio.app.features.details.MetaDetailsRepository\$CachedMetaEntry")
            .declaredConstructors.first { it.parameterCount == 3 }.apply { isAccessible = true }
        cache["${meta.type}:${meta.id}"] = constructor.newInstance(meta, null, null)
    }
}
