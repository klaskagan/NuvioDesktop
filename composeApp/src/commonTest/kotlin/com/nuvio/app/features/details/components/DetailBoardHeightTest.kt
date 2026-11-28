package com.nuvio.app.features.details.components

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

class DetailBoardHeightTest {
    @Test
    fun collapsedBoardIsHomesBoardHeight() {
        assertEquals(540.dp, detailBoardHeight(1000.dp, expanded = false))
        assertEquals(430.dp, detailBoardHeight(700.dp, expanded = false))
        assertEquals(DetailBoardHeight, detailBoardHeight(Dp.Unspecified, expanded = false))
    }

    @Test
    fun expandedBoardGrowsToHomesExpandedHeight() {
        assertEquals(850.dp, detailBoardHeight(1000.dp, expanded = true))
    }

    @Test
    fun clipTimesReadAsMinutesAndSeconds() {
        assertEquals("0:41", trailerClockTime(41_900))
        assertEquals("2:24", trailerClockTime(144_000))
        assertEquals("1:02:05", trailerClockTime(3_725_000))
    }

    @Test
    fun expandedBoardNeverShrinksBelowTheCollapsedHeight() {
        assertEquals(430.dp, detailBoardHeight(500.dp, expanded = true))
        assertEquals(DetailBoardHeight, detailBoardHeight(Dp.Unspecified, expanded = true))
    }
}
