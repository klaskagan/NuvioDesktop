package com.nuvio.app.features.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.nuvio.app.features.streams.StreamBadge

interface PlayerEngineController {
    val playbackEngine: AndroidPlaybackEngine? get() = null
    /** True while the engine's own controls page receives and handles keyboard shortcuts. */
    val handlesKeyboardShortcuts: Boolean get() = false
    suspend fun prepareBufferedQuality(choice: PlayerQualityChoice, checkpoint: PlayerQualityCheckpoint): BufferedPlayerQuality? = null
    suspend fun restoreQuickQuality(checkpoint: PlayerQualityCheckpoint): Boolean = restoreQuality(checkpoint)
    fun qualityCheckpoint(): PlayerQualityCheckpoint? = null
    suspend fun restoreQuality(checkpoint: PlayerQualityCheckpoint): Boolean = false
    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    fun trySeekTo(positionMs: Long): Boolean {
        seekTo(positionMs)
        return true
    }
    fun seekBy(offsetMs: Long)
    fun retry()
    /** Loads the current source again and starts it at [positionMs]. */
    fun retryFrom(positionMs: Long) = retry()
    fun setPlaybackSpeed(speed: Float)
    fun setMuted(muted: Boolean) {}
    /** Adjusts output volume by [deltaFraction] on a 0..1 scale; true when the platform applied it. */
    fun adjustVolumeBy(deltaFraction: Float): Boolean = false
    fun getAudioTracks(): List<AudioTrack>
    fun getSubtitleTracks(): List<SubtitleTrack>
    fun applyAudioLanguagePreferences(languages: List<String>)
    fun selectAudioTrack(index: Int)
    fun selectSubtitleTrack(index: Int)
    fun setSubtitleUri(url: String)
    fun clearExternalSubtitle()
    fun clearExternalSubtitleAndSelect(trackIndex: Int)
    fun applySubtitleStyle(style: SubtitleStyleState, useLibass: Boolean = false) {}
    fun applySubtitlePreferences(
        preferredLanguage: String,
        secondaryPreferredLanguage: String? = null,
        useForcedSubtitles: Boolean,
        autoSelectionApplied: Boolean,
        hasActiveSubtitle: Boolean,
        useCustomSubtitles: Boolean = false,
    ) {}
    fun setSubtitleVisible(visible: Boolean) {}
    /**
     * Desktop: decodes a second subtitle track next to the main one (mpv secondary-sid) and hands
     * its text to the controls, which draw it above the main subtitle. Null turns it off.
     * [onUnavailable] runs on the UI thread when the file can't be loaded and was given up.
     */
    fun setSecondarySubtitle(source: SecondarySubtitleSource?, onUnavailable: () -> Unit = {}) {}
    /** Desktop: keeps the right [fraction] of the window free of picture (the docked party chat). */
    fun setVideoMarginRight(fraction: Float) {}
    fun setSubtitleDelayMs(delayMs: Int) {}
    /** Whether [setAudioDelayMs] has an effect; the player hides the audio delay control otherwise. */
    val supportsAudioDelay: Boolean get() = false
    /** Plays the audio [delayMs] later than the video; negative values play it earlier. */
    fun setAudioDelayMs(delayMs: Int) {}
    /** Whether [setAudioAmplificationDb] has an effect; the player hides the amplification control otherwise. */
    val supportsAudioAmplification: Boolean get() = false
    /** Boosts the audio by [db] decibels, from 0 (off) to [AUDIO_AMPLIFICATION_MAX_DB]. */
    fun setAudioAmplificationDb(db: Int) {}
    /** Whether the audio playing now goes through a downmix whose center level [setCenterMixLevelDb] changes. */
    fun isCenterMixActive(): Boolean = false
    /** Center channel level in the downmix, from [CENTER_MIX_LEVEL_MIN_DB] to [CENTER_MIX_LEVEL_MAX_DB]. */
    fun setCenterMixLevelDb(db: Int) {}
    /**
     * Whether [setNightModeEnabled] has an effect in the Compose audio panel. Desktop toggles Night
     * Mode from its HTML controls instead and leaves this false.
     */
    val supportsNightMode: Boolean get() = false
    fun isNightModeActive(): Boolean = false
    /** Applies [NIGHT_MODE_AUDIO_FILTER]; true when the engine now matches [enabled]. */
    fun setNightModeEnabled(enabled: Boolean): Boolean = false
    fun configureIosVideoOutput(settings: PlayerSettingsUiState) {}
    fun updateNowPlayingMetadata(info: PlayerNowPlayingInfo) {}
    fun clearNowPlayingInfo() {}

    /** Optional barrier for platforms that must release native resources before their route is removed. */
    fun releaseBeforeNavigation(
        onReleased: () -> Unit,
        onReleaseFailed: (String) -> Unit = {},
    ) {
        onReleased()
    }

    suspend fun getMediaInfo(): PlayerMediaInfo = PlayerMediaInfo()
    /** The loaded file's chapters, unsorted; empty when the engine cannot read them. */
    suspend fun getChapters(): List<PlayerChapter> = emptyList()
}

enum class PlayerControlsAction {
    ToggleChrome,
    RevealLockedOverlay,
    Back,
    TogglePlayback,
    KeyboardTogglePlayback,
    SeekBack,
    KeyboardSeekBack,
    SeekForward,
    KeyboardSeekForward,
    KeyboardVolumeDown,
    KeyboardVolumeUp,
    PictureInPicture,
    ResizeMode,
    Speed,
    Subtitles,
    Audio,
    Sources,
    Episodes,
    OpenExternalPlayer,
    ContinueOnTv,
    SubmitIntro,
    LockToggle,
    VideoSettings,
    DoubleTapSeekBack,
    DoubleTapSeekForward,
}

data class PlayerControlTvDevice(val name: String, val platform: String)
data class PlayerControlSubtitleFont(
    val id: String,
    val label: String,
)

data class PlayerControlChapter(
    val startMs: Long,
    val title: String,
)

data class PlayerControlInfoItem(
    val label: String,
    val value: String,
)

data class PlayerControlInfoSection(
    val title: String,
    val logo: String? = null,
    val name: String? = null,
    val subtitle: String? = null,
    val description: String? = null,
    val items: List<PlayerControlInfoItem> = emptyList(),
)

data class PlayerControlResizeOption(
    val value: Int,
    val label: String,
)

data class PlayerControlPicture(
    val label: String = "Picture",
    /** [PlayerResizeMode.ordinal] of the current mode. */
    val value: Int = 0,
    val options: List<PlayerControlResizeOption> = emptyList(),
    val brightnessLabel: String = "Brightness",
    /** Video-only brightness, 0.2 to 1.5 (1.0 unchanged). Desktop fills it from its own setting. */
    val brightness: Float = 1f,
)

/**
 * What the opening screen and the moments (buffering, playback error, parental guide) show beyond
 * the base state. Grouped because [PlayerControlsState] is at the JVM constructor limit.
 */
data class PlayerControlMoments(
    /** Where the opening will start playback, or 0 when it starts from the beginning. */
    val resumePositionMs: Long = 0L,
    /** "Resuming from {time}". */
    val resumeTemplate: String = "Resuming from {time}",
    /** Says that a source failed before the first frame and which one is tried instead. */
    val sourceStatus: String = "",
    val chooseSourceLabel: String = "Choose source",
    val retryLabel: String = "Retry",
    /** "Try {source}" for the source Try next source plays, empty when there is none. */
    val tryNextSourceLabel: String = "",
    /** Index of that source in [PlayerControlsState.sourceItems], or -1. */
    val tryNextSourceIndex: Int = -1,
    /** "Buffering {percent} %". */
    val bufferingPercentTemplate: String = "Buffering {percent} %",
    /** The title's age rating (TV-MA, 15), shown above the parental guide reasons. */
    val rating: String = "",
    /**
     * The resume point is still to be applied (a percentage resume waits for the duration), so
     * the opening stays up instead of showing the start of the video and then jumping.
     */
    val awaitingInitialSeek: Boolean = false,
    /** Two subtitles (Audio & subtitles popover). Kept here because of the constructor limit. */
    val secondSubtitle: PlayerControlSecondSubtitle = PlayerControlSecondSubtitle(),
    /** Seconds left before the next episode auto-plays (the Up next ring), or 0 for no countdown. */
    val nextEpisodeCountdown: Int = 0,
    /** Sleep timer and "Still watching?". Kept here because of the constructor limit. */
    val sleep: PlayerControlSleep = PlayerControlSleep(),
)

/** The sleep timer chip, Settings row and cards, and the "Still watching?" card. */
data class PlayerControlSleep(
    /** False hides the Settings row, the chip and the key (the platform has no UI for it). */
    val supported: Boolean = false,
    /** [PlayerSleepTimerOption.key]. */
    val option: String = PlayerSleepTimerOption.Off.key,
    /** [PlayerSleepTimerPhase.key]. */
    val phase: String = PlayerSleepTimerPhase.Off.key,
    /** Wall clock end of a minutes timer, 0 otherwise. */
    val endsAtEpochMs: Long = 0L,
    /** Playback position where End of this episode ends, 0 while unknown or not chosen. */
    val endPositionMs: Long = 0L,
    /** End of this episode reads "End of this film" for a film. */
    val isEpisode: Boolean = true,
    val stillWatching: Boolean = false,
    val stillWatchingTitle: String = "",
    val stillWatchingText: String = "",
    val stillWatchingImage: String = "",
)

/** Where the engine reads the second subtitle from. */
sealed interface SecondarySubtitleSource {
    /** A track in the engine's subtitle list, by [SubtitleTrack.index]. */
    data class BuiltIn(val trackIndex: Int) : SecondarySubtitleSource

    /** An addon subtitle file the engine loads next to the main one. */
    data class External(val url: String) : SecondarySubtitleSource
}

/** The "Second subtitle" row and picker of the Audio & subtitles popover. */
data class PlayerControlSecondSubtitle(
    /** False hides the row (the engine cannot show two subtitles). */
    val supported: Boolean = false,
    val label: String = "Second subtitle",
    /** Detail on the main track's row in the second picker, which cannot be picked twice. */
    val mainLabel: String = "Main subtitle",
    /** Id of the chosen option in subtitleOptionItems, empty when off. */
    val optionId: String = "",
)

/**
 * At the JVM limit of 255 constructor parameter slots: one more field compiles, then throws
 * `ClassFormatError` when the class loads. Put new control words in [uiText] instead.
 */
data class PlayerControlsState(
    val lineupsAvailable: Boolean = false,
    val lineupsActive: Boolean = false,
    /** Embedded presentations can expand independently of the app window. */
    val presentationFullscreen: Boolean? = null,
    val title: String = "",
    val episodeText: String = "",
    val streamTitle: String = "",
    val providerName: String = "",
    val pauseOverlayEnabled: Boolean = true,
    val pauseOverlayWatchingLabel: String = "You're watching",
    val pauseOverlayLogo: String? = null,
    val pauseOverlayEpisodeInfo: String = "",
    val pauseOverlayEpisodeTitle: String = "",
    val pauseOverlayDescription: String = "",
    val resizeModeLabel: String = "Fit",
    /**
     * Desktop Settings → Picture: title, current mode and the modes this platform supports, in one
     * field. This class is at the JVM's 255-slot constructor limit, so group new fields like this.
     */
    val picture: PlayerControlPicture = PlayerControlPicture(),
    val moments: PlayerControlMoments = PlayerControlMoments(),
    val playbackSpeedLabel: String = "1x",
    val holdToSpeedEnabled: Boolean = true,
    val holdToSpeedValue: Float? = 2f,
    val volumeLevel: Float? = null,
    val subtitlesLabel: String = "Subs",
    val audioLabel: String = "Audio",
    val nightModeLabel: String = "Night Mode",
    /** Static control words, see [playerControlsUiText]. */
    val uiText: Map<String, String> = emptyMap(),
    val nightModeErrorLabel: String = "Night Mode could not be applied.",
    val nightModeActive: Boolean = false,
    val nightModeErrorToken: Int = 0,
    val sourcesLabel: String = "Sources",
    val episodesLabel: String = "Episodes",
    val externalPlayerLabel: String = "External",
    val tvHandoffLabel: String = "Continue on TV",
    val showTvHandoff: Boolean = false,
    val tvHandoffDevices: List<PlayerControlTvDevice> = emptyList(),
    val tvHandoffReady: Boolean = false,
    val tvHandoffBusy: Boolean = false,
    val tvHandoffCanResume: Boolean = false,
    val tvHandoffStatus: String = "",
    val playLabel: String = "Play",
    val pauseLabel: String = "Pause",
    val closeLabel: String = "Close player",
    val mutedLabel: String = "",
    val volumeLevelLabelFormat: String = "",
    val lockLabel: String = "Lock player controls",
    val unlockLabel: String = "Unlock player controls",
    val submitIntroLabel: String = "Submit Intro",
    val videoSettingsLabel: String = "Video settings",
    val tapToUnlockLabel: String = "Tap to unlock",
    val pipLabel: String = "",
    val pipPlaceholderTitle: String = "",
    val pipRestoreLabel: String = "",
    val pipWindowTitle: String = "",
    val playbackErrorTitle: String = "Playback error",
    val playbackErrorMessage: String = "",
    val playbackErrorActionLabel: String = "Go back",
    val sourcesPanelTitle: String = "Sources",
    val episodesPanelTitle: String = "Episodes",
    val streamsPanelTitle: String = "Streams",
    val allFilterLabel: String = "All",
    val reloadLabel: String = "Reload",
    val backLabel: String = "Back",
    val panelCloseLabel: String = "Close",
    val cancelLabel: String = "Cancel",
    val playingLabel: String = "Playing",
    val noStreamsLabel: String = "No streams found",
    val noEpisodesLabel: String = "No episodes available",
    val submitIntroPanelTitle: String = "Submit Timestamps",
    val submitIntroSegmentTypeLabel: String = "SEGMENT TYPE",
    val submitIntroSegmentIntroLabel: String = "Intro",
    val submitIntroSegmentRecapLabel: String = "Recap",
    val submitIntroSegmentOutroLabel: String = "Outro",
    val submitIntroStartTimeLabel: String = "START TIME (MM:SS)",
    val submitIntroEndTimeLabel: String = "END TIME (MM:SS)",
    val submitIntroCaptureLabel: String = "Capture",
    val submitIntroSubmitLabel: String = "Submit",
    val p2pConsentTitle: String = "P2P Streaming",
    val p2pConsentBody: String = "",
    val p2pConsentEnableLabel: String = "Enable P2P",
    val p2pConsentCancelLabel: String = "Cancel",
    val speedPanelTitle: String = "Playback Speed",
    val audioTracksPanelTitle: String = "Audio Tracks",
    val noAudioTracksLabel: String = "No audio tracks available",
    val subtitlesPanelTitle: String = "Subtitles",
    val subtitleLanguagesLabel: String = "Languages",
    val subtitleBuiltInTabLabel: String = "Built-in",
    val subtitleAddonsTabLabel: String = "Addons",
    val subtitleStyleTabLabel: String = "Style",
    val forcedLabel: String = "Forced",
    val noneLabel: String = "None",
    val fetchSubtitlesLabel: String = "Find addon subtitles",
    val subtitleDelayLabel: String = "Subtitle Delay",
    val resetLabel: String = "Reset",
    val autoSyncLabel: String = "Auto Sync",
    val selectAddonSubtitleFirstLabel: String = "Select an addon subtitle first",
    val loadingSubtitleLinesLabel: String = "Loading subtitle lines...",
    val fontSizeLabel: String = "Font Size",
    val outlineLabel: String = "Outline",
    val boldLabel: String = "Bold",
    val bottomOffsetLabel: String = "Bottom Offset",
    val colorLabel: String = "Color",
    val textOpacityLabel: String = "Text Opacity",
    val outlineColorLabel: String = "Outline Color",
    val fontLabel: String = "Font",
    val backgroundColorLabel: String = "Background Color",
    val backgroundOpacityLabel: String = "Background opacity",
    val fontImportLabel: String = "Import font",
    val fontImportHint: String = "",
    val fontImportError: String = "",
    val doneLabel: String = "Done",
    val fontRemoveLabel: String = "Remove {name}",
    val subtitleFontImportFailed: Boolean = false,
    val shadowLabel: String = "Drop shadow",
    val shadowOpacityLabel: String = "Shadow opacity",
    val shadowSizeLabel: String = "Shadow size",
    val subtitleFonts: List<PlayerControlSubtitleFont> = emptyList(),
    val noSubtitleLinesFoundLabel: String = "No subtitle lines found",
    val resetDefaultsLabel: String = "Reset Defaults",
    val onLabel: String = "On",
    val offLabel: String = "Off",
    val themeAccentColor: String = "#2f6fed",
    val themeAccentGradientColors: List<String> = emptyList(),
    val themeAccentStrongColor: String = "#3c7bff",
    val themeOnAccentColor: String = "#ffffff",
    val themeFocusColor: String = "#9ecaff",
    val themeSelectedSurfaceColor: String = "#26384f",
    val themeSelectedSurfaceHoverColor: String = "#2d4565",
    val themeSelectedRingColor: String = "rgba(47, 111, 237, .35)",
    val themeTimelineFillColor: String = "#ffffff",
    val themeTimelineTrackColor: String = "rgba(255, 255, 255, .3)",
    val themeBufferingColor: String = "#ffffff",
    val themeBufferingTrackColor: String = "rgba(255, 255, 255, .35)",
    val themeControlForegroundColor: String = "#ffffff",
    val themeSurfaceElevatedColor: String = "#16171d",
    val themeSurfaceCardColor: String = "rgba(255, 255, 255, .08)",
    val themeSurfacePopoverColor: String = "rgba(255, 255, 255, .08)",
    val themeTextPrimaryColor: String = "#ffffff",
    val themeTextSecondaryColor: String = "rgba(255, 255, 255, .72)",
    val themeTextMutedColor: String = "rgba(255, 255, 255, .60)",
    val themeBorderDefaultColor: String = "rgba(255, 255, 255, .12)",
    val themeDangerColor: String = "#e5484d",
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val isLocked: Boolean = false,
    val lockedOverlayVisible: Boolean = false,
    val controlsVisible: Boolean = true,
    val parentalWarnings: List<ParentalWarning> = emptyList(),
    val showParentalGuide: Boolean = false,
    val showOpeningOverlay: Boolean = false,
    val openingArtwork: String? = null,
    val openingLogo: String? = null,
    val openingTitle: String = "",
    val openingMessage: String? = null,
    val openingProgress: Float? = null,
    val skipPromptVisible: Boolean = false,
    val skipPromptLabel: String = "Skip",
    val skipPromptStartMs: Long = 0L,
    val skipPromptEndMs: Long = 0L,
    val skipPromptDismissed: Boolean = false,
    val movieRecommendationItems: List<PlayerControlMovieRecommendation> = emptyList(),
    val movieRecommendationSessionKey: String = "",
    val movieRecommendationStage: Int = 0,
    val movieRecommendationDismissed: Boolean = false,
    val movieRecommendationCollapsed: Boolean = false,
    val movieRecommendationLabel: String = "More Like This",
    val movieRecommendationCloseLabel: String = "Close",
    val nextEpisodeVisible: Boolean = false,
    val nextEpisodeHeaderLabel: String = "Next episode",
    val nextEpisodeTitle: String = "",
    val nextEpisodeThumbnail: String = "",
    val nextEpisodeThumbnailBlurred: Boolean = false,
    val nextEpisodeStatus: String = "",
    val nextEpisodeActionLabel: String = "Play",
    val nextEpisodePlayable: Boolean = false,
    val showSubmitIntro: Boolean = false,
    val showVideoSettings: Boolean = false,
    val showSources: Boolean = false,
    val showEpisodes: Boolean = false,
    val showExternalPlayer: Boolean = false,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val sourceIsLoading: Boolean = false,
    val sourceFilters: List<PlayerControlFilterItem> = emptyList(),
    val sourceItems: List<PlayerControlSourceItem> = emptyList(),
    val qualityLabel: String = "Quality",
    val qualityPlayingLabelFormat: String = "Playing {quality}",
    val qualityItems: List<PlayerControlQualityItem> = emptyList(),
    val qualityBusy: Boolean = false,
    val qualityStatus: String = "",
    val qualityRequestedHeight: Int = 0,
    val qualityActualHeight: Int = 0,
    val episodeItems: List<PlayerControlEpisodeItem> = emptyList(),
    val episodeSeasons: List<PlayerControlSeasonItem> = emptyList(),
    val episodeStreamsVisible: Boolean = false,
    val episodeStreamsIsLoading: Boolean = false,
    val selectedEpisodeLabel: String = "",
    val episodeStreamFilters: List<PlayerControlFilterItem> = emptyList(),
    val episodeStreamItems: List<PlayerControlSourceItem> = emptyList(),
    val blurUnwatchedEpisodes: Boolean = false,
    val submitIntroSegmentType: String = "intro",
    val submitIntroStartTime: String = "00:00",
    val submitIntroEndTime: String = "00:00",
    val isSubmitIntroSubmitting: Boolean = false,
    val submitIntroStatusMessage: String = "",
    val showP2pConsent: Boolean = false,
    val subtitleActiveTab: String = "BuiltIn",
    val subtitleLanguageItems: List<PlayerControlSubtitleLanguageItem> = emptyList(),
    val subtitleOptionItems: List<PlayerControlSubtitleOptionItem> = emptyList(),
    val selectedSubtitleLanguageKey: String = "__off__",
    val selectedSubtitleOptionId: String = "",
    val addonSubtitleItems: List<PlayerControlAddonSubtitleItem> = emptyList(),
    val isLoadingAddonSubtitles: Boolean = false,
    val selectedAddonSubtitleId: String = "",
    val useCustomSubtitles: Boolean = false,
    val subtitleStyle: SubtitleStyleState = SubtitleStyleState.DEFAULT,
    val subtitleDelayMs: Int = 0,
    val hasSelectedAddonSubtitle: Boolean = false,
    val subtitleAutoSyncCapturedPositionMs: Long = -1L,
    val subtitleAutoSyncCues: List<PlayerControlSubtitleCueItem> = emptyList(),
    val subtitleAutoSyncIsLoading: Boolean = false,
    val subtitleAutoSyncErrorMessage: String = "",
    val closeModalsToken: Long = 0L,
    val submitIntroContentKey: String = "",
    val submitIntroSuccessToken: Long = 0L,
    val notificationMessage: String = "",
    val notificationToken: Long = 0L,
    val party: PlayerControlPartyState = PlayerControlPartyState(),
    val badges: List<StreamBadge> = emptyList(),
    val chapters: List<PlayerControlChapter> = emptyList(),
    val chapterTitleEnabled: Boolean = true,
    /** Desktop controls page: grab seek-bar thumbnails from the stream. */
    val seekPreviewThumbnails: Boolean = false,
    val chaptersLabel: String = "Chapters",
    val chaptersPanelTitle: String = "Chapters",
    val chapterRemainingTemplate: String = "{time} left",
    val autoSyncedLabel: String = "Auto synced",
    val streamInfoLabel: String = "Stream info",
    val streamInfoSections: List<PlayerControlInfoSection> = emptyList(),
)

data class PlayerControlFilterItem(
    val id: String = "",
    val label: String = "",
    val isSelected: Boolean = false,
    val isLoading: Boolean = false,
    val hasError: Boolean = false,
)

data class PlayerControlSeasonItem(
    val season: Int = 0,
    val label: String = "",
    val isSelected: Boolean = false,
)

data class PlayerControlSourceBadgeItem(
    val name: String = "",
    val imageURL: String = "",
    val tagColor: String = "",
    val tagStyle: String = "",
    val borderColor: String = "",
)

data class PlayerControlSourceItem(
    val index: Int = 0,
    val filterId: String = "",
    val label: String = "",
    val subtitle: String = "",
    val addonName: String = "",
    val addonLogo: String = "",
    val showAddonLogo: Boolean = false,
    val isCurrent: Boolean = false,
    val isEnabled: Boolean = true,
    val badges: List<PlayerControlSourceBadgeItem> = emptyList(),
    val formattedSize: String = "",
    val badgePlacement: String = "BOTTOM",
    /** The Details Sources sheet's decoding of the release (see streamRowInfo). */
    val quality: String = "",
    val qualityRank: Int = 0,
    val headline: String = "",
    val details: String = "",
    val releaseName: String = "",
    val languages: List<String> = emptyList(),
    val audioTags: List<String> = emptyList(),
)

data class PlayerControlEpisodeItem(
    val index: Int = 0,
    val id: String = "",
    val title: String = "",
    val code: String = "",
    val overview: String = "",
    val thumbnail: String = "",
    val released: String = "",
    val season: Int = 0,
    val episode: Int = 0,
    val isCurrent: Boolean = false,
    val isWatched: Boolean = false,
    val runtime: String = "",
    /** Watched share of the episode, 0–1. */
    val progress: Float = 0f,
)

data class PlayerControlAddonSubtitleItem(
    val index: Int = 0,
    val id: String = "",
    val display: String = "",
    val language: String = "",
    val languageLabel: String = "",
    val addonName: String = "",
    val isSelected: Boolean = false,
)

data class PlayerControlSubtitleLanguageItem(
    val key: String = "",
    val label: String = "",
    val count: Int = 0,
    val isSelected: Boolean = false,
)

data class PlayerControlSubtitleOptionItem(
    val id: String = "",
    val languageKey: String = "",
    val kind: String = "",
    val index: Int = 0,
    val sourceLabel: String = "",
    val title: String = "",
    val metadata: String = "",
    val isSelected: Boolean = false,
    val isAutoSynced: Boolean = false,
)

data class PlayerControlSubtitleCueItem(
    val index: Int = 0,
    val timeMs: Long = 0L,
    val timeLabel: String = "",
    val text: String = "",
)

internal fun sanitizePlaybackHeaders(headers: Map<String, String>?): Map<String, String> {
    val rawHeaders = headers ?: return emptyMap()
    if (rawHeaders.isEmpty()) return emptyMap()

    val sanitized = LinkedHashMap<String, String>(rawHeaders.size)
    rawHeaders.forEach { (rawKey, rawValue) ->
        val key = rawKey.trim()
        val value = rawValue.trim()
        if (key.isEmpty() || value.isEmpty()) return@forEach
        if (key.equals("Range", ignoreCase = true)) return@forEach
        sanitized[key] = value
    }
    return sanitized
}

internal fun sanitizePlaybackResponseHeaders(headers: Map<String, String>?): Map<String, String> {
    val rawHeaders = headers ?: return emptyMap()
    if (rawHeaders.isEmpty()) return emptyMap()

    val sanitized = LinkedHashMap<String, String>(rawHeaders.size)
    rawHeaders.forEach { (rawKey, rawValue) ->
        val key = rawKey.trim()
        val value = rawValue.trim()
        if (key.isEmpty() || value.isEmpty()) return@forEach
        sanitized[key] = value
    }
    return sanitized
}

@Composable
expect fun PlatformPlayerSurface(
    sourceUrl: String,
    sourceAudioUrl: String? = null,
    sourceHeaders: Map<String, String> = emptyMap(),
    sourceResponseHeaders: Map<String, String> = emptyMap(),
    externalSubtitles: List<com.nuvio.app.features.streams.StreamSubtitle> = emptyList(),
    streamType: String? = null,
    useYoutubeChunkedPlayback: Boolean = false,
    modifier: Modifier = Modifier,
    playWhenReady: Boolean = true,
    initialPositionMs: Long? = null,
    initialPositionRequestKey: String? = null,
    resizeMode: PlayerResizeMode = PlayerResizeMode.Fit,
    playbackEngine: AndroidPlaybackEngine? = null,
    useNativeController: Boolean = false,
    playerControlsState: PlayerControlsState = PlayerControlsState(),
    onPlayerControlsAction: (PlayerControlsAction) -> Boolean = { false },
    onPlayerControlsEvent: (String, Double) -> Boolean = { _, _ -> false },
    onPlayerControlsScrubChange: (Long) -> Boolean = { false },
    onPlayerControlsScrubFinished: (Long) -> Boolean = { false },
    onInitialPositionHandled: (key: String, handled: Boolean) -> Unit = { _, _ -> },
    onControllerReady: (PlayerEngineController) -> Unit,
    onSnapshot: (PlayerPlaybackSnapshot) -> Unit,
    onError: (String?) -> Unit,
    sourceAvailable: Boolean = true,
)

/** actionKey identifies both the movie playback session and the recommended title. */
data class PlayerControlMovieRecommendation(val actionKey: String, val title: String, val poster: String)
