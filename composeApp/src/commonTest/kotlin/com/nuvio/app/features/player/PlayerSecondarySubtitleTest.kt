package com.nuvio.app.features.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlayerSecondarySubtitleTest {
    private val tracks = listOf(
        SubtitleTrack(index = 0, id = "3", label = "English", language = "en"),
        SubtitleTrack(index = 1, id = "4", label = "Russian · Forced", language = "ru", isForced = true),
        SubtitleTrack(index = 2, id = "5", label = "Russian · Full", language = "ru"),
    )

    @Test
    fun `second subtitle finds its track by id after the list changes`() {
        val choice = SecondarySubtitleChoice.BuiltIn(trackId = "5", language = "ru", label = "Russian · Full", isForced = false)
        assertEquals(2, choice.resolve(tracks)?.index)
        // A new source lists the same track at another position and id.
        val moved = listOf(
            SubtitleTrack(index = 0, id = "2", label = "Russian · Full", language = "ru"),
            SubtitleTrack(index = 1, id = "3", label = "English", language = "en"),
        )
        assertEquals(0, choice.resolve(moved)?.index)
    }

    @Test
    fun `second subtitle without its language resolves to nothing`() {
        val choice = SecondarySubtitleChoice.BuiltIn(trackId = "9", language = "ja", label = "Japanese", isForced = false)
        assertNull(choice.resolve(tracks))
        assertNull(choice.resolve(emptyList()))
    }

    @Test
    fun `quality switch keeps only the main subtitle selected`() {
        val trackList = """
            [
              {"id":1,"type":"video","selected":true},
              {"id":3,"type":"sub","lang":"eng","title":"English","selected":true,"main-selection":0,"forced":false},
              {"id":5,"type":"sub","lang":"rus","title":"Russian","selected":true,"main-selection":1,"forced":false}
            ]
        """.trimIndent()
        val subs = readQualityTracks { name -> if (name == "track-list") trackList else "" }.filter { it.type == "sub" }
        assertEquals(listOf(3), subs.filter { it.selected }.map { it.id })
    }
}
