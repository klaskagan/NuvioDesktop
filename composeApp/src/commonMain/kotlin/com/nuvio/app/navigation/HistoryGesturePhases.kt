package com.nuvio.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.Flow
import androidx.compose.ui.geometry.Offset
import kotlin.math.abs

internal enum class HistoryGesturePhase { Began, Ended, Cancelled, Unphased, Momentum }

@Composable
internal expect fun PlatformHistoryGesturePhaseObserver(onPhase: (HistoryGesturePhase) -> Unit)

// An injected phase stream also lets UI tests exercise finger contact without native hardware.
internal val LocalHistoryGesturePhaseEvents = staticCompositionLocalOf<Flow<HistoryGesturePhase>?> { null }

@Composable
internal fun ObserveHistoryGesturePhases(onPhase: (HistoryGesturePhase) -> Unit) {
    val events = LocalHistoryGesturePhaseEvents.current
    val latest by rememberUpdatedState(onPhase)
    if (events == null) PlatformHistoryGesturePhaseObserver(onPhase)
    else LaunchedEffect(events) { events.collect { latest(it) } }
}

/** Native contact phases own the gesture until finger-up, including pauses while held. */
internal class HistorySwipeSession {
    private val detector = HistorySwipeDetector()
    private var nativeSequence = false
    private var fingersDown = false
    private var momentum = false
    private var swipeTaken = false
    // Axis lock ("rails", as in Chrome/Safari): a contact is sideways or vertical from its first
    // few hundredths of a wheel unit, and a sideways one never scrolls the page under it.
    private var sideways = 0f
    private var upDown = 0f
    private var contentOwns = false
    val preview: HistorySwipePreview? get() = detector.preview

    /** While fingers are down: the history swipe takes this contact's scroll away from the page. */
    val ownsContactScroll: Boolean get() = nativeSequence && fingersDown && !contentOwns &&
        (sideways + upDown < AxisLockDistance || sideways > upDown)
    val needsFallbackCompletion: Boolean get() = !nativeSequence
    /**
     * True from the release that took a history swipe until the next contact: the trackpad's
     * momentum belongs to that swipe and must not scroll the page sliding away or the one arriving.
     */
    val ownsTrailingScroll: Boolean get() = swipeTaken

    fun onPhase(phase: HistoryGesturePhase): HistorySwipe? = when (phase) {
        HistoryGesturePhase.Began -> {
            swipeTaken = false
            sideways = 0f
            upDown = 0f
            contentOwns = false
            nativeSequence = true
            fingersDown = true
            momentum = false
            detector.reset()
            null
        }
        HistoryGesturePhase.Ended -> {
            val wasDown = fingersDown
            fingersDown = false
            (if (wasDown) detector.finish() else null).also { swipeTaken = it != null }
        }
        HistoryGesturePhase.Cancelled -> {
            fingersDown = false
            detector.reset()
            detector.finish()
            null
        }
        HistoryGesturePhase.Unphased -> {
            swipeTaken = false
            if (nativeSequence) detector.reset()
            nativeSequence = false
            momentum = false
            fingersDown = false
            null
        }
        HistoryGesturePhase.Momentum -> { momentum = true; null }
    }

    fun onScroll(delta: Offset, time: Long, blocked: Boolean) {
        if (momentum || nativeSequence && !fingersDown) return
        if (fingersDown) {
            // A row or other content that claims the contact keeps it, as before.
            if (blocked) contentOwns = true
            // Lock the axis once: later wobble doesn't flip a decided contact.
            if (sideways + upDown < AxisLockDistance) {
                sideways += abs(delta.x)
                upDown += abs(delta.y)
            }
        }
        detector.onScroll(delta, time, blocked, preserveSession = fingersDown)
    }

    fun finishFallback(): HistorySwipe? = if (needsFallbackCompletion) detector.finish() else null
    fun reset() {
        detector.reset()
        // Keep the native sequence latched until a new begin or an ordinary wheel event.
        fingersDown = false
    }
}

/** Wheel units a contact travels before its axis is decided; the page waits that long. */
private const val AxisLockDistance = 0.3f
