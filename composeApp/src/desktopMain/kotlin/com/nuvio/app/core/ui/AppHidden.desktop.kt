package com.nuvio.app.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.nuvio.app.features.player.desktop.DesktopHostOs
import com.nuvio.app.features.trailer.TrailerExtractionPlatform
import com.sun.jna.Function
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import java.awt.Desktop
import java.awt.desktop.AppForegroundEvent
import java.awt.desktop.AppForegroundListener
import java.awt.desktop.AppHiddenEvent
import java.awt.desktop.AppHiddenListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Follows macOS hiding and showing the app (⌘H), for [LocalAppHidden]. Other systems have no such
 * state and always read false.
 */
@Composable
internal fun rememberAppHidden(): () -> Boolean {
    if (DesktopHostOs.current != DesktopHostOs.MACOS) return NeverHidden
    val scope = rememberCoroutineScope()
    val watch = remember(scope) { AppHiddenWatch(scope, ::askMacAppHidden) }
    DisposableEffect(watch) {
        val desktop = runCatching { Desktop.getDesktop() }.getOrNull()
        val hiding = object : AppHiddenListener {
            override fun appHidden(event: AppHiddenEvent) = watch.onHidden()

            override fun appUnhidden(event: AppHiddenEvent) = watch.onUnhidden()
        }
        val foreground = object : AppForegroundListener {
            override fun appMovedToBackground(event: AppForegroundEvent) = watch.onBackground()

            override fun appRaisedToForeground(event: AppForegroundEvent) = watch.onForeground()
        }
        runCatching {
            desktop?.addAppEventListener(hiding)
            desktop?.addAppEventListener(foreground)
        }
        onDispose {
            runCatching {
                desktop?.removeAppEventListener(hiding)
                desktop?.removeAppEventListener(foreground)
            }
        }
    }
    return remember(watch) { { watch.hidden } }
}

private val NeverHidden: () -> Boolean = { false }

/**
 * Whether the app is hidden, from Java's events and from asking macOS.
 *
 * With a full-screen window Java reports only that the app went to the background, never that it was
 * hidden (NUVIO-BUG-196). Going to the background isn't enough on its own: that is also a click on
 * another app while Nuvio stays in view on a second display. So [askHidden] decides, for a few seconds
 * after the app goes to the background, since macOS can still be hiding it when the event arrives.
 * A full-screen app hidden from elsewhere later than that is not noticed.
 */
internal class AppHiddenWatch(
    private val scope: CoroutineScope,
    private val askHidden: () -> Boolean,
) {
    private var reported by mutableStateOf(false)
    private var asked by mutableStateOf(false)
    private var asking: Job? = null

    val hidden: Boolean get() = reported || asked

    fun onHidden() {
        reported = true
    }

    fun onUnhidden() {
        reported = false
    }

    fun onBackground() {
        asking?.cancel()
        asking = scope.launch {
            var asksLeft = AppHiddenAsks
            while (asksLeft-- > 0 && !asked) {
                asked = askHidden()
                if (!asked) delay(AppHiddenAskEveryMs)
            }
            TrailerExtractionPlatform.diagnostic("app in background: hidden=$asked reported=$reported")
            // Shown again without coming to the front, which sends no event either.
            while (asked) {
                delay(AppShownAskEveryMs)
                asked = askHidden()
            }
        }
    }

    fun onForeground() {
        asking?.cancel()
        asked = false
        reported = false
    }
}

internal const val AppHiddenAsks = 15
internal const val AppHiddenAskEveryMs = 200L
internal const val AppShownAskEveryMs = 1_000L

private fun askMacAppHidden(): Boolean = runCatching(::macAppHidden)
    .onFailure { TrailerExtractionPlatform.diagnostic("asking macOS if the app is hidden failed: $it") }
    .getOrDefault(false)

/** `NSRunningApplication.currentApplication.hidden`, which AppKit allows from any thread. */
internal fun macAppHidden(): Boolean {
    val pool = MacObjC.poolPush.invokePointer(emptyArray())
    try {
        val app = MacObjC.send.invokePointer(arrayOf(MacObjC.runningApplication, MacObjC.currentApplication))
            ?: return false
        // BOOL is one byte: the rest of the register is undefined.
        return MacObjC.send.invokeInt(arrayOf(app, MacObjC.isHidden)) and 0xFF != 0
    } finally {
        MacObjC.poolPop.invokeVoid(arrayOf(pool))
    }
}

private object MacObjC {
    private val objc = NativeLibrary.getInstance("objc")
    val send: Function = objc.getFunction("objc_msgSend")
    val poolPush: Function = objc.getFunction("objc_autoreleasePoolPush")
    val poolPop: Function = objc.getFunction("objc_autoreleasePoolPop")

    val runningApplication: Pointer = run {
        NativeLibrary.getInstance("AppKit")
        checkNotNull(objc.getFunction("objc_getClass").invokePointer(arrayOf("NSRunningApplication")))
    }
    val currentApplication: Pointer = selector("currentApplication")
    val isHidden: Pointer = selector("isHidden")

    private fun selector(name: String): Pointer =
        checkNotNull(objc.getFunction("sel_registerName").invokePointer(arrayOf(name)))
}
