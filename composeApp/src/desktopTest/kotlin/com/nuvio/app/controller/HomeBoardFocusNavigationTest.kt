package com.nuvio.app.controller

import androidx.compose.ui.geometry.Rect
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-69: Home's board (the featured View details button beside a Resume tile over Up next
 * rows) with arrow keys. Bounds are the ones the real window reported.
 */
class HomeBoardFocusNavigationTest {
    private val registered = mutableListOf<String>()

    private fun node(
        id: String,
        bounds: Rect,
        group: String?,
        successorKey: String? = null,
    ): ControllerFocusNode = ControllerFocusNode(
        id = id,
        zone = ControllerFocusZone.Content,
        groupKey = group,
        boundsInRoot = bounds,
        unclippedBoundsInRoot = bounds,
        successorKey = successorKey,
    ).also {
        ControllerFocusEngine.upsertNode(it)
        registered += id
    }

    private fun board() {
        node("hero_a", Rect(142f, 1283f, 476f, 1386f), "home_board", successorKey = "hero")
        node("resume", Rect(2623f, 263f, 3405f, 779f), "home_board")
        node("up_mobland", Rect(2701f, 1040f, 3484f, 1140f), "home_board")
        node("up_dexter", Rect(2701f, 1167f, 3484f, 1267f), "home_board")
        // Level with View details: grouping by height alone put the two in one band.
        node("up_lastofus", Rect(2701f, 1294f, 3484f, 1394f), "home_board")
        // Clipped by the Up next list's edge.
        node("up_innocent", Rect(2701f, 1408f, 3484f, 1419f), "home_board")
        listOf(76f, 822f, 1568f, 2314f).forEachIndexed { index, left ->
            node("cw_$index", Rect(left, 1635f, left + 708f, 2022f), "shelf_1")
        }
    }

    private fun press(direction: ControllerDirection) {
        assertTrue(ControllerFocusEngine.handleEvent(ControllerEvent.Navigate(direction)))
    }

    private val focused get() = ControllerFocusEngine.focusedNodeId.value

    @AfterTest
    fun tearDown() {
        registered.forEach { ControllerFocusEngine.removeNode(it) }
        ControllerFocusEngine.clearFocus()
    }

    @Test
    fun downFromViewDetailsGoesToTheRowBelowNotAnUpNextRow() {
        board()
        ControllerFocusEngine.requestFocus("hero_a", triggerScroll = false)
        press(ControllerDirection.Down)
        assertEquals("cw_0", focused)
        press(ControllerDirection.Up)
        assertEquals("hero_a", focused)
    }

    @Test
    fun upAndDownMoveThroughTheStackedSideColumn() {
        board()
        ControllerFocusEngine.requestFocus("resume", triggerScroll = false)
        press(ControllerDirection.Down)
        assertEquals("up_mobland", focused)
        press(ControllerDirection.Down)
        assertEquals("up_dexter", focused)
        press(ControllerDirection.Down)
        assertEquals("up_lastofus", focused)
        press(ControllerDirection.Down)
        assertEquals("up_innocent", focused)
        press(ControllerDirection.Up)
        assertEquals("up_lastofus", focused)
    }

    @Test
    fun theNextSlidesButtonTakesFocusFromTheLeavingOne() {
        board()
        ControllerFocusEngine.requestFocus("hero_a", triggerScroll = false)
        ControllerFocusEngine.removeNode("hero_a")
        registered -= "hero_a"
        node("hero_b", Rect(142f, 1283f, 476f, 1386f), "home_board", successorKey = "hero")
        assertEquals("hero_b", focused)
    }
}
