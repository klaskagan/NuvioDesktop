package com.nuvio.app.features.player

import com.nuvio.app.features.watchprogress.WatchProgressEntry
import com.nuvio.app.features.watchprogress.WatchProgressUiState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

/**
 * The player rebuilds its controls state on every playback tick (4 a second), so the lookups it
 * makes for each subtitle and episode must stay cheap. They used to sort the language table,
 * compile a Regex, scan every language option and regroup the whole watch history per call,
 * which kept the desktop UI thread at 50 to 75 % of a core during playback.
 */
class PlayerTickLookupCostTest {

    @Test
    fun languageLabelLookupMatchesTheLinearScanForEveryOptionAndAlias() {
        val inputs = AvailableLanguageOptions.map { it.code } + listOf(
            "eng", "en_US", "English", "english sdh", "pt-BR", "Portuguese (Brazil)", "pob",
            "spa", "Spanish (Latin America)", "es-419", "fre", "ger", "chi", "zh-Hant", "und", "", "xx-yy",
        )
        inputs.forEach { input ->
            val normalized = normalizeLanguageCode(input)
            val expected = normalized?.let { code ->
                AvailableLanguageOptions.firstOrNull { normalizeLanguageCode(it.code) == code }?.labelRes
            }
            assertEquals(expected, languageLabelResForCode(input), "label for \"$input\"")
        }
    }

    @Test
    fun longestLanguageNameStillWinsInsideALongerTitle() {
        assertEquals("en", normalizeLanguageCode("Full English"))
        assertEquals("pt-br", normalizeLanguageCode("Portuguese - Brazilian"))
        assertEquals("es-419", normalizeLanguageCode("Spanish   Latino"))
    }

    @Test
    fun watchProgressByVideoIdIsComputedOncePerState() {
        val state = WatchProgressUiState(
            entries = listOf(
                WatchProgressEntry(
                    contentType = "series",
                    parentMetaId = "tt1",
                    parentMetaType = "series",
                    videoId = "tt1:1:1",
                    title = "Show",
                    lastPositionMs = 1_000L,
                    durationMs = 10_000L,
                    lastUpdatedEpochMs = 1L,
                ),
            ),
        )

        assertSame(state.byVideoId, state.byVideoId)
        assertEquals(setOf("tt1:1:1"), state.byVideoId.keys)
    }
}
