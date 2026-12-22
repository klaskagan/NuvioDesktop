package com.nuvio.app.features.player.desktop

import com.nuvio.app.core.i18n.localizedString
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.player_error_previous_shutting_down
import nuvio.composeapp.generated.resources.player_error_previous_starting
import nuvio.composeapp.generated.resources.player_error_controls_timeout
import nuvio.composeapp.generated.resources.player_error_native_shutting_down
import nuvio.composeapp.generated.resources.player_error_native_shutdown_failed
import nuvio.composeapp.generated.resources.player_error_native_shutdown_timeout
import nuvio.composeapp.generated.resources.player_error_unable_to_play_stream
import com.nuvio.app.features.player.qualityCompatibility
import com.nuvio.app.features.player.qualityTrackMatch
import com.nuvio.app.features.player.readQualityTracks
import androidx.compose.ui.graphics.Color
import co.touchlab.kermit.Logger
import com.nuvio.app.features.player.PlayerControlAddonSubtitleItem
import com.nuvio.app.features.player.PlayerControlEpisodeItem
import com.nuvio.app.features.player.PlayerControlFilterItem
import com.nuvio.app.features.player.PlayerControlPartyState
import com.nuvio.app.features.player.PlayerControlSeasonItem
import com.nuvio.app.features.player.PlayerControlSourceItem
import com.nuvio.app.features.player.PlayerControlSubtitleCueItem
import com.nuvio.app.features.player.PlayerControlSubtitleLanguageItem
import com.nuvio.app.features.player.PlayerControlSubtitleOptionItem
import com.nuvio.app.features.player.AudioTrack
import com.nuvio.app.features.player.ParentalWarning
import com.nuvio.app.features.player.PlayerControlsAction
import com.nuvio.app.features.player.PlayerControlsState
import com.nuvio.app.features.player.PlayerChapter
import com.nuvio.app.features.player.PlayerSettingsRepository
import com.nuvio.app.features.player.PlayerSettingsStorage
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.player.PlayerEngineController
import com.nuvio.app.features.player.PlayerMediaInfo
import com.nuvio.app.features.player.mpvMediaInfo
import com.nuvio.app.features.player.PlayerPlaybackSnapshot
import com.nuvio.app.features.player.PlayerResizeMode
import com.nuvio.app.features.player.SUBTITLE_DELAY_MAX_MS
import com.nuvio.app.features.player.findPreferredAudioTrackIndex
import com.nuvio.app.features.player.SUBTITLE_DELAY_MIN_MS
import com.nuvio.app.features.player.SubtitleColorSwatches
import com.nuvio.app.features.player.SubtitleFontResolver
import com.nuvio.app.features.player.SubtitleOutlineColorSwatches
import com.nuvio.app.features.player.SubtitleStyleState
import com.nuvio.app.features.player.SubtitleTrack
import com.nuvio.app.features.player.SecondarySubtitleSource
import com.nuvio.app.features.player.inferForcedSubtitleTrack
import com.nuvio.app.features.player.isHttpUrl
import com.nuvio.app.features.player.toStorageHexString
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.awt.Component
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import javax.swing.SwingUtilities
import kotlin.concurrent.Volatile
import kotlin.math.roundToInt

internal typealias NativePlayerCreate = (
    Long,
    String,
    Array<String>,
    Boolean,
    Long,
    String,
    Int,
    Boolean,
    Boolean,
    NativePlayerEventSink,
) -> Long

internal class NativePlayerController(
    private val host: NativePlayerHost,
    private val nativeCreate: NativePlayerCreate = { hostViewPtr, source, headers, playWhenReady, positionMs, controlsUrl, decoder, rtx, rtxHdr, sink ->
        NativePlayerBridge.ensureLoaded()
        if (host.embedded && DesktopHostOs.current == DesktopHostOs.MACOS) {
            NativePlayerBridge.createEmbedded(hostViewPtr, source, headers, playWhenReady, positionMs, controlsUrl, decoder, rtx, sink, host.embeddedBounds)
        } else NativePlayerBridge.create(hostViewPtr, source, headers, playWhenReady, positionMs, controlsUrl, decoder, rtx, rtxHdr, sink)
    },
    private val nativeDispose: (Long) -> Unit = NativePlayerBridge::dispose,
    private val nativeSeekTo: (Long, Long) -> Unit = NativePlayerBridge::seekTo,
    private val isHostDisplayable: () -> Boolean = { host.isDisplayable },
    private val resolveHostView: () -> Long = { AwtNativeViewResolver.resolveNativeViewPointer(host) },
    private val createWaitTimeoutMs: Long = 5_000L,
    private val releaseTimeoutMs: Long = 10_000L,
    private val onCreateWaitCompleted: () -> Unit = {},
    private val nativeEventForwarder: ((String, Double) -> Unit)? = null,
    private val nativeAddSubtitle: (Long, String) -> Unit = NativePlayerBridge::addSubtitleUrl,
    private val nativeClearExternalSubtitles: (Long) -> Unit = NativePlayerBridge::clearExternalSubtitles,
    private val subtitleFiles: DesktopSubtitleFiles = DesktopSubtitleFiles(),
) : PlayerEngineController {
    private companion object {
        val json = Json { ignoreUnknownKeys = true }
        val log = Logger.withTag("NativePlayerControls")

        /** Cap on waiting for the previous player's teardown so a hung one cannot block playback. */
        const val TEARDOWN_WAIT_MS = 5_000L

        @Volatile
        var rememberedVolumeLevel: Float = DesktopPlayerVolumeStorage.loadVolumeLevel() ?: 1f

        @Volatile
        var rememberedResizeMode: PlayerResizeMode = PlayerResizeMode.Fit

        const val SECONDARY_SUBTITLE_POLL_MS = 40L
        const val SECONDARY_SUBTITLE_RECONCILE_MS = 500L
        const val SECONDARY_SUBTITLE_ADD_RETRY_MS = 5_000L

        /** One thread reads the second subtitle's text for every player while one is on. */
        val secondarySubtitlePoller: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { task ->
            Thread(task, "nuvio-second-subtitle").apply { isDaemon = true }
        }
    }

    private val secondaryLock = Any()

    private data class ReleaseCallback(
        val onReleased: () -> Unit,
        val onFailed: (String) -> Unit,
    )

    private val lifecycleLock = Any()
    private var nativeControlsEnabled = true
    private var fullscreenOverride: Boolean? = null
    private var currentNowPlayingTitle: String = ""
    private var currentNowPlayingSubtitle: String = ""
    private var currentArtworkUrl: String = ""

    @Volatile
    private var handle: Long = 0L

    // The controls webview gets every key press too and maps arrows/Space/J/K/L itself.
    override val handlesKeyboardShortcuts: Boolean get() = handle != 0L

    /** Native teardown of the previous player, if one is still running. */
    @Volatile
    private var disposeInFlight: Thread? = null

    @Volatile
    private var pendingSource: PendingSource? = null
    @Volatile
    private var releaseRequested: Boolean = false
    val isReleasing: Boolean
        get() = releaseRequested
    private val createsInFlight = mutableSetOf<Thread>()
    private var createWaitInFlight: Thread? = null
    private val releaseCallbacks = mutableListOf<ReleaseCallback>()
    private var releaseInFlight: Thread? = null
    private var releaseTimedOut: Boolean = false
    private var terminalReleaseFailure: String? = null
    private var controlsState = PlayerControlsState()
    private val nightModeProfileId = ProfileRepository.activeProfileId
    private var nightModeRestorePending = false
    // A held start (macOS) waits under the opening until this controller has set up its audio.
    private var startConfiguredHandle = 0L
    private var startAudioPreferenceHandle = 0L
    private var startReadyHandle = 0L
    private var startReadySinceNanos = 0L
    // Night Mode or an audio track change made during a held start: mpv rebuilds its audio output
    // only once sound flows, a moment into playback, so the start settles it first (NUVIO-BUG-57).
    private var startAudioChainChangedHandle = 0L
    private var startAudioSettledHandle = 0L
    private var nightModeActive = false
    private var nightModeErrorToken = 0
    private var brightnessLevel = loadDesktopBrightness()
    private var bufferedSourceToAdopt: Pair<String, Map<String, String>>? = null
    private var pictureInPictureActive = false
    @Volatile
    private var currentVolumeLevel = rememberedVolumeLevel.coerceDesktopPlayerVolumeLevel()
    /** Sleep timer fade (1 full, 0 silent), see [setSleepFade]. */
    private var sleepFadeFactor = 1f
    private var pendingSubtitleDelayMs: Int? = null
    private var pendingSubtitleStyle: SubtitleStyleState? = null
    private var pendingUseLibass: Boolean = false
    private var lastSentControlsStructureKey: NativeControlsStructureKey? = null
    private var onAction: (PlayerControlsAction) -> Boolean = { false }
    private var onEvent: (String, Double) -> Boolean = { _, _ -> false }
    private var onScrubChange: (Long) -> Boolean = { false }
    private var onScrubFinished: (Long) -> Boolean = { false }
    private val seekPreviewThumbnailer = java.util.concurrent.atomic.AtomicReference<SeekPreviewThumbnailer?>(null)
    private val eventSink = NativePlayerEventSink { type, value ->
        SwingUtilities.invokeLater {
            handlePlayerEvent(type, value)
        }
    }

    fun attach(
        sourceUrl: String,
        sourceHeaders: Map<String, String>,
        playWhenReady: Boolean,
        initialPositionMs: Long,
        decoderPriority: Int,
        nvidiaRtxSuperResolutionEnabled: Boolean,
        nvidiaRtxHdrEnabled: Boolean = false,
        onError: (String?) -> Unit,
        sourceAudioUrl: String? = null,
    ) {
        // mpv opens much more than web streams: only http(s) and the app's own files (NUVIO-BUG-140).
        if (!isAllowedPlaybackUrl(sourceUrl) || (!sourceAudioUrl.isNullOrBlank() && !isAllowedPlaybackUrl(sourceAudioUrl))) {
            log.w { "attach refused source=${sourceUrl.toPlaybackLogKey()}: not a web address or an app file" }
            // As with a source that fails to open, the previous source stops and nothing replaces it.
            val refused = synchronized(lifecycleLock) {
                if (!releaseRequested) pendingSource = null
                !releaseRequested
            }
            if (!refused) return
            disposeSeekPreviewThumbnailer()
            disposePlayerHandle()
            val message = localizedString(Res.string.player_error_unable_to_play_stream)
            SwingUtilities.invokeLater {
                if (!releaseRequested && pendingSource == null) onError(message)
            }
            return
        }
        disposeSeekPreviewThumbnailer()
        val pending = PendingSource(
            sourceUrl = sourceUrl,
            sourceAudioUrl = sourceAudioUrl,
            headerLines = sourceHeaders.toHeaderLines(),
            playWhenReady = playWhenReady,
            initialPositionMs = initialPositionMs.coerceAtLeast(0L),
            decoderPriority = decoderPriority,
            nvidiaRtxSuperResolutionEnabled = nvidiaRtxSuperResolutionEnabled,
            nvidiaRtxHdrEnabled = nvidiaRtxHdrEnabled,
            onError = onError,
        )
        var terminalFailure: String? = null
        val accepted = synchronized(lifecycleLock) {
            when {
                releaseRequested -> false
                terminalReleaseFailure != null -> {
                    terminalFailure = terminalReleaseFailure
                    false
                }
                else -> {
                    pendingSource = pending
                    observeTvHandoffLocked()
                    true
                }
            }
        }
        if (!accepted) {
            terminalFailure?.let { message -> SwingUtilities.invokeLater { pending.onError(message) } }
            return
        }
        log.d {
            "attach requested source=${sourceUrl.toPlaybackLogKey()} headers=${sourceHeaders.size} " +
                "playWhenReady=$playWhenReady initialPositionMs=$initialPositionMs decoderPriority=$decoderPriority"
        }
        host.onPeerReady = { attachPending() }
        if (isHostDisplayable()) {
            attachPending()
        }
    }

    private fun attachPending() {
        val pending = pendingSource ?: return
        SwingUtilities.invokeLater {
            val terminalFailure = synchronized(lifecycleLock) { terminalReleaseFailure }
            if (terminalFailure != null) {
                if (!releaseRequested && pendingSource === pending) pending.onError(terminalFailure)
                return@invokeLater
            }
            if (
                releaseRequested ||
                pendingSource !== pending ||
                !isHostDisplayable()
            ) {
                return@invokeLater
            }
            if (deferAttachUntilCreatesComplete()) return@invokeLater
            disposePlayerHandle()
            val teardown = disposeInFlight
            if (teardown == null || !teardown.isAlive) {
                createPlayer(pending)
                return@invokeLater
            }
            // The previous player is still tearing down natively. It owns child windows of this
            // same host, so creating the next one on top of it races its teardown and can leave the
            // new player wedged (controls never resized, playback never starts). Wait for it, but
            // off the EDT, because the teardown itself needs the EDT to keep pumping messages.
            Thread({
                runCatching { teardown.join(TEARDOWN_WAIT_MS) }
                val teardownCompleted = !teardown.isAlive
                SwingUtilities.invokeLater {
                    val terminalFailure = synchronized(lifecycleLock) { terminalReleaseFailure }
                    if (terminalFailure != null) {
                        if (!releaseRequested && pendingSource === pending) pending.onError(terminalFailure)
                        return@invokeLater
                    }
                    if (!releaseRequested && isHostDisplayable() && pendingSource === pending) {
                        if (teardownCompleted) {
                            createPlayer(pending)
                        } else {
                            log.w { "attach aborted because previous native teardown exceeded ${TEARDOWN_WAIT_MS}ms" }
                            if (!releaseRequested && pendingSource === pending) {
                                pending.onError(localizedString(Res.string.player_error_previous_shutting_down))
                            }
                        }
                    }
                }
            }, "nuvio-player-attach").apply {
                isDaemon = true
                start()
            }
        }
    }

    private fun deferAttachUntilCreatesComplete(): Boolean = synchronized(lifecycleLock) {
        createsInFlight.removeAll { worker -> !worker.isAlive }
        if (createsInFlight.isEmpty()) return@synchronized false
        if (createWaitInFlight?.isAlive == true) return@synchronized true
        val workers = createsInFlight.toList()
        val pendingAtWaitStart = pendingSource
        val worker = Thread({
            val deadlineNanos = System.nanoTime() + createWaitTimeoutMs * 1_000_000L
            var interrupted = false
            workers.forEach { create ->
                while (create.isAlive) {
                    val remainingNanos = deadlineNanos - System.nanoTime()
                    if (remainingNanos <= 0L) break
                    try {
                        val millis = (remainingNanos / 1_000_000L).coerceAtLeast(1L)
                        create.join(millis)
                    } catch (_: InterruptedException) {
                        interrupted = true
                    }
                }
            }
            if (interrupted) Thread.currentThread().interrupt()
            synchronized(lifecycleLock) {
                if (createWaitInFlight === Thread.currentThread()) createWaitInFlight = null
            }
            runCatching { onCreateWaitCompleted() }
            SwingUtilities.invokeLater {
                if (releaseRequested || !runCatching { isHostDisplayable() }.getOrDefault(false)) {
                    return@invokeLater
                }
                val (current, terminalFailure) = synchronized(lifecycleLock) {
                    createsInFlight.removeAll { create -> !create.isAlive }
                    pendingSource to terminalReleaseFailure
                }
                if (terminalFailure != null) {
                    current?.onError(terminalFailure)
                    return@invokeLater
                }
                val capturedCreatesRemain = workers.any { create -> create.isAlive }
                when {
                    current == null -> Unit
                    !capturedCreatesRemain -> attachPending()
                    current !== pendingAtWaitStart -> attachPending()
                    else -> current.onError(localizedString(Res.string.player_error_previous_starting))
                }
            }
        }, "nuvio-player-create-wait").apply { isDaemon = true }
        createWaitInFlight = worker
        worker.start()
        true
    }

    private fun createPlayer(pending: PendingSource) {
        val terminalFailure = synchronized(lifecycleLock) { terminalReleaseFailure }
        if (terminalFailure != null) {
            if (!releaseRequested && pendingSource === pending) pending.onError(terminalFailure)
            return
        }
        // Resolving the AWT peer must happen on the EDT; everything after it must not.
        host.updateEmbeddedBounds()
        val hostViewPtr = runCatching { resolveHostView() }
            .getOrElse { error ->
                log.w(error) { "attach failed to resolve host source=${pending.sourceUrl.toPlaybackLogKey()}" }
                if (!releaseRequested && pendingSource === pending) pending.onError(error.message)
                return
            }
        val resolvedSource = resolveNativeSourcePath(pending.sourceUrl)

        // Native create blocks until the player's own UI thread finishes initialising, and that
        // thread creates child windows of the AWT host, which needs the EDT to keep pumping
        // messages. Creating on the EDT is therefore the same circular wait that the teardown had:
        // the app stops responding and Windows closes it as "stopped interacting" (Hang 1002).
        // Create off the EDT and come back to it for the parts that touch Swing state.
        val createWorker = Thread({
            try {
                runCatching {
                    nativeCreate(
                        hostViewPtr,
                        nativePlaybackUrl(resolvedSource, pending.sourceAudioUrl),
                        pending.headerLines.toTypedArray(),
                        pending.playWhenReady,
                        pending.initialPositionMs,
                        NativePlayerBridge.controlsPageUrl,
                        pending.decoderPriority,
                        pending.nvidiaRtxSuperResolutionEnabled,
                        pending.nvidiaRtxHdrEnabled,
                        NativePlayerEventSink { type, value ->
                            SwingUtilities.invokeLater {
                                if (pendingSource === pending && !releaseRequested) {
                                    if (nativeEventForwarder != null) nativeEventForwarder.invoke(type, value) else handlePlayerEvent(type, value)
                                }
                            }
                        },
                    ).also { if (it == 0L) error("Native player did not return a handle.") }
                }.onSuccess { created ->
                    val accepted = synchronized(lifecycleLock) {
                        if (!releaseRequested && terminalReleaseFailure == null && pendingSource === pending) {
                            handle = created
                            true
                        } else {
                            false
                        }
                    }
                    if (!accepted) {
                        runCatching { nativeDispose(created) }
                            .onFailure { error -> recordTerminalDisposeFailure(error, "superseded create", created) }
                        return@onSuccess
                    }
                    SwingUtilities.invokeLater {
                        val shouldConfigure = synchronized(lifecycleLock) {
                            when {
                                handle != created -> false
                                pendingSource !== pending || !isHostDisplayable() -> {
                                    handle = 0L
                                    lastSentControlsStructureKey = null
                                    startTrackedDisposeLocked(created)
                                    false
                                }
                                else -> true
                            }
                        }
                        if (!shouldConfigure) return@invokeLater
                        log.d {
                            "attach created handle=$created source=${resolvedSource.toPlaybackLogKey()} " +
                                "initialPositionMs=${pending.initialPositionMs}"
                        }
                        restoreNightMode()
                        applyBrightness()
                        applyRememberedVolume()
                        setNativeControlsEnabled(nativeControlsEnabled)
                        updateEmbeddedLayout()
                        updateControls(controlsState)
                        setResizeMode(rememberedResizeMode)
                        if (currentNowPlayingTitle.isNotEmpty() || currentArtworkUrl.isNotEmpty()) {
                            setNowPlayingMetadata(currentNowPlayingTitle, currentNowPlayingSubtitle, currentArtworkUrl)
                        }
                        applyPendingSubtitleSettings()
                    }
                }.onFailure { error ->
                    log.w(error) { "attach failed source=${pending.sourceUrl.toPlaybackLogKey()}" }
                    SwingUtilities.invokeLater {
                        if (!releaseRequested && pendingSource === pending) pending.onError(error.message)
                    }
                }
            } finally {
                synchronized(lifecycleLock) {
                    createsInFlight.remove(Thread.currentThread())
                }
            }
        }, "nuvio-player-create").apply { isDaemon = true }
        var admissionFailure: String? = null
        val admitted = synchronized(lifecycleLock) {
            when {
                releaseRequested || pendingSource !== pending -> false
                terminalReleaseFailure != null -> {
                    admissionFailure = terminalReleaseFailure
                    false
                }
                else -> {
                    createsInFlight += createWorker
                    createWorker.start()
                    true
                }
            }
        }
        if (!admitted) {
            admissionFailure?.let { message ->
                SwingUtilities.invokeLater {
                    if (!releaseRequested && pendingSource === pending) pending.onError(message)
                }
            }
            return
        }
    }

    fun setControlCallbacks(
        onAction: (PlayerControlsAction) -> Boolean,
        onEvent: (String, Double) -> Boolean,
        onScrubChange: (Long) -> Boolean,
        onScrubFinished: (Long) -> Boolean,
    ) {
        synchronized(lifecycleLock) {
            controlCallbacksAttached = true
            observeTvHandoffLocked()
        }
        this.onAction = onAction
        this.onEvent = onEvent
        this.onScrubChange = onScrubChange
        this.onScrubFinished = onScrubFinished
        log.d { "control callbacks attached handle=$handle" }
        host.onCursorActivity = {
            this.onEvent("cursorActivity", 0.0)
        }
    }

    // Only a player with controls follows TV handoff; the buffered-quality staging player has none.
    @Volatile
    private var controlCallbacksAttached = false

    /**
     * The TV handoff observers are app-wide, so a registration keeps this player and its screen in
     * memory. dispose() unregisters it, attach() registers again when PlayerEngine reuses the player
     * for its next source, and a release unregisters it for good (NUVIO-BUG-143). Call while holding
     * [lifecycleLock]: a release sets [releaseRequested] under it before it unregisters.
     */
    private fun observeTvHandoffLocked() {
        if (controlCallbacksAttached && !releaseRequested) {
            com.nuvio.app.features.handoff.observeTvHandoffPlayback(this, ::refreshControlsForImage)
        }
    }

    // The embedded controls WebView can lose keyboard focus when the desktop
    // window is reactivated (for example after alt-tab). Re-apply native focus
    // whenever the host window gains focus. Returns the uninstaller; null until
    // the host is inside a window (the ancestor does not exist before first paint).
    fun installWindowFocusForwarding(): (() -> Unit)? {
        val window = SwingUtilities.getWindowAncestor(host) ?: return null
        val listener = object : WindowAdapter() {
            override fun windowGainedFocus(event: WindowEvent) {
                requestKeyboardFocus()
            }
        }
        window.addWindowFocusListener(listener)
        return { window.removeWindowFocusListener(listener) }
    }

    @Synchronized
    fun updateControls(state: PlayerControlsState) {
        // Turning the setting off releases the stream connection right away.
        if (!state.seekPreviewThumbnails) disposeSeekPreviewThumbnailer()
        host.setControlsVisible(state.controlsVisible)
        val currentHandle = handle
        val current = currentHandle.takeIf { it != 0L } ?: run {
            controlsState = state
            return
        }
        val handoff = com.nuvio.app.features.handoff.tvHandoffPlaybackView()
        val stateWithVolume = state.copy(
            nightModeActive = nightModeActive,
            nightModeErrorToken = nightModeErrorToken,
            picture = state.picture.copy(brightness = brightnessLevel),
            tvHandoffDevices = handoff.devices,
            tvHandoffReady = handoff.ready,
            tvHandoffBusy = handoff.busy,
            tvHandoffCanResume = handoff.canResume,
            tvHandoffStatus = handoff.status,
            volumeLevel = resolveDesktopPlayerVolumeLevel(
                requestedLevel = state.volumeLevel,
                currentLevel = currentVolumeLevel,
                rememberedLevel = rememberedVolumeLevel,
            ),
        )
        currentVolumeLevel = stateWithVolume.volumeLevel ?: currentVolumeLevel
        controlsState = stateWithVolume
        val isFullscreen = fullscreenOverride ?: isDesktopAppFullscreen(SwingUtilities.getWindowAncestor(host))
        val structureKey = NativeControlsStructureKey(
            state = stateWithVolume.nativeControlsStructureKey(),
            isFullscreen = isFullscreen,
            isInPip = DesktopPlayerPictureInPicture.isEnabled,
        )
        if (structureKey == lastSentControlsStructureKey) return
        lastSentControlsStructureKey = structureKey
        log.d {
            "updateControls handle=$current title=${stateWithVolume.title.take(40)} " +
                "pos=${stateWithVolume.positionMs} duration=${stateWithVolume.durationMs} " +
                "speed=${stateWithVolume.playbackSpeedLabel} audioLabel=${stateWithVolume.audioLabel} " +
                "subsLabel=${stateWithVolume.subtitlesLabel} fullscreen=$isFullscreen"
        }
        NativePlayerBridge.updateControls(current, stateWithVolume.toControlsJson(isFullscreen, ::refreshControlsForImage))
    }

    private fun refreshControlsForImage() {
        SwingUtilities.invokeLater {
            if (releaseRequested) return@invokeLater
            lastSentControlsStructureKey = null
            updateControls(controlsState)
        }
    }

    fun onDesktopFullscreenChanged() {
        lastSentControlsStructureKey = null
        updateControls(controlsState)
        requestKeyboardFocus()
    }

    fun reparentSurface(host: Component): Boolean {
        val current = handle.takeIf { it != 0L } ?: return false
        if (!host.isDisplayable) return false
        val pointer = runCatching { AwtNativeViewResolver.resolveNativeViewPointer(host) }
            .onFailure { error -> log.w(error) { "failed to resolve PiP native host ${host.javaClass.name}" } }
            .getOrNull() ?: return false
        return NativePlayerBridge.reparentSurface(current, pointer)
    }

    fun setNativeControlsEnabled(enabled: Boolean) {
        nativeControlsEnabled = enabled
        if (DesktopHostOs.current == DesktopHostOs.MACOS) {
            handle.takeIf { it != 0L }?.let { NativePlayerBridge.setNativeControlsVisible(it, enabled) }
        }
    }

    fun setPresentationFullscreen(fullscreen: Boolean?) {
        if (fullscreenOverride == fullscreen) return
        fullscreenOverride = fullscreen
        lastSentControlsStructureKey = null
        updateControls(controlsState)
    }

    fun updateEmbeddedLayout() {
        synchronized(lifecycleLock) {
            if (releaseRequested) return
            if (host.embedded && DesktopHostOs.current == DesktopHostOs.MACOS) {
                handle.takeIf { it != 0L }?.let {
                    NativePlayerBridge.updateEmbeddedBounds(it, host.embeddedBounds, host.isShowing)
                }
            }
        }
    }

    fun layoutNativeSubviews() {
        val current = handle.takeIf { it != 0L } ?: return
        NativePlayerBridge.layoutNativeSubviews(current)
    }

    fun requestKeyboardFocus() {
        SwingUtilities.invokeLater {
            val current = handle.takeIf { it != 0L } ?: return@invokeLater
            if (DesktopPlayerPictureInPicture.isEnabled) {
                DesktopPlayerPictureInPicture.pipWindow?.videoHolderPanel?.requestFocusInWindow()
                NativePlayerBridge.requestFocus(current)
                return@invokeLater
            }
            if (!isHostDisplayable()) return@invokeLater
            host.requestFocusInWindow()
            NativePlayerBridge.requestFocus(current)
        }
    }

    fun setNowPlayingMetadata(title: String?, subtitle: String?, artworkUrl: String?) {
        if (DesktopHostOs.current != DesktopHostOs.MACOS) return
        currentNowPlayingTitle = title.orEmpty()
        currentNowPlayingSubtitle = subtitle.orEmpty()
        currentArtworkUrl = artworkUrl.orEmpty()
        handle.takeIf { it != 0L }?.let { current ->
            NativePlayerBridge.setNowPlayingMetadata(
                current,
                currentNowPlayingTitle,
                currentNowPlayingSubtitle,
                currentArtworkUrl,
            )
        }
    }

    @Synchronized
    fun setResizeMode(mode: PlayerResizeMode) {
        rememberedResizeMode = mode
        applyResizeMode()
    }

    @Synchronized
    fun setPictureInPictureActive(active: Boolean) {
        pictureInPictureActive = active
        applyResizeMode()
    }

    private fun applyResizeMode() {
        val mode = desktopEffectiveResizeMode(rememberedResizeMode, pictureInPictureActive)
        handle.takeIf { it != 0L }?.let { current ->
            NativePlayerBridge.setResizeMode(
                handle = current,
                mode = when (mode) {
                    PlayerResizeMode.Fit -> 0
                    PlayerResizeMode.Fill -> 1
                    PlayerResizeMode.Zoom -> 2
                    PlayerResizeMode.Stretch -> 3
                },
            )
        }
    }

    private fun handlePlayerEvent(type: String, value: Double) {
        if (type.shouldLogNativeControlEvent()) {
            log.d { "event received handle=$handle type=$type value=$value" }
        }
        when (type) {
            "selectHandoffTv" -> {
                if (value.isFinite() && value >= 0 && value == value.toInt().toDouble())
                    com.nuvio.app.features.handoff.selectTvHandoffDevice(value.toInt())
            }
            "resumeTvHandoff" -> com.nuvio.app.features.handoff.resumeTvHandoffPlayback()
            "cursorActivity" -> host.noteCursorActivity()
            "nativeOpeningPainted" -> host.onNativeOpeningPainted?.invoke()
            "nativeOpeningTimedOut" -> pendingSource?.onError(localizedString(Res.string.player_error_controls_timeout))
            "seekPreviewWarm" -> seekPreviewThumbnailerForEvent()?.let { thumbnailer ->
                currentDurationMs()?.let { duration -> thumbnailer.warmUp(value.toLong(), duration) }
            }
            "seekPreviewRequest" -> seekPreviewThumbnailerForEvent()?.let { thumbnailer ->
                currentDurationMs()?.let { duration -> thumbnailer.request(value.toLong(), duration) }
            }
            "seekPreviewEnd" -> seekPreviewThumbnailer.get()?.endScrub()
            "seekPreviewBuffering" -> seekPreviewThumbnailer.get()?.setBuffering(value != 0.0)
            "scrubChange" -> {
                val handled = onScrubChange(value.toLong())
                log.d { "scrubChange positionMs=${value.toLong()} handled=$handled handle=$handle" }
                if (!handled) {
                    updateLocalProgress(value.toLong())
                }
            }
            "scrubFinish" -> {
                val scrubHandled = onScrubFinished(value.toLong())
                log.d { "scrubFinish positionMs=${value.toLong()} handled=$scrubHandled handle=$handle" }
                if (!scrubHandled) {
                    seekTo(value.toLong())
                }
            }
            "toggleFullscreen" -> {
                if (onEvent(type, value)) 
                    return
                if (DesktopPlayerPictureInPicture.isEnabled) {
                    DesktopPlayerPictureInPicture.toggle()
                } else {
                    toggleDesktopAppFullscreen(SwingUtilities.getWindowAncestor(host))
                    onDesktopFullscreenChanged()
                }
            }
            "dragWindow" -> if (!host.embedded) NativePlayerBridge.beginWindowDrag(handle)
            "nightMode" -> {
                synchronized(lifecycleLock) {
                    if (handle == 0L || releaseRequested) return
                    val enabled = !desktopNightModeInChain(qualityGet("af"))
                    if (applyNightMode(enabled)) {
                        nightModeRestorePending = false
                        PlayerSettingsStorage.saveNightModeEnabled(nightModeProfileId, enabled)
                    }
                }
                updateControls(controlsState)
            }
            "setBrightness" -> {
                brightnessLevel = value.toFloat().coerceDesktopBrightness()
                saveDesktopBrightness(brightnessLevel)
                applyBrightness()
                updateControls(controlsState)
            }
            "sleepFade" -> setSleepFade(value.toFloat())
            "volumeChange" -> setFallbackVolume(value.toFloat())
            "volumeChangeTemporary" -> setTemporaryVolume(value.toFloat())
            "setPlaybackSpeed" -> {
                if (onEvent(type, value)) return
                setPlaybackSpeed(value.toFloat())
            }
            else -> {
                val eventHandled = onEvent(type, value)
                if (type.shouldLogNativeControlEvent()) {
                    log.d { "event delegated type=$type handled=$eventHandled handle=$handle" }
                }
                if (eventHandled) return
                val action = type.toPlayerControlsAction()
                if (action == null) return
                val actionHandled = onAction(action)
                log.d { "action delegated action=$action handled=$actionHandled handle=$handle" }
                if (!actionHandled) {
                    handleFallbackAction(action)
                }
            }
        }
    }

    private fun currentDurationMs(): Long? =
        handle.takeIf { it != 0L }?.let(NativePlayerBridge::durationMs)?.takeIf { it > 0L }

    /** EDT. Created on the controls page's first warm-up/request for the current source. */
    private fun seekPreviewThumbnailerForEvent(): SeekPreviewThumbnailer? {
        if (!controlsState.seekPreviewThumbnails) {
            disposeSeekPreviewThumbnailer()
            return null
        }
        seekPreviewThumbnailer.get()?.let { return it }
        val pending = pendingSource ?: return null
        if (releaseRequested || handle == 0L) return null
        val url = resolveNativeSourcePath(pending.sourceUrl)
        val headerLines = pending.headerLines
        lateinit var created: SeekPreviewThumbnailer
        created = SeekPreviewThumbnailer(
            openSource = { NativeSeekPreviewFrameSource.open(url, headerLines) },
            onThumbnail = { thumbnail ->
                val script = "window.seekPreviewFrame&&window.seekPreviewFrame(" +
                    "{bucketMs:${thumbnail.bucketMs},positionMs:${thumbnail.positionMs},src:\"${thumbnail.dataUrl()}\"})"
                deliverSeekPreviewScript(created, script)
            },
            onUnavailable = {
                deliverSeekPreviewScript(created, "window.seekPreviewUnavailable&&window.seekPreviewUnavailable()")
            },
        )
        if (!seekPreviewThumbnailer.compareAndSet(null, created)) {
            created.dispose()
            return seekPreviewThumbnailer.get()
        }
        return created
    }

    private fun deliverSeekPreviewScript(owner: SeekPreviewThumbnailer, script: String) {
        SwingUtilities.invokeLater {
            if (seekPreviewThumbnailer.get() !== owner || releaseRequested) return@invokeLater
            handle.takeIf { it != 0L }?.let { NativePlayerBridge.evaluateControlsScript(it, script) }
        }
    }

    private fun disposeSeekPreviewThumbnailer() {
        seekPreviewThumbnailer.getAndSet(null)?.dispose()
    }

    @Synchronized
    private fun updateLocalProgress(positionMs: Long) {
        controlsState = controlsState.copy(positionMs = positionMs)
        updateControls(controlsState)
    }

    private fun handleFallbackAction(action: PlayerControlsAction) {
        log.d { "fallback action=$action handle=$handle" }
        when (action) {
            PlayerControlsAction.TogglePlayback,
            PlayerControlsAction.KeyboardTogglePlayback -> {
                val current = handle
                if (current == 0L) return
                val isEnded = NativePlayerBridge.isEnded(current)
                val isPaused = NativePlayerBridge.isPaused(current)
                if (isEnded) {
                    NativePlayerBridge.seekTo(current, 0L)
                    NativePlayerBridge.setPaused(current, false)
                } else {
                    NativePlayerBridge.setPaused(current, !isPaused)
                }
            }
            PlayerControlsAction.SeekBack,
            PlayerControlsAction.KeyboardSeekBack -> fallbackSeekBy(-10_000L)
            PlayerControlsAction.SeekForward,
            PlayerControlsAction.KeyboardSeekForward -> fallbackSeekBy(10_000L)
            PlayerControlsAction.KeyboardVolumeDown -> adjustFallbackVolume(-10f)
            PlayerControlsAction.KeyboardVolumeUp -> adjustFallbackVolume(10f)
            PlayerControlsAction.PictureInPicture -> togglePictureInPictureFromShortcut()
            PlayerControlsAction.Speed -> cycleFallbackSpeed()
            else -> Unit
        }
    }

    fun togglePictureInPictureFromShortcut() {
        DesktopPlayerPictureInPicture.toggle()
    }

    override fun adjustVolumeBy(deltaFraction: Float): Boolean {
        adjustFallbackVolume(deltaFraction * 100f)
        return true
    }

    @Synchronized
    private fun adjustFallbackVolume(delta: Float) {
        val current = handle
        if (current != 0L) {
            val currentLevel = resolveDesktopPlayerVolumeLevel(
                requestedLevel = null,
                currentLevel = currentVolumeLevel,
                rememberedLevel = rememberedVolumeLevel,
            )
            val nextLevel = (currentLevel + (delta / 100f)).coerceDesktopPlayerVolumeLevel()
            setFallbackVolume(nextLevel)
        }
    }

    @Synchronized
    private fun setFallbackVolume(level: Float) {
        val current = handle
        if (current != 0L) {
            val nextLevel = level.coerceDesktopPlayerVolumeLevel()
            rememberedVolumeLevel = nextLevel
            currentVolumeLevel = nextLevel
            DesktopPlayerVolumeStorage.saveVolumeLevel(nextLevel)
            NativePlayerBridge.setVolume(current, nextLevel * sleepFadeFactor)
            controlsState = controlsState.copy(volumeLevel = nextLevel)
            updateControls(controlsState)
        }
    }

    /**
     * The sleep timer's fade over its last 30 s (1 full, 0 silent). It scales what mpv plays and
     * leaves the saved volume and the volume slider alone, so Keep watching restores the sound.
     */
    @Synchronized
    private fun setSleepFade(factor: Float) {
        val next = if (factor.isFinite()) factor.coerceIn(0f, 1f) else 1f
        if (next == sleepFadeFactor) return
        sleepFadeFactor = next
        val current = handle
        if (current != 0L) NativePlayerBridge.setVolume(current, currentVolumeLevel * next)
    }

    @Synchronized
    private fun setTemporaryVolume(level: Float) {
        val current = handle
        if (current != 0L) {
            val nextLevel = level.coerceDesktopPlayerVolumeLevel()
            currentVolumeLevel = nextLevel
            NativePlayerBridge.setVolume(current, nextLevel * sleepFadeFactor)
            controlsState = controlsState.copy(volumeLevel = nextLevel)
            updateControls(controlsState)
        }
    }

    @Synchronized
    private fun applyRememberedVolume() {
        val current = handle
        if (current == 0L) return
        val level = rememberedVolumeLevel.coerceDesktopPlayerVolumeLevel()
        currentVolumeLevel = level
        NativePlayerBridge.setVolume(current, level * sleepFadeFactor)
        controlsState = controlsState.copy(volumeLevel = level)
        log.d { "applied remembered volume level=$level handle=$current" }
    }

    private fun fallbackSeekBy(offsetMs: Long) {
        val current = handle
        if (current != 0L) {
            NativePlayerBridge.seekBy(current, offsetMs)
        }
    }

    private fun cycleFallbackSpeed() {
        val current = handle
        if (current == 0L) return
        val speeds = listOf(1f, 1.25f, 1.5f, 2f)
        val currentSpeed = NativePlayerBridge.speed(current)
        val next = speeds.firstOrNull { it > currentSpeed + 0.01f } ?: speeds.first()
        NativePlayerBridge.setSpeed(current, next)
    }

    fun snapshot(): PlayerPlaybackSnapshot {
        val current = handle
        if (current == 0L) return PlayerPlaybackSnapshot(isLoading = true)
        return runCatching {
            val isLoading = NativePlayerBridge.isLoading(current)
            val isEnded = NativePlayerBridge.isEnded(current)
            val nightModeRestored = !isLoading && finishNightModeRestore(current)
            if (nightModeRestored) {
                SwingUtilities.invokeLater {
                    if (handle == current && !releaseRequested) updateControls(controlsState)
                }
            }
            // Not in the tick that restored Night Mode: its isLoading predates the settling seek.
            if (!isLoading && !nightModeRestored) markStartConfiguredIfReady(current)
            publishBufferingProgress(current, isLoading)
            val videoSize = desktopMpvVideoSize { name -> NativePlayerBridge.stringProperty(current, name) }
            PlayerPlaybackSnapshot(
                isLoading = isLoading,
                isPlaying = !NativePlayerBridge.isPaused(current) && !isLoading && !isEnded,
                isEnded = isEnded,
                durationMs = NativePlayerBridge.durationMs(current),
                positionMs = NativePlayerBridge.positionMs(current),
                bufferedPositionMs = NativePlayerBridge.bufferedPositionMs(current),
                playbackSpeed = NativePlayerBridge.speed(current),
                videoWidth = NativePlayerBridge.stringProperty(current, "video-params/w").toIntOrNull() ?: 0,
                videoHeight = NativePlayerBridge.stringProperty(current, "video-params/h").toIntOrNull() ?: 0,
                displayVideoWidth = videoSize.width,
                displayVideoHeight = videoSize.height,
            )
        }.getOrDefault(PlayerPlaybackSnapshot(isLoading = true))
    }

    @Volatile
    private var lastBufferingScript: String? = null

    /**
     * While mpv waits for its cache, hands the controls how full the cache is and how fast it fills
     * ("Buffering 42 %" and the speed under the ring). These change too often for the controls state.
     */
    private fun publishBufferingProgress(current: Long, isLoading: Boolean) {
        if (!isLoading) {
            lastBufferingScript = null
            return
        }
        // The fill only means something while mpv waits for its cache; during a seek it reads 100.
        val waitingForCache = NativePlayerBridge.stringProperty(current, "paused-for-cache").let { it == "yes" || it == "true" }
        val percent = NativePlayerBridge.stringProperty(current, "cache-buffering-state").toIntOrNull()
            ?.takeIf { waitingForCache && it < 100 }
        val bytesPerSecond = NativePlayerBridge.stringProperty(current, "cache-speed").toLongOrNull()
        val script = desktopBufferingScript(percent, bytesPerSecond)
        if (script == lastBufferingScript) return
        lastBufferingScript = script
        SwingUtilities.invokeLater {
            if (handle == current && !releaseRequested) NativePlayerBridge.evaluateControlsScript(current, script)
        }
    }

    fun releaseBeforeNavigation(onReleased: () -> Unit) {
        releaseBeforeNavigation(onReleased, onReleaseFailed = {})
    }

    override fun releaseBeforeNavigation(
        onReleased: () -> Unit,
        onReleaseFailed: (String) -> Unit,
    ) {
        synchronized(lifecycleLock) {
            releaseRequested = true
        }
        host.resetCursorVisibility()
        invalidateForRelease()
        val callback = ReleaseCallback(onReleased, onReleaseFailed)
        var shouldStart = false
        var immediateFailure: String? = null
        val worker = synchronized(lifecycleLock) {
            val active = releaseInFlight?.takeIf { it.isAlive }
            when {
                terminalReleaseFailure != null -> {
                    immediateFailure = terminalReleaseFailure
                    active ?: Thread.currentThread()
                }
                active != null && releaseTimedOut -> {
                    immediateFailure = localizedString(Res.string.player_error_native_shutting_down)
                    active
                }
                else -> {
                    releaseCallbacks += callback
                    active ?: Thread({
                    awaitThreadCompletion(disposeInFlight, "native teardown")
                    awaitInFlightCreates()
                    // A create worker publishes/configures its result on the EDT before leaving
                    // createsInFlight. Release must drain those already-queued callbacks before
                    // taking the final disposal snapshot: a stale publication can reject its
                    // handle and start a tracked disposal after the create thread has exited.
                    awaitSwingCallbacksQueuedByCreates()
                    awaitThreadCompletion(disposeInFlight, "native teardown queued by create")
                    var failureMessage = synchronized(lifecycleLock) { terminalReleaseFailure }
                    val current = if (failureMessage == null) detachPlayerHandle() else 0L
                    if (current != 0L) {
                        log.d { "pre-navigation dispose started handle=$current" }
                        runCatching { nativeDispose(current) }
                            .onSuccess { log.d { "pre-navigation dispose completed handle=$current" } }
                            .onFailure { error ->
                                failureMessage = localizedString(Res.string.player_error_native_shutdown_failed)
                                log.w(error) { "pre-navigation dispose failed handle=$current" }
                            }
                    }
                    val callbacks = synchronized(lifecycleLock) {
                        releaseInFlight = null
                        releaseTimedOut = false
                        if (failureMessage != null) terminalReleaseFailure = failureMessage
                        releaseCallbacks.toList().also { releaseCallbacks.clear() }
                    }
                    SwingUtilities.invokeLater {
                        callbacks.forEach { pending ->
                            val invoke = if (failureMessage == null) {
                                { pending.onReleased() }
                            } else {
                                { pending.onFailed(failureMessage) }
                            }
                            runCatching(invoke)
                                .onFailure { error -> log.w(error) { "release callback failed" } }
                        }
                    }
                }, "nuvio-player-release").apply {
                    isDaemon = true
                    releaseInFlight = this
                    releaseTimedOut = false
                    shouldStart = true
                }
            }
        }
        }
        if (immediateFailure != null) {
            SwingUtilities.invokeLater {
                runCatching { callback.onFailed(immediateFailure) }
                    .onFailure { error -> log.w(error) { "immediate release failure callback failed" } }
            }
            return
        }
        if (shouldStart) {
            worker.start()
            startReleaseWatchdog(worker)
        }
    }

    private fun startReleaseWatchdog(worker: Thread) {
        Thread({
            try {
                Thread.sleep(releaseTimeoutMs)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return@Thread
            }
            val callbacks = synchronized(lifecycleLock) {
                if (releaseInFlight !== worker || !worker.isAlive) return@synchronized emptyList()
                releaseTimedOut = true
                releaseCallbacks.toList().also { releaseCallbacks.clear() }
            }
            if (callbacks.isEmpty()) return@Thread
            // Resolve the message here, not on the EDT: the first resource read in a JVM can take
            // seconds and would hold the EDT (and every queued callback) that long.
            val message = localizedString(Res.string.player_error_native_shutdown_timeout)
            SwingUtilities.invokeLater {
                callbacks.forEach { pending ->
                    runCatching {
                        pending.onFailed(message)
                    }.onFailure { error -> log.w(error) { "release timeout callback failed" } }
                }
            }
        }, "nuvio-player-release-watchdog").apply {
            isDaemon = true
            start()
        }
    }

    fun dispose() {
        com.nuvio.app.features.handoff.stopObservingTvHandoffPlayback(this)
        disposeSeekPreviewThumbnailer()
        setSecondarySubtitle(null)
        // Playback ended: the downloaded subtitle copies go with it.
        subtitleRequest.incrementAndGet()
        subtitleFiles.clear()
        host.resetCursorVisibility()
        val accepted = synchronized(lifecycleLock) {
            if (releaseRequested) {
                false
            } else {
                pendingSource = null
                true
            }
        }
        if (!accepted) return
        host.onPeerReady = null
        disposePlayerHandle()
    }

    private fun cancelPendingAttachment() {
        synchronized(lifecycleLock) {
            pendingSource = null
        }
        host.onPeerReady = null
    }

    private fun invalidateForRelease() {
        disposeSeekPreviewThumbnailer()
        synchronized(secondaryLock) {
            secondarySource = null
            secondaryPoll?.cancel(false)
            secondaryPoll = null
        }
        com.nuvio.app.features.handoff.stopObservingTvHandoffPlayback(this)
        cancelPendingAttachment()
        host.onCursorActivity = null
        onAction = { false }
        onEvent = { _, _ -> false }
        onScrubChange = { false }
        onScrubFinished = { false }
    }

    private fun awaitInFlightCreates() {
        while (true) {
            val workers = synchronized(lifecycleLock) {
                createsInFlight.removeAll { worker -> !worker.isAlive }
                createsInFlight.toList()
            }
            if (workers.isEmpty()) return
            workers.forEach { worker -> awaitThreadCompletion(worker, "native create") }
        }
    }

    private fun awaitSwingCallbacksQueuedByCreates() {
        val completed = CountDownLatch(1)
        SwingUtilities.invokeLater { completed.countDown() }
        var interrupted = false
        while (true) {
            try {
                completed.await()
                break
            } catch (_: InterruptedException) {
                interrupted = true
            }
        }
        if (interrupted) {
            Thread.currentThread().interrupt()
            log.w { "interrupted while awaiting queued native create callbacks; completion was preserved" }
        }
    }

    private fun awaitThreadCompletion(thread: Thread?, operation: String) {
        if (thread == null || thread === Thread.currentThread()) return
        var interrupted = false
        while (thread.isAlive) {
            try {
                thread.join()
            } catch (_: InterruptedException) {
                interrupted = true
            }
        }
        if (interrupted) {
            Thread.currentThread().interrupt()
            log.w { "interrupted while awaiting $operation; completion was preserved" }
        }
    }

    private fun detachPlayerHandle(): Long = synchronized(lifecycleLock) {
        val current = handle
        handle = 0L
        lastSentControlsStructureKey = null
        current
    }

    private fun recordTerminalDisposeFailure(error: Throwable, operation: String, nativeHandle: Long) {
        synchronized(lifecycleLock) {
            terminalReleaseFailure = localizedString(Res.string.player_error_native_shutdown_failed)
        }
        log.w(error) { "$operation dispose failed handle=$nativeHandle" }
    }

    /** Must be called while holding [lifecycleLock]. */
    private fun startTrackedDisposeLocked(current: Long) {
        val prior = disposeInFlight?.takeIf { it.isAlive }
        disposeInFlight = Thread(
            {
                awaitThreadCompletion(prior, "prior native teardown")
                runCatching { nativeDispose(current) }
                    .onFailure { error -> recordTerminalDisposeFailure(error, "native", current) }
            },
            "nuvio-player-dispose",
        ).apply {
            isDaemon = true
            start()
        }
    }

    private fun disposePlayerHandle() {
        synchronized(lifecycleLock) {
            if (releaseRequested) return
            val current = handle
            if (current == 0L) return
            handle = 0L
            lastSentControlsStructureKey = null
            // Register and start teardown atomically so terminal release cannot sample an empty
            // worker slot between detaching the handle and starting native disposal.
            startTrackedDisposeLocked(current)
        }
    }

    override fun play() {
        log.d { "play handle=$handle" }
        handle.takeIf { it != 0L }?.let { NativePlayerBridge.setPaused(it, false) }
    }

    override fun pause() {
        log.d { "pause handle=$handle" }
        handle.takeIf { it != 0L }?.let { NativePlayerBridge.setPaused(it, true) }
    }

    override fun seekTo(positionMs: Long) {
        log.d { "seekTo positionMs=$positionMs handle=$handle" }
        handle.takeIf { it != 0L }?.let { nativeSeekTo(it, positionMs) }
    }

    override fun trySeekTo(positionMs: Long): Boolean {
        val current = handle.takeIf { it != 0L } ?: return false
        log.d { "trySeekTo positionMs=$positionMs handle=$current" }
        nativeSeekTo(current, positionMs)
        return true
    }

    override fun seekBy(offsetMs: Long) {
        log.d { "seekBy offsetMs=$offsetMs handle=$handle" }
        handle.takeIf { it != 0L }?.let { NativePlayerBridge.seekBy(it, offsetMs) }
    }

    override fun retry() {
        retryFrom(pendingSource?.initialPositionMs ?: return)
    }

    override fun retryFrom(positionMs: Long) {
        val pending = pendingSource ?: return
        attach(
            sourceUrl = pending.sourceUrl,
            sourceAudioUrl = pending.sourceAudioUrl,
            sourceHeaders = pending.headerLines.toHeaderMap(),
            playWhenReady = pending.playWhenReady,
            initialPositionMs = positionMs.takeIf { it > 0L } ?: pending.initialPositionMs,
            decoderPriority = pending.decoderPriority,
            nvidiaRtxSuperResolutionEnabled = pending.nvidiaRtxSuperResolutionEnabled,
            nvidiaRtxHdrEnabled = pending.nvidiaRtxHdrEnabled,
            onError = pending.onError,
        )
    }

    override fun setPlaybackSpeed(speed: Float) {
        log.d { "setPlaybackSpeed speed=$speed handle=$handle" }
        handle.takeIf { it != 0L }?.let { NativePlayerBridge.setSpeed(it, speed) }
    }

    private fun qualityGet(name: String): String = synchronized(lifecycleLock) {
        if (handle == 0L || releaseRequested) "" else NativePlayerBridge.qualityProperty(handle, false, name)
    }
    private fun qualitySet(name: String, value: String): Boolean = synchronized(lifecycleLock) {
        handle != 0L && !releaseRequested && NativePlayerBridge.qualitySet(handle, false, name, value)
    }
    /** Above 100 % mpv lifts the picture; below it the controls page dims it (see DesktopPlayerBrightness). */
    private fun applyBrightness() {
        if (handle == 0L || releaseRequested) return
        val gamma = desktopBrightnessMpvGamma(brightnessLevel).toString()
        if (qualityGet("gamma") != gamma && !qualitySet("gamma", gamma)) {
            log.w { "mpv could not set gamma=$gamma" }
        }
    }

    private fun restoreNightMode() = synchronized(lifecycleLock) {
        val enabled = PlayerSettingsStorage.loadNightModeEnabled(nightModeProfileId)
        nightModeActive = desktopNightModeInChain(qualityGet("af"))
        nightModeRestorePending = enabled && !nightModeActive
        if (nightModeRestorePending) {
            finishNightModeRestore(handle)
        } else if (!enabled && nightModeActive) {
            applyNightMode(false)
        }
    }

    /**
     * Tells the bridge that the start's audio setup is done, so a held start may begin: Night mode
     * is restored and the preferred audio track is chosen (or was not within
     * [START_AUDIO_PREFERENCE_WAIT_NANOS], when there is nothing to choose). Done later, either one
     * rebuilds the audio chain a moment into playback: sound is skipped and the picture stutters.
     */
    private fun markStartConfiguredIfReady(current: Long) = synchronized(lifecycleLock) {
        if (current == 0L || current != handle || releaseRequested || startConfiguredHandle == current) return@synchronized
        if (startReadyHandle != current) {
            startReadyHandle = current
            startReadySinceNanos = System.nanoTime()
        }
        if (nightModeRestorePending) return@synchronized
        val waited = System.nanoTime() - startReadySinceNanos >= START_AUDIO_PREFERENCE_WAIT_NANOS
        if (startAudioPreferenceHandle != current && !waited) return@synchronized
        if (startAudioChainChangedHandle == current && startAudioSettledHandle != current) {
            // Seek in place while still paused: mpv runs the new audio chain and reopens its output
            // now, under the opening. The start is marked configured after that seek's first frame.
            startAudioSettledHandle = current
            NativePlayerBridge.seekTo(current, NativePlayerBridge.positionMs(current).coerceAtLeast(0L))
            return@synchronized
        }
        startConfiguredHandle = current
        qualitySet(START_CONFIGURED_PROPERTY, "yes")
    }

    private fun noteStartAudioChainChanged(current: Long) = synchronized(lifecycleLock) {
        if (current != 0L && startConfiguredHandle != current) startAudioChainChangedHandle = current
    }

    private fun finishNightModeRestore(current: Long): Boolean = synchronized(lifecycleLock) {
        if (!nightModeRestorePending || current == 0L || current != handle || releaseRequested ||
            qualityGet("audio-out-params/channel-count").isBlank()
        ) return@synchronized false

        nightModeRestorePending = false
        if (applyNightMode(true)) noteStartAudioChainChanged(current)
        true
    }

    // Called under lifecycleLock so confirmation always reads the same mpv handle.
    private fun applyNightMode(enabled: Boolean): Boolean {
        val before = desktopNightModeInChain(qualityGet("af"))
        val accepted = before == enabled || if (enabled) {
            // mpv can accept an unvalidated graph before an audio output exists.
            qualityGet("audio-out-params/channel-count").isNotBlank() &&
                qualityCommand("af", "add", DESKTOP_NIGHT_MODE_FILTER)
        } else {
            qualityCommand("af", "remove", DESKTOP_NIGHT_MODE_LABEL)
        }
        nightModeActive = desktopNightModeInChain(qualityGet("af"))
        return (accepted && nightModeActive == enabled).also { applied ->
            if (!applied) {
                nightModeErrorToken++
                log.w { "mpv could not set Night Mode to $enabled" }
            }
        }
    }

    private fun qualityCommand(vararg args: String): Boolean = synchronized(lifecycleLock) {
        handle != 0L && !releaseRequested && NativePlayerBridge.qualityCommand(handle, false, arrayOf(*args))
    }
    override fun qualityCheckpoint(): com.nuvio.app.features.player.PlayerQualityCheckpoint? {
        if (handle == 0L || releaseRequested) return null
        return com.nuvio.app.features.player.PlayerQualityCheckpoint(
            ((qualityGet("time-pos").toDoubleOrNull() ?: return null) * 1000).toLong(), handle.let { it != 0L && NativePlayerBridge.isPaused(it) }, qualityGet("speed").toFloatOrNull() ?: snapshot().playbackSpeed,
            qualityGet("volume").toFloatOrNull() ?: 100f, qualityGet("mute") == "yes",
            ((qualityGet("sub-delay").toDoubleOrNull() ?: 0.0) * 1000).toInt(),
            readQualityTracks(::qualityGet), snapshot().durationMs, qualityGet("seekable") == "yes",
        )
    }
    override suspend fun prepareBufferedQuality(
        choice: com.nuvio.app.features.player.PlayerQualityChoice,
        checkpoint: com.nuvio.app.features.player.PlayerQualityCheckpoint,
    ): com.nuvio.app.features.player.BufferedPlayerQuality? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        if (DesktopHostOs.current != DesktopHostOs.MACOS || host.embedded || DesktopPlayerPictureInPicture.isEnabled) return@withContext null
        val originalHandle = handle.takeIf { it != 0L } ?: error("Player unavailable")
        val originalPending = pendingSource ?: error("Source unavailable")
        val adoptedHandle = java.util.concurrent.atomic.AtomicLong(0)
        val failure = java.util.concurrent.atomic.AtomicReference<String?>(null)
        lateinit var stage: NativePlayerController
        val window = qualityOnEdt {
            val container = javax.swing.JWindow()
            try { container.apply {
                focusableWindowState = false
                setBounds(-20_000, -20_000, 320, 180)
                val stagingHost = NativePlayerHost()
                add(stagingHost)
                isVisible = true
                check(java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.none { it.defaultConfiguration.bounds.intersects(bounds) }) {
                    "Cannot create an offscreen staging host"
                }
                stage = NativePlayerController(
                    host = stagingHost,
                    nativeCreate = { view, source, headers, play, position, controls, decoder, rtx, _, sink ->
                        NativePlayerBridge.createStaging(view, source, headers, play, position, controls, decoder, rtx, sink)
                    },
                    nativeEventForwarder = { type, value ->
                        if (adoptedHandle.get() != 0L && handle == adoptedHandle.get()) handlePlayerEvent(type, value)
                    },
                )
                stage.setNativeControlsEnabled(false)
                stage.pendingSubtitleStyle = pendingSubtitleStyle
                stage.pendingUseLibass = pendingUseLibass
                stage.pendingSubtitleDelayMs = checkpoint.subtitleDelayMs
                // The staging document can be painted before a promotion-time JS update
                // completes. Its very first snapshot must already describe this choice.
                stage.updateControls(bufferedQualityPreparationControls(controlsState, choice.height))
                stage.attach(choice.url, choice.headers, false, 0L,
                    originalPending.decoderPriority, originalPending.nvidiaRtxSuperResolutionEnabled,
                    originalPending.nvidiaRtxHdrEnabled,
                    { message -> if (message != null) failure.set(message) })
            } } catch (error: Throwable) { container.dispose(); throw error }
        }
        var promoted = false
        var lastPrepared = checkpoint
        val cleaned = java.util.concurrent.atomic.AtomicBoolean(false)
        val session = object : com.nuvio.app.features.player.BufferedPlayerQuality {
            override fun promote(): com.nuvio.app.features.player.PlayerQualityCheckpoint = qualityOnEdt {
                synchronized(lifecycleLock) {
                    check(!releaseRequested && !DesktopPlayerPictureInPicture.isEnabled && handle == originalHandle && pendingSource === originalPending) { "Source changed during buffering" }
                    val live = qualityCheckpoint() ?: error("Player unavailable")
                    val position = ((stage.qualityGet("time-pos").toDoubleOrNull() ?: -1.0) * 1000).toLong()
                    val target = bufferedQualityTarget(live.positionMs, stage.snapshot().durationMs,
                        live.seekable && stage.qualityGet("seekable") == "yes")
                    check(kotlin.math.abs(position - target) <= 750) { "Prepared quality is no longer aligned" }
                    check(live.tracks.filter { it.selected } == lastPrepared.tracks.filter { it.selected }) { "Track selection changed during buffering" }
                    val next = stage.handle.takeIf { it != 0L } ?: error("Prepared player was released")
                    val view = resolveHostView().takeIf { it != 0L } ?: error("Player view unavailable")
                    // The old player remains alive until the buffered renderer has joined its host.
                    check(NativePlayerBridge.reparentSurface(next, view)) { "Cannot promote prepared quality" }
                    NativePlayerBridge.setPaused(originalHandle, true)
                    NativePlayerBridge.setStaging(originalHandle, true)
                    NativePlayerBridge.setStaging(next, false)
                    handle = next
                    stage.handle = 0L
                    pendingSource = stage.pendingSource?.copy(onError = originalPending.onError, playWhenReady = !live.paused, initialPositionMs = position)
                    bufferedSourceToAdopt = choice.url to choice.headers
                    adoptedHandle.set(next)
                    restoreNightMode()
                    applyBrightness()
                    promoted = true
                    currentVolumeLevel = desktopPlayerVolumeLevelFromPlayed(live.volume, sleepFadeFactor, currentVolumeLevel)
                    qualitySet("volume", live.volume.toString())
                    qualitySet("mute", if (live.muted) "yes" else "no")
                    qualitySet("speed", live.speed.toString())
                    setPlaybackSpeed(live.speed)
                    qualitySet("sub-delay", (live.subtitleDelayMs / 1000.0).toString())
                    lastSentControlsStructureKey = null
                    // Seed the prepared document before revealing it. Main controls can
                    // still contain the outgoing tier until Compose publishes its next state.
                    updateControls(bufferedQualityPromotionControls(controlsState, choice.height))
                    setNativeControlsEnabled(nativeControlsEnabled)
                    setResizeMode(rememberedResizeMode)
                    setNowPlayingMetadata(currentNowPlayingTitle, currentNowPlayingSubtitle, currentArtworkUrl)
                    NativePlayerBridge.setPaused(next, live.paused)
                    requestKeyboardFocus()
                    startTrackedDisposeLocked(originalHandle)
                    stage.host.onPeerReady = null
                    window.dispose()
                    live
                }
            }
            override suspend fun cancel() {
                if (!cleaned.compareAndSet(false, true) || promoted) return
                val released = kotlinx.coroutines.CompletableDeferred<Unit>()
                qualityOnEdt {
                    stage.releaseBeforeNavigation(
                        onReleased = { window.dispose(); released.complete(Unit) },
                        onReleaseFailed = { message ->
                            // Do not destroy a host still owned by a native create/dispose worker.
                            log.e { "background quality cleanup failed: $message" }
                            released.complete(Unit)
                        },
                    )
                }
                // A network-backed native dispose can outlive the switch timeout.
                // Its callback still owns the hidden host until release actually completes.
                kotlinx.coroutines.withTimeoutOrNull(5_000) { released.await() }
            }
        }
        try {
            var appliedSettings: com.nuvio.app.features.player.PlayerQualityCheckpoint? = null
            var bufferFilled = false
            while (true) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                check(handle == originalHandle && pendingSource === originalPending && !releaseRequested && !DesktopPlayerPictureInPicture.isEnabled) { "Source changed during buffering" }
                failure.get()?.let { error("Background player failed to load") }
                val live = qualityCheckpoint() ?: error("Player unavailable")
                val snapshot = stage.snapshot()
                if (com.nuvio.app.features.player.isQualityStatusVideo(choice.stream, snapshot.durationMs, checkpoint.durationMs)) {
                    throw com.nuvio.app.features.player.QualitySourceUnavailableException(com.nuvio.app.features.player.qualityStatusVideoReason())
                }
                val stagePosition = ((stage.qualityGet("time-pos").toDoubleOrNull() ?: -1.0) * 1000).toLong()
                val seeking = stage.qualityGet("seeking") == "yes"
                val canSeek = live.seekable && stage.qualityGet("seekable") == "yes"
                val target = bufferedQualityTarget(live.positionMs, snapshot.durationMs, canSeek)
                val settings = live.copy(positionMs = 0, seekable = canSeek)
                if (!snapshot.isLoading && stagePosition >= 0 && !seeking &&
                    (appliedSettings != settings || (bufferFilled && kotlin.math.abs(stagePosition - target) > 500))) {
                    stage.restoreQuickQuality(live.copy(seekable = canSeek))
                    // Preparation must stay silent and paused, irrespective of the source's defaults.
                    stage.qualitySet("pause", "yes")
                    stage.qualitySet("mute", "yes")
                    appliedSettings = settings
                    lastPrepared = live
                } else if (appliedSettings != null) {
                    val ahead = ((stage.qualityGet("demuxer-cache-duration").toDoubleOrNull() ?: 0.0) * 1000).toLong()
                    val buffered = maxOf(snapshot.bufferedPositionMs, stagePosition + ahead)
                    bufferFilled = buffered - stagePosition >= 1900 || (snapshot.durationMs > 0 && buffered >= snapshot.durationMs - 100)
                    if (bufferedQualityReady(stagePosition, target, buffered, snapshot.durationMs,
                            stage.qualityGet("video-out-params/w").toIntOrNull()?.let { it > 0 } == true,
                            seeking, snapshot.isLoading)) {
                        lastPrepared = live
                        return@withContext session
                    }
                }
                kotlinx.coroutines.delay(100)
            }
            @Suppress("UNREACHABLE_CODE") null
        } catch (error: Throwable) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { session.cancel() }
            throw error
        }
    }

    fun consumeBufferedSource(url: String, headers: Map<String, String>): Boolean = synchronized(lifecycleLock) {
        if (handle != 0L && bufferedSourceToAdopt == (url to headers)) {
            bufferedSourceToAdopt = null
            true
        } else false
    }

    override suspend fun restoreQuickQuality(savedCheckpoint: com.nuvio.app.features.player.PlayerQualityCheckpoint): Boolean {
        if (handle == 0L || qualityGet("time-pos").toDoubleOrNull() == null) return false
        val checkpoint = savedCheckpoint.withLocalSubtitleFiles()
        val tracks = readQualityTracks(::qualityGet)
        for (type in listOf("audio", "sub")) {
            val selected = checkpoint.tracks.firstOrNull { it.selected && it.type == type }
            if (selected == null) {
                qualitySet(if (type == "audio") "aid" else "sid", "no")
                continue
            }
            if (selected.externalUrl != null && type == "sub") {
                // mpv would send the stream's headers with it: only a local copy is loaded.
                if (!isHttpUrl(selected.externalUrl) && isAllowedSubtitleLocation(selected.externalUrl)) {
                    qualityCommand("sub-add", selected.externalUrl, "select", selected.title, selected.language.orEmpty())
                }
                continue
            }
            val matching = qualityTrackMatch(selected, tracks) ?: tracks.firstOrNull {
                it.type == type && selected.language != null &&
                    com.nuvio.app.features.player.normalizeLanguageCode(it.language) == com.nuvio.app.features.player.normalizeLanguageCode(selected.language)
            }
            // Missing language/role uses the new stream's defaults; the cloud picker remains available.
            matching?.let { qualitySet(if (type == "audio") "aid" else "sid", it.id.toString()) }
        }
        setPlaybackSpeed(checkpoint.speed)
        qualitySet("volume", checkpoint.volume.toString())
        currentVolumeLevel = desktopPlayerVolumeLevelFromPlayed(checkpoint.volume, sleepFadeFactor, currentVolumeLevel)
        qualitySet("mute", if (checkpoint.muted) "yes" else "no")
        qualitySet("sub-delay", (checkpoint.subtitleDelayMs / 1000.0).toString())
        val duration = qualityGet("duration").toDoubleOrNull()?.let { (it * 1000).toLong() }
        val target = checkpoint.positionMs.coerceAtMost((duration?.minus(1000) ?: checkpoint.positionMs).coerceAtLeast(0))
        if (checkpoint.seekable && target > 0) qualityCommand("seek", (target / 1000.0).toString(), "absolute+exact")
        return true
    }

    override suspend fun restoreQuality(savedCheckpoint: com.nuvio.app.features.player.PlayerQualityCheckpoint): Boolean {
        val current = qualityCheckpoint() ?: return false
        if (current.durationMs <= 0) return false
        val checkpoint = savedCheckpoint.withLocalSubtitleFiles()
        val external = checkpoint.tracks.filter { it.selected && it.externalUrl != null }
        external.forEach { track ->
            // mpv would send the stream's headers with it: only a local copy is loaded.
            if (current.tracks.none { it.externalUrl == track.externalUrl } && !isHttpUrl(track.externalUrl!!) && isAllowedSubtitleLocation(track.externalUrl))
                qualityCommand("sub-add", track.externalUrl!!, when (track.role) { "forced" -> "select+forced"; "forced+hearing-impaired" -> "select+forced+hearing-impaired"; "hearing-impaired" -> "select+hearing-impaired"; else -> "select" }, track.title, track.language.orEmpty())
        }
        val tracks = readQualityTracks(::qualityGet)
        if (qualityCompatibility(checkpoint, tracks, current.durationMs) != null) error("Selected tracks cannot be preserved")
        for (type in listOf("audio", "sub")) {
            val selected = checkpoint.tracks.firstOrNull { it.type == type && it.selected }
            val property = if (type == "audio") "aid" else "sid"
            val match = selected?.let { qualityTrackMatch(it, tracks) ?: error("Track unavailable") }
            check(qualitySet(property, match?.id?.toString() ?: "no"))
        }
        setPlaybackSpeed(checkpoint.speed)
        check(qualitySet("speed", checkpoint.speed.toString()))
        check(qualitySet("volume", checkpoint.volume.toString()))
        currentVolumeLevel = desktopPlayerVolumeLevelFromPlayed(checkpoint.volume, sleepFadeFactor, currentVolumeLevel)
        check(qualitySet("mute", if (checkpoint.muted) "yes" else "no"))
        check(qualitySet("sub-delay", (checkpoint.subtitleDelayMs / 1000.0).toString()))
        val position = ((qualityGet("time-pos").toDoubleOrNull() ?: return false) * 1000).toLong()
        if (kotlin.math.abs(position - checkpoint.positionMs) > 1500) {
            qualityCommand("seek", (checkpoint.positionMs / 1000.0).toString(), "absolute+exact")
            return false
        }
        if (kotlin.math.abs(snapshot().playbackSpeed - checkpoint.speed) > .01f) return false
        val restored = readQualityTracks(::qualityGet)
        return checkpoint.tracks.filter { it.selected }.all { selected ->
            qualityTrackMatch(selected, restored.filter { it.selected }) != null
        } && (checkpoint.tracks.any { it.type == "sub" && it.selected } || restored.none { it.type == "sub" && it.selected })
    }

    override fun getAudioTracks(): List<AudioTrack> =
        decodeTracks { NativePlayerBridge.audioTracksJson(it) }.map { track ->
            AudioTrack(
                index = track.index,
                id = track.id,
                label = track.label,
                language = track.language.takeUnless(String::isBlank),
                isSelected = track.selected,
            )
        }

    override suspend fun getChapters(): List<PlayerChapter> {
        if (!PlayerSettingsRepository.uiState.value.androidExoChaptersEnabled) return emptyList()
        val current = handle.takeIf { it != 0L } ?: return emptyList()
        val count = NativePlayerBridge.stringProperty(current, "chapter-list/count").toIntOrNull() ?: return emptyList()
        return (0 until count).mapNotNull { index ->
            val seconds = NativePlayerBridge.stringProperty(current, "chapter-list/$index/time").toDoubleOrNull()
                ?: return@mapNotNull null
            PlayerChapter(
                startMs = (seconds * 1000.0).toLong(),
                title = NativePlayerBridge.stringProperty(current, "chapter-list/$index/title").takeIf { it.isNotBlank() },
            )
        }
    }

    override fun setVideoMarginRight(fraction: Float) {
        // mpv scales the whole picture into the space left of the margin; subtitles follow it.
        qualitySet("video-margin-ratio-right", fraction.coerceIn(0f, 0.6f).toString())
    }

    override suspend fun getMediaInfo(): PlayerMediaInfo {
        val current = handle.takeIf { it != 0L } ?: return PlayerMediaInfo()
        return mpvMediaInfo { name -> NativePlayerBridge.stringProperty(current, name).takeIf { it.isNotBlank() } }
    }

    override fun getSubtitleTracks(): List<SubtitleTrack> {
        // The second subtitle's own addon file is not a track to pick, also in the moment between
        // its sub-add and the reconcile pass that records its id.
        val secondaryUrl = (secondarySource as? SecondarySubtitleSource.External)?.url
            ?.let { url -> subtitleFiles.readyPath(url) ?: url }
        val hiddenIds = buildSet {
            secondaryExternalTrackId.takeIf { it >= 0 }?.let(::add)
            if (secondaryUrl != null) {
                readQualityTracks(::qualityGet).forEach { if (it.type == "sub" && it.externalUrl == secondaryUrl) add(it.id) }
            }
        }
        return decodeTracks { NativePlayerBridge.subtitleTracksJson(it) }.mapNotNull { track ->
            val trackId = track.id.toIntOrNull()
            // mpv also marks the second track "selected", which would read as the main subtitle.
            if (trackId != null && trackId in hiddenIds) return@mapNotNull null
            SubtitleTrack(
                index = track.index,
                id = track.id,
                label = track.label,
                language = track.language.takeUnless(String::isBlank),
                isSelected = track.selected && (trackId == null || trackId != secondaryTrackId),
                isExternal = track.external,
                isForced = track.forced || inferForcedSubtitleTrack(
                    label = track.label,
                    language = track.language,
                    trackId = track.id,
                ),
            )
        }
    }

    override fun applyAudioLanguagePreferences(languages: List<String>) {
        handle.takeIf { it != 0L }?.let { NativePlayerBridge.setAudioLanguages(it, languages.joinToString(",")) }
        val trackIndex = findPreferredAudioTrackIndex(getAudioTracks(), languages)
        if (trackIndex >= 0) selectAudioTrack(trackIndex)
        noteStartAudioPreference()
    }

    /** The player screen has chosen the audio track of a loaded file: a held start need not wait for it any longer. */
    private fun noteStartAudioPreference() {
        val current = handle
        if (current != 0L && runCatching { !NativePlayerBridge.isLoading(current) }.getOrDefault(false)) {
            synchronized(lifecycleLock) { startAudioPreferenceHandle = current }
            markStartConfiguredIfReady(current)
        }
    }

    override fun selectAudioTrack(index: Int) {
        val current = handle.takeIf { it != 0L } ?: return
        val tracks = decodeTracks { NativePlayerBridge.audioTracksJson(it) }
        val trackId = resolveTrackId(index, tracks) ?: run {
            log.w { "selectAudioTrack missing track index=$index count=${tracks.size} handle=$current" }
            return
        }
        log.d { "selectAudioTrack index=$index trackId=$trackId count=${tracks.size} handle=$current" }
        val changed = tracks.none { it.id.toIntOrNull() == trackId && it.selected }
        NativePlayerBridge.selectAudioTrack(current, trackId)
        if (changed) noteStartAudioChainChanged(current)
        noteStartAudioPreference()
    }

    override fun selectSubtitleTrack(index: Int) {
        val current = handle.takeIf { it != 0L } ?: return
        if (index < 0) {
            log.d { "selectSubtitleTrack off handle=$current" }
            NativePlayerBridge.selectSubtitleTrack(current, -1)
            return
        }
        val tracks = decodeTracks { NativePlayerBridge.subtitleTracksJson(it) }
        val trackId = resolveTrackId(index, tracks) ?: run {
            log.w { "selectSubtitleTrack missing track index=$index count=${tracks.size} handle=$current" }
            return
        }
        log.d { "selectSubtitleTrack index=$index trackId=$trackId count=${tracks.size} handle=$current" }
        NativePlayerBridge.selectSubtitleTrack(current, trackId)
        applyPendingSubtitleSettings()
    }

    override fun setSubtitleUri(url: String) {
        log.d { "setSubtitleUri ${url.toPlaybackLogKey()} handle=$handle" }
        val request = subtitleRequest.incrementAndGet()
        val current = handle.takeIf { it != 0L } ?: return
        nativeClearExternalSubtitles(current)
        if (!isHttpUrl(url)) {
            if (isAllowedSubtitleLocation(url)) {
                nativeAddSubtitle(current, url)
            } else {
                log.w { "subtitle refused ${url.toPlaybackLogKey()}: not a web address or an app file" }
            }
            return
        }
        // mpv sends the stream's headers with every request it makes, so it gets a local copy
        // fetched without them (NUVIO-BUG-139). A newer choice, or the end of this player, wins.
        subtitleCopy(url).whenComplete { file, error ->
            SwingUtilities.invokeLater {
                if (subtitleRequest.get() != request || handle != current || releaseRequested) return@invokeLater
                if (error != null || file == null) {
                    log.w { "subtitle download failed ${url.toPlaybackLogKey()}: ${error?.cause?.message ?: error?.message}" }
                    return@invokeLater
                }
                nativeAddSubtitle(current, file.absolutePath)
            }
        }
    }

    /** A local subtitle mpv may load: one of this player's downloaded copies, or a file in the app's folders. */
    private fun isAllowedSubtitleLocation(location: String): Boolean =
        subtitleFiles.isCopy(location) || isAllowedPlaybackUrl(location)

    /** Bumped by every main subtitle change, so a download that finishes late cannot add an old choice. */
    private val subtitleRequest = java.util.concurrent.atomic.AtomicInteger()

    /** The local copy of an http(s) subtitle, with the current stream's headers only for its own origin. */
    private fun subtitleCopy(url: String): java.util.concurrent.CompletableFuture<java.io.File> {
        val source = pendingSource
        return subtitleFiles.copy(url, source?.sourceUrl, source?.headerLines?.toHeaderMap().orEmpty())
    }

    /** A quality checkpoint whose external subtitles are local files mpv may load. */
    private suspend fun com.nuvio.app.features.player.PlayerQualityCheckpoint.withLocalSubtitleFiles(): com.nuvio.app.features.player.PlayerQualityCheckpoint {
        if (tracks.none { it.externalUrl != null }) return this
        return copy(
            tracks = tracks.map { track ->
                // Only selected tracks are added back.
                val location = track.externalUrl?.takeIf { track.selected } ?: return@map track
                val url = subtitleFiles.originalOfMissingCopy(location) ?: location
                if (!isHttpUrl(url)) return@map track
                val local = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { subtitleCopy(url).get(60, TimeUnit.SECONDS).absolutePath }.getOrNull()
                }
                track.copy(externalUrl = local ?: url)
            },
        )
    }

    override fun clearExternalSubtitle() {
        log.d { "clearExternalSubtitle handle=$handle" }
        subtitleRequest.incrementAndGet()
        handle.takeIf { it != 0L }?.let(nativeClearExternalSubtitles)
    }

    override fun clearExternalSubtitleAndSelect(trackIndex: Int) {
        subtitleRequest.incrementAndGet()
        val current = handle.takeIf { it != 0L } ?: return
        val trackId = if (trackIndex < 0) {
            -1
        } else {
            val tracks = decodeTracks { NativePlayerBridge.subtitleTracksJson(it) }
            resolveTrackId(trackIndex, tracks) ?: run {
                log.w { "clearExternalSubtitleAndSelect missing track index=$trackIndex count=${tracks.size} handle=$current" }
                return
            }
        }
        log.d { "clearExternalSubtitleAndSelect trackIndex=$trackIndex trackId=$trackId handle=$current" }
        NativePlayerBridge.clearExternalSubtitlesAndSelect(current, trackId)
        applyPendingSubtitleSettings()
    }

    // Two subtitles: mpv decodes the second track (secondary-sid) with its own drawing hidden, and
    // the controls draw its text above the main subtitle, smaller and in a quieter colour.
    @Volatile
    private var secondarySource: SecondarySubtitleSource? = null

    /** mpv id of the track shown as the second subtitle, or -1. */
    @Volatile
    private var secondaryTrackId = -1

    /** mpv id of the addon file loaded only for the second subtitle, or -1. */
    @Volatile
    private var secondaryExternalTrackId = -1
    private var secondaryPoll: ScheduledFuture<*>? = null
    private var secondaryReconciledAt = 0L
    private var secondaryAddRequestedAt = 0L
    private var secondaryCopyRequestedAt = 0L
    private var secondaryHiddenOnHandle = 0L

    @Volatile
    private var lastSecondaryScript: String? = null

    override fun setSecondarySubtitle(source: SecondarySubtitleSource?) {
        log.d { "setSecondarySubtitle ${source?.let { it::class.simpleName }} handle=$handle" }
        synchronized(secondaryLock) {
            secondarySource = source
            secondaryReconciledAt = 0L
            secondaryAddRequestedAt = 0L
            secondaryCopyRequestedAt = 0L
            if (source == null) {
                secondaryPoll?.cancel(false)
                secondaryPoll = null
            } else if (secondaryPoll == null) {
                secondaryPoll = secondarySubtitlePoller.scheduleWithFixedDelay(
                    { runCatching { pollSecondarySubtitle() }.onFailure { log.w { "second subtitle poll failed: ${it.message}" } } },
                    0L,
                    SECONDARY_SUBTITLE_POLL_MS,
                    TimeUnit.MILLISECONDS,
                )
            }
        }
        if (source == null) {
            if (secondaryTrackId >= 0) qualitySet("secondary-sid", "no")
            removeSecondaryExternalTrack()
            secondaryTrackId = -1
            publishSecondarySubtitle(handle, "", "")
        }
    }

    private fun removeSecondaryExternalTrack() {
        val id = secondaryExternalTrackId.takeIf { it >= 0 } ?: return
        secondaryExternalTrackId = -1
        qualityCommand("sub-remove", id.toString())
    }

    private fun pollSecondarySubtitle() {
        val current = handle
        if (current == 0L || releaseRequested) return
        val now = System.currentTimeMillis()
        synchronized(secondaryLock) {
            val source = secondarySource ?: return
            if (now - secondaryReconciledAt >= SECONDARY_SUBTITLE_RECONCILE_MS) {
                secondaryReconciledAt = now
                reconcileSecondarySubtitle(current, source, now)
            }
        }
        val text = if (secondaryTrackId >= 0) qualityGet("secondary-sub-text") else ""
        publishSecondarySubtitle(current, text, qualityGet("sub-text"))
    }

    /**
     * Keeps mpv's secondary-sid on the wanted track. Runs every half second because a main
     * subtitle change (sub-remove of every addon file), a quality switch or a new file can drop it.
     */
    private fun reconcileSecondarySubtitle(current: Long, source: SecondarySubtitleSource, now: Long) {
        if (secondaryHiddenOnHandle != current && qualitySet("secondary-sub-visibility", "no")) {
            secondaryHiddenOnHandle = current
        }
        // mpv's own track list, in the order getSubtitleTracks numbers it. This pass runs twice a
        // second for as long as the player is open, so it must not go through the bridge's
        // Objective-C track listing (NUVIO-BUG-124).
        fun subtitleTracks() = readQualityTracks(::qualityGet).filter { it.type == "sub" }
        val wantedId = when (source) {
            is SecondarySubtitleSource.BuiltIn -> {
                if (secondaryExternalTrackId >= 0) removeSecondaryExternalTrack()
                subtitleTracks().getOrNull(source.trackIndex)?.id
            }
            is SecondarySubtitleSource.External -> {
                val location = secondarySubtitleLocation(source.url, now)
                val loaded = location?.let { path -> subtitleTracks().lastOrNull { it.externalUrl == path } }
                if (loaded == null) {
                    secondaryExternalTrackId = -1
                    // sub-add without "select" leaves the main subtitle alone; the next pass finds it.
                    if (location != null && now - secondaryAddRequestedAt >= SECONDARY_SUBTITLE_ADD_RETRY_MS) {
                        secondaryAddRequestedAt = now
                        qualityCommand("sub-add", location, "auto")
                    }
                    null
                } else {
                    secondaryExternalTrackId = loaded.id
                    loaded.id
                }
            }
        }
        // mpv refuses the main track as the second one; show nothing until they differ.
        val mainId = qualityGet("sid").toIntOrNull()
        val target = wantedId?.takeIf { it != mainId }
        if (target == null) {
            if (secondaryTrackId >= 0 || qualityGet("secondary-sid").toIntOrNull() != null) qualitySet("secondary-sid", "no")
            secondaryTrackId = -1
            return
        }
        if (qualityGet("secondary-sid").toIntOrNull() != target) qualitySet("secondary-sid", target.toString())
        secondaryTrackId = target
    }

    /** The second subtitle's file for mpv: an http(s) one only once its local copy is ready. */
    private fun secondarySubtitleLocation(url: String, now: Long): String? {
        if (!isHttpUrl(url)) return url.takeIf { isAllowedSubtitleLocation(it) }
        subtitleFiles.readyPath(url)?.let { return it }
        if (now - secondaryCopyRequestedAt >= SECONDARY_SUBTITLE_ADD_RETRY_MS) {
            secondaryCopyRequestedAt = now
            subtitleCopy(url)
        }
        return null
    }

    private fun publishSecondarySubtitle(current: Long, text: String, mainText: String) {
        if (current == 0L) return
        val mainLines = if (mainText.isBlank()) 0 else mainText.trim().lines().size
        val script = desktopSecondarySubtitleScript(text, mainLines)
        if (script == lastSecondaryScript) return
        lastSecondaryScript = script
        SwingUtilities.invokeLater {
            if (handle == current && !releaseRequested) NativePlayerBridge.evaluateControlsScript(current, script)
        }
    }

    override fun setSubtitleVisible(visible: Boolean) {
        handle.takeIf { it != 0L }?.let { NativePlayerBridge.setSubtitleVisible(it, visible) }
    }

    override fun setSubtitleDelayMs(delayMs: Int) {
        val clamped = delayMs.coerceIn(SUBTITLE_DELAY_MIN_MS, SUBTITLE_DELAY_MAX_MS)
        pendingSubtitleDelayMs = clamped
        handle.takeIf { it != 0L }?.let { current ->
            NativePlayerBridge.setSubtitleDelayMs(current, clamped)
        }
    }

    override fun applySubtitleStyle(style: SubtitleStyleState, useLibass: Boolean) {
        pendingSubtitleStyle = style
        pendingUseLibass = useLibass
        handle.takeIf { it != 0L }?.let { current ->
            applySubtitleStyle(current, style, useLibass)
        }
    }

    private fun applyPendingSubtitleSettings() {
        val current = handle.takeIf { it != 0L } ?: return
        pendingSubtitleDelayMs?.let { delayMs ->
            NativePlayerBridge.setSubtitleDelayMs(current, delayMs)
        }
        pendingSubtitleStyle?.let { style ->
            applySubtitleStyle(current, style, pendingUseLibass)
        }
    }

    private fun applySubtitleStyle(handle: Long, style: SubtitleStyleState, useLibass: Boolean) {
        val shadow = style.toMpvSubtitleShadow()
        NativePlayerBridge.applySubtitleStyle(
            handle = handle,
            textColor = style.textColor.toMpvColorString(),
            backgroundColor = style.backgroundColor.toMpvColorString(),
            outlineColor = shadow.outlineColor,
            outlineSize = shadow.outlineSize,
            bold = style.bold,
            fontSize = style.toMpvSubtitleFontSize(),
            subPos = style.toMpvSubtitlePosition(),
            useLibass = useLibass,
            stripSdh = style.stripSdh,
        )
        NativePlayerBridge.setSubtitleAppearance(
            handle = handle,
            font = SubtitleFontResolver.mpvFontName(style.appearance.fontId),
            fontsDir = SubtitleFontResolver.fontsDir(),
            shadowColor = shadow.color,
            shadowOffset = shadow.offset,
            shadowBlur = shadow.blur,
        )
    }

    private fun decodeTracks(readJson: (Long) -> String): List<NativeMpvTrack> {
        val current = handle.takeIf { it != 0L } ?: return emptyList()
        return runCatching {
            json.decodeFromString<List<NativeMpvTrack>>(readJson(current))
        }.getOrDefault(emptyList())
    }
}

private fun String.toPlaybackLogKey(): String {
    val scheme = substringBefore(':', missingDelimiterValue = "unknown")
        .takeIf { it.isNotBlank() }
        ?: "unknown"
    return "scheme=$scheme length=$length hash=${hashCode()}"
}

private fun String.shouldLogNativeControlEvent(): Boolean {
    val normalized = lowercase()
    if (normalized.startsWith("seekpreview")) return false
    return normalized.contains("audio") ||
        normalized.contains("subtitle") ||
        normalized.contains("speed") ||
        normalized.contains("scrub") ||
        normalized.contains("seek") ||
        normalized.contains("episode") ||
        normalized == "resize" ||
        normalized == "toggle"
}

@Serializable
private data class NativeMpvTrack(
    val index: Int = 0,
    val id: String = "",
    val label: String = "",
    val language: String = "",
    val selected: Boolean = false,
    val forced: Boolean = false,
    val external: Boolean = false,
)

private fun resolveTrackId(index: Int, tracks: List<NativeMpvTrack>): Int? =
    tracks.firstNotNullOfOrNull { track ->
        if (track.index == index) {
            track.id.toIntOrNull()
        } else {
            null
        }
    } ?: tracks.getOrNull(index)?.id?.toIntOrNull()

private fun Color.toMpvColorString(): String {
    val alphaInt = (alpha * 255f).toInt().coerceIn(0, 255)
    val redInt = (red * 255f).toInt().coerceIn(0, 255)
    val greenInt = (green * 255f).toInt().coerceIn(0, 255)
    val blueInt = (blue * 255f).toInt().coerceIn(0, 255)
    return buildString {
        append('#')
        append(alphaInt.toHexByte())
        append(redInt.toHexByte())
        append(greenInt.toHexByte())
        append(blueInt.toHexByte())
    }
}

private fun SubtitleStyleState.toMpvSubtitlePosition(): Int =
    (100 - (bottomOffset / 2)).coerceIn(0, 150)

private const val OUTLINED_SHADOW_OPACITY_SCALE = 0.47f

private data class MpvSubtitleShadow(
    val color: String,
    val offset: Float,
    val blur: Float,
    val outlineColor: String,
    val outlineSize: Float,
)

private fun SubtitleStyleState.toMpvSubtitleShadow(): MpvSubtitleShadow {
    val outlineSize = if (outlineEnabled) outlineWidth.toFloat() else 0f
    val outlineColor = outlineColor.toMpvColorString()
    if (!appearance.shadowEnabled) {
        return MpvSubtitleShadow(
            color = "#00000000",
            offset = 0f,
            blur = 0f,
            outlineColor = outlineColor,
            outlineSize = outlineSize,
        )
    }
    val softened = backgroundColor.alpha == 0f
    val needsGlyphGuard = softened && outlineSize == 0f
    val opacityScale = if (softened && !needsGlyphGuard) OUTLINED_SHADOW_OPACITY_SCALE else 1f
    val shadowAlpha = (appearance.shadowOpacity * 255 / 100 * opacityScale).roundToInt().coerceIn(0, 255)
    return MpvSubtitleShadow(
        color = "#" + shadowAlpha.toHexByte() + "000000",
        offset = appearance.shadowSize.toFloat(),
        blur = if (softened) (appearance.shadowSize * 0.5f + 1f).coerceIn(1.5f, 4f) else 0f,
        outlineColor = if (needsGlyphGuard) "#00000000" else outlineColor,
        outlineSize = if (needsGlyphGuard) 1f else outlineSize,
    )
}

private fun SubtitleStyleState.toMpvSubtitleFontSize(): Float =
    (fontSizeSp * 3f).coerceIn(18f, 96f)

private fun Int.toHexByte(): String {
    val digits = "0123456789ABCDEF"
    val value = coerceIn(0, 255)
    return buildString {
        append(digits[value / 16])
        append(digits[value % 16])
    }
}

/** mpv takes plain paths for local files; file: URLs are decoded to one. */
private fun resolveNativeSourcePath(sourceUrl: String): String =
    if (sourceUrl.startsWith("file:", ignoreCase = true)) {
        runCatching { java.io.File(java.net.URI(sourceUrl)).absolutePath }.getOrElse {
            val stripped = sourceUrl.replaceFirst(Regex("^file:/{1,3}", RegexOption.IGNORE_CASE), "")
            runCatching { java.net.URLDecoder.decode(stripped, "UTF-8") }.getOrDefault(stripped)
        }
    } else {
        sourceUrl
    }

private data class PendingSource(
    val sourceUrl: String,
    val sourceAudioUrl: String?,
    val headerLines: List<String>,
    val playWhenReady: Boolean,
    val initialPositionMs: Long,
    val decoderPriority: Int,
    val nvidiaRtxSuperResolutionEnabled: Boolean,
    val nvidiaRtxHdrEnabled: Boolean,
    val onError: (String?) -> Unit,
)

private fun Map<String, String>.toHeaderLines(): List<String> =
    entries.mapNotNull { (key, value) ->
        val cleanKey = key.trim()
        val cleanValue = value.trim()
        if (cleanKey.isBlank() || cleanValue.isBlank()) {
            null
        } else {
            "$cleanKey: $cleanValue"
        }
    }

private fun List<String>.toHeaderMap(): Map<String, String> =
    mapNotNull { line ->
        val separator = line.indexOf(':')
        if (separator <= 0) return@mapNotNull null
        line.substring(0, separator).trim() to line.substring(separator + 1).trim()
    }.toMap()

private fun String.toPlayerControlsAction(): PlayerControlsAction? =
    when (this) {
        "toggleChrome" -> PlayerControlsAction.ToggleChrome
        "back" -> PlayerControlsAction.Back
        "toggle" -> PlayerControlsAction.TogglePlayback
        "keyboardToggle" -> PlayerControlsAction.KeyboardTogglePlayback
        "seekBack" -> PlayerControlsAction.SeekBack
        "keyboardSeekBack" -> PlayerControlsAction.KeyboardSeekBack
        "seekForward" -> PlayerControlsAction.SeekForward
        "keyboardSeekForward" -> PlayerControlsAction.KeyboardSeekForward
        "keyboardVolumeDown" -> PlayerControlsAction.KeyboardVolumeDown
        "keyboardVolumeUp" -> PlayerControlsAction.KeyboardVolumeUp
        "pictureInPicture", "pip" -> PlayerControlsAction.PictureInPicture
        "resize" -> PlayerControlsAction.ResizeMode
        "speed" -> PlayerControlsAction.Speed
        "subtitles" -> PlayerControlsAction.Subtitles
        "audio" -> PlayerControlsAction.Audio
        "sources" -> PlayerControlsAction.Sources
        "episodes" -> PlayerControlsAction.Episodes
        "external" -> PlayerControlsAction.OpenExternalPlayer
        "continueOnTv" -> PlayerControlsAction.ContinueOnTv
        "submitIntro" -> PlayerControlsAction.SubmitIntro
        "videoSettings" -> PlayerControlsAction.VideoSettings
        else -> null
    }

private data class NativeControlsStructureKey(
    val state: PlayerControlsState,
    val isFullscreen: Boolean,
    val isInPip: Boolean,
)

internal fun PlayerControlsState.toControlsJson(isFullscreen: Boolean, onImageReady: () -> Unit): String =
    buildString {
        append('{')
        appendJsonField("lineupsAvailable", lineupsAvailable)
        append(',')
        appendJsonField("lineupsActive", lineupsActive)
        append(',')
        appendJsonField("title", title)
        append(',')
        appendJsonField("episodeText", episodeText)
        append(',')
        appendJsonField("streamTitle", streamTitle)
        append(',')
        appendJsonField("providerName", providerName)
        append(',')
        appendJsonField("pauseOverlayEnabled", pauseOverlayEnabled)
        append(',')
        appendJsonField("pauseOverlayWatchingLabel", pauseOverlayWatchingLabel)
        append(',')
        appendJsonField("pauseOverlayLogo", pauseOverlayLogo.orEmpty())
        append(',')
        appendJsonField("pauseOverlayEpisodeInfo", pauseOverlayEpisodeInfo)
        append(',')
        appendJsonField("pauseOverlayEpisodeTitle", pauseOverlayEpisodeTitle)
        append(',')
        appendJsonField("pauseOverlayDescription", pauseOverlayDescription)
        append(',')
        appendJsonField("resizeModeLabel", resizeModeLabel)
        append(',')
        appendJsonArrayField("resizeModeOptions", picture.options) { option ->
            append('{')
            appendJsonField("value", option.value.toLong()); append(',')
            appendJsonField("label", option.label)
            append('}')
        }
        append(',')
        appendJsonField("resizeModeValue", picture.value.toLong())
        append(',')
        appendJsonField("pictureLabel", picture.label)
        append(',')
        appendJsonField("brightnessLabel", picture.brightnessLabel)
        append(',')
        appendJsonField("brightness", picture.brightness)
        append(",\"moments\":{")
        appendJsonField("resumePositionMs", moments.resumePositionMs); append(',')
        appendJsonField("awaitingInitialSeek", moments.awaitingInitialSeek); append(',')
        appendJsonField("resumeTemplate", moments.resumeTemplate); append(',')
        appendJsonField("sourceStatus", moments.sourceStatus); append(',')
        appendJsonField("chooseSourceLabel", moments.chooseSourceLabel); append(',')
        appendJsonField("retryLabel", moments.retryLabel); append(',')
        appendJsonField("tryNextSourceLabel", moments.tryNextSourceLabel); append(',')
        appendJsonField("tryNextSourceIndex", moments.tryNextSourceIndex.toLong()); append(',')
        appendJsonField("bufferingPercentTemplate", moments.bufferingPercentTemplate); append(',')
        appendJsonField("rating", moments.rating); append(',')
        appendJsonField("nextEpisodeCountdown", moments.nextEpisodeCountdown.toLong())
        append('}')
        moments.secondSubtitle.let { second ->
            append(",\"secondSubtitle\":{")
            appendJsonField("supported", second.supported); append(',')
            appendJsonField("label", second.label); append(',')
            appendJsonField("mainLabel", second.mainLabel); append(',')
            appendJsonField("optionId", second.optionId)
            append('}')
        }
        moments.sleep.let { sleep ->
            append(",\"sleep\":{")
            appendJsonField("supported", sleep.supported); append(',')
            appendJsonField("option", sleep.option); append(',')
            appendJsonField("phase", sleep.phase); append(',')
            appendJsonField("endsAtEpochMs", sleep.endsAtEpochMs); append(',')
            appendJsonField("endPositionMs", sleep.endPositionMs); append(',')
            appendJsonField("isEpisode", sleep.isEpisode); append(',')
            appendJsonField("stillWatching", sleep.stillWatching); append(',')
            appendJsonField("stillWatchingTitle", sleep.stillWatchingTitle); append(',')
            appendJsonField("stillWatchingText", sleep.stillWatchingText); append(',')
            appendJsonField("stillWatchingImage", sleep.stillWatchingImage)
            append('}')
        }
        append(',')
        appendJsonField("playbackSpeedLabel", playbackSpeedLabel)
        append(',')
        appendJsonField("holdToSpeedEnabled", holdToSpeedEnabled)
        append(',')
        appendJsonField("holdToSpeedValue", holdToSpeedValue)
        append(',')
        appendJsonField("isFullscreen", isFullscreen)
        append(',')
        appendJsonField("volumeLevel", volumeLevel)
        append(',')
        appendJsonField("subtitlesLabel", subtitlesLabel)
        append(',')
        appendJsonField("audioLabel", audioLabel)
        append(',')
        appendJsonField("nightModeLabel", nightModeLabel)
        append(',')
        appendJsonField("uiText", uiText)
        append(',')
        appendJsonField("nightModeErrorLabel", nightModeErrorLabel)
        append(',')
        appendJsonField("nightModeActive", nightModeActive)
        append(',')
        appendJsonField("nightModeErrorToken", nightModeErrorToken)
        append(',')
        appendJsonField("sourcesLabel", sourcesLabel)
        append(',')
        appendJsonField("episodesLabel", episodesLabel)
        append(',')
        appendJsonField("externalPlayerLabel", externalPlayerLabel)
        append(',')
        appendJsonField("tvHandoffLabel", tvHandoffLabel)
        append(',')
        appendJsonField("tvHandoffReady", tvHandoffReady)
        append(',')
        appendJsonField("tvHandoffBusy", tvHandoffBusy)
        append(',')
        appendJsonField("tvHandoffCanResume", tvHandoffCanResume)
        append(',')
        appendJsonField("tvHandoffStatus", tvHandoffStatus)
        append(",\"tvHandoffDevices\":[")
        tvHandoffDevices.forEachIndexed { index, device ->
            if (index > 0) append(',')
            append('{')
            appendJsonField("name", device.name)
            append(',')
            appendJsonField("platform", device.platform)
            append('}')
        }
        append(']')
        append(',')
        appendJsonField("showTvHandoff", showTvHandoff)
        append(',')
        appendJsonField("playLabel", playLabel)
        append(',')
        appendJsonField("pauseLabel", pauseLabel)
        append(',')
        appendJsonField("closeLabel", closeLabel)
        append(',')
        appendJsonField("mutedLabel", mutedLabel)
        append(',')
        appendJsonField("volumeLevelLabelFormat", volumeLevelLabelFormat)
        append(',')
        appendJsonField("submitIntroLabel", submitIntroLabel)
        append(',')
        appendJsonField("videoSettingsLabel", videoSettingsLabel)
        append(',')
        appendJsonField("playbackErrorTitle", playbackErrorTitle)
        append(',')
        appendJsonField("playbackErrorMessage", playbackErrorMessage)
        append(',')
        appendJsonField("playbackErrorActionLabel", playbackErrorActionLabel)
        append(',')
        appendJsonField("sourcesPanelTitle", sourcesPanelTitle)
        append(',')
        appendJsonField("episodesPanelTitle", episodesPanelTitle)
        append(',')
        appendJsonField("streamsPanelTitle", streamsPanelTitle)
        append(',')
        appendJsonField("allFilterLabel", allFilterLabel)
        append(',')
        appendJsonField("reloadLabel", reloadLabel)
        append(',')
        appendJsonField("backLabel", backLabel)
        append(',')
        appendJsonField("panelCloseLabel", panelCloseLabel)
        append(',')
        appendJsonField("cancelLabel", cancelLabel)
        append(',')
        appendJsonField("playingLabel", playingLabel)
        append(',')
        appendJsonField("noStreamsLabel", noStreamsLabel)
        append(',')
        appendJsonField("noEpisodesLabel", noEpisodesLabel)
        append(',')
        appendJsonField("submitIntroPanelTitle", submitIntroPanelTitle)
        append(',')
        appendJsonField("submitIntroSegmentTypeLabel", submitIntroSegmentTypeLabel)
        append(',')
        appendJsonField("submitIntroSegmentIntroLabel", submitIntroSegmentIntroLabel)
        append(',')
        appendJsonField("submitIntroSegmentRecapLabel", submitIntroSegmentRecapLabel)
        append(',')
        appendJsonField("submitIntroSegmentOutroLabel", submitIntroSegmentOutroLabel)
        append(',')
        appendJsonField("submitIntroStartTimeLabel", submitIntroStartTimeLabel)
        append(',')
        appendJsonField("submitIntroEndTimeLabel", submitIntroEndTimeLabel)
        append(',')
        appendJsonField("submitIntroCaptureLabel", submitIntroCaptureLabel)
        append(',')
        appendJsonField("submitIntroSubmitLabel", submitIntroSubmitLabel)
        append(',')
        appendJsonField("p2pConsentTitle", p2pConsentTitle)
        append(',')
        appendJsonField("p2pConsentBody", p2pConsentBody)
        append(',')
        appendJsonField("p2pConsentEnableLabel", p2pConsentEnableLabel)
        append(',')
        appendJsonField("p2pConsentCancelLabel", p2pConsentCancelLabel)
        append(',')
        appendJsonField("speedPanelTitle", speedPanelTitle)
        append(',')
        appendJsonField("audioTracksPanelTitle", audioTracksPanelTitle)
        append(',')
        appendJsonField("noAudioTracksLabel", noAudioTracksLabel)
        append(',')
        appendJsonField("subtitlesPanelTitle", subtitlesPanelTitle)
        append(',')
        appendJsonField("subtitleLanguagesLabel", subtitleLanguagesLabel)
        append(',')
        appendJsonField("subtitleBuiltInTabLabel", subtitleBuiltInTabLabel)
        append(',')
        appendJsonField("subtitleAddonsTabLabel", subtitleAddonsTabLabel)
        append(',')
        appendJsonField("subtitleStyleTabLabel", subtitleStyleTabLabel)
        append(',')
        appendJsonField("forcedLabel", forcedLabel)
        append(',')
        appendJsonField("noneLabel", noneLabel)
        append(',')
        appendJsonField("fetchSubtitlesLabel", fetchSubtitlesLabel)
        append(',')
        appendJsonField("subtitleDelayLabel", subtitleDelayLabel)
        append(',')
        appendJsonField("resetLabel", resetLabel)
        append(',')
        appendJsonField("autoSyncLabel", autoSyncLabel)
        append(',')
        appendJsonField("selectAddonSubtitleFirstLabel", selectAddonSubtitleFirstLabel)
        append(',')
        appendJsonField("loadingSubtitleLinesLabel", loadingSubtitleLinesLabel)
        append(',')
        appendJsonField("fontSizeLabel", fontSizeLabel)
        append(',')
        appendJsonField("outlineLabel", outlineLabel)
        append(',')
        appendJsonField("boldLabel", boldLabel)
        append(',')
        appendJsonField("bottomOffsetLabel", bottomOffsetLabel)
        append(',')
        appendJsonField("colorLabel", colorLabel)
        append(',')
        appendJsonField("textOpacityLabel", textOpacityLabel)
        append(',')
        appendJsonField("outlineColorLabel", outlineColorLabel)
        append(',')
        appendJsonField("fontLabel", fontLabel)
        append(',')
        appendJsonField("backgroundColorLabel", backgroundColorLabel)
        append(',')
        appendJsonField("backgroundOpacityLabel", backgroundOpacityLabel)
        append(',')
        appendJsonField("fontImportLabel", fontImportLabel)
        append(',')
        appendJsonField("fontImportHint", fontImportHint)
        append(',')
        appendJsonField("fontImportError", fontImportError)
        append(',')
        appendJsonField("doneLabel", doneLabel)
        append(',')
        appendJsonField("fontRemoveLabel", fontRemoveLabel)
        append(',')
        appendJsonField("subtitleFontImportFailed", subtitleFontImportFailed)
        append(',')
        appendJsonField("shadowLabel", shadowLabel)
        append(',')
        appendJsonField("shadowOpacityLabel", shadowOpacityLabel)
        append(',')
        appendJsonField("shadowSizeLabel", shadowSizeLabel)
        append(',')
        appendJsonArrayField("subtitleFonts", subtitleFonts) {
            append("{\"id\":").append(it.id.toJsonString())
            append(",\"label\":").append(it.label.toJsonString())
            append('}')
        }
        append(',')
        appendJsonField("noSubtitleLinesFoundLabel", noSubtitleLinesFoundLabel)
        append(',')
        appendJsonField("resetDefaultsLabel", resetDefaultsLabel)
        append(',')
        appendJsonField("onLabel", onLabel)
        append(',')
        appendJsonField("offLabel", offLabel)
        append(',')
        appendJsonField("themeAccentColor", themeAccentColor)
        append(',')
        appendJsonArrayField("themeAccentGradientColors", themeAccentGradientColors) { append(it.toJsonString()) }
        append(',')
        appendJsonField("themeAccentStrongColor", themeAccentStrongColor)
        append(',')
        appendJsonField("themeOnAccentColor", themeOnAccentColor)
        append(',')
        appendJsonField("themeFocusColor", themeFocusColor)
        append(',')
        appendJsonField("themeSelectedSurfaceColor", themeSelectedSurfaceColor)
        append(',')
        appendJsonField("themeSelectedSurfaceHoverColor", themeSelectedSurfaceHoverColor)
        append(',')
        appendJsonField("themeSelectedRingColor", themeSelectedRingColor)
        append(',')
        appendJsonField("themeTimelineFillColor", themeTimelineFillColor)
        append(',')
        appendJsonField("themeTimelineTrackColor", themeTimelineTrackColor)
        append(',')
        appendJsonField("themeBufferingColor", themeBufferingColor)
        append(',')
        appendJsonField("themeBufferingTrackColor", themeBufferingTrackColor)
        append(',')
        appendJsonField("themeControlForegroundColor", themeControlForegroundColor)
        append(',')
        appendJsonField("themeSurfaceElevatedColor", themeSurfaceElevatedColor)
        append(',')
        appendJsonField("themeSurfaceCardColor", themeSurfaceCardColor)
        append(',')
        appendJsonField("themeSurfacePopoverColor", themeSurfacePopoverColor)
        append(',')
        appendJsonField("themeTextPrimaryColor", themeTextPrimaryColor)
        append(',')
        appendJsonField("themeTextSecondaryColor", themeTextSecondaryColor)
        append(',')
        appendJsonField("themeTextMutedColor", themeTextMutedColor)
        append(',')
        appendJsonField("themeBorderDefaultColor", themeBorderDefaultColor)
        append(',')
        appendJsonField("themeDangerColor", themeDangerColor)
        append(',')
        appendJsonField("isPlaying", isPlaying)
        append(',')
        appendJsonField("isLoading", isLoading)
        append(',')
        appendJsonField(
            "pipLabel",
            if (DesktopHostOs.current == DesktopHostOs.WINDOWS ||
                DesktopHostOs.current == DesktopHostOs.MACOS
            ) {
                pipLabel
            } else {
                ""
            },
        )
        append(',')
        appendJsonField("lockLabel", lockLabel)
        append(',')
        appendJsonField("unlockLabel", unlockLabel)
        append(',')
        appendJsonField("isInPip", DesktopPlayerPictureInPicture.isEnabled)
        append(',')
        appendJsonField("controlsVisible", controlsVisible)
        append(',')
        appendJsonArrayField("parentalWarnings", parentalWarnings) { appendParentalWarningJson(it) }
        append(',')
        appendJsonField("showParentalGuide", showParentalGuide)
        append(',')
        appendJsonField("showOpeningOverlay", showOpeningOverlay)
        append(',')
        appendJsonField("openingArtwork", openingArtwork.orEmpty())
        append(',')
        appendJsonField("openingLogo", openingLogo.orEmpty())
        append(',')
        appendJsonField("openingTitle", openingTitle)
        append(',')
        appendJsonField("openingMessage", openingMessage.orEmpty())
        append(',')
        appendJsonField("openingProgress", openingProgress)
        append(',')
        appendJsonField("skipPromptVisible", skipPromptVisible)
        append(',')
        appendJsonField("skipPromptLabel", skipPromptLabel)
        append(',')
        appendJsonField("skipPromptStartMs", skipPromptStartMs)
        append(',')
        appendJsonField("skipPromptEndMs", skipPromptEndMs)
        append(',')
        appendJsonField("skipPromptDismissed", skipPromptDismissed)
        append(',')
        appendJsonArrayField("movieRecommendationItems", movieRecommendationItems) {
            append('{')
            appendJsonField("actionKey", it.actionKey)
            append(',')
            appendJsonField("title", it.title)
            append(',')
            appendJsonField("poster", it.poster)
            append('}')
        }
        append(',')
        appendJsonField("movieRecommendationSessionKey", movieRecommendationSessionKey)
        append(',')
        appendJsonField("movieRecommendationStage", movieRecommendationStage)
        append(',')
        appendJsonField("movieRecommendationDismissed", movieRecommendationDismissed)
        append(',')
        appendJsonField("movieRecommendationCollapsed", movieRecommendationCollapsed)
        append(',')
        appendJsonField("movieRecommendationLabel", movieRecommendationLabel)
        append(',')
        appendJsonField("movieRecommendationCloseLabel", movieRecommendationCloseLabel)
        append(',')
        appendJsonField("nextEpisodeVisible", nextEpisodeVisible)
        append(',')
        appendJsonField("nextEpisodeHeaderLabel", nextEpisodeHeaderLabel)
        append(',')
        appendJsonField("nextEpisodeTitle", nextEpisodeTitle)
        append(',')
        appendJsonField("nextEpisodeThumbnail", nextEpisodeThumbnail)
        append(',')
        appendJsonField("nextEpisodeThumbnailBlurred", nextEpisodeThumbnailBlurred)
        append(',')
        appendJsonField("nextEpisodeStatus", nextEpisodeStatus)
        append(',')
        appendJsonField("nextEpisodeActionLabel", nextEpisodeActionLabel)
        append(',')
        appendJsonField("nextEpisodePlayable", nextEpisodePlayable)
        append(',')
        appendJsonField("showSubmitIntro", showSubmitIntro)
        append(',')
        appendJsonField("showVideoSettings", showVideoSettings)
        append(',')
        appendJsonField("showSources", showSources)
        append(',')
        appendJsonField("showEpisodes", showEpisodes)
        append(',')
        appendJsonField("showExternalPlayer", showExternalPlayer)
        append(',')
        appendJsonField("durationMs", durationMs)
        append(',')
        appendJsonField("positionMs", positionMs)
        append(',')
        appendJsonField("bufferedPositionMs", bufferedPositionMs)
        append(',')
        appendJsonField("sourceIsLoading", sourceIsLoading)
        append(',')
        appendJsonArrayField("sourceFilters", sourceFilters) { appendFilterItemJson(it) }
        append(',')
        appendJsonField("qualityLabel", qualityLabel)
        append(',')
        appendJsonField("qualityPlayingLabelFormat", qualityPlayingLabelFormat)
        append(',')
        appendJsonField("qualityBusy", qualityBusy)
        append(',')
        appendJsonField("qualityStatus", qualityStatus)
        append(',')
        appendJsonField("qualityRequestedHeight", qualityRequestedHeight.toLong())
        append(',')
        appendJsonField("qualityActualHeight", qualityActualHeight.toLong())
        append(',')
        appendJsonArrayField("qualityItems", qualityItems) { item ->
            append('{')
            appendJsonField("height", item.height.toLong()); append(',')
            appendJsonField("enabled", item.enabled); append(',')
            appendJsonField("reason", item.reason)
            append('}')
        }
        append(',')
        appendJsonArrayField("sourceItems", sourceItems) { appendSourceItemJson(it) }
        append(',')
        appendJsonArrayField("episodeItems", episodeItems) { appendEpisodeItemJson(it) }
        append(',')
        appendJsonArrayField("episodeSeasons", episodeSeasons) { appendSeasonItemJson(it) }
        append(',')
        appendJsonField("episodeStreamsVisible", episodeStreamsVisible)
        append(',')
        appendJsonField("episodeStreamsIsLoading", episodeStreamsIsLoading)
        append(',')
        appendJsonField("selectedEpisodeLabel", selectedEpisodeLabel)
        append(',')
        appendJsonArrayField("episodeStreamFilters", episodeStreamFilters) { appendFilterItemJson(it) }
        append(',')
        appendJsonArrayField("episodeStreamItems", episodeStreamItems) { appendSourceItemJson(it) }
        append(',')
        appendJsonField("blurUnwatchedEpisodes", blurUnwatchedEpisodes)
        append(',')
        appendJsonField("submitIntroSegmentType", submitIntroSegmentType)
        append(',')
        appendJsonField("submitIntroContentKey", submitIntroContentKey)
        append(',')
        appendJsonField("submitIntroStartTime", submitIntroStartTime)
        append(',')
        appendJsonField("submitIntroEndTime", submitIntroEndTime)
        append(',')
        appendJsonField("isSubmitIntroSubmitting", isSubmitIntroSubmitting)
        append(',')
        appendJsonField("submitIntroStatusMessage", submitIntroStatusMessage)
        append(',')
        appendJsonField("showP2pConsent", showP2pConsent)
        append(',')
        appendJsonField("subtitleActiveTab", subtitleActiveTab)
        append(',')
        appendJsonArrayField("subtitleLanguageItems", subtitleLanguageItems) { appendSubtitleLanguageItemJson(it) }
        append(',')
        appendJsonArrayField("subtitleOptionItems", subtitleOptionItems) { appendSubtitleOptionItemJson(it) }
        append(',')
        appendJsonField("selectedSubtitleLanguageKey", selectedSubtitleLanguageKey)
        append(',')
        appendJsonField("selectedSubtitleOptionId", selectedSubtitleOptionId)
        append(',')
        appendJsonArrayField("addonSubtitleItems", addonSubtitleItems) { appendAddonSubtitleItemJson(it) }
        append(',')
        appendJsonField("isLoadingAddonSubtitles", isLoadingAddonSubtitles)
        append(',')
        appendJsonField("selectedAddonSubtitleId", selectedAddonSubtitleId)
        append(',')
        appendJsonField("useCustomSubtitles", useCustomSubtitles)
        append(',')
        appendJsonField("subtitleDelayMs", subtitleDelayMs)
        append(',')
        appendJsonField("hasSelectedAddonSubtitle", hasSelectedAddonSubtitle)
        append(',')
        appendJsonField("subtitleAutoSyncCapturedPositionMs", subtitleAutoSyncCapturedPositionMs)
        append(',')
        appendJsonArrayField("subtitleAutoSyncCues", subtitleAutoSyncCues) { appendSubtitleCueItemJson(it) }
        append(',')
        appendJsonField("subtitleAutoSyncIsLoading", subtitleAutoSyncIsLoading)
        append(',')
        appendJsonField("subtitleAutoSyncErrorMessage", subtitleAutoSyncErrorMessage)
        append(',')
        appendJsonField("subtitleStyle", subtitleStyle)
        append(',')
        appendJsonArrayField("subtitleColorSwatches", SubtitleColorSwatches.map { it.toStorageHexString() }) { append(it.toJsonString()) }
        append(',')
        appendJsonArrayField("subtitleOutlineColorSwatches", SubtitleOutlineColorSwatches.map { it.toStorageHexString() }) { append(it.toJsonString()) }
        append(',')
        appendJsonField("closeModalsToken", closeModalsToken)
        append(',')
        appendJsonField("submitIntroSuccessToken", submitIntroSuccessToken)
        append(',')
        appendJsonField("notificationMessage", notificationMessage)
        append(',')
        appendJsonField("notificationToken", notificationToken)
        append(',')
        appendJsonArrayField("badges", badges) {
            append("{\"name\":").append(it.name.toJsonString())
            append(",\"imageUrl\":").append(it.imageURL.toJsonString())
            append(",\"tagColor\":").append(it.tagColor.toJsonString())
            append(",\"tagStyle\":").append(it.tagStyle.toJsonString())
            append(",\"borderColor\":").append(it.borderColor.toJsonString())
            append('}')
        }
        append(',')
        appendJsonArrayField("chapters", chapters) {
            append("{\"startMs\":").append(it.startMs)
            append(",\"title\":").append(it.title.toJsonString())
            append('}')
        }
        append(',')
        appendJsonField("chapterTitleEnabled", chapterTitleEnabled)
        append(',')
        appendJsonField("seekPreviewThumbnails", seekPreviewThumbnails)
        append(',')
        appendJsonField("chaptersLabel", chaptersLabel)
        append(',')
        appendJsonField("chaptersPanelTitle", chaptersPanelTitle)
        append(',')
        appendJsonField("chapterRemainingTemplate", chapterRemainingTemplate)
        append(',')
        appendJsonField("autoSyncedLabel", autoSyncedLabel)
        append(',')
        appendJsonField("streamInfoLabel", streamInfoLabel)
        append(',')
        appendJsonArrayField("streamInfoSections", streamInfoSections) { section ->
            append("{\"title\":").append(section.title.toJsonString())
            append(",\"logo\":").append((section.logo ?: "").toJsonString())
            append(",\"name\":").append((section.name ?: "").toJsonString())
            append(",\"subtitle\":").append((section.subtitle ?: "").toJsonString())
            append(",\"description\":").append((section.description ?: "").toJsonString())
            append(",\"items\":[")
            section.items.forEachIndexed { index, item ->
                if (index > 0) append(',')
                append("{\"label\":").append(item.label.toJsonString())
                append(",\"value\":").append(item.value.toJsonString())
                append('}')
            }
            append("]}")
        }
        append(",\"party\":")
        append(partyJson.encodeToString(PlayerControlPartyState.serializer(), party.withWebviewImages(onImageReady)))
        append('}')
    }

private val partyJson = Json { encodeDefaults = true }

private fun PlayerControlPartyState.withWebviewImages(onImageReady: () -> Unit): PlayerControlPartyState =
    copy(profile = profile.copy(imageUrl = if (active) "" else WebviewImages.resolve(profile.imageUrl, onImageReady)))

private fun PlayerControlsState.nativeControlsStructureKey(): PlayerControlsState =
    copy(
        isPlaying = false,
        isLoading = false,
        durationMs = 0L,
        positionMs = 0L,
        bufferedPositionMs = 0L,
    )

private fun StringBuilder.appendJsonField(name: String, value: String) {
    append('"').append(name).append("\":")
    append(value.toJsonString())
}

private fun StringBuilder.appendJsonField(name: String, value: Map<String, String>) {
    append('"').append(name).append("\":{")
    value.entries.forEachIndexed { index, (key, text) ->
        if (index > 0) append(',')
        append(key.toJsonString()).append(':').append(text.toJsonString())
    }
    append('}')
}

private fun StringBuilder.appendJsonField(name: String, value: Boolean) {
    append('"').append(name).append("\":").append(value)
}

private fun StringBuilder.appendJsonField(name: String, value: Long) {
    append('"').append(name).append("\":").append(value)
}

private fun StringBuilder.appendJsonField(name: String, value: Float?) {
    append('"').append(name).append("\":")
    if (value == null || value.isNaN() || value.isInfinite()) {
        append("null")
    } else if (name == "holdToSpeedValue") {
        append(value.coerceIn(1f, 4f))
    } else if (name == "brightness") {
        append(value.coerceDesktopBrightness())
    } else {
        append(value.coerceIn(0f, 1f))
    }
}

private fun StringBuilder.appendJsonField(name: String, value: Int) {
    append('"').append(name).append("\":").append(value)
}

private fun StringBuilder.appendJsonField(name: String, value: SubtitleStyleState) {
    append('"').append(name).append("\":")
    appendSubtitleStyleJson(value)
}

private inline fun <T> StringBuilder.appendJsonArrayField(
    name: String,
    values: List<T>,
    appendValue: StringBuilder.(T) -> Unit,
) {
    append('"').append(name).append("\":[")
    values.forEachIndexed { index, value ->
        if (index > 0) append(',')
        appendValue(value)
    }
    append(']')
}

private fun StringBuilder.appendFilterItemJson(item: PlayerControlFilterItem) {
    append('{')
    appendJsonField("id", item.id)
    append(',')
    appendJsonField("label", item.label)
    append(',')
    appendJsonField("isSelected", item.isSelected)
    append(',')
    appendJsonField("isLoading", item.isLoading)
    append(',')
    appendJsonField("hasError", item.hasError)
    append('}')
}

private fun StringBuilder.appendSeasonItemJson(item: PlayerControlSeasonItem) {
    append('{')
    appendJsonField("season", item.season)
    append(',')
    appendJsonField("label", item.label)
    append(',')
    appendJsonField("isSelected", item.isSelected)
    append('}')
}

private fun StringBuilder.appendSourceItemJson(item: PlayerControlSourceItem) {
    append('{')
    appendJsonField("index", item.index)
    append(',')
    appendJsonField("filterId", item.filterId)
    append(',')
    appendJsonField("label", item.label)
    append(',')
    appendJsonField("subtitle", item.subtitle)
    append(',')
    appendJsonField("addonName", item.addonName)
    append(',')
    appendJsonField("addonLogo", item.addonLogo)
    append(',')
    appendJsonField("showAddonLogo", item.showAddonLogo)
    append(',')
    appendJsonField("isCurrent", item.isCurrent)
    append(',')
    appendJsonField("isEnabled", item.isEnabled)
    append(',')
    appendJsonField("formattedSize", item.formattedSize)
    append(',')
    appendJsonField("badgePlacement", item.badgePlacement)
    append(',')
    appendJsonField("quality", item.quality)
    append(',')
    appendJsonField("qualityRank", item.qualityRank)
    append(',')
    appendJsonField("headline", item.headline)
    append(',')
    appendJsonField("details", item.details)
    append(',')
    appendJsonField("releaseName", item.releaseName)
    append(',')
    appendJsonArrayField("languages", item.languages) { append(it.toJsonString()) }
    append(',')
    appendJsonArrayField("audioTags", item.audioTags) { append(it.toJsonString()) }
    append(',')
    appendJsonArrayField("badges", item.badges) { badge ->
        append('{')
        appendJsonField("name", badge.name)
        append(',')
        appendJsonField("imageURL", badge.imageURL)
        append(',')
        appendJsonField("tagColor", badge.tagColor)
        append(',')
        appendJsonField("tagStyle", badge.tagStyle)
        append(',')
        appendJsonField("borderColor", badge.borderColor)
        append('}')
    }
    append('}')
}

private fun StringBuilder.appendEpisodeItemJson(item: PlayerControlEpisodeItem) {
    append('{')
    appendJsonField("index", item.index)
    append(',')
    appendJsonField("id", item.id)
    append(',')
    appendJsonField("title", item.title)
    append(',')
    appendJsonField("code", item.code)
    append(',')
    appendJsonField("overview", item.overview)
    append(',')
    appendJsonField("thumbnail", item.thumbnail)
    append(',')
    appendJsonField("released", item.released)
    append(',')
    appendJsonField("season", item.season)
    append(',')
    appendJsonField("episode", item.episode)
    append(',')
    appendJsonField("isCurrent", item.isCurrent)
    append(',')
    appendJsonField("isWatched", item.isWatched)
    append(',')
    appendJsonField("runtime", item.runtime)
    append(',')
    appendJsonField("progress", item.progress)
    append('}')
}

private fun StringBuilder.appendAddonSubtitleItemJson(item: PlayerControlAddonSubtitleItem) {
    append('{')
    appendJsonField("index", item.index)
    append(',')
    appendJsonField("id", item.id)
    append(',')
    appendJsonField("display", item.display)
    append(',')
    appendJsonField("language", item.language)
    append(',')
    appendJsonField("languageLabel", item.languageLabel)
    append(',')
    appendJsonField("addonName", item.addonName)
    append(',')
    appendJsonField("isSelected", item.isSelected)
    append('}')
}

private fun StringBuilder.appendSubtitleLanguageItemJson(item: PlayerControlSubtitleLanguageItem) {
    append('{')
    appendJsonField("key", item.key)
    append(',')
    appendJsonField("label", item.label)
    append(',')
    appendJsonField("count", item.count)
    append(',')
    appendJsonField("isSelected", item.isSelected)
    append('}')
}

private fun StringBuilder.appendSubtitleOptionItemJson(item: PlayerControlSubtitleOptionItem) {
    append('{')
    appendJsonField("id", item.id)
    append(',')
    appendJsonField("languageKey", item.languageKey)
    append(',')
    appendJsonField("kind", item.kind)
    append(',')
    appendJsonField("index", item.index)
    append(',')
    appendJsonField("sourceLabel", item.sourceLabel)
    append(',')
    appendJsonField("title", item.title)
    append(',')
    appendJsonField("metadata", item.metadata)
    append(',')
    appendJsonField("isSelected", item.isSelected)
    append(',')
    appendJsonField("isAutoSynced", item.isAutoSynced)
    append('}')
}

private fun StringBuilder.appendSubtitleCueItemJson(item: PlayerControlSubtitleCueItem) {
    append('{')
    appendJsonField("index", item.index)
    append(',')
    appendJsonField("timeMs", item.timeMs)
    append(',')
    appendJsonField("timeLabel", item.timeLabel)
    append(',')
    appendJsonField("text", item.text)
    append('}')
}

private fun StringBuilder.appendParentalWarningJson(item: ParentalWarning) {
    append('{')
    appendJsonField("label", item.label)
    append(',')
    appendJsonField("severity", item.severity)
    append('}')
}

private fun StringBuilder.appendSubtitleStyleJson(style: SubtitleStyleState) {
    append('{')
    appendJsonField("textColor", style.textColor.toStorageHexString())
    append(',')
    appendJsonField("outlineColor", style.outlineColor.toStorageHexString())
    append(',')
    appendJsonField("backgroundColor", style.backgroundColor.toStorageHexString())
    append(',')
    appendJsonField("outlineEnabled", style.outlineEnabled)
    append(',')
    appendJsonField("bold", style.bold)
    append(',')
    appendJsonField("fontSizeSp", style.fontSizeSp)
    append(',')
    appendJsonField("bottomOffset", style.bottomOffset)
    append(',')
    appendJsonField("fontId", style.appearance.fontId)
    append(',')
    appendJsonField("shadowEnabled", style.appearance.shadowEnabled)
    append(',')
    appendJsonField("shadowOpacity", style.appearance.shadowOpacity)
    append(',')
    appendJsonField("shadowSize", style.appearance.shadowSize)
    append('}')
}

private fun String.toJsonString(): String =
    buildString(length + 2) {
        append('"')
        for (char in this@toJsonString) {
            when (char) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> {
                    if (char.code < 0x20) {
                        append("\\u")
                        append(char.code.toString(16).padStart(4, '0'))
                    } else {
                        append(char)
                    }
                }
            }
        }
        append('"')
    }

/** The script that hands the controls mpv's cache fill ([percent], 0–100) and fill speed. */
internal fun desktopBufferingScript(percent: Int?, bytesPerSecond: Long?): String {
    val p = percent?.coerceIn(0, 100) ?: -1
    // Rounded to 10 kB/s so the script only changes when the label could.
    val speed = bytesPerSecond?.takeIf { it > 0 }?.let { (it / 10_000L) * 10_000L } ?: 0L
    return "window.playerBuffering&&window.playerBuffering({percent:$p,bytesPerSecond:$speed})"
}

/** Hands the controls the second subtitle's text and how many lines the main subtitle has. */
internal fun desktopSecondarySubtitleScript(text: String, mainLines: Int): String {
    val escaped = buildString {
        text.trim().forEach { char ->
            when (char) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> Unit
                '\u2028', '\u2029' -> append(' ')
                '<' -> append("\\u003c")
                else -> if (char < ' ') append(' ') else append(char)
            }
        }
    }
    return "window.playerSecondSubtitle&&window.playerSecondSubtitle({text:\"$escaped\",mainLines:$mainLines})"
}

/** Set to "yes" on mpv once the start's audio setup is done. The macOS bridge holds the start for it. */
private const val START_CONFIGURED_PROPERTY = "user-data/nuvio/start-configured"

/** How long a ready start waits for the player screen to choose the audio track before it begins anyway. */
private const val START_AUDIO_PREFERENCE_WAIT_NANOS = 1_200_000_000L
