const root = document.getElementById("playerRoot");
const seek = document.getElementById("seek");
const positionLabel = document.getElementById("position");
const durationLabel = document.getElementById("duration");
const timeLabel = document.getElementById("timeLabel");
const volumeControl = document.getElementById("volumeControl");
const volumeButton = document.getElementById("volumeButton");
const volumeIcon = document.getElementById("volumeIcon");
const volumeSlider = document.getElementById("volumeSlider");
const bufferingStatus = document.getElementById("bufferingStatus");
const playbackError = document.getElementById("playbackError");
const playbackErrorTitle = document.getElementById("playbackErrorTitle");
const playbackErrorMessage = document.getElementById("playbackErrorMessage");
const playbackErrorAction = document.getElementById("playbackErrorAction");
const playbackErrorActionLabel = document.getElementById("playbackErrorActionLabel");
const pauseMetadataOverlay = document.getElementById("pauseMetadataOverlay");
const pauseWatchingLabel = document.getElementById("pauseWatchingLabel");
const pauseLogo = document.getElementById("pauseLogo");
const pauseTitle = document.getElementById("pauseTitle");
const pauseEpisodeInfo = document.getElementById("pauseEpisodeInfo");
const pauseEpisodeTitle = document.getElementById("pauseEpisodeTitle");
const pauseDescription = document.getElementById("pauseDescription");
const toggle = document.getElementById("toggle");
const toggleIcon = document.getElementById("toggleIcon");
const toggleLabel = document.getElementById("toggleLabel");
const nextEpisodeButton = document.getElementById("nextEpisodeButton");
const nextEpisodeButtonLabel = document.getElementById("nextEpisodeButtonLabel");
const fullscreenButton = document.getElementById("fullscreenButton");
const pipButton = document.getElementById("pipButton");
const fullscreenIcon = document.getElementById("fullscreenIcon");
const title = document.getElementById("title");
const episode = document.getElementById("episode");
const playbackMetadata = document.querySelector(".metadata");
const streamTitle = document.getElementById("streamTitle");
const providerName = document.getElementById("providerName");
const playerBadges = document.getElementById("playerBadges");
const titleLogo = document.getElementById("titleLogo");
const metaLine = document.getElementById("metaLine");
const metaTags = document.getElementById("metaTags");
const chapterPill = document.getElementById("chapterPill");
const settingsButton = document.getElementById("settingsButton");
const settingsModal = document.getElementById("settingsModal");
const settingsMenu = document.getElementById("settingsMenu");
const subtitlesButton = document.getElementById("subtitlesButton");
const seekWrap = document.getElementById("seekWrap");
const seekPreviewChapter = document.getElementById("seekPreviewChapter");
const controlTip = document.getElementById("controlTip");
const controlTipLabel = document.getElementById("controlTipLabel");
const controlTipKey = document.getElementById("controlTipKey");
const resizeLabel = document.getElementById("resizeLabel");
const speedLabel = document.getElementById("speedLabel");
const subtitlesLabel = document.getElementById("subtitlesLabel");
const nightModeButton = document.getElementById("nightModeButton");
const nightModeLabel = document.getElementById("nightModeLabel");
const videoDim = document.getElementById("videoDim");
const settingsBrightnessRow = document.getElementById("settingsBrightnessRow");
const settingsBrightnessTitle = document.getElementById("settingsBrightnessTitle");
const brightnessSlider = document.getElementById("brightnessSlider");
const brightnessValue = document.getElementById("brightnessValue");
const sourcesLabel = document.getElementById("sourcesLabel");
const episodesLabel = document.getElementById("episodesLabel");
const submitIntroButton = document.getElementById("submitIntroButton");
const videoSettingsButton = document.getElementById("videoSettingsButton");
const backButton = document.getElementById("backButton");
const openingOverlay = document.getElementById("openingOverlay");
const openingArtwork = document.getElementById("openingArtwork");
const openingBackButton = document.getElementById("openingBackButton");
const openingFullscreenButton = document.getElementById("openingFullscreenButton");
const openingFullscreenIcon = document.getElementById("openingFullscreenIcon");
const openingLogoSlot = document.getElementById("openingLogoSlot");
const openingLogoBase = document.getElementById("openingLogoBase");
const openingLogoFillClip = document.getElementById("openingLogoFillClip");
const openingLogoFill = document.getElementById("openingLogoFill");
const openingTitle = document.getElementById("openingTitle");
const openingSpinner = document.getElementById("openingSpinner");
const openingLoadingIndicator = window.createLoadingIndicator(openingSpinner);
const bufferingLoadingIndicator = window.createLoadingIndicator(bufferingStatus.querySelector("canvas"));
const openingStatus = document.getElementById("openingStatus");
const openingEpisode = document.getElementById("openingEpisode");
const openingSteps = document.getElementById("openingSteps");
const nextEpisodePlay = document.getElementById("nextEpisodePlay");
const movieRecommendationEyebrow = document.getElementById("movieRecommendationEyebrow");
const nextEpisodeHide = document.getElementById("nextEpisodeHide");
const bufferingLabel = document.getElementById("bufferingLabel");
const bufferingDetail = document.getElementById("bufferingDetail");
const openingExtras = document.getElementById("openingExtras");
const openingResume = document.getElementById("openingResume");
const openingChooseSource = document.getElementById("openingChooseSource");
const openingChooseSourceLabel = document.getElementById("openingChooseSourceLabel");
const parentalGuideRating = document.getElementById("parentalGuideRating");
const playbackErrorTryNext = document.getElementById("playbackErrorTryNext");
const playbackErrorTryNextLabel = document.getElementById("playbackErrorTryNextLabel");
const playbackErrorChooseSource = document.getElementById("playbackErrorChooseSource");
const playbackErrorChooseSourceLabel = document.getElementById("playbackErrorChooseSourceLabel");
const playbackErrorRetry = document.getElementById("playbackErrorRetry");
const playbackErrorRetryLabel = document.getElementById("playbackErrorRetryLabel");
// Cache fill and speed while mpv waits for data; pushed by window.playerBuffering, not the state.
let bufferingInfo = { percent: -1, bytesPerSecond: 0 };
let openingResumeMs = 0;
const moments = () => state.moments || {};
const openingMessage = document.getElementById("openingMessage");
const openingProgressTrack = document.getElementById("openingProgressTrack");
const openingProgressBar = document.getElementById("openingProgressBar");
const parentalGuide = document.getElementById("parentalGuide");
const parentalGuideLine = document.getElementById("parentalGuideLine");
const parentalGuideList = document.getElementById("parentalGuideList");
const skipPrompt = document.getElementById("skipPrompt");
const skipPromptLabel = document.getElementById("skipPromptLabel");
const skipPromptProgress = document.getElementById("skipPromptProgress");
const movieRecommendationCard = document.getElementById("movieRecommendationCard");
const movieRecommendationItems = document.getElementById("movieRecommendationItems");
const movieRecommendationLabel = document.getElementById("movieRecommendationLabel");
const movieRecommendationToggle = document.getElementById("movieRecommendationToggle");
const movieRecommendationRow = movieRecommendationCard.querySelector(".movie-recommendation-row");
const nextEpisodeCard = document.getElementById("nextEpisodeCard");
const nextEpisodeThumb = document.getElementById("nextEpisodeThumb");
const nextEpisodeHeader = document.getElementById("nextEpisodeHeader");
const nextEpisodeTitle = document.getElementById("nextEpisodeTitle");
const nextEpisodeStatus = document.getElementById("nextEpisodeStatus");
const nextEpisodeAction = document.getElementById("nextEpisodeAction");
const sourcesButton = document.getElementById("sourcesButton");
const episodesButton = document.getElementById("episodesButton");
const tvHandoffModal = document.getElementById("tvHandoffModal");
const tvHandoffDeviceList = document.getElementById("tvHandoffDeviceList");
const tvHandoffStatus = document.getElementById("tvHandoffStatus");
const chaptersButton = document.getElementById("chaptersButton");
const chaptersLabel = document.getElementById("chaptersLabel");
const chapterTitle = document.getElementById("chapterTitle");
const chapterMarks = document.getElementById("chapterMarks");
const seekPreview = document.getElementById("seekPreview");
const seekPreviewTime = document.getElementById("seekPreviewTime");
const seekPreviewFrame = document.getElementById("seekPreviewFrame");
const seekPreviewImage = document.getElementById("seekPreviewImage");
const seekPreviewSpinner = document.getElementById("seekPreviewSpinner");
const seekPreviewLoadingIndicator = window.createLoadingIndicator(seekPreviewSpinner);
const chaptersModal = document.getElementById("chaptersModal");
const streamInfoButton = document.getElementById("streamInfoButton");
const streamInfoLabel = document.getElementById("streamInfoLabel");
const streamInfoOverlay = document.getElementById("streamInfoOverlay");
const streamInfoSource = document.getElementById("streamInfoSource");
const streamInfoTracks = document.getElementById("streamInfoTracks");
const chaptersPanelTitle = document.getElementById("chaptersPanelTitle");
const chaptersCount = document.getElementById("chaptersCount");
const tvHandoffContext = document.getElementById("tvHandoffContext");
const tvHandoffSend = document.getElementById("tvHandoffSend");
const tvHandoffResume = document.getElementById("tvHandoffResume");
const chapterList = document.getElementById("chapterList");
const subtitleModal = document.getElementById("subtitleModal");
const settingsQualityRow = document.getElementById("settingsQualityRow");
const settingsRoot = document.getElementById("settingsRoot");
const settingsSubpage = document.getElementById("settingsSubpage");
const settingsBack = document.getElementById("settingsBack");
const settingsSubpageTitle = document.getElementById("settingsSubpageTitle");
const settingsSubpageValue = document.getElementById("settingsSubpageValue");
const settingsOptionList = document.getElementById("settingsOptionList");
const settingsSubpageNote = document.getElementById("settingsSubpageNote");
const audioPanelTitle = document.getElementById("audioPanelTitle");
const audioTrackList = document.getElementById("audioTrackList");
const subtitleTrackList = document.getElementById("subtitleTrackList");
const subtitlePanelTitle = document.getElementById("subtitlePanelTitle");
const subtitleStyleRailTitle = document.getElementById("subtitleStyleRailTitle");
const audioTrackCount = document.getElementById("audioTrackCount");
const subtitleTrackCount = document.getElementById("subtitleTrackCount");
const secondSubtitleRowWrap = document.getElementById("secondSubtitleRowWrap");
const secondSubtitleRow = document.getElementById("secondSubtitleRow");
const secondSubtitleRowLabel = document.getElementById("secondSubtitleRowLabel");
const secondSubtitleRowValue = document.getElementById("secondSubtitleRowValue");
const secondSubtitleLine = document.getElementById("secondSubtitle");
const secondSubtitleText = document.getElementById("secondSubtitleText");
const tracksSync = document.getElementById("tracksSync");
const subtitleStyleOpen = document.getElementById("subtitleStyleOpen");
const subtitleStyleOpenLabel = document.getElementById("subtitleStyleOpenLabel");
const subtitleStyleBack = document.getElementById("subtitleStyleBack");
const subtitleStyleClose = document.getElementById("subtitleStyleClose");
const subtitleSample = document.getElementById("subtitleSample");
const subtitleSampleText = document.getElementById("subtitleSampleText");
const backgroundToggle = document.getElementById("backgroundToggle");
const backgroundSection = document.getElementById("backgroundSection");
const shadowSection = document.getElementById("shadowSection");
const subtitleStylePanel = document.getElementById("subtitleStylePanel");
const subtitleDelayLabel = document.getElementById("subtitleDelayLabel");
const subtitleDelayMinus = document.getElementById("subtitleDelayMinus");
const subtitleDelayValue = document.getElementById("subtitleDelayValue");
const subtitleDelayPlus = document.getElementById("subtitleDelayPlus");
const subtitleDelayReset = document.getElementById("subtitleDelayReset");
const autoSyncLabel = document.getElementById("autoSyncLabel");
const autoSyncReload = document.getElementById("autoSyncReload");
const autoSyncCapture = document.getElementById("autoSyncCapture");
const autoSyncStatus = document.getElementById("autoSyncStatus");
const autoSyncCueList = document.getElementById("autoSyncCueList");
const fontSizeLabel = document.getElementById("fontSizeLabel");
const fontSizeMinus = document.getElementById("fontSizeMinus");
const fontSizeValue = document.getElementById("fontSizeValue");
const fontSizePlus = document.getElementById("fontSizePlus");
const outlineLabel = document.getElementById("outlineLabel");
const outlineToggle = document.getElementById("outlineToggle");
const subtitleFontLabel = document.getElementById("subtitleFontLabel");
const subtitleFontRow = document.getElementById("subtitleFontRow");
const subtitleFontName = document.getElementById("subtitleFontName");
const subtitleFontModal = document.getElementById("subtitleFontModal");
const subtitleFontModalTitle = document.getElementById("subtitleFontModalTitle");
const subtitleFontList = document.getElementById("subtitleFontList");
const subtitleFontHint = document.getElementById("subtitleFontHint");
const subtitleFontError = document.getElementById("subtitleFontError");
const subtitleFontImport = document.getElementById("subtitleFontImport");
const subtitleFontDone = document.getElementById("subtitleFontDone");
const backgroundColorLabel = document.getElementById("backgroundColorLabel");
const backgroundColorSwatches = document.getElementById("backgroundColorSwatches");
const backgroundOpacityLabel = document.getElementById("backgroundOpacityLabel");
const backgroundOpacityValue = document.getElementById("backgroundOpacityValue");
const backgroundOpacityMinus = document.getElementById("backgroundOpacityMinus");
const backgroundOpacityPlus = document.getElementById("backgroundOpacityPlus");
const outlineColorSection = document.getElementById("outlineColorSection");
let fontPickerOpen = false;
const shadowLabel = document.getElementById("shadowLabel");
const shadowToggle = document.getElementById("shadowToggle");
const shadowOpacityLabel = document.getElementById("shadowOpacityLabel");
const shadowOpacityValue = document.getElementById("shadowOpacityValue");
const shadowOpacityMinus = document.getElementById("shadowOpacityMinus");
const shadowOpacityPlus = document.getElementById("shadowOpacityPlus");
const shadowSizeLabel = document.getElementById("shadowSizeLabel");
const shadowSizeValue = document.getElementById("shadowSizeValue");
const shadowSizeMinus = document.getElementById("shadowSizeMinus");
const shadowSizePlus = document.getElementById("shadowSizePlus");
const boldLabel = document.getElementById("boldLabel");
const boldToggle = document.getElementById("boldToggle");
const bottomOffsetLabel = document.getElementById("bottomOffsetLabel");
const bottomOffsetMinus = document.getElementById("bottomOffsetMinus");
const bottomOffsetValue = document.getElementById("bottomOffsetValue");
const bottomOffsetPlus = document.getElementById("bottomOffsetPlus");
const subtitleColorLabel = document.getElementById("subtitleColorLabel");
const subtitleColorSwatches = document.getElementById("subtitleColorSwatches");
const textOpacityLabel = document.getElementById("textOpacityLabel");
const textOpacityMinus = document.getElementById("textOpacityMinus");
const textOpacityValue = document.getElementById("textOpacityValue");
const textOpacityPlus = document.getElementById("textOpacityPlus");
const outlineColorLabel = document.getElementById("outlineColorLabel");
const outlineColorSwatches = document.getElementById("outlineColorSwatches");
const subtitleStyleReset = document.getElementById("subtitleStyleReset");
const sourceModal = document.getElementById("sourceModal");
const sourcePanelTitle = document.getElementById("sourcePanelTitle");
const sourceReloadButton = document.getElementById("sourceReloadButton");
const sourceCloseButton = document.getElementById("sourceCloseButton");
const sourceContextLabel = document.getElementById("sourceContextLabel");
const sourceFilterList = document.getElementById("sourceFilterList");
const sourceList = document.getElementById("sourceList");
const episodesModal = document.getElementById("episodesModal");
const episodeListView = document.getElementById("episodeListView");
const episodeStreamsView = document.getElementById("episodeStreamsView");
const episodesPanelTitle = document.getElementById("episodesPanelTitle");
const episodesCloseButton = document.getElementById("episodesCloseButton");
const seasonFilterList = document.getElementById("seasonFilterList");
const episodeList = document.getElementById("episodeList");
const streamsPanelTitle = document.getElementById("streamsPanelTitle");
const episodeBackButton = document.getElementById("episodeBackButton");
const episodeReloadButton = document.getElementById("episodeReloadButton");
const episodeStreamsCloseButton = document.getElementById("episodeStreamsCloseButton");
const episodeStreamContextLabel = document.getElementById("episodeStreamContextLabel");
const episodeStreamFilterList = document.getElementById("episodeStreamFilterList");
const episodeStreamList = document.getElementById("episodeStreamList");
const submitIntroModal = document.getElementById("submitIntroModal");
const submitIntroPanelTitle = document.getElementById("submitIntroPanelTitle");
const submitIntroCloseButton = document.getElementById("submitIntroCloseButton");
const segmentTypeLabel = document.getElementById("segmentTypeLabel");
const segmentIntroButton = document.getElementById("segmentIntroButton");
const segmentRecapButton = document.getElementById("segmentRecapButton");
const segmentOutroButton = document.getElementById("segmentOutroButton");
const startTimeLabel = document.getElementById("startTimeLabel");
const endTimeLabel = document.getElementById("endTimeLabel");
const submitIntroStartInput = document.getElementById("submitIntroStartInput");
const submitIntroEndInput = document.getElementById("submitIntroEndInput");
const captureStartButton = document.getElementById("captureStartButton");
const captureEndButton = document.getElementById("captureEndButton");
const submitIntroStatus = document.getElementById("submitIntroStatus");
const submitIntroCancelButton = document.getElementById("submitIntroCancelButton");
const submitIntroSubmitButton = document.getElementById("submitIntroSubmitButton");
const p2pConsentModal = document.getElementById("p2pConsentModal");
const p2pConsentTitle = document.getElementById("p2pConsentTitle");
const p2pConsentCloseButton = document.getElementById("p2pConsentCloseButton");
const p2pConsentBody = document.getElementById("p2pConsentBody");
const p2pConsentCancelButton = document.getElementById("p2pConsentCancelButton");
const p2pConsentEnableButton = document.getElementById("p2pConsentEnableButton");
const playerToast = document.getElementById("playerToast");
const playerToastIcon = document.getElementById("playerToastIcon");
const playerToastIconUse = document.getElementById("playerToastIconUse");
const playerToastText = document.getElementById("playerToastText");

let state = {
  title: "",
  episodeText: "",
  streamTitle: "",
  providerName: "",
  pauseOverlayEnabled: false,
  pauseOverlayWatchingLabel: "You're watching",
  pauseOverlayLogo: "",
  pauseOverlayEpisodeInfo: "",
  pauseOverlayEpisodeTitle: "",
  pauseOverlayDescription: "",
  resizeModeLabel: "Fit",
  playbackSpeedLabel: "1x",
  holdToSpeedEnabled: true,
  holdToSpeedValue: 2.0,
  isFullscreen: false,
  volumeLevel: null,
  subtitlesLabel: "Subs",
  audioLabel: "Audio",
  sourcesLabel: "Sources",
  episodesLabel: "Episodes",
  externalPlayerLabel: "External",
  playLabel: "Play",
  pauseLabel: "Pause",
  closeLabel: "Close player",
  lockLabel: "Lock player controls",
  unlockLabel: "Unlock player controls",
  submitIntroLabel: "Submit Intro",
  videoSettingsLabel: "Video settings",
  playbackErrorTitle: "Playback error",
  playbackErrorMessage: "",
  playbackErrorActionLabel: "Go back",
  sourcesPanelTitle: "Sources",
  episodesPanelTitle: "Episodes",
  streamsPanelTitle: "Streams",
  allFilterLabel: "All",
  reloadLabel: "Reload",
  backLabel: "Back",
  panelCloseLabel: "Close",
  cancelLabel: "Cancel",
  playingLabel: "Playing",
  noStreamsLabel: "No streams found",
  noEpisodesLabel: "No episodes available",
  submitIntroPanelTitle: "Submit Timestamps",
  submitIntroSegmentTypeLabel: "SEGMENT TYPE",
  submitIntroSegmentIntroLabel: "Intro",
  submitIntroSegmentRecapLabel: "Recap",
  submitIntroSegmentOutroLabel: "Outro",
  submitIntroStartTimeLabel: "START TIME (MM:SS)",
  submitIntroEndTimeLabel: "END TIME (MM:SS)",
  submitIntroCaptureLabel: "Capture",
  submitIntroSubmitLabel: "Submit",
  p2pConsentTitle: "P2P Streaming",
  p2pConsentBody: "",
  p2pConsentEnableLabel: "Enable P2P",
  p2pConsentCancelLabel: "Cancel",
  audioTracksPanelTitle: "Audio Tracks",
  noAudioTracksLabel: "No audio tracks available",
  subtitlesPanelTitle: "Subtitles",
  subtitleLanguagesLabel: "Languages",
  subtitleBuiltInTabLabel: "Built-in",
  subtitleAddonsTabLabel: "Addons",
  subtitleStyleTabLabel: "Style",
  forcedLabel: "Forced",
  noneLabel: "None",
  fetchSubtitlesLabel: "Find addon subtitles",
  subtitleDelayLabel: "Subtitle Delay",
  resetLabel: "Reset",
  autoSyncLabel: "Auto Sync",
  selectAddonSubtitleFirstLabel: "Select an addon subtitle first",
  loadingSubtitleLinesLabel: "Loading subtitle lines...",
  fontSizeLabel: "Font Size",
  outlineLabel: "Outline",
  boldLabel: "Bold",
  bottomOffsetLabel: "Bottom Offset",
  colorLabel: "Color",
  textOpacityLabel: "Text Opacity",
  outlineColorLabel: "Outline Color",
  noSubtitleLinesFoundLabel: "No subtitle lines found",
  resetDefaultsLabel: "Reset Defaults",
  onLabel: "On",
  offLabel: "Off",
  themeAccentColor: "#2f6fed",
  themeAccentGradientColors: [],
  themeAccentStrongColor: "#3c7bff",
  themeOnAccentColor: "#fff",
  themeFocusColor: "#9ecaff",
  themeSelectedSurfaceColor: "#26384f",
  themeSelectedSurfaceHoverColor: "#2d4565",
  themeSelectedRingColor: "rgba(47, 111, 237, .35)",
  themeTimelineFillColor: "#fff",
  themeTimelineTrackColor: "rgba(255, 255, 255, .3)",
  themeBufferingColor: "#fff",
  themeBufferingTrackColor: "rgba(255, 255, 255, .35)",
  themeControlForegroundColor: "#fff",
  themeSurfaceElevatedColor: "#16171d",
  themeSurfaceCardColor: "rgba(255, 255, 255, .08)",
  themeSurfacePopoverColor: "rgba(255, 255, 255, .08)",
  themeTextPrimaryColor: "#fff",
  themeTextSecondaryColor: "rgba(255, 255, 255, .72)",
  themeTextMutedColor: "rgba(255, 255, 255, .6)",
  themeBorderDefaultColor: "rgba(255, 255, 255, .12)",
  isPlaying: false,
  isLoading: true,
  controlsVisible: true,
  parentalWarnings: [],
  showParentalGuide: false,
  showOpeningOverlay: false,
  openingArtwork: "",
  openingLogo: "",
  openingTitle: "",
  openingMessage: "",
  openingProgress: null,
  skipPromptVisible: false,
  skipPromptLabel: "Skip",
  skipPromptStartMs: 0,
  skipPromptEndMs: 0,
  skipPromptDismissed: false,
  movieRecommendationItems: [],
  movieRecommendationSessionKey: "",
  movieRecommendationStage: 0,
  movieRecommendationDismissed: false,
  movieRecommendationCollapsed: false,
  movieRecommendationLabel: "More Like This",
  movieRecommendationCloseLabel: "Close",
  nextEpisodeVisible: false,
  nextEpisodeHeaderLabel: "Next episode",
  nextEpisodeTitle: "",
  nextEpisodeThumbnail: "",
  nextEpisodeThumbnailBlurred: false,
  nextEpisodeStatus: "",
  nextEpisodeActionLabel: "Play",
  nextEpisodePlayable: false,
  showSubmitIntro: false,
  showVideoSettings: false,
  showSources: false,
  showEpisodes: false,
  showExternalPlayer: false,
  durationMs: 0,
  positionMs: 0,
  bufferedPositionMs: 0,
  audioTracks: [],
  subtitleTracks: [],
  secondSubtitle: { supported: false, label: "Second subtitle", mainLabel: "Main subtitle", optionId: "" },
  sourceIsLoading: false,
  sourceFilters: [],
  sourceItems: [],
  episodeItems: [],
  episodeSeasons: [],
  episodeStreamsVisible: false,
  episodeStreamsIsLoading: false,
  selectedEpisodeLabel: "",
  episodeStreamFilters: [],
  episodeStreamItems: [],
  blurUnwatchedEpisodes: false,
  submitIntroSegmentType: "intro",
  submitIntroStartTime: "00:00",
  submitIntroEndTime: "00:00",
  isSubmitIntroSubmitting: false,
  submitIntroStatusMessage: "",
  showP2pConsent: false,
  subtitleActiveTab: "BuiltIn",
  subtitleLanguageItems: [],
  subtitleOptionItems: [],
  selectedSubtitleLanguageKey: "__off__",
  selectedSubtitleOptionId: "",
  addonSubtitleItems: [],
  isLoadingAddonSubtitles: false,
  selectedAddonSubtitleId: "",
  useCustomSubtitles: false,
  subtitleDelayMs: 0,
  hasSelectedAddonSubtitle: false,
  subtitleAutoSyncCapturedPositionMs: -1,
  subtitleAutoSyncCues: [],
  subtitleAutoSyncIsLoading: false,
  subtitleAutoSyncErrorMessage: "",
  subtitleStyle: {
    textColor: "#FFFFFFFF",
    outlineColor: "#FF000000",
    outlineEnabled: true,
    bold: false,
    fontSizeSp: 18,
    bottomOffset: 20,
  },
  subtitleColorSwatches: [],
  subtitleOutlineColorSwatches: [],
  closeModalsToken: 0,
  submitIntroContentKey: "",
  notificationMessage: "",
  notificationToken: 0,
};
let isScrubbing = false;
let scrubPositionMs = 0;
let tapTimer = 0;
let activeModal = "";
let pressedButton = null;
let focusedActionCommand = "";
let sourceFilterId = "";
let sourceVirtualKey = "";
let sourceVirtualItems = [];
let sourceVirtualHeights = [];
let sourceVirtualOffsets = [];
let sourceVirtualTotalHeight = 0;
let sourceVirtualSpacer = null;
let sourceVirtualRenderRaf = 0;
let appliedRememberedVolume = false;
let rememberedEpisodeSeason = null;
let currentEpisodeStreamItems = [];
let currentEpisodeItems = [];
let selectedEpisodeSeason = null;
let episodeStreamFilterId = "";
let activeSubtitleLanguageKey = "";
let pendingSubtitleOptionId = "";
let pendingIsPlaying = null;
let pendingPlaybackTimer = 0;
let lastNativeIsPlaying = true;
let suppressNextPointerToggleClick = false;
let pendingSpeedIndex = null;
let pendingSpeedTimer = 0;
let submitIntroDraft = {
  contentKey: "",
  segmentType: "intro",
  startTime: "00:00",
  endTime: "00:00",
  status: "",
};
let hasReceivedPlayerControls = false;
let parentalGuideRunId = 0;
let parentalGuideStartedKey = "";
let parentalGuideCompletedKey = "";
let skipPromptKey = "";
let skipPromptWasDismissed = false;
let skipPromptAutoHidden = false;
let skipPromptAutoHideTimer = 0;
let skipPromptAutoHideActive = false;
let skipPromptLiftTimer = 0;
let pauseMetadataReady = false;
let pauseMetadataTimer = 0;
let pauseMetadataEligibilityKey = "";
let chromeAutoHideTimer = 0;
let chromeAutoHideKey = "";
let chromeAutoHideActivity = 0;
let chromeInteractionLastNotedAt = 0;
let isChromePointerInside = false;
let isChromePointerDown = false;
let isChromeFocusInside = false;
let hiddenCursorTimer = 0;
let hiddenCursorTemporarilyVisible = false;
let cursorActivityLastSentAt = 0;
let nativeViewportTimer = 0;
let playerToastTimer = 0;
let playerToastToken = 0;
let pendingSettingToastCommand = "";
let pendingSettingToastToken = 0;
let timeLabelShowRemaining = true;
let isPipLocked = false;
const pipLockButton = document.getElementById("pipLockButton");
const pipCloseButton = document.getElementById("pipCloseButton");
const pipLockOverlay = document.getElementById("pipLockOverlay");
const pipLockBadge = document.getElementById("pipLockBadge");
const pipLockLabel = () => String(state.lockLabel || "Lock player controls").trim();
const pipUnlockLabel = () => String(state.unlockLabel || "Unlock player controls").trim();
const setTextContent = (element, text) => {
  const value = String(text ?? "");
  const only = element.firstChild;
  if (only && only === element.lastChild && only.nodeType === 3) {
    if (only.data !== value) only.data = value;
  } else if (value || only) {
    element.textContent = value;
  }
};

const setAttr = (element, name, value) => {
  const text = String(value);
  if (element.getAttribute(name) !== text) element.setAttribute(name, text);
};

const syncPipLockLabels = () => {
  const lockLabel = isPipLocked ? pipUnlockLabel() : pipLockLabel();
  if (pipLockButton) {
    setAttr(pipLockButton, "aria-label", lockLabel);
    setAttr(pipLockButton, "title", lockLabel);
  }
  if (pipLockBadge) {
    const unlockLabel = pipUnlockLabel();
    setAttr(pipLockBadge, "aria-label", unlockLabel);
    setAttr(pipLockBadge, "title", unlockLabel);
  }
};
const setPipLocked = locked => {
  isPipLocked = locked;
  if (locked && document.body.style.cursor && document.body.style.cursor.includes("resize")) {
    document.body.style.cursor = "";
  }
  root.classList.toggle("pip-locked", locked);
  if (pipLockButton) {
    pipLockButton.setAttribute("aria-pressed", String(locked));
    const useEl = pipLockButton.querySelector("use");
    if (useEl) useEl.setAttribute("href", locked ? "#icon-lock-open" : "#icon-lock");
  }
  if (pipLockOverlay) {
    pipLockOverlay.setAttribute("aria-hidden", "true");
  }
  if (pipLockBadge) {
    pipLockBadge.hidden = !locked;
  }
  syncPipLockLabels();
  setAttr(pipCloseButton, "aria-label", state.panelCloseLabel || "Close");
  setAttr(pipCloseButton, "title", state.panelCloseLabel || "Close");
};
const prefersReducedMotion = window.matchMedia &&
  window.matchMedia("(prefers-reduced-motion: reduce)").matches;
const modalTransitionMs = prefersReducedMotion ? 1 : 240;
const chromeAutoHideDelayMs = 3500;
const chromeActivityThrottleMs = 300;
const hiddenCursorHideDelayMs = 3000;
const cursorActivityThrottleMs = 100;
const playerToastDurationMs = 1400;
const chromeInteractionSelector = [
  "button",
  "input",
  "textarea",
  "select",
  "[contenteditable='true']",
  ".header-actions",
  ".action-row",
  ".action-pill",
  ".volume-control",
  ".center-controls",
  ".progress",
  ".modal-layer",
  ".skip-prompt",
  ".next-episode-card",
  ".movie-recommendation-card",
].join(",");

const send = (type, value = 0) => {
  const bridge = window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.player;
  if (bridge) {
    bridge.postMessage({ type, value });
    return;
  }
  const webViewBridge = window.chrome && window.chrome.webview;
  if (webViewBridge) webViewBridge.postMessage({ type, value });
};

// Static words from the app (PlayerControlsState.uiText, filled by playerControlsUiText in Kotlin).
// `t` keeps the English fallback for the first frame, before the app's state arrives.
const t = (key, fallback, arg) => {
  const text = (state.uiText && state.uiText[key]) || fallback;
  return arg === undefined ? text : text.replace("%1$s", arg);
};

let appliedUiText = null;
const applyStaticText = () => {
  if (!state.uiText || state.uiText === appliedUiText) return;
  appliedUiText = state.uiText;
  const apply = (attribute, write) => document.querySelectorAll(`[${attribute}]`).forEach(element => {
    const text = state.uiText[element.getAttribute(attribute)];
    if (text) write(element, text);
  });
  apply("data-i18n", (element, text) => { element.textContent = text; });
  apply("data-i18n-aria", (element, text) => element.setAttribute("aria-label", text));
  apply("data-i18n-title", (element, text) => element.setAttribute("title", text));
  apply("data-i18n-tip", (element, text) => element.setAttribute("data-tip-label", text));
};

const syncFullscreenButtons = () => {
  const isFullscreen = Boolean(state.isFullscreen);
  const icon = isFullscreen ? "#icon-fullscreen-exit" : "#icon-fullscreen";
  const label = isFullscreen ? t("player_ui_exit_fullscreen", "Exit fullscreen") : t("player_ui_enter_fullscreen", "Enter fullscreen");
  if (fullscreenIcon) setAttr(fullscreenIcon, "href", icon);
  if (openingFullscreenIcon) setAttr(openingFullscreenIcon, "href", icon);
  if (fullscreenButton) setAttr(fullscreenButton, "aria-label", label);
  if (openingFullscreenButton) setAttr(openingFullscreenButton, "aria-label", label);
};

const togglePlayerFullscreen = (fromEscape = false) => {
  send("toggleFullscreen", fromEscape ? 1 : 0);
};

const hidePlayerToast = token => {
  if (!playerToast || (token != null && token !== playerToastToken)) return;
  if (isSpeedBoosting) {
    const speedValueFormatted = formatSpeedBoostString(normalizedSpeedBoost());
    showPlayerToast(`${speedValueFormatted}x`, { icon: "icon-speed", persistent: true });
    return;
  }
  playerToast.classList.remove("visible");
  playerToast.setAttribute("aria-hidden", "true");
};

const showPlayerToast = (message, { durationMs = playerToastDurationMs, icon = null, persistent = false } = {}) => {
  const cleanMessage = String(message || "").trim();
  if (!playerToast || !playerToastText || !cleanMessage) return;
  window.clearTimeout(playerToastTimer);
  playerToastToken += 1;
  const token = playerToastToken;
  playerToastText.textContent = cleanMessage;
  if (playerToastIcon && playerToastIconUse) {
    if (icon) {
      playerToastIconUse.setAttribute("href", icon.startsWith("#") ? icon : `#${icon}`);
      playerToastIcon.removeAttribute("hidden");
    } else {
      playerToastIcon.setAttribute("hidden", "hidden");
    }
  }
  playerToast.setAttribute("aria-hidden", "false");
  playerToast.classList.add("visible");
  if (!persistent && durationMs > 0) {
    playerToastTimer = window.setTimeout(() => hidePlayerToast(token), durationMs);
  }
};

const settingToastLabel = command => {
  if (command === "resize") return state.resizeModeLabel || "Fit";
  if (command === "speed") return state.playbackSpeedLabel || "1x";
  return "";
};

const maxVolumeLevel = 2;
const standardMaxVolumeLevel = 1;
const volumeStepLevel = 0.05;

const clampVolumeLevel = level => Math.max(0, Math.min(maxVolumeLevel, level));

const volumeToastLabel = (fallbackDelta = 0) => {
  const volumeLevel = state.volumeLevel;
  if (typeof volumeLevel === "number" && Number.isFinite(volumeLevel)) {
    const percent = Math.round(clampVolumeLevel(volumeLevel) * 100);
    const mutedStr = state.mutedLabel || "";
    const volumeFormat = state.volumeLevelLabelFormat || "";
    return percent === 0 ? mutedStr : volumeFormat.replace("%s", `${percent}%`).replace("%1$s", `${percent}%`);
  }
  return "";
};

const syncVolumeControl = () => {
  if (!volumeControl || !volumeSlider || !volumeIcon) return;
  const volumeLevel = state.volumeLevel;
  const hasLevel = typeof volumeLevel === "number" && Number.isFinite(volumeLevel);
  const clampedLevel = hasLevel ? clampVolumeLevel(volumeLevel) : 1;
  const percent = Math.round(clampedLevel * 100);
  const sliderPosition = Math.round((clampedLevel / maxVolumeLevel) * 100);
  const mutedStr = state.mutedLabel || "";
  const volumeFormat = state.volumeLevelLabelFormat || "";
  const label = percent === 0 ? mutedStr : volumeFormat.replace("%s", `${percent}%`).replace("%1$s", `${percent}%`);
  volumeControl.style.setProperty("--volume-position", `${sliderPosition}%`);
  volumeControl.classList.toggle("is-boosting", percent > 100);
  volumeSlider.value = String(percent);
  volumeSlider.setAttribute("aria-label", label);
  volumeSlider.setAttribute("aria-valuetext", percent > 100 ? t("player_ui_volume_boosted", "%1$s, boosted", `${percent}%`) : `${percent}%`);
  volumeSlider.setAttribute("title", label);
  volumeIcon.setAttribute("href", percent === 0 ? "#icon-volume-muted" : "#icon-volume");
  if (volumeButton) {
    const btnLabel = percent === 0 ? t("player_ui_unmute", "Unmute") : t("player_ui_mute", "Mute");
    volumeButton.setAttribute("aria-label", btnLabel);
    volumeButton.setAttribute("title", btnLabel);
  }
};

const seekToastLabel = command => {
  if (command === "seekBack" || command === "keyboardSeekBack") return "-10s";
  if (command === "seekForward" || command === "keyboardSeekForward") return "+10s";
  if (command === "pictureInPicture" || command === "pip") return state.pipLabel || "";
  return "";
};

const showCommandToast = command => {
  queueSettingToast(command);
  const seekLabel = seekToastLabel(command);
  if (seekLabel) {
    showPlayerToast(seekLabel);
  }
};

const queueSettingToast = command => {
  if (command !== "resize" && command !== "speed") return;
  pendingSettingToastCommand = command;
  pendingSettingToastToken += 1;
  const token = pendingSettingToastToken;
  window.setTimeout(() => {
    if (pendingSettingToastCommand !== command || pendingSettingToastToken !== token) return;
    const icon = command === "speed" ? "icon-speed" : command === "resize" ? "icon-aspect" : null;
    showPlayerToast(settingToastLabel(command), { icon });
  }, 900);
  window.setTimeout(() => {
    if (pendingSettingToastCommand !== command || pendingSettingToastToken !== token) return;
    pendingSettingToastCommand = "";
  }, 2500);
};

// Reduce motion shortens the steps of an animation, never the time something stays on screen to be
// read or clicked: those waits use readingDelay (or a plain timeout).
const animationDelay = ms => new Promise(resolve => {
  window.setTimeout(resolve, prefersReducedMotion ? 1 : ms);
});
const readingDelay = ms => new Promise(resolve => window.setTimeout(resolve, ms));

const normalizedParentalWarnings = () =>
  Array.isArray(state.parentalWarnings)
    ? state.parentalWarnings
        .map(warning => ({
          label: String(warning && warning.label || "").trim(),
          severity: String(warning && warning.severity || "").trim(),
        }))
        .filter(warning => warning.label || warning.severity)
        .slice(0, 5)
    : [];

const parentalWarningKey = warnings =>
  warnings.map(warning => `${warning.label}\u0000${warning.severity}`).join("\u0001");

const hideParentalGuide = () => {
  root.classList.remove("parental-visible", "parental-line-visible");
  parentalGuide.setAttribute("aria-hidden", "true");
  parentalGuideList.querySelectorAll(".parental-guide-row").forEach(row => {
    row.classList.remove("visible");
  });
};

const renderParentalGuideRows = warnings => {
  parentalGuideList.innerHTML = "";
  const rowHeight = 22;
  const rowGap = 0;
  const totalHeight = warnings.length > 0
    ? (rowHeight * warnings.length) + (rowGap * (warnings.length - 1))
    : 0;
  const rating = String(moments().rating || "").trim();
  parentalGuideRating.textContent = rating;
  parentalGuideRating.hidden = !rating;
  // The tag (28) and its 8 gap sit above the reasons, so the rule runs past them.
  parentalGuideLine.style.height = `${totalHeight + (rating ? 36 : 0)}px`;

  warnings.forEach(warning => {
    const row = document.createElement("div");
    row.className = "parental-guide-row";

    const label = document.createElement("span");
    label.className = "parental-guide-label";
    label.textContent = warning.label;

    const separator = document.createElement("span");
    separator.className = "parental-guide-separator";
    separator.textContent = " · ";

    const severity = document.createElement("span");
    severity.className = "parental-guide-severity";
    severity.textContent = warning.severity;

    row.appendChild(label);
    row.appendChild(separator);
    row.appendChild(severity);
    parentalGuideList.appendChild(row);
  });
};

const runParentalGuideAnimation = async (warnings, key, runId) => {
  renderParentalGuideRows(warnings);
  parentalGuide.setAttribute("aria-hidden", "false");
  root.classList.add("parental-visible");
  await animationDelay(300);
  if (runId !== parentalGuideRunId) return;

  root.classList.add("parental-line-visible");
  await animationDelay(400);
  if (runId !== parentalGuideRunId) return;

  const rows = Array.from(parentalGuideList.querySelectorAll(".parental-guide-row"));
  for (const row of rows) {
    await animationDelay(80);
    if (runId !== parentalGuideRunId) return;
    row.classList.add("visible");
    await animationDelay(200);
    if (runId !== parentalGuideRunId) return;
  }

  await readingDelay(5000);
  if (runId !== parentalGuideRunId) return;

  for (const row of rows.slice().reverse()) {
    await animationDelay(60);
    if (runId !== parentalGuideRunId) return;
    row.classList.remove("visible");
    await animationDelay(150);
    if (runId !== parentalGuideRunId) return;
  }

  await animationDelay(100);
  if (runId !== parentalGuideRunId) return;
  root.classList.remove("parental-line-visible");

  await animationDelay(300);
  if (runId !== parentalGuideRunId) return;

  await animationDelay(200);
  if (runId !== parentalGuideRunId) return;
  root.classList.remove("parental-visible");
  await animationDelay(300);
  if (runId !== parentalGuideRunId) return;
  parentalGuide.setAttribute("aria-hidden", "true");
  parentalGuideCompletedKey = key;
  send("parentalGuideComplete", 0);
};

const syncParentalGuide = showOpening => {
  const warnings = normalizedParentalWarnings();
  const shouldShow = Boolean(state.showParentalGuide && warnings.length && !showOpening);
  if (!shouldShow) {
    parentalGuideRunId += 1;
    parentalGuideStartedKey = "";
    if (!state.showParentalGuide) {
      parentalGuideCompletedKey = "";
    }
    hideParentalGuide();
    return;
  }

  const key = parentalWarningKey(warnings);
  if (parentalGuideStartedKey === key || parentalGuideCompletedKey === key) return;
  parentalGuideStartedKey = key;
  parentalGuideRunId += 1;
  runParentalGuideAnimation(warnings, key, parentalGuideRunId);
};

const cssColorOrFallback = (value, fallback) => {
  const text = String(value || "").trim();
  return /^(#[0-9a-fA-F]{3,8}|rgba?\([^)]+\))$/.test(text) ? text : fallback;
};

const applyTheme = () => {
  const style = document.documentElement.style;
  const gradientColors = Array.isArray(state.themeAccentGradientColors)
    ? state.themeAccentGradientColors.map(color => cssColorOrFallback(color, "")).filter(Boolean)
    : [];
  const loadingColors = gradientColors.length > 0
    ? gradientColors
    : [cssColorOrFallback(state.themeAccentColor, "#2f6fed")];
  openingLoadingIndicator.setColors(loadingColors);
  bufferingLoadingIndicator.setColors(loadingColors);
  seekPreviewLoadingIndicator.setColors(loadingColors);
  if (gradientColors.length > 1) {
    style.setProperty("--theme-accent-gradient", `linear-gradient(to right, ${gradientColors.join(", ")})`);
    style.setProperty("--theme-accent-gradient-vertical", `linear-gradient(to bottom, ${gradientColors.join(", ")})`);
  } else {
    style.removeProperty("--theme-accent-gradient");
    style.removeProperty("--theme-accent-gradient-vertical");
  }
  const setColor = (name, value, fallback) => {
    style.setProperty(name, cssColorOrFallback(value, fallback));
  };
  setColor("--theme-accent", state.themeAccentColor, "#2f6fed");
  setColor("--theme-accent-strong", state.themeAccentStrongColor, "#3c7bff");
  setColor("--theme-on-accent", state.themeOnAccentColor, "#fff");
  setColor("--theme-focus", state.themeFocusColor, "#9ecaff");
  setColor("--theme-selected-surface", state.themeSelectedSurfaceColor, "#26384f");
  setColor("--theme-selected-surface-hover", state.themeSelectedSurfaceHoverColor, "#2d4565");
  setColor("--theme-selected-ring", state.themeSelectedRingColor, "rgba(47, 111, 237, .35)");
  setColor("--theme-timeline-fill", state.themeTimelineFillColor, "#fff");
  setColor("--theme-timeline-track", state.themeTimelineTrackColor, "rgba(255, 255, 255, .3)");
  setColor("--theme-buffering", state.themeBufferingColor, "#fff");
  setColor("--theme-buffering-track", state.themeBufferingTrackColor, "rgba(255, 255, 255, .35)");
  setColor("--theme-control-foreground", state.themeControlForegroundColor, "#fff");
  setColor("--theme-surface-elevated", state.themeSurfaceElevatedColor, "#16171d");
  setColor("--theme-surface-card", state.themeSurfaceCardColor, "rgba(255, 255, 255, .08)");
  setColor("--theme-surface-popover", state.themeSurfacePopoverColor, "rgba(255, 255, 255, .08)");
  setColor("--theme-text-primary", state.themeTextPrimaryColor, "#fff");
  setColor("--theme-text-secondary", state.themeTextSecondaryColor, "rgba(255, 255, 255, .72)");
  setColor("--theme-text-muted", state.themeTextMutedColor, "rgba(255, 255, 255, .6)");
  setColor("--theme-border-default", state.themeBorderDefaultColor, "rgba(255, 255, 255, .12)");
  setColor("--theme-danger", state.themeDangerColor, "#e36a8a");
};

const formatTime = milliseconds => {
  if (!Number.isFinite(milliseconds) || milliseconds < 0) milliseconds = 0;
  const total = Math.floor(milliseconds / 1000);
  const h = Math.floor(total / 3600);
  const m = Math.floor((total % 3600) / 60);
  const s = total % 60;
  return h > 0
    ? `${h}:${String(m).padStart(2, "0")}:${String(s).padStart(2, "0")}`
    : `${String(m).padStart(2, "0")}:${String(s).padStart(2, "0")}`;
};

const setProgress = (positionMs, durationMs, bufferedPositionMs) => {
  const percent = durationMs > 0 ? Math.max(0, Math.min(100, positionMs / durationMs * 100)) : 0;
  const bufferPercent = bufferedPositionMs > 0 ?
    Math.max(0, Math.min(100, bufferedPositionMs / durationMs * 100)) : 0;
  seek.value = Math.round(percent * 10);
  seek.style.setProperty("--progress", `${percent}%`);
  seek.style.setProperty("--bufferProgress", `${bufferPercent}%`);
  seekWrap.style.setProperty("--progress", `${percent}%`);
  seekWrap.style.setProperty("--progress-fraction", String(percent / 100));
  seekWrap.style.setProperty("--bufferProgress", `${bufferPercent}%`);
  setTextContent(positionLabel, formatTime(positionMs));
  setTextContent(durationLabel, formatTime(durationMs));
  if (timeLabel) {
    durationMs = durationMs - (durationMs % 1000);
    if (timeLabelShowRemaining) {
      let remainingTimeMs = durationMs - positionMs + (positionMs % 1000 == 0 ? 0 : 1000);
      setTextContent(timeLabel, `\u2212${formatTime(remainingTimeMs)}`);
    } else {
      setTextContent(timeLabel, formatTime(durationMs));
    }
  }
};

const setText = (element, text) => {
  setTextContent(element, text || "");
  element.hidden = !text;
};

function formatCssColor(colorStr) {
  if (!colorStr) return null;
  let str = String(colorStr).trim();
  if (!str) return null;
  const hex = str.replace(/^#/, "");
  if (/^[0-9a-fA-F]{6}$/.test(hex)) {
    return '#' + hex;
  }
  if (/^[0-9a-fA-F]{8}$/.test(hex)) {
    const a = parseInt(hex.substring(0, 2), 16) / 255;
    const r = parseInt(hex.substring(2, 4), 16);
    const g = parseInt(hex.substring(4, 6), 16);
    const b = parseInt(hex.substring(6, 8), 16);
    if (a <= 0) return null;
    return `rgba(${r}, ${g}, ${b}, ${a.toFixed(3)})`;
  }
  return str.startsWith('#') ? str : '#' + str;
}

let playerBadgesSignature = "";

// Title block: the logo replaces the text title when it loads; the meta line keeps up to three
// format tags (resolution, HDR, audio channels) and the addon. The full badge row lives in Stream info.
const metaTagPriority = [/^(4k|uhd|2160p?|1080p?|720p?|480p?|sd|hd)$/i, /dolby ?vision|^dv$|hdr/i, /^(\d\.\d)$|atmos/i];
let metaTagsSignature = "";
const renderTitleBlock = () => {
  const logoUrl = String(state.pauseOverlayLogo || state.openingLogo || "").trim();
  if (logoUrl) {
    if (titleLogo.getAttribute("src") !== logoUrl) {
      titleLogo.hidden = true;
      titleLogo.onload = () => {
        if (titleLogo.getAttribute("src") !== logoUrl) return;
        titleLogo.hidden = false;
        root.classList.add("title-logo-loaded");
      };
      titleLogo.onerror = () => {
        titleLogo.hidden = true;
        root.classList.remove("title-logo-loaded");
      };
      root.classList.remove("title-logo-loaded");
      titleLogo.src = logoUrl;
    }
  } else if (titleLogo.hasAttribute("src")) {
    titleLogo.removeAttribute("src");
    titleLogo.hidden = true;
    root.classList.remove("title-logo-loaded");
  }
  const names = (Array.isArray(state.badges) ? state.badges : [])
    .map(badge => String(badge.name || "").trim())
    .filter(Boolean);
  const picked = [];
  metaTagPriority.forEach(pattern => {
    const match = names.find(name => pattern.test(name) && !picked.includes(name));
    if (match) picked.push(match);
  });
  const signature = picked.join("|");
  if (signature !== metaTagsSignature) {
    metaTagsSignature = signature;
    metaTags.textContent = "";
    picked.forEach((name, index) => {
      const tag = document.createElement("span");
      tag.className = index === 0 ? "meta-tag filled" : "meta-tag";
      tag.textContent = name;
      metaTags.appendChild(tag);
    });
  }
  metaLine.hidden = !picked.length && !String(state.providerName || "").trim();
};

const renderPlayerBadges = () => {
  const badges = Array.isArray(state.badges) ? state.badges : [];
  const signature = JSON.stringify(badges);
  if (signature === playerBadgesSignature) return;
  playerBadgesSignature = signature;
  playerBadges.textContent = "";
  badges.forEach((badge) => {
    const chip = document.createElement("span");
    chip.className = "player-badge";
    if (String(badge.tagStyle || "").toLowerCase() === "filled") {
      const bg = formatCssColor(badge.tagColor);
      if (bg) chip.style.background = bg;
    }
    const borderColor = formatCssColor(badge.borderColor);
    if (borderColor) chip.style.borderColor = borderColor;
    const image = document.createElement("img");
    image.alt = badge.name || "";
    image.draggable = false;
    image.addEventListener("error", () => chip.remove());
    image.addEventListener("load", () => { playerBadges.hidden = !playerBadges.childElementCount; });
    image.src = badge.imageUrl;
    chip.appendChild(image);
    playerBadges.appendChild(chip);
  });
  playerBadges.hidden = badges.length === 0;
};

const setVisible = (element, visible) => {
  element.hidden = !visible;
};

const setActionButtonLabel = (command, label) => {
  const button = document.querySelector(`.action[data-command="${command}"]`);
  if (!button) return;
  const text = String(label || "").trim();
  if (!text) return;
  setAttr(button, "aria-label", text);
  setAttr(button, "title", text);
};

const setImageVisualState = (element, stateName) => {
  const frame = element.parentElement;
  [element, frame].filter(Boolean).forEach(target => {
    target.classList.remove("image-loading", "image-loaded", "image-error");
    if (stateName) target.classList.add(`image-${stateName}`);
  });
};

const setImageSource = (element, source) => {
  const url = String(source || "").trim();
  if (!url) {
    element.removeAttribute("src");
    element.removeAttribute("data-loaded-src");
    setImageVisualState(element, "");
    return "";
  }
  const currentUrl = element.getAttribute("src") || "";
  const loadedUrl = element.getAttribute("data-loaded-src") || "";
  if (currentUrl !== url) {
    element.setAttribute("decoding", "async");
    setImageVisualState(element, "loading");
    element.onload = () => {
      if (element.getAttribute("src") !== url) return;
      element.setAttribute("data-loaded-src", url);
      window.requestAnimationFrame(() => setImageVisualState(element, "loaded"));
    };
    element.onerror = () => {
      if (element.getAttribute("src") !== url) return;
      element.removeAttribute("data-loaded-src");
      setImageVisualState(element, "error");
    };
    element.setAttribute("src", url);
    if (element.complete && element.naturalWidth > 0) {
      element.onload();
    }
  } else if (loadedUrl === url) {
    setImageVisualState(element, "loaded");
  }
  return url;
};

const resetPauseMetadataTimer = () => {
  window.clearTimeout(pauseMetadataTimer);
  pauseMetadataTimer = 0;
  pauseMetadataReady = false;
  pauseMetadataEligibilityKey = "";
};

const syncPauseMetadataTimer = showOpening => {
  const durationMs = Math.max(0, Number(state.durationMs) || 0);
  const eligible = Boolean(!state.isPlaying && !state.isLoading && durationMs > 0 && !showOpening);
  const key = eligible ? `${Math.round(durationMs)}:${state.title || ""}:${state.pauseOverlayEpisodeInfo || ""}` : "";
  if (!eligible) {
    resetPauseMetadataTimer();
    return;
  }
  if (pauseMetadataEligibilityKey === key) return;
  window.clearTimeout(pauseMetadataTimer);
  pauseMetadataReady = false;
  pauseMetadataEligibilityKey = key;
  pauseMetadataTimer = window.setTimeout(() => {
    pauseMetadataTimer = 0;
    pauseMetadataReady = true;
    renderChrome();
  }, 5000);
};

const renderPauseMetadataOverlay = showOpening => {
  syncPauseMetadataTimer(showOpening);

  const logoUrl = setImageSource(pauseLogo, state.pauseOverlayLogo);
  const titleText = String(state.title || "").trim();
  const episodeInfo = String(state.pauseOverlayEpisodeInfo || state.providerName || "").trim();
  const episodeTitleText = String(state.pauseOverlayEpisodeTitle || "").trim();
  const descriptionText = String(state.pauseOverlayDescription || "").trim();
  const showOverlay = Boolean(
    pauseMetadataReady &&
    !state.controlsVisible &&
    !activeModal &&
    !showOpening &&
    !root.classList.contains("recommendations-open"),
  );

  pauseWatchingLabel.textContent = state.pauseOverlayWatchingLabel || "You're watching";
  pauseLogo.hidden = !logoUrl;
  pauseTitle.textContent = titleText;
  pauseTitle.hidden = Boolean(logoUrl || !titleText);
  pauseEpisodeInfo.textContent = episodeInfo;
  pauseEpisodeInfo.hidden = !episodeInfo;
  pauseEpisodeTitle.textContent = episodeTitleText;
  pauseEpisodeTitle.hidden = !episodeTitleText;
  pauseDescription.textContent = descriptionText;
  pauseDescription.hidden = !descriptionText;
  pauseMetadataOverlay.classList.toggle("visible", showOverlay);
  pauseMetadataOverlay.setAttribute("aria-hidden", showOverlay ? "false" : "true");
};

const normalizedOpeningProgress = () => {
  const progress = Number(state.openingProgress);
  return Number.isFinite(progress) ? Math.max(0, Math.min(1, progress)) : null;
};

const playbackErrorText = () => String(state.playbackErrorMessage || "").trim();

const rangePositionMs = () => {
  const durationMs = Math.max(0, Number(state.durationMs) || 0);
  return durationMs > 0 ? Math.round(durationMs * Number(seek.value) / 1000) : 0;
};

const modalByName = {
  tvHandoff: tvHandoffModal,
  subtitles: subtitleModal,
  sources: sourceModal,
  episodes: episodesModal,
  chapters: chaptersModal,
  submitIntro: submitIntroModal,
  p2pConsent: p2pConsentModal,
  settings: settingsModal,
};
const modalElements = Object.values(modalByName);
const modalCloseTimers = new Map();

const setModalVisibility = (modal, visible, animated = true) => {
  const pendingTimer = modalCloseTimers.get(modal);
  if (pendingTimer) {
    window.clearTimeout(pendingTimer);
    modalCloseTimers.delete(modal);
  }
  if (visible) {
    modal.dataset.modalState = "open";
    modal.hidden = false;
    modal.classList.remove("modal-closing");
    window.requestAnimationFrame(() => {
      if (modal.dataset.modalState === "open") {
        modal.classList.add("modal-visible");
      }
    });
    return;
  }

  modal.dataset.modalState = "closed";
  modal.classList.remove("modal-visible");
  if (!animated || modal.hidden) {
    modal.hidden = true;
    modal.classList.remove("modal-closing");
    return;
  }

  modal.classList.add("modal-closing");
  const timer = window.setTimeout(() => {
    modalCloseTimers.delete(modal);
    if (modal.dataset.modalState === "closed") {
      modal.hidden = true;
      modal.classList.remove("modal-closing");
    }
  }, modalTransitionMs);
  modalCloseTimers.set(modal, timer);
};


const closePlayerModal = (notifyDismiss = false, animated = true) => {
  const closingModal = activeModal;
  activeModal = "";
  if (closingModal === "subtitles") secondPickerOpen = false;
  if (closingModal === "tvHandoff") send("dismissTvHandoff", 0);
  if (fontPickerOpen) setFontPickerOpen(false);
  modalElements.forEach(modal => {
    setModalVisibility(modal, false, animated);
  });
  if (notifyDismiss && closingModal === "p2pConsent") {
    send("cancelP2pForPlayerControls", 0);
  }
  if (closingModal === "settings") resetSettingsPage();

  if (closingModal === "episodes") onEpisodesModalClosed();
  renderChrome();
};

const openPlayerModal = requestedModal => {
  // The Watch party column stays open beside the video while menus come and go.
  if (requestedModal === "party") {
    openPartyColumn();
    return;
  }
  // Audio (T / A) and Subtitles (S) share one popover; "audio" only moves focus to the Audio column.
  const modal = requestedModal === "audio" ? "subtitles" : requestedModal;
  const targetModal = modalByName[modal];
  if (!targetModal) {
    closePlayerModal(false);
    return;
  }
  if (activeModal === "tvHandoff" && modal !== "tvHandoff") send("dismissTvHandoff", 0);
  const reopeningTracks = modal === "subtitles" && activeModal === "subtitles";
  activeModal = modal;
  if (modal === "submitIntro") {
    const contentKey = state.submitIntroContentKey || "";
    if (submitIntroDraft.contentKey !== contentKey) {
      submitIntroDraft = {
        contentKey: contentKey,
        segmentType: state.submitIntroSegmentType || "intro",
        startTime: state.submitIntroStartTime || "00:00",
        endTime: state.submitIntroEndTime || "00:00",
        status: "",
      };
    }
  }
  if (modal === "subtitles" && !reopeningTracks) {
    secondPickerOpen = false;
    pendingSecondOptionId = null;
  }
  if (modal === "subtitles" && activeModal !== "subtitles") {
    setTracksView("tracks", false);
    setAutoSyncOpen(false);
  }
  if (modal === "subtitles") {
    resetSubtitleSelectionState();
  }
  renderActiveModal(modal === "chapters");
  modalElements.forEach(modalElement => {
    setModalVisibility(modalElement, modalElement === targetModal);
  });
  if (modal === "subtitles" && !reopeningTracks) focusTracksColumn(requestedModal === "audio" ? "audio" : "subtitles");
  anchorPopover(modal);
  renderChrome();
};

// Chapters opens above the chapter name and On TV under its button, wherever those sit.
const anchorPopover = modal => {
  const rootRect = root.getBoundingClientRect();
  if (modal === "chapters") {
    const rect = chapterPill.getBoundingClientRect();
    if (rect.width) chaptersModal.style.setProperty("--anchor-x", `${rect.left + rect.width / 2 - rootRect.left}px`);
  }
  if (modal === "tvHandoff") {
    const button = document.getElementById("tvHandoffButton");
    const rect = button ? button.getBoundingClientRect() : null;
    if (rect && rect.width) {
      tvHandoffModal.style.setProperty("--anchor-y", `${rect.bottom - rootRect.top + 12}px`);
      tvHandoffModal.style.setProperty("--anchor-right", `${Math.max(12, rootRect.right - rect.right - 44)}px`);
    }
  }
};

const onEpisodesModalClosed = () => {
  episodeViewShowsStreams = false;
  currentEpisodeItems = [];
  currentEpisodeStreamItems = [];
  selectedEpisodeSeason = null;
  episodeStreamFilterId = "";
  send("backToEpisodes", 0);
};

const normalizeTracks = tracks =>
  Array.isArray(tracks) ? tracks.filter(track => track && typeof track === "object") : [];

const trackIdValue = track => {
  const parsed = Number(track && track.id);
  return Number.isFinite(parsed) ? parsed : -1;
};

const buildCheckIcon = () => {
  const svg = document.createElementNS("http://www.w3.org/2000/svg", "svg");
  svg.setAttribute("class", "track-check");
  const use = document.createElementNS("http://www.w3.org/2000/svg", "use");
  use.setAttribute("href", "#icon-check");
  svg.appendChild(use);
  return svg;
};

const appendEmptyTrackState = (container, label, retryCommand) => {
  const empty = document.createElement("div");
  empty.className = "track-empty";
  empty.textContent = label;
  if (retryCommand) {
    const retry = document.createElement("button");
    retry.type = "button";
    retry.className = "track-empty-action";
    retry.textContent = state.reloadLabel || "Reload";
    retry.addEventListener("click", event => {
      event.stopPropagation();
      send(retryCommand, 0);
    });
    empty.appendChild(retry);
  }
  container.appendChild(empty);
};

const speedOptions = [
  { value: 0.25, label: "0.25x" },
  { value: 0.5, label: "0.5x" },
  { value: 0.75, label: "0.75x" },
  { value: 1.0, label: "1x (Normal)" },
  { value: 1.25, label: "1.25x" },
  { value: 1.5, label: "1.5x" },
  { value: 1.75, label: "1.75x" },
  { value: 2.0, label: "2x" },
];

let qualityLoadingTarget = 0;
const qualityName = height => Number(height) >= 4320 ? "8K" : Number(height) >= 2160 ? "4K" : `${height}p`;

// On TV: a popover under its button (Player design: "On TV"). Pick a paired TV, then Send.
let tvHandoffPickedIndex = -1;
const renderTvHandoffList = () => {
  tvHandoffPanelTitle.textContent = state.tvHandoffLabel || "Continue on TV";
  const position = formatChapterClock(Math.max(0, Number(state.positionMs) || 0));
  const what = state.episodeText || state.title || "";
  tvHandoffContext.textContent = [what, t("player_ui_tv_from_time", "from {time}").replace("{time}", position)]
    .filter(Boolean).join(" · ");
  tvHandoffDeviceList.textContent = "";
  const devices = normalizeItems(state.tvHandoffDevices);
  if (tvHandoffPickedIndex >= devices.length) tvHandoffPickedIndex = -1;
  if (tvHandoffPickedIndex < 0 && devices.length) tvHandoffPickedIndex = 0;
  const busy = !state.tvHandoffReady || Boolean(state.tvHandoffBusy);
  if (!devices.length) {
    appendTracksNote(tvHandoffDeviceList, t("player_ui_tv_no_devices", "Add a TV in Settings → Advanced → Paired TVs."));
  }
  devices.forEach((device, index) => {
    const picked = index === tvHandoffPickedIndex;
    const row = document.createElement("button");
    row.type = "button";
    row.className = `tv-device${picked ? " selected" : ""}`;
    row.setAttribute("role", "radio");
    row.setAttribute("aria-checked", String(picked));
    row.disabled = busy;
    row.innerHTML = '<span class="tv-radio" aria-hidden="true"></span><svg aria-hidden="true"><use href="#icon-tv"></use></svg>';
    const copy = document.createElement("span");
    copy.className = "tracks-row-copy";
    const name = document.createElement("span");
    name.className = "tracks-row-title";
    name.textContent = device.name;
    const detail = document.createElement("span");
    detail.className = "tracks-row-detail";
    detail.textContent = device.platform === "sony" ? "Android TV" : "LG webOS";
    copy.append(name, detail);
    row.appendChild(copy);
    row.addEventListener("click", event => {
      event.stopPropagation();
      tvHandoffPickedIndex = index;
      renderTvHandoffList();
      tvHandoffDeviceList.children[index]?.focus({ preventScroll: true });
    });
    tvHandoffDeviceList.appendChild(row);
  });
  const picked = devices[tvHandoffPickedIndex];
  tvHandoffSend.hidden = !devices.length;
  tvHandoffSend.disabled = busy || !picked;
  tvHandoffSend.textContent = picked
    ? t("player_ui_tv_send_to", "Send to {name}").replace("{name}", picked.name)
    : t("player_ui_tv_send", "Send");
  tvHandoffResume.hidden = !state.tvHandoffCanResume;
  tvHandoffResume.textContent = t("player_ui_tv_resume_here", "Resume here");
  const status = String(state.tvHandoffStatus || "");
  tvHandoffStatus.textContent = status;
  tvHandoffStatus.hidden = !status;
};

// Audio & subtitles popover (Player design: "Audio & subtitles"). Native track labels arrive as
// "Name (5.1, E-AC-3)"; the popover shows the name, then "language · channels · codec".
const splitTrackLabel = label => {
  const text = String(label || "").trim();
  const match = text.match(/^(.*\S)\s+\(([^()]+)\)$/);
  if (!match) return { name: text, details: [] };
  return { name: match[1], details: match[2].split(",").map(part => part.trim()).filter(Boolean) };
};

const buildTracksRow = ({ title, detail, chip, selected, onSelect, extraClass = "" }) => {
  const row = document.createElement("button");
  row.type = "button";
  row.className = `tracks-row${extraClass ? ` ${extraClass}` : ""}${selected ? " selected" : ""}`;
  row.setAttribute("role", "option");
  row.setAttribute("aria-selected", String(Boolean(selected)));
  const copy = document.createElement("span");
  copy.className = "tracks-row-copy";
  const name = document.createElement("span");
  name.className = "tracks-row-title";
  name.textContent = title;
  copy.appendChild(name);
  if (chip || detail) {
    const sub = document.createElement("span");
    sub.className = "tracks-row-detail";
    if (chip) {
      const tag = document.createElement("span");
      tag.className = "tracks-tag";
      tag.textContent = chip;
      sub.appendChild(tag);
    }
    if (detail) sub.appendChild(document.createTextNode(detail));
    copy.appendChild(sub);
  }
  row.appendChild(copy);
  row.appendChild(buildCheckIcon());
  row.addEventListener("click", event => {
    event.stopPropagation();
    onSelect(event);
  });
  return row;
};

const appendTracksNote = (container, label, onClick) => {
  const note = document.createElement(onClick ? "button" : "div");
  note.className = `tracks-note${onClick ? " action" : ""}`;
  note.textContent = label;
  if (onClick) {
    note.type = "button";
    note.addEventListener("click", event => {
      event.stopPropagation();
      onClick();
    });
  }
  container.appendChild(note);
};

const markTrackRowSelected = (container, row) => {
  container.querySelectorAll(".tracks-row.selected").forEach(item => {
    item.classList.remove("selected");
    item.setAttribute("aria-selected", "false");
  });
  row.classList.add("selected");
  row.setAttribute("aria-selected", "true");
};

const renderAudioTrackList = () => {
  const focusedIndex = Array.from(audioTrackList.children).indexOf(document.activeElement);
  audioPanelTitle.textContent = t("player_ui_audio_title", "Audio");
  audioTrackList.textContent = "";
  const tracks = normalizeTracks(state.audioTracks);
  audioTrackCount.textContent = tracks.length > 1 ? `${tracks.length} tracks` : "";
  if (tracks.length === 0) {
    appendTracksNote(audioTrackList, state.noAudioTracksLabel || "No audio tracks available");
    return;
  }
  tracks.forEach(track => {
    const { name, details } = splitTrackLabel(track.label);
    const language = normalizedLanguageCode(track.language);
    const languageName = language && language !== "und" ? displayLanguageName(language) : "";
    const title = name || languageName || t("player_ui_track_n", "Track %1$s", String(Number(track.index || 0) + 1));
    const parts = [];
    if (languageName && languageName.toLowerCase() !== title.toLowerCase()) parts.push(languageName);
    parts.push(...details);
    const row = buildTracksRow({
      title,
      detail: parts.join(" · "),
      selected: Boolean(track.selected),
      onSelect: event => {
        markTrackRowSelected(audioTrackList, event.currentTarget);
        send("selectAudioTrack", trackIdValue(track));
      },
    });
    audioTrackList.appendChild(row);
  });
  if (focusedIndex >= 0 && audioTrackList.children[focusedIndex]) audioTrackList.children[focusedIndex].focus();
};

const normalizedLanguageCode = value => String(value || "")
  .trim()
  .toLowerCase()
  .replace(/_/g, "-");

const displayLanguageName = (language, fallback = "") => {
  const normalized = normalizedLanguageCode(language);
  if (!normalized || normalized === "__unknown__" || normalized === "und") return fallback || "Unknown";
  try {
    const locale = document.documentElement.lang || navigator.language || "en";
    const displayNames = new Intl.DisplayNames([locale], { type: "language" });
    return displayNames.of(normalized) || fallback || normalized.toUpperCase();
  } catch (_) {
    return fallback || normalized.toUpperCase();
  }
};

const subtitleSelectionOptions = () => normalizeItems(state.subtitleOptionItems).map(item => ({
  id: String(item.id || ""),
  kind: item.kind === "addon" ? "addon" : "builtIn",
  languageKey: String(item.languageKey || "__unknown__"),
  sourceLabel: String(item.sourceLabel || ""),
  title: String(item.title || ""),
  metadata: String(item.metadata || ""),
  selected: Boolean(item.isSelected),
  autoSynced: Boolean(item.isAutoSynced),
  index: Number(item.index) || 0,
}));

const subtitleLanguages = () => normalizeItems(state.subtitleLanguageItems).map(item => ({
  key: String(item.key || "__unknown__"),
  count: Math.max(0, Number(item.count) || 0),
  label: String(item.label || ""),
  selected: Boolean(item.isSelected),
}));

const selectedSubtitleOption = options => options.find(option => option.selected) ||
  options.find(option => option.id === String(state.selectedSubtitleOptionId || ""));

const resetSubtitleSelectionState = () => {
  const options = subtitleSelectionOptions();
  const languages = subtitleLanguages();
  const selected = selectedSubtitleOption(options);
  const selectedLanguageKey = String(state.selectedSubtitleLanguageKey || "__off__");
  activeSubtitleLanguageKey = languages.some(item => item.key === selectedLanguageKey)
    ? selectedLanguageKey
    : (selected ? selected.languageKey : "__off__");
  pendingSubtitleOptionId = String(state.selectedSubtitleOptionId || (selected ? selected.id : ""));
};

const selectSubtitleOption = (option, row) => {
  pendingSubtitleOptionId = option ? option.id : "";
  activeSubtitleLanguageKey = option ? option.languageKey : "__off__";
  showHiddenSubtitles();
  if (row) markTrackRowSelected(subtitleTrackList, row);
  if (!option) send("selectBuiltInSubtitleTrack", -1);
  else if (option.kind === "builtIn") send("selectBuiltInSubtitleTrack", option.index);
  else send("selectAddonSubtitle", option.index);
};

// Two subtitles: the Second subtitle row under the list swaps the column to the same grouped list.
let secondPickerOpen = false;
// The option picked in the second picker, shown until Kotlin confirms it (null = follow the state).
let pendingSecondOptionId = null;

const secondSubtitleState = () => state.secondSubtitle || {};
const secondOptionId = () => (pendingSecondOptionId !== null ? pendingSecondOptionId : String(secondSubtitleState().optionId || ""));

const swapSubtitleColumn = () => {
  subtitleTrackList.classList.remove("tracks-swap");
  void subtitleTrackList.offsetWidth;
  subtitleTrackList.classList.add("tracks-swap");
};

const setSecondPickerOpen = (open, focus = true) => {
  const next = Boolean(open) && Boolean(secondSubtitleState().supported);
  if (next === secondPickerOpen) return;
  secondPickerOpen = next;
  subtitleTrackList.scrollTop = 0;
  renderSubtitleSelectionRails();
  swapSubtitleColumn();
  if (!focus) return;
  if (secondPickerOpen) {
    const target = subtitleTrackList.querySelector(".tracks-row.selected:not([disabled])") ||
      subtitleTrackList.querySelector(".tracks-row:not(.tracks-back)");
    if (target) {
      target.focus({ preventScroll: true });
      keepRowVisible(target, subtitleTrackList);
    }
  } else {
    secondSubtitleRow.focus({ preventScroll: true });
  }
};

const selectSecondSubtitleOption = option => {
  pendingSecondOptionId = option ? option.id : "";
  showHiddenSubtitles();
  if (!option) send("secondSubtitleOff", 0);
  else if (option.kind === "builtIn") send("selectSecondBuiltInSubtitle", option.index);
  else send("selectSecondAddonSubtitle", option.index);
  renderSecondSubtitleLine();
  setSecondPickerOpen(false);
};

const renderSecondSubtitleRow = () => {
  const second = secondSubtitleState();
  const visible = Boolean(second.supported) && !secondPickerOpen;
  secondSubtitleRowWrap.hidden = !second.supported;
  secondSubtitleRowWrap.classList.toggle("collapsed", !visible);
  secondSubtitleRow.tabIndex = visible ? 0 : -1;
  secondSubtitleRowLabel.textContent = second.label || "Second subtitle";
  const id = secondOptionId();
  const option = id ? subtitleSelectionOptions().find(item => item.id === id) : null;
  const languageLabel = option ? (subtitleLanguages().find(item => item.key === option.languageKey) || {}).label : "";
  secondSubtitleRowValue.textContent = option ? (option.title || languageLabel || displayLanguageName(option.languageKey)) : (state.offLabel || "Off");
};

// The second picker: Back, Off, then the same language groups. The main track is shown but cannot be picked.
const renderSecondSubtitlePicker = options => {
  const second = secondSubtitleState();
  const selectedId = secondOptionId();
  const mainOption = selectedSubtitleOption(options);
  const mainId = activeSubtitleLanguageKey === "__off__" ? "" : (pendingSubtitleOptionId || (mainOption ? mainOption.id : ""));
  const offSelected = !options.some(option => option.id === selectedId);
  const back = document.createElement("button");
  back.type = "button";
  back.className = "tracks-row compact tracks-back";
  back.innerHTML = '<svg aria-hidden="true"><use href="#icon-chevron-right"></use></svg>';
  const backLabel = document.createElement("span");
  backLabel.className = "tracks-row-title";
  backLabel.textContent = second.label || "Second subtitle";
  back.appendChild(backLabel);
  back.addEventListener("click", event => {
    event.stopPropagation();
    setSecondPickerOpen(false);
  });
  subtitleTrackList.appendChild(back);
  subtitleTrackList.appendChild(buildTracksRow({
    title: state.offLabel || "Off",
    selected: offSelected,
    extraClass: "compact",
    onSelect: () => selectSecondSubtitleOption(null),
  }));
  const addonChip = t("player_ui_addon_tag", "Addon");
  const kindOrder = option => (option.kind === "builtIn" ? 0 : 1);
  subtitleLanguages().filter(language => language.key !== "__off__").forEach(language => {
    const group = options
      .filter(option => option.languageKey === language.key)
      .sort((left, right) => kindOrder(left) - kindOrder(right));
    if (!group.length) return;
    const header = document.createElement("div");
    header.className = "tracks-eyebrow";
    header.textContent = language.label || displayLanguageName(language.key);
    subtitleTrackList.appendChild(header);
    group.forEach(option => {
      const isMain = option.id === mainId;
      const metadataRepeats = option.metadata && option.sourceLabel &&
        option.metadata.toLowerCase().includes(option.sourceLabel.toLowerCase());
      const detailParts = isMain
        ? [second.mainLabel || "Main subtitle"]
        : option.kind === "builtIn"
          ? [option.metadata]
          : [option.sourceLabel, metadataRepeats ? "" : option.metadata];
      const row = buildTracksRow({
        title: option.title || language.label,
        chip: option.kind === "builtIn" ? (option.sourceLabel || "Built-in") : addonChip,
        detail: detailParts.filter(Boolean).join(" · "),
        selected: !offSelected && option.id === selectedId,
        onSelect: () => selectSecondSubtitleOption(option),
      });
      if (isMain) {
        row.disabled = true;
        row.classList.add("is-main");
      }
      subtitleTrackList.appendChild(row);
    });
  });
  const hasAddon = options.some(option => option.kind === "addon");
  if (state.isLoadingAddonSubtitles) {
    appendTracksNote(subtitleTrackList, t("player_ui_loading_subtitles", "Loading subtitles…"));
  } else if (!hasAddon) {
    appendTracksNote(subtitleTrackList, state.fetchSubtitlesLabel || "Find addon subtitles", () => send("fetchAddonSubtitles", 0));
  }
};

// Subtitles column: Off, then one group per language (eyebrow header), built-in tracks before addon ones.
const renderSubtitleSelectionRails = () => {
  const focusedIndex = Array.from(subtitleTrackList.querySelectorAll(".tracks-row")).indexOf(document.activeElement);
  const scrollTop = subtitleTrackList.scrollTop;
  const options = subtitleSelectionOptions();
  const languages = subtitleLanguages();
  const selected = selectedSubtitleOption(options);
  const selectedId = pendingSubtitleOptionId || (selected ? selected.id : "");
  const offSelected = !options.some(option => option.id === selectedId) || activeSubtitleLanguageKey === "__off__";
  subtitleTrackList.textContent = "";
  subtitleTrackCount.textContent = options.length > 1 ? `${options.length} tracks` : "";
  renderSecondSubtitleRow();
  if (secondPickerOpen) {
    renderSecondSubtitlePicker(options);
    subtitleTrackList.scrollTop = scrollTop;
    const pickerRows = subtitleTrackList.querySelectorAll(".tracks-row");
    if (focusedIndex >= 0 && pickerRows[focusedIndex]) pickerRows[focusedIndex].focus();
    return;
  }
  subtitleTrackList.appendChild(buildTracksRow({
    title: state.offLabel || "Off",
    selected: offSelected,
    extraClass: "compact",
    onSelect: event => selectSubtitleOption(null, event.currentTarget),
  }));
  const addonChip = t("player_ui_addon_tag", "Addon");
  const kindOrder = option => (option.kind === "builtIn" ? 0 : 1);
  languages.filter(language => language.key !== "__off__").forEach(language => {
    const group = options
      .filter(option => option.languageKey === language.key)
      .sort((left, right) => kindOrder(left) - kindOrder(right));
    if (!group.length) return;
    const header = document.createElement("div");
    header.className = "tracks-eyebrow";
    header.textContent = language.label || displayLanguageName(language.key);
    subtitleTrackList.appendChild(header);
    group.forEach(option => {
      // Addon "display" text often repeats the language and source ("English (OpenSubtitles v3)").
      const metadataRepeats = option.metadata && option.sourceLabel &&
        option.metadata.toLowerCase().includes(option.sourceLabel.toLowerCase());
      const detailParts = option.kind === "builtIn"
        ? [option.metadata]
        : [option.sourceLabel, metadataRepeats ? "" : option.metadata];
      const row = buildTracksRow({
        title: option.title || language.label,
        chip: option.kind === "builtIn" ? (option.sourceLabel || "Built-in") : addonChip,
        detail: detailParts.filter(Boolean).join(" · "),
        selected: !offSelected && option.id === selectedId,
        onSelect: event => selectSubtitleOption(option, event.currentTarget),
      });
      if (option.autoSynced) row.classList.add("auto-synced");
      subtitleTrackList.appendChild(row);
    });
  });
  const hasAddon = options.some(option => option.kind === "addon");
  if (state.isLoadingAddonSubtitles) {
    appendTracksNote(subtitleTrackList, t("player_ui_loading_subtitles", "Loading subtitles…"));
  } else if (!hasAddon) {
    appendTracksNote(subtitleTrackList, state.fetchSubtitlesLabel || "Find addon subtitles", () => send("fetchAddonSubtitles", 0));
  }
  subtitleTrackList.scrollTop = scrollTop;
  const rows = subtitleTrackList.querySelectorAll(".tracks-row");
  if (focusedIndex >= 0 && rows[focusedIndex]) rows[focusedIndex].focus();
};

const formatDelay = delayMs => {
  const value = Math.round((Number(delayMs) || 0) / 100) / 10;
  const sign = value > 0 ? "+" : value < 0 ? "−" : "+";
  return `${sign}${Math.abs(value).toFixed(1)} s`;
};

const parseArgb = value => {
  const raw = String(value || "").replace("#", "");
  const hex = raw.length === 8 ? raw : `FF${raw.padStart(6, "0")}`;
  const alpha = parseInt(hex.slice(0, 2), 16);
  const red = parseInt(hex.slice(2, 4), 16);
  const green = parseInt(hex.slice(4, 6), 16);
  const blue = parseInt(hex.slice(6, 8), 16);
  return { alpha, red, green, blue, css: `rgba(${red}, ${green}, ${blue}, ${(alpha / 255).toFixed(3)})` };
};

const sameRgb = (left, right) => {
  const a = parseArgb(left);
  const b = parseArgb(right);
  return a.red === b.red && a.green === b.green && a.blue === b.blue;
};

const renderSwatches = (container, colors, selectedColor, eventType) => {
  container.textContent = "";
  const items = Array.isArray(colors) ? colors : [];
  items.forEach((color, index) => {
    const parsed = parseArgb(color);
    const swatch = document.createElement("button");
    swatch.type = "button";
    // The transparent swatch shares black's RGB; tell them apart by alpha.
    const selectedAlpha = parseArgb(selectedColor).alpha;
    const selected = parsed.alpha === 0 ? selectedAlpha === 0 : selectedAlpha > 0 && sameRgb(color, selectedColor);
    swatch.className = `style-swatch${parsed.alpha === 0 ? " transparent" : ""}${selected ? " selected" : ""}`;
    swatch.setAttribute("aria-pressed", String(selected));
    swatch.setAttribute("aria-label", `#${String(color).replace("#", "").slice(-6)}`);
    swatch.style.setProperty("--swatch", `rgb(${parsed.red}, ${parsed.green}, ${parsed.blue})`);
    swatch.addEventListener("click", event => {
      event.stopPropagation();
      send(eventType, index);
    });
    container.appendChild(swatch);
  });
};

// Sync automatically (today's auto-sync): capture the lines around now, then pick the one just heard.
let autoSyncOpen = false;
const setAutoSyncOpen = open => {
  autoSyncOpen = Boolean(open);
  tracksSync.classList.toggle("open", autoSyncOpen);
  tracksSync.setAttribute("aria-hidden", String(!autoSyncOpen));
  autoSyncCapture.setAttribute("aria-expanded", String(autoSyncOpen));
  autoSyncCapture.classList.toggle("active", autoSyncOpen);
};

const renderAutoSyncCues = () => {
  autoSyncCueList.textContent = "";
  autoSyncLabel.textContent = t("player_ui_sync_automatically", "Sync automatically");
  autoSyncReload.textContent = t("compose_player_reload", "Reload");
  autoSyncCapture.disabled = !state.hasSelectedAddonSubtitle;
  autoSyncCapture.title = state.hasSelectedAddonSubtitle ? "" : (state.selectAddonSubtitleFirstLabel || "Select an addon subtitle first");
  autoSyncReload.disabled = !state.hasSelectedAddonSubtitle;
  if (!state.hasSelectedAddonSubtitle) {
    if (autoSyncOpen) setAutoSyncOpen(false);
    autoSyncStatus.textContent = state.selectAddonSubtitleFirstLabel || "Select an addon subtitle first";
    return;
  }
  const cues = normalizeItems(state.subtitleAutoSyncCues);
  if (state.subtitleAutoSyncIsLoading) {
    autoSyncStatus.textContent = state.loadingSubtitleLinesLabel || "Loading subtitle lines...";
  } else if (state.subtitleAutoSyncErrorMessage) {
    autoSyncStatus.textContent = state.subtitleAutoSyncErrorMessage;
  } else if (Number(state.subtitleAutoSyncCapturedPositionMs) >= 0 && cues.length === 0) {
    autoSyncStatus.textContent = state.noSubtitleLinesFoundLabel || "No subtitle lines found";
  } else {
    autoSyncStatus.textContent = t("player_ui_pick_heard_line", "Pick the line you just heard");
  }
  cues.forEach(cue => {
    const row = document.createElement("button");
    row.type = "button";
    row.className = "sync-cue";
    row.addEventListener("click", event => {
      event.stopPropagation();
      send("subtitleAutoSyncCue", Number(cue.index) || 0);
      setAutoSyncOpen(false);
    });
    const time = document.createElement("span");
    time.className = "sync-time";
    time.textContent = cue.timeLabel || "";
    const text = document.createElement("span");
    text.className = "sync-text";
    text.textContent = cue.text || "";
    row.appendChild(time);
    row.appendChild(text);
    autoSyncCueList.appendChild(row);
  });
};

const setSwitch = (button, on) => {
  button.setAttribute("aria-pressed", String(Boolean(on)));
};

// The pinned sample line follows the native mpv mapping (sub-font-size = fontSizeSp × 3, clamped
// 18–96, scaled by window height / 720; sub-pos = 100 − bottomOffset / 2; 22 px margin at 720 p).
const renderSubtitleSample = () => {
  const style = state.subtitleStyle || {};
  const scale = Math.max(1, window.innerHeight) / 720;
  const fontPx = Math.max(18, Math.min(96, (Number(style.fontSizeSp) || 18) * 3)) * scale;
  const subPos = Math.max(0, Math.min(150, 100 - (Number(style.bottomOffset) || 0) / 2));
  const text = parseArgb(style.textColor || "#FFFFFFFF");
  const outline = parseArgb(style.outlineColor || "#FF000000");
  const background = parseArgb(style.backgroundColor || "#00000000");
  const outlinePx = style.outlineEnabled ? 2 * scale : 0;
  const shadowAlpha = style.shadowEnabled ? Math.max(0, Math.min(100, Number(style.shadowOpacity) || 0)) / 100 : 0;
  const shadowPx = style.shadowEnabled ? Math.max(1, Number(style.shadowSize) || 1) * scale : 0;
  const shadows = [];
  if (outlinePx > 0) {
    for (const [x, y] of [[1, 0], [-1, 0], [0, 1], [0, -1], [0.7, 0.7], [-0.7, 0.7], [0.7, -0.7], [-0.7, -0.7]]) {
      shadows.push(`${(x * outlinePx).toFixed(1)}px ${(y * outlinePx).toFixed(1)}px 0 ${outline.css}`);
    }
  }
  if (shadowAlpha > 0) shadows.push(`${shadowPx.toFixed(1)}px ${shadowPx.toFixed(1)}px ${(shadowPx * 1.5).toFixed(1)}px rgba(0, 0, 0, ${shadowAlpha.toFixed(2)})`);
  subtitleSample.style.setProperty("--sample-size", `${fontPx.toFixed(1)}px`);
  subtitleSample.style.setProperty("--sample-bottom", `calc(${(100 - Math.min(100, subPos)).toFixed(1)}% + ${(22 * scale).toFixed(1)}px)`);
  subtitleSample.style.setProperty("--sample-color", text.css);
  subtitleSample.style.setProperty("--sample-weight", style.bold ? "700" : "500");
  subtitleSample.style.setProperty("--sample-shadow", shadows.length ? shadows.join(", ") : "none");
  subtitleSample.style.setProperty("--sample-background", background.alpha > 0 ? background.css : "transparent");
  subtitleSample.style.setProperty("--sample-family", fontSampleFamily(style.fontId || "default"));
  subtitleSampleText.textContent = t("player_ui_subtitle_sample", "This is how subtitles will look.");
};

const renderSubtitleStylePanel = () => {
  const style = state.subtitleStyle || {};
  subtitleStyleRailTitle.textContent = t("player_ui_subtitle_style", "Subtitle style");
  subtitleStyleOpenLabel.textContent = state.subtitleStyleTabLabel || "Style";
  fontSizeLabel.textContent = t("player_ui_size", "Size");
  fontSizeValue.textContent = String(Number(style.fontSizeSp) || 18);
  subtitleFontLabel.textContent = state.fontLabel || "Font";
  const activeFont = (state.subtitleFonts || []).find(font => font.id === (style.fontId || "default"));
  subtitleFontName.textContent = activeFont ? activeFont.label : ((state.subtitleFonts || [])[0] || {}).label || "";
  renderFontPicker();
  boldLabel.textContent = state.boldLabel || "Bold";
  setSwitch(boldToggle, style.bold);
  subtitleColorLabel.textContent = t("player_ui_text_colour", "Text colour");
  textOpacityLabel.textContent = t("player_ui_opacity", "Opacity");
  textOpacityValue.textContent = `${Math.round((parseArgb(style.textColor).alpha / 255) * 100)}%`;
  renderSwatches(subtitleColorSwatches, state.subtitleColorSwatches, style.textColor, "subtitleTextColor");
  const backgroundAlpha = Math.round((parseArgb(style.backgroundColor).alpha / 255) * 100);
  backgroundColorLabel.textContent = t("player_ui_background", "Background");
  setSwitch(backgroundToggle, backgroundAlpha > 0);
  backgroundSection.classList.toggle("open", backgroundAlpha > 0);
  backgroundOpacityLabel.textContent = t("player_ui_opacity", "Opacity");
  backgroundOpacityValue.textContent = `${backgroundAlpha}%`;
  renderSwatches(backgroundColorSwatches, state.subtitleColorSwatches, style.backgroundColor, "subtitleBackgroundColor");
  outlineLabel.textContent = state.outlineLabel || "Outline";
  setSwitch(outlineToggle, style.outlineEnabled);
  outlineColorSection.classList.toggle("open", Boolean(style.outlineEnabled));
  outlineColorLabel.textContent = t("player_ui_outline_colour", "Outline colour");
  renderSwatches(outlineColorSwatches, state.subtitleColorSwatches, style.outlineColor, "subtitleOutlineColor");
  shadowLabel.textContent = t("player_ui_shadow", "Shadow");
  setSwitch(shadowToggle, style.shadowEnabled);
  shadowSection.classList.toggle("open", Boolean(style.shadowEnabled));
  shadowOpacityLabel.textContent = t("player_ui_opacity", "Opacity");
  shadowOpacityValue.textContent = `${Number(style.shadowOpacity) || 0}%`;
  shadowSizeLabel.textContent = t("player_ui_size", "Size");
  shadowSizeValue.textContent = String(Number(style.shadowSize) || 1);
  bottomOffsetLabel.textContent = t("player_ui_position", "Position");
  bottomOffsetValue.textContent = String(Number(style.bottomOffset) || 0);
  subtitleStyleReset.textContent = t("player_ui_reset_to_default", "Reset to default");
  renderSubtitleSample();
};

const isBuiltInFont = id => ["default", "sans", "serif", "mono"].includes(id);
const fontSampleFamily = id => ({ sans: "sans-serif", serif: "serif", mono: "monospace" })[id] || "inherit";

const renderFontPicker = () => {
  subtitleFontModalTitle.textContent = state.fontLabel || "Font";
  subtitleFontImport.textContent = state.fontImportLabel || "Import font";
  subtitleFontDone.textContent = state.doneLabel || "Done";
  subtitleFontHint.textContent = state.fontImportHint || "";
  subtitleFontError.textContent = state.fontImportError || "";
  subtitleFontError.hidden = !state.subtitleFontImportFailed;
  if (!fontPickerOpen) return;
  const selectedId = (state.subtitleStyle || {}).fontId || "default";
  subtitleFontList.textContent = "";
  (state.subtitleFonts || []).forEach((font, index) => {
    const wrapper = document.createElement("div");
    wrapper.className = "font-option";
    const row = document.createElement("button");
    row.type = "button";
    row.className = `track-row${font.id === selectedId ? " selected" : ""}`;
    row.addEventListener("click", event => {
      event.stopPropagation();
      send("subtitleFont", index);
    });
    const sample = document.createElement("span");
    sample.className = "font-option-sample";
    sample.style.fontFamily = fontSampleFamily(font.id);
    sample.textContent = "Aa";
    const label = document.createElement("span");
    label.className = "track-label";
    label.textContent = font.label;
    row.append(sample, label);
    if (font.id === selectedId) row.appendChild(buildCheckIcon());
    wrapper.appendChild(row);
    if (!isBuiltInFont(font.id)) {
      const remove = document.createElement("button");
      remove.type = "button";
      remove.className = "panel-button";
      remove.textContent = "×";
      remove.setAttribute("aria-label", (state.fontRemoveLabel || "Remove {name}").replace("{name}", font.label));
      remove.addEventListener("click", event => {
        event.stopPropagation();
        send("subtitleFontRemove", index);
      });
      wrapper.appendChild(remove);
    }
    subtitleFontList.appendChild(wrapper);
  });
};

const setFontPickerOpen = open => {
  fontPickerOpen = open;
  if (open) renderFontPicker();
  setModalVisibility(subtitleFontModal, open);
};

// "tracks" shows the popover; "style" swaps it for the Subtitle style side panel and pins the sample line.
let tracksView = "tracks";
const setTracksView = (view, animated = true) => {
  tracksView = view === "style" ? "style" : "tracks";
  subtitleModal.classList.toggle("no-view-motion", !animated);
  subtitleModal.classList.toggle("style-open", tracksView === "style");
  root.classList.toggle("style-panel-open", activeModal === "subtitles" && tracksView === "style");
  root.classList.toggle("side-open", activeModal === "subtitles" && tracksView === "style");
  if (!animated) window.requestAnimationFrame(() => subtitleModal.classList.remove("no-view-motion"));
  if (tracksView === "style") {
    setAutoSyncOpen(false);
    renderSubtitleStylePanel();
    subtitleStyleBack.focus({ preventScroll: true });
  } else if (animated) {
    subtitleStyleOpen.focus({ preventScroll: true });
  }
};

// Scrolls only the list (WKWebView would scroll the overlay document with scrollIntoView).
const keepRowVisible = (row, list) => {
  const rowRect = row.getBoundingClientRect();
  const listRect = list.getBoundingClientRect();
  if (rowRect.top < listRect.top) list.scrollTop -= listRect.top - rowRect.top + 28;
  else if (rowRect.bottom > listRect.bottom) list.scrollTop += rowRect.bottom - listRect.bottom + 8;
};

const focusTracksColumn = column => {
  const list = column === "audio" ? audioTrackList : subtitleTrackList;
  const target = list.querySelector(".tracks-row.selected") || list.querySelector(".tracks-row");
  if (target) {
    target.focus({ preventScroll: true });
    keepRowVisible(target, list);
  }
};

const renderSubtitleModal = () => {
  subtitlePanelTitle.textContent = t("player_ui_subtitles", "Subtitles");
  subtitleDelayLabel.textContent = t("player_ui_subtitle_delay", "Subtitle delay");
  subtitleDelayValue.textContent = formatDelay(state.subtitleDelayMs);
  subtitleDelayReset.disabled = !(Number(state.subtitleDelayMs) || 0);
  subtitleStyleOpenLabel.textContent = state.subtitleStyleTabLabel || "Style";
  renderAudioTrackList();
  renderSubtitleSelectionRails();
  renderAutoSyncCues();
  if (tracksView === "style") renderSubtitleStylePanel();
};

const filterRows = document.querySelectorAll(".filter-row");
let filterRowPointerId = null;
let filterRowStartX = null;
let filterRowStartY = null;
let filterRowDragging = false;

const resetFilterRowDragHelpers = () => {
  filterRowPointerId = null;
  filterRowStartX = null;
  filterRowStartY = null;
  filterRowDragging = false;
};

const releaseFilterRowPointerCaptures = () => {
  filterRows.forEach(filterRow => {
    if (filterRow?.hasPointerCapture(filterRowPointerId)) {
      filterRow.releasePointerCapture(filterRowPointerId);
      resetFilterRowDragHelpers();
    }
  });
};

filterRows.forEach(filterRow => {
  const setXYValues = (event) => {
    filterRowStartX = event.screenX;
    filterRowStartY = event.screenY;
  };
  const prepareDrag = (event) => {
    resetFilterRowDragHelpers();
    setXYValues(event);
  }
  const shouldDragStart = (event) => {
    const dx = Math.abs(event.screenX - filterRowStartX);
    const dy = Math.abs(event.screenY - filterRowStartY);
    if (dx > 8 || dy > 8) {
      filterRow.setPointerCapture(event.pointerId);
      filterRowPointerId = event.pointerId;
      filterRowDragging = true;
    }
  };
  const clearDrag = (event) => {
    filterRow.releasePointerCapture(event.pointerId);
    resetFilterRowDragHelpers();
  };
  const drag = (event) => {
    if (filterRowStartX && !filterRowDragging) shouldDragStart(event);
    if (filterRow.hasPointerCapture(event.pointerId)) filterRow.scrollLeft -= event.movementX;
  };

  filterRow.addEventListener("pointerdown", (event) => {
    if (event.button == 0) prepareDrag(event);
  });
  filterRow.addEventListener("pointermove", drag);
  filterRow.addEventListener("pointerup", clearDrag);
  filterRow.addEventListener("pointercancel", clearDrag);
});

// WKWebView (macOS controls) ignores scrollIntoView's `container` option and
// scrolls every ancestor, including the fixed overlay document itself. Scroll
// only the element's own scroll container instead.
const scrollIntoContainer = (element, container, { block = null, inline = null, behavior = "auto" } = {}) => {
  if (!element || !container) return;
  const elementRect = element.getBoundingClientRect();
  const containerRect = container.getBoundingClientRect();
  const options = { behavior };
  if (block === "start") options.top = container.scrollTop + elementRect.top - containerRect.top;
  if (inline === "start") options.left = container.scrollLeft + elementRect.left - containerRect.left;
  container.scrollTo(options);
};

const normalizeItems = items =>
  Array.isArray(items) ? items.filter(item => item && typeof item === "object") : [];

const appendFilterChip = (container, label, selected, onSelect, isLoading = false, hasError = false, count = null) => {
  const chip = document.createElement("button");
  chip.type = "button";
  chip.className = `filter-chip${selected ? " selected" : ""}${hasError ? " has-error" : ""}`;
  if (isLoading) {
    const loading = document.createElement("span");
    loading.className = "filter-chip-loading";
    chip.appendChild(loading);
  }
  const text = document.createElement("span");
  text.textContent = label;
  chip.appendChild(text);
  if (count != null && count > 0) {
    const small = document.createElement("small");
    small.className = "filter-chip-count";
    small.textContent = String(count);
    chip.appendChild(small);
  }
  chip.addEventListener("click", event => {
    event.stopPropagation();
    if (!selected) {
      scrollIntoContainer(chip, container, { inline: "start", behavior: "smooth" });
      onSelect();
    }
  });
  container.appendChild(chip);
};

const renderFilterRow = (container, filters, selectedId, onSelect) => {
  container.textContent = "";
  const list = normalizeItems(filters);
  container.hidden = list.length === 0;
  list.forEach(filter => {
    appendFilterChip(
      container,
      filter.label || state.allFilterLabel || "All",
      String(filter.id ?? "") === String(selectedId ?? ""),
      () => onSelect(String(filter.id ?? "")),
      Boolean(filter.isLoading),
      Boolean(filter.hasError),
      filter.count == null ? null : Number(filter.count),
    );
  });
};

const SourceRowEstimatedHeight = 116;
const SourceRowGap = 8;
const SourceRowOverscanPx = 720;

const sourceKeyForItems = items => {
  const first = items[0] || {};
  const last = items[items.length - 1] || {};
  return [
    sourceFilterId || "",
    items.length,
    first.index == null ? "" : first.index,
    first.label || "",
    last.index == null ? "" : last.index,
    last.label || "",
  ].join("\u0001");
};

const resetSourceVirtualState = (items, key) => {
  sourceVirtualKey = key;
  sourceVirtualItems = items;
  sourceVirtualHeights = new Array(items.length).fill(SourceRowEstimatedHeight);
  sourceVirtualOffsets = [];
  sourceVirtualTotalHeight = 0;
  sourceVirtualSpacer = null;
  window.cancelAnimationFrame(sourceVirtualRenderRaf);
  sourceVirtualRenderRaf = 0;
};

const rebuildSourceVirtualLayout = () => {
  let offset = 0;
  sourceVirtualOffsets = sourceVirtualItems.map((_, index) => {
    const current = offset;
    offset += sourceVirtualHeights[index] || SourceRowEstimatedHeight;
    if (index < sourceVirtualItems.length - 1) offset += SourceRowGap;
    return current;
  });
  sourceVirtualTotalHeight = offset;
  if (sourceVirtualSpacer) {
    sourceVirtualSpacer.style.height = `${sourceVirtualTotalHeight}px`;
  }
};

const sourceIndexForOffset = offset => {
  let low = 0;
  let high = sourceVirtualOffsets.length - 1;
  let result = 0;
  while (low <= high) {
    const mid = Math.floor((low + high) / 2);
    const rowBottom = sourceVirtualOffsets[mid] + (sourceVirtualHeights[mid] || SourceRowEstimatedHeight);
    if (rowBottom < offset) {
      low = mid + 1;
    } else {
      result = mid;
      high = mid - 1;
    }
  }
  return result;
};

// Sources rows follow the Details Sources sheet (Player design: "Sources"): the decoded name, then
// size · seeds · service, the release name, and the dub/subtitle details; languages sit right as codes.
const firstLine = text => String(text || "").split("\n").map(line => line.trim()).find(Boolean) || "";

const buildSourceRow = (item, onSelect) => {
  const row = document.createElement("button");
  row.type = "button";
  row.className = `src-row${item.isCurrent ? " selected" : ""}${item.isEnabled === false ? " disabled" : ""}`;
  row.disabled = item.isEnabled === false;
  if (item.isCurrent) row.setAttribute("aria-current", "true");
  row.addEventListener("click", event => {
    event.stopPropagation();
    onSelect(item);
  });

  const line1 = document.createElement("span");
  line1.className = "src-line1";
  const name = document.createElement("span");
  name.className = "src-headline";
  name.textContent = item.headline || firstLine(item.label) || "Stream";
  line1.appendChild(name);
  if (item.isCurrent) {
    const playing = document.createElement("span");
    playing.className = "side-badge";
    playing.textContent = state.playingLabel || "Playing";
    line1.appendChild(playing);
  }
  const languages = Array.isArray(item.languages) ? item.languages.filter(Boolean).slice(0, 4) : [];
  if (languages.length) {
    const langs = document.createElement("span");
    langs.className = "src-langs";
    languages.forEach(code => {
      const chip = document.createElement("i");
      chip.textContent = code;
      langs.appendChild(chip);
    });
    line1.appendChild(langs);
  }
  row.appendChild(line1);

  const detailText = item.details || [item.formattedSize, item.addonName].filter(Boolean).join(" · ");
  if (detailText) {
    const details = document.createElement("span");
    details.className = "src-line2";
    details.textContent = detailText;
    row.appendChild(details);
  }
  const release = item.releaseName || firstLine(item.subtitle);
  if (release) {
    const releaseLine = document.createElement("span");
    releaseLine.className = "src-line3";
    releaseLine.textContent = release;
    releaseLine.title = release;
    row.appendChild(releaseLine);
  }
  const tags = Array.isArray(item.audioTags) ? item.audioTags.filter(Boolean) : [];
  if (tags.length) {
    const tagRow = document.createElement("span");
    tagRow.className = "src-tags";
    tags.forEach(tag => {
      const chip = document.createElement("span");
      chip.className = "src-tag";
      chip.textContent = tag;
      tagRow.appendChild(chip);
    });
    row.appendChild(tagRow);
  }
  return row;
};

// Rows grouped by quality, best first; the order inside a group is the addons' own.
const groupSourceEntries = items => {
  const hasQuality = items.some(item => item.quality);
  if (!hasQuality) return items.map(item => ({ item }));
  const groups = new Map();
  items.forEach(item => {
    const key = item.quality || "";
    if (!groups.has(key)) groups.set(key, { rank: Number(item.qualityRank) || 0, items: [] });
    groups.get(key).items.push(item);
  });
  const entries = [];
  Array.from(groups.entries())
    .sort((left, right) => right[1].rank - left[1].rank)
    .forEach(([label, group]) => {
      entries.push({ header: label || t("player_ui_other_quality", "Other") });
      group.items.forEach(item => entries.push({ item }));
    });
  return entries;
};

const buildSourceGroupHeader = label => {
  const header = document.createElement("div");
  header.className = "src-group";
  const text = document.createElement("span");
  text.textContent = label;
  header.appendChild(text);
  return header;
};

const buildSourceEntry = (entry, onSelect) =>
  entry.header != null ? buildSourceGroupHeader(entry.header) : buildSourceRow(entry.item, onSelect);

const renderSourceVirtualRows = () => {
  sourceVirtualRenderRaf = 0;
  if (!sourceVirtualSpacer) return;
  const count = sourceVirtualItems.length;
  if (count === 0) return;

  const viewportTop = Math.max(0, sourceList.scrollTop - SourceRowOverscanPx);
  const viewportBottom = sourceList.scrollTop + sourceList.clientHeight + SourceRowOverscanPx;
  const start = sourceIndexForOffset(viewportTop);
  let end = start;
  while (end < count && sourceVirtualOffsets[end] <= viewportBottom) {
    end += 1;
  }
  end = Math.min(count, Math.max(end + 1, start + 1));

  sourceVirtualSpacer.textContent = "";
  const fragment = document.createDocumentFragment();
  const rendered = [];
  for (let index = start; index < end; index += 1) {
    const entry = sourceVirtualItems[index];
    const wrapper = document.createElement("div");
    wrapper.className = "source-virtual-row";
    wrapper.style.transform = `translateY(${sourceVirtualOffsets[index]}px)`;
    const row = buildSourceEntry(entry, selected => {
      send("selectSource", Number(selected.index) || 0);
      window.setTimeout(closePlayerModal, 120);
    });
    wrapper.appendChild(row);
    fragment.appendChild(wrapper);
    rendered.push({ index, wrapper });
  }
  sourceVirtualSpacer.appendChild(fragment);

  window.requestAnimationFrame(() => {
    let changed = false;
    rendered.forEach(({ index, wrapper }) => {
      const measured = Math.ceil(wrapper.getBoundingClientRect().height);
      if (measured > 0 && Math.abs((sourceVirtualHeights[index] || SourceRowEstimatedHeight) - measured) > 1) {
        sourceVirtualHeights[index] = measured;
        changed = true;
      }
    });
    if (changed) {
      rebuildSourceVirtualLayout();
      requestSourceVirtualRender();
    }
  });
};

const requestSourceVirtualRender = () => {
  if (sourceVirtualRenderRaf) return;
  sourceVirtualRenderRaf = window.requestAnimationFrame(renderSourceVirtualRows);
};

const renderSourceModal = (modalOpened = false) => {
  sourcePanelTitle.textContent = state.sourcesPanelTitle || "Sources";
  setAttr(sourceReloadButton, "aria-label", state.reloadLabel || "Reload");
  setAttr(sourceCloseButton, "aria-label", state.panelCloseLabel || "Close");
  sourceContextLabel.textContent = state.episodeText || state.title || "";
  sourceContextLabel.hidden = !sourceContextLabel.textContent;

  const allSourceItems = normalizeItems(state.sourceItems);
  const filters = normalizeItems(state.sourceFilters).map(filter => ({
    ...filter,
    count: String(filter.id || "")
      ? allSourceItems.filter(item => String(item.filterId || "") === String(filter.id)).length
      : allSourceItems.length,
  }));
  if (sourceFilterId && !filters.some(filter => String(filter.id || "") === sourceFilterId)) {
    sourceFilterId = "";
  }
  renderFilterRow(sourceFilterList, filters, sourceFilterId, id => {
    sourceFilterId = id;
    sourceList.scrollTop = 0;
    renderSourceModal(true);
  });

  if (!modalOpened || !sourceVirtualSpacer) {
    window.requestAnimationFrame(() => {
      scrollIntoContainer(sourceFilterList.querySelector(".filter-chip.selected"), sourceFilterList, { inline: "start" });
    });
  }

  sourceList.textContent = "";
  sourceList.classList.remove("virtualized");
  let items = normalizeItems(state.sourceItems);
  if (sourceFilterId) {
    items = items.filter(item => String(item.filterId || "") === sourceFilterId);
  }
  if (items.length === 0) {
    sourceVirtualItems = [];
    sourceVirtualSpacer = null;
    window.cancelAnimationFrame(sourceVirtualRenderRaf);
    sourceVirtualRenderRaf = 0;
    appendEmptyTrackState(
      sourceList,
      state.sourceIsLoading ? "Loading streams..." : (state.noStreamsLabel || "No streams found"),
      state.sourceIsLoading ? null : "reloadSources",
    );
    return;
  }
  const entries = groupSourceEntries(items);
  const nextKey = sourceKeyForItems(items);
  if (nextKey !== sourceVirtualKey) {
    resetSourceVirtualState(entries, nextKey);
    sourceList.scrollTop = 0;
  } else {
    sourceVirtualItems = entries;
  }
  sourceList.classList.add("virtualized");
  sourceVirtualSpacer = document.createElement("div");
  sourceVirtualSpacer.className = "source-virtual-spacer";
  sourceList.appendChild(sourceVirtualSpacer);
  rebuildSourceVirtualLayout();
  requestSourceVirtualRender();
};

// Episodes rows follow Details Episodes (Player design: "Episodes"): 132 × 74 still with its progress
// bar and a play button on hover; "N. Title" with a Playing badge or a watched check; date · runtime;
// two lines of overview.
const episodeProgress = item => {
  if (item.isCurrent) {
    const duration = Number(state.durationMs) || 0;
    return duration > 0 ? Math.min(1, Math.max(0, (Number(state.positionMs) || 0) / duration)) : 0;
  }
  return item.isWatched ? 0 : Math.min(1, Math.max(0, Number(item.progress) || 0));
};

const appendEpisodeRow = (container, item) => {
  const row = document.createElement("button");
  row.type = "button";
  row.className = `ep-row${item.isCurrent ? " selected" : ""}`;
  if (item.isCurrent) row.setAttribute("aria-current", "true");
  row.addEventListener("click", event => {
    event.stopPropagation();
    send("selectEpisode", Number(item.index) || 0);
  });

  const thumb = document.createElement("span");
  thumb.className = `ep-thumb${state.blurUnwatchedEpisodes && !item.isWatched && !item.isCurrent ? " blurred" : ""}`;
  if (item.thumbnail) {
    const image = document.createElement("img");
    image.alt = "";
    image.loading = "lazy";
    setImageSource(image, item.thumbnail);
    thumb.appendChild(image);
  }
  const progress = episodeProgress(item);
  if (progress > 0.01) {
    const bar = document.createElement("span");
    bar.className = "ep-bar";
    const fill = document.createElement("u");
    fill.style.width = `${(progress * 100).toFixed(1)}%`;
    bar.appendChild(fill);
    thumb.appendChild(bar);
  }
  if (!item.isCurrent) {
    const play = document.createElement("span");
    play.className = "ep-play";
    play.innerHTML = '<span><svg aria-hidden="true"><use href="#icon-play"></use></svg></span>';
    thumb.appendChild(play);
  }
  row.appendChild(thumb);

  const copy = document.createElement("span");
  copy.className = "ep-copy";
  const name = document.createElement("span");
  name.className = "ep-title";
  const title = document.createElement("span");
  title.className = "ep-title-text";
  const number = Number(item.episode) > 0 ? `${item.episode}. ` : "";
  title.textContent = `${number}${item.title || item.code || "Episode"}`;
  name.appendChild(title);
  if (item.isCurrent) {
    const badge = document.createElement("span");
    badge.className = "side-badge";
    badge.textContent = state.playingLabel || "Playing";
    name.appendChild(badge);
  } else if (item.isWatched) {
    const watched = document.createElement("span");
    watched.className = "ep-watched";
    watched.appendChild(buildCheckIcon());
    name.appendChild(watched);
  }
  copy.appendChild(name);
  const meta = [item.released, item.runtime].filter(Boolean).join(" · ");
  if (meta) {
    const metaLine = document.createElement("span");
    metaLine.className = "ep-meta";
    metaLine.textContent = meta;
    copy.appendChild(metaLine);
  }
  if (item.overview) {
    const overview = document.createElement("span");
    overview.className = "ep-overview";
    overview.textContent = item.overview;
    copy.appendChild(overview);
  }
  row.appendChild(copy);
  container.appendChild(row);
};

const ensureEpisodeSeason = (modalOpened) => {
  const seasons = normalizeItems(state.episodeSeasons);
  if (seasons.length === 0) {
    selectedEpisodeSeason = null;
    rememberedEpisodeSeason = null;
    return null;
  }
  if (
    selectedEpisodeSeason == null ||
    !seasons.some(season => Number(season.season) === Number(selectedEpisodeSeason))
  ) {
    const preferred = seasons.find(season => Boolean(season.isSelected)) || seasons[0];
    selectedEpisodeSeason = Number(preferred.season) || 0;
    rememberedEpisodeSeason = selectedEpisodeSeason;
  }
  return modalOpened ? selectedEpisodeSeason : rememberedEpisodeSeason;
};

const compareArrays = (prevArray, currArray) => {
  if (prevArray === null || currArray === null) return false;
  if (!Array.isArray(prevArray) || !Array.isArray(currArray)) return false;
  if (prevArray.length !== currArray.length) return false;
  return (JSON.stringify(currArray) === JSON.stringify(prevArray));
};

const renderEpisodeList = (modalOpened = false) => {
  episodesPanelTitle.textContent = state.episodesPanelTitle || "Episodes";
  setAttr(episodesCloseButton, "aria-label", state.panelCloseLabel || "Close");

  const selectedSeason = ensureEpisodeSeason(modalOpened);
  const seasons = normalizeItems(state.episodeSeasons);
  renderFilterRow(
    seasonFilterList,
    seasons.map(season => ({ id: String(season.season), label: season.label })),
    selectedSeason == null ? "" : String(selectedSeason),
    id => {
      selectedEpisodeSeason = Number(id);
      currentEpisodeItems = [];
      renderEpisodeList(true);
    },
  );

  if (!modalOpened) {
    window.requestAnimationFrame(() => {
      scrollIntoContainer(seasonFilterList.querySelector(".filter-chip.selected"), seasonFilterList, { inline: "start" });
    });
  }

  let items = normalizeItems(state.episodeItems);
  if (selectedSeason != null) {
    items = items.filter(item => Number(item.season) === Number(selectedSeason));
  }
  if (items.length === 0) {
    episodeList.textContent = "";
    appendEmptyTrackState(episodeList, state.noEpisodesLabel || "No episodes available");
    return;
  }

  if (!compareArrays(currentEpisodeItems, items)) {
    episodeList.textContent = "";
    items.forEach(item => appendEpisodeRow(episodeList, item));
    currentEpisodeItems = items;

    window.requestAnimationFrame(() => {
      const selectedEpisode = episodeList.querySelector(".ep-row.selected");
      if (selectedEpisode) {
        scrollIntoContainer(selectedEpisode, episodeList, { block: "start" });
      } else {
        episodeList.scrollTop = 0;
      }
    });
  }
};

const renderEpisodeStreams = (modalOpened = false) => {
  streamsPanelTitle.textContent = state.streamsPanelTitle || "Streams";
  setAttr(episodeBackButton, "aria-label", state.backLabel || "Back");
  setAttr(episodeReloadButton, "aria-label", state.reloadLabel || "Reload");
  setAttr(episodeStreamsCloseButton, "aria-label", state.panelCloseLabel || "Close");
  episodeStreamContextLabel.textContent = state.selectedEpisodeLabel || "";
  episodeStreamContextLabel.hidden = !episodeStreamContextLabel.textContent;

  const filters = normalizeItems(state.episodeStreamFilters);
  if (episodeStreamFilterId && !filters.some(filter => String(filter.id || "") === episodeStreamFilterId)) {
    episodeStreamFilterId = "";
  }
  renderFilterRow(episodeStreamFilterList, filters, episodeStreamFilterId, id => {
    episodeStreamFilterId = id;
    episodeStreamList.scrollTop = 0;
    currentEpisodeStreamItems = [];
    renderEpisodeStreams(true);
  });

  if (!modalOpened && currentEpisodeStreamItems?.length === 0) {
    window.requestAnimationFrame(() => {
      scrollIntoContainer(episodeStreamFilterList.querySelector(".filter-chip.selected"), episodeStreamFilterList, { inline: "start" });
    });
  }

  let items = normalizeItems(state.episodeStreamItems);
  if (episodeStreamFilterId) {
    items = items.filter(item => String(item.filterId || "") === episodeStreamFilterId);
  }
  if (items.length === 0) {
    episodeStreamList.textContent = "";
    appendEmptyTrackState(
      episodeStreamList,
      state.episodeStreamsIsLoading ? "Loading streams..." : (state.noStreamsLabel || "No streams found"),
      state.episodeStreamsIsLoading ? null : "reloadEpisodeStreams",
    );
    return;
  }
  if (!compareArrays(currentEpisodeStreamItems, items)) {
    episodeStreamList.textContent = "";
    groupSourceEntries(items).forEach(entry => {
      episodeStreamList.appendChild(buildSourceEntry(entry, selected => {
        send("selectEpisodeStream", Number(selected.index) || 0);
        window.setTimeout(closePlayerModal, 120);
      }));
    });
    currentEpisodeStreamItems = items;
  };
};

let episodeViewShowsStreams = false;
const renderEpisodesModal = (modalOpened = false) => {
  const showStreams = Boolean(state.episodeStreamsVisible);
  // Switching between the episode list and an episode's streams slides like the Settings pages.
  if (!modalOpened && showStreams !== episodeViewShowsStreams) {
    const panel = episodeListView.parentElement;
    panel.classList.remove("view-forward", "view-back");
    void panel.offsetWidth;
    panel.classList.add(showStreams ? "view-forward" : "view-back");
  }
  episodeViewShowsStreams = showStreams;
  episodeListView.hidden = showStreams;
  episodeStreamsView.hidden = !showStreams;
  if (showStreams) {
    renderEpisodeStreams();
  } else {
    renderEpisodeList(modalOpened);
  }
};

const setInputValue = (input, value) => {
  if (document.activeElement !== input && input.value !== value) {
    input.value = value;
  }
};

const renderSubmitIntroModal = () => {
  submitIntroPanelTitle.textContent = state.submitIntroPanelTitle || "Submit Timestamps";
  submitIntroCloseButton.textContent = state.panelCloseLabel || "Close";
  segmentTypeLabel.textContent = state.submitIntroSegmentTypeLabel || "SEGMENT TYPE";
  segmentIntroButton.textContent = state.submitIntroSegmentIntroLabel || "Intro";
  segmentRecapButton.textContent = state.submitIntroSegmentRecapLabel || "Recap";
  segmentOutroButton.textContent = state.submitIntroSegmentOutroLabel || "Outro";
  startTimeLabel.textContent = state.submitIntroStartTimeLabel || "START TIME (MM:SS)";
  endTimeLabel.textContent = state.submitIntroEndTimeLabel || "END TIME (MM:SS)";
  captureStartButton.textContent = state.submitIntroCaptureLabel || "Capture";
  captureEndButton.textContent = state.submitIntroCaptureLabel || "Capture";
  submitIntroCancelButton.textContent = state.cancelLabel || "Cancel";
  submitIntroSubmitButton.textContent = state.isSubmitIntroSubmitting
    ? `${state.submitIntroSubmitLabel || "Submit"}...`
    : (state.submitIntroSubmitLabel || "Submit");
  submitIntroSubmitButton.disabled = Boolean(state.isSubmitIntroSubmitting);

  [segmentIntroButton, segmentRecapButton, segmentOutroButton].forEach(button => {
    button.classList.toggle("selected", button.dataset.segment === submitIntroDraft.segmentType);
  });
  setInputValue(submitIntroStartInput, submitIntroDraft.startTime);
  setInputValue(submitIntroEndInput, submitIntroDraft.endTime);
  submitIntroStatus.textContent = submitIntroDraft.status || state.submitIntroStatusMessage || "";
};

const renderP2pConsentModal = () => {
  p2pConsentTitle.textContent = state.p2pConsentTitle || "P2P Streaming";
  p2pConsentBody.textContent = state.p2pConsentBody || "";
  p2pConsentCloseButton.textContent = state.p2pConsentCancelLabel || "Cancel";
  p2pConsentCancelButton.textContent = state.p2pConsentCancelLabel || "Cancel";
  p2pConsentEnableButton.textContent = state.p2pConsentEnableLabel || "Enable P2P";
};

const formatChapterClock = ms => {
  const total = Math.max(0, Math.floor(ms / 1000));
  const hours = Math.floor(total / 3600);
  const minutes = Math.floor((total % 3600) / 60);
  const seconds = total % 60;
  const pad = value => String(value).padStart(2, "0");
  return hours > 0 ? `${hours}:${pad(minutes)}:${pad(seconds)}` : `${pad(minutes)}:${pad(seconds)}`;
};

const currentChapterIndex = chapters => {
  const positionMs = Math.max(0, Number(state.positionMs) || 0);
  let index = -1;
  chapters.forEach((chapter, i) => {
    if (chapter.startMs <= positionMs) index = i;
  });
  return index;
};

let chapterListSignature = "";

let streamInfoSignature = "";
let streamInfoOn = false;

const infoLine = (className, text) => {
  const line = document.createElement("div");
  line.className = className;
  line.textContent = text;
  return line;
};

// Stream info stays on while you watch, so it is plain text in the top strip beside Back rather
// than a card: the source, its release name and format on the left, then one line each for Video,
// Audio and Subtitle. The addon's description (language flags, seeders) is left out, the playing
// languages are on the Audio and Subtitle lines, and Video carries live bitrate, drops and buffer.
const renderStreamInfoOverlay = () => {
  const visible = streamInfoOn && !state.isInPip;
  streamInfoOverlay.hidden = !visible;
  setAttr(streamInfoButton, "aria-pressed", String(streamInfoOn));
  if (!visible) return;
  // The right column runs up to whichever top buttons are shown (party and On TV come and go).
  const actions = document.querySelector(".header-actions");
  const actionsLeft = actions ? actions.getBoundingClientRect().left : 0;
  const rootRight = root.getBoundingClientRect().right;
  if (actionsLeft > 0) streamInfoOverlay.style.right = `${Math.max(0, rootRight - actionsLeft + 16)}px`;
  const sections = Array.isArray(state.streamInfoSections) ? state.streamInfoSections : [];
  const current = normalizeItems(state.sourceItems).find(item => item.isCurrent) || null;
  const signature = JSON.stringify([sections, current]);
  if (signature === streamInfoSignature) return;
  streamInfoSignature = signature;
  const [source, ...tracks] = sections;
  const head = [source?.name, source?.subtitle].map(part => String(part || "").trim()).filter(Boolean);
  const release = String(current?.releaseName || "").trim();
  const format = [current?.headline, current?.formattedSize].map(part => String(part || "").trim()).filter(Boolean);
  streamInfoSource.replaceChildren(
    ...[
      head.length ? infoLine("stream-info-head", [...new Set(head)].join(" · ")) : null,
      release ? infoLine("stream-info-release", release) : null,
      format.length ? infoLine("stream-info-format", format.join(" · ")) : null,
    ].filter(Boolean),
  );
  streamInfoTracks.replaceChildren(
    ...tracks.map(section => {
      const values = (Array.isArray(section.items) ? section.items : [])
        .map(item => String(item.value || "").trim())
        .filter(Boolean);
      if (!values.length) return null;
      const line = document.createElement("div");
      line.className = "stream-info-line";
      const label = document.createElement("span");
      label.className = "stream-info-label";
      label.textContent = String(section.title || "").toUpperCase();
      line.append(label, document.createTextNode(values.join(" · ")));
      return line;
    }).filter(Boolean),
  );
};

const setStreamInfoOn = on => {
  if (streamInfoOn === on) return;
  streamInfoOn = on;
  streamInfoSignature = "";
  send("streamInfo", on ? 1 : 0);
  renderStreamInfoOverlay();
};

// Chapters: a popover above the chapter name (Player design: "Chapters"). Name, start time; the
// current chapter shows its range, how far into it you are and the time left.
const renderChaptersModal = (modalOpened = false) => {
  const chapters = Array.isArray(state.chapters) ? state.chapters : [];
  const durationMs = Math.max(0, Number(state.durationMs) || 0);
  const positionMs = Math.max(0, Number(state.positionMs) || 0);
  // The app's title may already carry the count ("Chapters (13)"); the count sits right instead.
  chaptersPanelTitle.textContent = String(state.chaptersPanelTitle || "Chapters").replace(/\s*\(\d+\)\s*$/, "");
  chaptersCount.textContent = chapters.length > 1 ? String(chapters.length) : "";
  const signature = JSON.stringify(chapters);
  if (signature !== chapterListSignature) {
    chapterListSignature = signature;
    chapterList.textContent = "";
    chapters.forEach((chapter, index) => {
      const row = document.createElement("button");
      row.type = "button";
      row.className = "chapter-row";
      row.addEventListener("click", event => {
        event.stopPropagation();
        send("selectChapter", index);
        window.setTimeout(closePlayerModal, 120);
      });
      const top = document.createElement("span");
      top.className = "chapter-row-top";
      const name = document.createElement("span");
      name.className = "chapter-row-name";
      name.textContent = chapter.title || `${t("player_ui_chapter", "Chapter")} ${index + 1}`;
      const remaining = document.createElement("span");
      remaining.className = "chapter-row-remaining";
      top.append(name, remaining);
      const time = document.createElement("span");
      time.className = "chapter-row-time";
      time.textContent = formatChapterClock(chapter.startMs);
      const bar = document.createElement("span");
      bar.className = "chapter-row-bar";
      bar.appendChild(document.createElement("u"));
      row.append(top, time, bar);
      chapterList.appendChild(row);
    });
  }
  const current = currentChapterIndex(chapters);
  Array.from(chapterList.children).forEach((row, index) => {
    const isCurrent = index === current;
    row.classList.toggle("current", isCurrent);
    const startMs = chapters[index].startMs;
    const endMs = chapters[index + 1] ? chapters[index + 1].startMs : durationMs;
    row.querySelector(".chapter-row-time").textContent = isCurrent && endMs > startMs
      ? `${formatChapterClock(startMs)} – ${formatChapterClock(endMs)}`
      : formatChapterClock(startMs);
    const remaining = row.querySelector(".chapter-row-remaining");
    if (!isCurrent || endMs <= startMs) {
      remaining.textContent = "";
      return;
    }
    const fraction = Math.min(1, Math.max(0, (positionMs - startMs) / (endMs - startMs)));
    row.querySelector(".chapter-row-bar > u").style.width = `${fraction * 100}%`;
    remaining.textContent = (state.chapterRemainingTemplate || "{time} left")
      .replace("{time}", formatChapterClock(Math.max(0, endMs - positionMs)));
  });
  if (modalOpened && current >= 0) {
    const row = chapterList.children[current];
    if (row) {
      keepRowVisible(row, chapterList);
      row.focus({ preventScroll: true });
    }
  }
};

let chapterMarksSignature = "";

const renderChapterMarks = () => {
  const chapters = Array.isArray(state.chapters) ? state.chapters : [];
  const durationMs = Math.max(0, Number(state.durationMs) || 0);
  const signature = `${durationMs}|${JSON.stringify(chapters.map(chapter => chapter.startMs))}`;
  if (signature !== chapterMarksSignature) {
    chapterMarksSignature = signature;
    chapterMarks.textContent = "";
    if (durationMs > 0) {
      chapters.forEach(chapter => {
        const fraction = chapter.startMs / durationMs;
        if (fraction <= 0 || fraction >= 1) return;
        const mark = document.createElement("span");
        mark.className = "chapter-mark";
        mark.style.left = `${fraction * 100}%`;
        chapterMarks.appendChild(mark);
      });
    }
  }
  const index = currentChapterIndex(chapters);
  setText(chapterTitle, index >= 0 && state.chapterTitleEnabled !== false ? chapters[index].title : "");
  chapterPill.hidden = chapterTitle.hidden;
};

// Chapters split the track into segments with 3px gaps (a mask, so fill and buffer follow it).
let chapterMaskSignature = "";
const renderChapterMask = () => {
  const chapters = Array.isArray(state.chapters) ? state.chapters : [];
  const durationMs = Math.max(0, Number(state.durationMs) || 0);
  const fractions = durationMs > 0
    ? chapters.map(chapter => chapter.startMs / durationMs).filter(f => f > 0.002 && f < 0.998).sort((a, b) => a - b)
    : [];
  const signature = fractions.map(f => f.toFixed(5)).join(",");
  if (signature === chapterMaskSignature) return;
  chapterMaskSignature = signature;
  if (!fractions.length) {
    seekWrap.style.removeProperty("--chapter-mask");
    return;
  }
  const stops = ["#000 0"];
  fractions.forEach(f => {
    const pct = `${(f * 100).toFixed(4)}%`;
    stops.push(`#000 calc(${pct} - 1.5px)`, `transparent calc(${pct} - 1.5px)`, `transparent calc(${pct} + 1.5px)`, `#000 calc(${pct} + 1.5px)`);
  });
  stops.push("#000 100%");
  seekWrap.style.setProperty("--chapter-mask", `linear-gradient(90deg, ${stops.join(", ")})`);
};

const chapterTitleAt = positionMs => {
  const chapters = Array.isArray(state.chapters) ? state.chapters : [];
  let name = "";
  chapters.forEach(chapter => {
    if (chapter.startMs <= positionMs) name = String(chapter.title || "");
  });
  return name;
};

// Seek preview: the target time above the bar while hovering or dragging it.
// Matches the range input's own value mapping (invisible 10px thumb, step of
// 1/1000) so the shown time is exactly where a click or release will seek.
// Pointer moves only write text and a transform: geometry is cached and
// re-measured when the layout can have changed, so the bubble keeps up 1:1.
const seekThumbWidthPx = 10;
let seekHoverFraction = null;
let seekPointerActive = false;
let seekPreviewVisible = false;
let seekGeometry = null;
let seekPreviewText = "";
let seekPreviewWidth = 0;

const invalidateSeekGeometry = () => {
  seekGeometry = null;
};

const currentSeekGeometry = () => {
  if (!seekGeometry) {
    const rect = seek.getBoundingClientRect();
    const host = seekPreview.offsetParent || seekPreview.parentElement;
    const hostRect = host ? host.getBoundingClientRect() : { left: 0, top: 0 };
    seekGeometry = {
      clientLeft: rect.left,
      width: rect.width,
      offsetLeft: rect.left - hostRect.left,
      offsetTop: rect.top - hostRect.top,
    };
  }
  return seekGeometry;
};

const seekFractionFromClientX = clientX => {
  const geometry = currentSeekGeometry();
  const track = geometry.width - seekThumbWidthPx;
  if (track <= 0) return 0;
  const raw = (clientX - geometry.clientLeft - seekThumbWidthPx / 2) / track;
  return Math.round(Math.max(0, Math.min(1, raw)) * 1000) / 1000;
};

// Seek-bar thumbnails: Kotlin grabs keyframes from the stream (SeekPreviewThumbnailer)
// and pushes them through window.seekPreviewFrame. Frames stay cached for the page.
const seekPreviewRequestIntervalMs = 80;
const seekPreviewFrames = new Map();
let seekPreviewThumbsUnavailable = false;
let seekPreviewPendingBucket = null;
let seekPreviewRequestedBucket = null;
let seekPreviewLastRequestAt = -Infinity;
let seekPreviewRequestTimer = 0;
let seekPreviewScrubSent = false;
let seekPreviewImageSrc = "";
let seekPreviewWarmSent = false;
let seekPreviewBufferingSent = null;

const seekPreviewThumbnailsEnabled = () => Boolean(state.seekPreviewThumbnails) && !seekPreviewThumbsUnavailable;

// Must match seekPreviewBucket in SeekPreviewThumbnailer.kt.
const seekPreviewBucket = (positionMs, durationMs) => {
  const duration = Math.floor(Number(durationMs) || 0);
  if (duration <= 0) return 0;
  const bucketMs = Math.min(5000, Math.max(1000, Math.floor(duration / 1000)));
  const position = Math.max(0, Math.min(duration, Math.round(Number(positionMs) || 0)));
  return Math.min(duration, Math.floor((position + Math.floor(bucketMs / 2)) / bucketMs) * bucketMs);
};

const nearestSeekPreviewFrame = bucket => {
  let best = null;
  let bestDistance = Infinity;
  seekPreviewFrames.forEach((frame, key) => {
    const distance = Math.abs(key - bucket);
    if (distance < bestDistance) {
      best = frame;
      bestDistance = distance;
    }
  });
  return best;
};

const flushSeekPreviewRequest = () => {
  seekPreviewRequestTimer = 0;
  const bucket = seekPreviewPendingBucket;
  seekPreviewPendingBucket = null;
  if (bucket === null || seekPreviewFrames.has(bucket)) return;
  seekPreviewLastRequestAt = window.performance ? window.performance.now() : Date.now();
  seekPreviewRequestedBucket = bucket;
  seekPreviewScrubSent = true;
  send("seekPreviewRequest", bucket);
};

const requestSeekPreviewFrame = bucket => {
  if (seekPreviewFrames.has(bucket) || seekPreviewRequestedBucket === bucket) return;
  seekPreviewPendingBucket = bucket;
  if (seekPreviewRequestTimer) return;
  const now = window.performance ? window.performance.now() : Date.now();
  const waitMs = seekPreviewRequestIntervalMs - (now - seekPreviewLastRequestAt);
  if (waitMs <= 0) flushSeekPreviewRequest();
  else seekPreviewRequestTimer = window.setTimeout(flushSeekPreviewRequest, waitMs);
};

const setSeekPreviewImage = src => {
  if (src !== seekPreviewImageSrc) {
    seekPreviewImageSrc = src;
    if (src) seekPreviewImage.src = src;
    else seekPreviewImage.removeAttribute("src");
    seekPreviewImage.hidden = !src;
  }
  seekPreviewLoadingIndicator.setActive(Boolean(seekPreviewVisible && !src && !seekPreviewFrame.hidden));
};

seekPreviewImage.addEventListener("load", () => {
  const { naturalWidth: width, naturalHeight: height } = seekPreviewImage;
  if (!width || !height) return;
  const ratio = Math.max(1, Math.min(2.4, width / height));
  seekPreviewFrame.style.aspectRatio = String(ratio);
});

const endSeekPreviewScrub = () => {
  window.clearTimeout(seekPreviewRequestTimer);
  seekPreviewRequestTimer = 0;
  seekPreviewPendingBucket = null;
  seekPreviewRequestedBucket = null;
  if (!seekPreviewScrubSent) return;
  seekPreviewScrubSent = false;
  send("seekPreviewEnd", 0);
};

const hideSeekPreview = () => {
  endSeekPreviewScrub();
  if (!seekPreviewVisible) return;
  seekPreviewVisible = false;
  seekPreview.classList.remove("visible");
  seekPreviewLoadingIndicator.setActive(false);
};

window.seekPreviewFrame = frame => {
  const bucket = Number(frame && frame.bucketMs);
  if (!Number.isFinite(bucket) || typeof frame.src !== "string" || !frame.src.startsWith("data:image/")) return;
  seekPreviewFrames.set(bucket, { positionMs: Number(frame.positionMs) || 0, src: frame.src });
  if (seekPreviewRequestedBucket === bucket) seekPreviewRequestedBucket = null;
  if (seekPreviewVisible) renderSeekPreview();
};

window.seekPreviewUnavailable = () => {
  seekPreviewThumbsUnavailable = true;
  if (seekPreviewVisible) renderSeekPreview();
};

// Opens the thumbnail connection shortly after the controls appear and tells
// Kotlin when the main player buffers, so prefetching yields to playback.
const syncSeekPreviewThumbnails = () => {
  const enabled = seekPreviewThumbnailsEnabled() && Number(state.durationMs) > 0;
  if (!enabled || !state.controlsVisible) {
    if (!state.controlsVisible) seekPreviewWarmSent = false;
  } else if (!seekPreviewWarmSent) {
    seekPreviewWarmSent = true;
    send("seekPreviewWarm", Math.round(Math.max(0, Number(state.positionMs) || 0)));
  }
  const buffering = Boolean(state.isLoading);
  if (enabled && buffering !== seekPreviewBufferingSent) {
    seekPreviewBufferingSent = buffering;
    send("seekPreviewBuffering", buffering ? 1 : 0);
  }
};

const renderSeekPreview = () => {
  const durationMs = Math.max(0, Number(state.durationMs) || 0);
  const scrubbingWithPointer = isScrubbing && seekPointerActive;
  const fraction = scrubbingWithPointer ? Number(seek.value) / 1000 : seekHoverFraction;
  if (
    fraction === null || !Number.isFinite(fraction) || durationMs <= 0 ||
    !state.controlsVisible || activeModal || playbackErrorText()
  ) {
    hideSeekPreview();
    return;
  }
  const positionMs = scrubbingWithPointer ? scrubPositionMs : Math.round(durationMs * fraction);
  const text = formatTime(positionMs);
  const showFrame = seekPreviewThumbnailsEnabled();
  let remeasure = !seekPreviewWidth;
  if (seekPreviewFrame.hidden === showFrame) {
    seekPreviewFrame.hidden = !showFrame;
    remeasure = true;
  }
  if (showFrame) {
    const bucket = seekPreviewBucket(positionMs, durationMs);
    const frame = seekPreviewFrames.get(bucket) || nearestSeekPreviewFrame(bucket);
    if (!seekPreviewFrames.has(bucket)) requestSeekPreviewFrame(bucket);
    setSeekPreviewImage(frame ? frame.src : "");
  }
  const chapterName = state.chapterTitleEnabled !== false ? chapterTitleAt(positionMs) : "";
  if (seekPreviewChapter.textContent !== chapterName) {
    seekPreviewChapter.textContent = chapterName;
    remeasure = true;
  }
  if (text !== seekPreviewText) {
    // Tabular digits: the width only changes with the character count.
    if (text.length !== seekPreviewText.length) remeasure = true;
    seekPreviewText = text;
    seekPreviewTime.textContent = text;
  }
  if (remeasure) seekPreviewWidth = seekPreview.offsetWidth;
  const geometry = currentSeekGeometry();
  const center = seekThumbWidthPx / 2 + fraction * Math.max(0, geometry.width - seekThumbWidthPx);
  const left = Math.max(0, Math.min(Math.max(0, geometry.width - seekPreviewWidth), center - seekPreviewWidth / 2));
  seekPreview.style.transform =
    `translate3d(${(geometry.offsetLeft + left).toFixed(1)}px, ${geometry.offsetTop}px, 0)`;
  if (!seekPreviewVisible) {
    seekPreviewVisible = true;
    seekPreview.classList.add("visible");
    if (showFrame) setSeekPreviewImage(seekPreviewImageSrc);
  }
};

window.addEventListener("resize", invalidateSeekGeometry);
window.addEventListener("resize", () => {
  if (activeModal === "subtitles" && tracksView === "style") renderSubtitleSample();
});
// The overlay is a fixed full-window surface; a scrollIntoView that reaches the
// document (WKWebView ignores `container`) would shift the controls and panels.
const resetOverlayDocumentScroll = () => {
  for (const element of [document.scrollingElement, document.documentElement, document.body, root]) {
    if (element && (element.scrollTop || element.scrollLeft)) element.scrollTo(0, 0);
  }
};
window.addEventListener("scroll", resetOverlayDocumentScroll, { passive: true });
document.body.addEventListener("scroll", resetOverlayDocumentScroll, { passive: true });
// PiP clips the player's rounded corners; if anything still scrolls the player itself, put it back.
root.addEventListener("scroll", resetOverlayDocumentScroll, { passive: true });

const renderActiveModal = (modalOpened = false) => {
  if (activeModal === "tvHandoff") renderTvHandoffList();
  if (activeModal === "subtitles") renderSubtitleModal();
  if (activeModal === "settings") renderSettingsSubpage();
  if (activeModal === "sources") renderSourceModal(modalOpened);
  if (activeModal === "episodes") renderEpisodesModal(modalOpened);
  if (activeModal === "chapters") renderChaptersModal(modalOpened);
  if (activeModal === "submitIntro") renderSubmitIntroModal();
  if (activeModal === "p2pConsent") renderP2pConsentModal();
  if (partyColumnOpen) renderPartyModal();
};

window.nuvioNativeViewportChanged = () => {
  root.classList.add("native-resizing");
  window.clearTimeout(nativeViewportTimer);
  const timeoutMs = state.isInPip ? 5000 : 180;
  nativeViewportTimer = window.setTimeout(() => {
    root.classList.remove("native-resizing");
  }, timeoutMs);
  syncSkipPromptPlacement(skipPrompt.classList.contains("visible"));
  if (activeModal) renderActiveModal();
};

window.nuvioNativeResizeEnded = () => {
  window.clearTimeout(nativeViewportTimer);
  root.classList.remove("native-resizing");
  noteChromeActivity(true);
  syncSkipPromptPlacement(skipPrompt.classList.contains("visible"));
  if (activeModal) renderActiveModal();
};

const trackListSignature = tracks =>
  normalizeTracks(tracks)
    .map(track => [
      track.id == null ? "" : String(track.id),
      track.index == null ? "" : String(track.index),
      track.label == null ? "" : String(track.label),
      track.language == null ? "" : String(track.language),
      Boolean(track.selected) ? "1" : "0",
    ].join(":"))
    .join("|");

let openingHideTimer = 0;

// Smooth start. The opening stays until the video is really moving (not merely "not loading"):
// mpv reports ready before the first frame is on screen, and a resume seek can flip loading back
// on, which used to drop the opening to black and flash it back. Once released, it stays released
// for this load. The native player stays invisible over the Compose opening until this page has
// painted its opening (with its backdrop), then fades in, so there is no black frame between them.
let openingHeld = false;
let openingHeldByPlayer = false;
let openingLogoFillMax = 0;
let openingFillStartedAt = 0;
let openingCreepTimer = 0;
// Set once playback is confirmed; the player's own state lags a moment behind (it still says
// loading), which would otherwise bring the opening straight back. Cleared when it catches up.
let openingDoneForLoad = false;
let openingPlaybackStartMs = null;
let openingPlaybackConfirmed = false;
let openingPausedTimer = 0;
let firstPaintReported = false;
let firstPaintTimer = 0;
let firstControlsAt = 0;
const OPENING_CONFIRM_ADVANCE_MS = 250;
// Held start (macOS bridge, startHeld in window.playerUpdate): mpv waits paused on the first frame
// until the opening leaves, then "startPlayback" starts sound and picture together. Without it the
// sound ran for the whole confirmation and fade under the opaque opening.
let nativeStartHeld = false;
// How long after "startPlayback" the sound really starts (the audio output's start-up), so the request can go out that much before the opening is gone.
let nativeAudioStartLeadMs = 0;
let startPlaybackRequested = false;
let startPlaybackTimer = 0;
// The opening's fade (controls.css, .opening-overlay opacity). Playback starts when it ends: the
// still first frame shows through the fade, then picture and sound move together. Started at the
// beginning of the fade, the sound still led the picture (owner's QA, 4 Dec 2026). The fade is read
// from the page's computed style, so the CSS stays the one source (~0 with reduced motion or
// .instant); OPENING_FADE_MS is only the fallback. A hard-coded 180 ms here started playback
// halfway through the 400 ms fade (NUVIO-BUG-57).
const OPENING_FADE_MS = 400;
const cssTimeMs = value => {
  const text = String(value || "").trim();
  const number = Number.parseFloat(text);
  if (!Number.isFinite(number)) return NaN;
  return text.endsWith("ms") ? number : number * 1000;
};
const openingFadeMs = () => {
  try {
    const style = window.getComputedStyle(openingOverlay);
    const properties = style.transitionProperty.split(",").map(name => name.trim());
    const index = properties.findIndex(name => name === "opacity" || name === "all");
    if (index < 0) return 0;
    const pick = list => { const items = list.split(","); return cssTimeMs(items[index % items.length]); };
    const total = pick(style.transitionDuration) + Math.max(0, pick(style.transitionDelay) || 0);
    return Number.isFinite(total) ? Math.max(0, total) : OPENING_FADE_MS;
  } catch (_) {
    return OPENING_FADE_MS;
  }
};
const FIRST_PAINT_ARTWORK_WAIT_MS = 1500;

const resetOpeningPlayback = () => {
  openingPlaybackStartMs = null;
  openingPlaybackConfirmed = false;
  window.clearTimeout(openingPausedTimer);
  openingPausedTimer = 0;
};

const trackOpeningPlayback = (positionMs, isLoading, isPlaying) => {
  if (!openingHeld || openingPlaybackConfirmed) return;
  // The resume point is still to come: whatever plays now is the start, not where we resume.
  if (isLoading || moments().awaitingInitialSeek) {
    resetOpeningPlayback();
    return;
  }
  // A held start's first frame is up: nothing is moving yet, so let the opening go now.
  if (nativeStartHeld) {
    openingPlaybackConfirmed = true;
    return;
  }
  if (!isPlaying) {
    // Opened paused: the first frame is up once loading ends; give it a moment to draw.
    openingPlaybackStartMs = null;
    if (!openingPausedTimer) {
      openingPausedTimer = window.setTimeout(() => {
        openingPausedTimer = 0;
        if (openingHeld && !state.isLoading && !state.isPlaying) {
          openingPlaybackConfirmed = true;
          renderChrome();
        }
      }, 700);
    }
    return;
  }
  window.clearTimeout(openingPausedTimer);
  openingPausedTimer = 0;
  const advance = openingPlaybackStartMs === null ? null : positionMs - openingPlaybackStartMs;
  // A jump (the resume seek landing) restarts the count instead of confirming playback.
  if (advance === null || advance < 0 || advance > 5000) {
    openingPlaybackStartMs = positionMs;
    return;
  }
  if (advance >= OPENING_CONFIRM_ADVANCE_MS) openingPlaybackConfirmed = true;
};

const openingImageSettled = (element, url) =>
  !url || element.classList.contains("image-loaded") || element.classList.contains("image-error");

const reportFirstPaint = () => {
  if (firstPaintReported) return;
  firstPaintReported = true;
  window.clearTimeout(firstPaintTimer);
  // Two frames: the opening's backdrop is composited before the native view fades in.
  window.requestAnimationFrame(() => window.requestAnimationFrame(() => {
    send("firstPaint", 0);
    window.setTimeout(() => openingOverlay.classList.remove("instant"), 400);
  }));
};

const maybeReportFirstPaint = (showOpening, artworkUrl, logoUrl) => {
  if (firstPaintReported || !hasReceivedPlayerControls) return;
  if (!firstControlsAt) firstControlsAt = Date.now();
  const imagesReady = openingImageSettled(openingArtwork, artworkUrl) && openingImageSettled(openingLogoBase, logoUrl);
  if (!showOpening || imagesReady || Date.now() - firstControlsAt >= FIRST_PAINT_ARTWORK_WAIT_MS) {
    reportFirstPaint();
    return;
  }
  if (!firstPaintTimer) {
    firstPaintTimer = window.setTimeout(() => {
      firstPaintTimer = 0;
      renderChrome();
    }, 120);
  }
};

const renderOpeningOverlay = suppress => {
  const progress = normalizedOpeningProgress();
  const artworkUrl = setImageSource(openingArtwork, state.openingArtwork);
  const logoUrl = setImageSource(openingLogoBase, state.openingLogo);
  setImageSource(openingLogoFill, state.openingLogo);

  const hasProgress = progress !== null;
  const openingBootstrap = !hasReceivedPlayerControls;
  const wantsOpening = Boolean(openingBootstrap || state.showOpeningOverlay);
  if (openingDoneForLoad && hasReceivedPlayerControls && !state.showOpeningOverlay) {
    openingDoneForLoad = false;
    openingLogoFillMax = 0;
    openingFillStartedAt = 0;
  }
  const loadingOpening = Boolean(wantsOpening && state.isLoading && !openingDoneForLoad);
  if (loadingOpening && !openingHeld) {
    openingHeld = true;
    resetOpeningPlayback();
  }
  // Only an opening the player asked for is held; the bootstrap one (before the first state, or
  // with the loading screen turned off in Settings) still leaves as soon as loading ends.
  if (openingHeld && hasReceivedPlayerControls && state.showOpeningOverlay) openingHeldByPlayer = true;
  const releaseUnrequested = hasReceivedPlayerControls && !openingHeldByPlayer && !loadingOpening;
  if (openingHeld && (openingPlaybackConfirmed || suppress || releaseUnrequested)) {
    if (openingPlaybackConfirmed && openingHeldByPlayer) openingDoneForLoad = true;
    openingHeldByPlayer = false;
    openingHeld = false;
    resetOpeningPlayback();
  }
  const showOpening = Boolean(!suppress && (loadingOpening || openingHeld));
  // Sound and picture start once the opening has faded out, never under it.
  if (nativeStartHeld && !showOpening && !state.isLoading && !startPlaybackRequested) {
    startPlaybackRequested = true;
    const fadeMs = openingOverlay.hidden || !firstPaintReported ? 0 : Math.max(0, openingFadeMs() - nativeAudioStartLeadMs);
    window.clearTimeout(startPlaybackTimer);
    startPlaybackTimer = window.setTimeout(() => {
      startPlaybackTimer = 0;
      if (nativeStartHeld && startPlaybackRequested) send("startPlayback");
    }, fadeMs);
  } else if (showOpening && startPlaybackRequested) {
    // The opening came back (a seek while held): wait for it to leave again.
    window.clearTimeout(startPlaybackTimer);
    startPlaybackTimer = 0;
    startPlaybackRequested = false;
  }
  // Until the native view has faded in, the opening appears at once (no fade from black).
  if (!firstPaintReported && showOpening) openingOverlay.classList.add("instant");
  const titleText = String(state.openingTitle || state.title || "").trim();
  const messageText = String(state.openingMessage || "").trim();
  const showHorizontalProgress = hasProgress && !logoUrl;

  window.clearTimeout(openingHideTimer);
  if (showOpening) {
    if (openingOverlay.hidden) {
      openingOverlay.hidden = false;
      void openingOverlay.offsetWidth;
    }
  } else if (!openingOverlay.hidden) {
    // Hidden once its fade has finished, not partway through it.
    openingHideTimer = window.setTimeout(() => { openingOverlay.hidden = true; }, openingFadeMs() + 60);
  }
  root.classList.toggle("opening-active", showOpening);
  openingOverlay.classList.toggle("visible", showOpening);
  openingOverlay.classList.toggle("has-artwork", Boolean(artworkUrl));
  openingOverlay.classList.toggle("has-progress", hasProgress);
  openingOverlay.setAttribute("aria-hidden", showOpening ? "false" : "true");
  openingBackButton.setAttribute("aria-label", state.backLabel || "Back");
  syncFullscreenButtons();

  openingLogoSlot.hidden = !logoUrl;
  // The logo fills as playback gets ready and never runs backwards. It continues from the app's
  // own opening (OpeningOverlay.kt `openingLogoFillTarget`): 30 % when connecting, creeping to
  // 40 %, then the rest with P2P progress or mpv's buffer fill; full as the video takes over.
  const cacheFill = Number(bufferingInfo.percent) > 0 ? Math.min(1, Number(bufferingInfo.percent) / 100) : 0;
  const readyFill = Math.max(progress || 0, cacheFill);
  if (showOpening && !openingFillStartedAt) openingFillStartedAt = Date.now();
  const creep = openingFillStartedAt ? Math.min(1, (Date.now() - openingFillStartedAt) / 4000) : 0;
  const stageFill = readyFill > 0 ? 0.4 + 0.6 * readyFill : 0.3 + 0.1 * creep;
  if (showOpening) openingLogoFillMax = Math.max(openingLogoFillMax, state.isLoading ? stageFill : 1);
  const logoFill = showOpening ? openingLogoFillMax : 1;
  if (showOpening && state.isLoading && creep < 1 && !openingCreepTimer) {
    openingCreepTimer = window.setTimeout(() => {
      openingCreepTimer = 0;
      renderChrome();
    }, 500);
  }
  openingLogoFillClip.style.width = `${logoFill * 100}%`;

  openingTitle.textContent = titleText;
  openingTitle.hidden = Boolean(logoUrl || !titleText);
  openingSpinner.hidden = Boolean(logoUrl || titleText);
  openingLoadingIndicator.setActive(showOpening && !openingSpinner.hidden);

  // Steps (Player design: "Opening · starting playback"). The player only knows whether the stream
  // is still connecting or already buffering with a share loaded, so the source is always found.
  const episodeText = String(state.episodeText || "").trim();
  openingEpisode.textContent = episodeText;
  openingEpisode.hidden = !episodeText;
  const cachePercent = Number(bufferingInfo.percent);
  // Connecting until mpv has opened the file (its length is known), then Buffering; all three are
  // done once it is ready to play and the opening waits only for the first frames.
  const ready = !state.isLoading && hasReceivedPlayerControls;
  const buffering = (hasProgress && progress > 0) || cachePercent > 0 || Number(state.durationMs) > 0;
  const stepState = ready
    ? { find: "done", connect: "done", buffer: "done" }
    : { find: "done", connect: buffering ? "done" : "now", buffer: buffering ? "now" : "" };
  openingSteps.querySelectorAll(".opening-step").forEach(step => {
    const value = stepState[step.dataset.step] || "";
    step.classList.toggle("done", value === "done");
    step.classList.toggle("now", value === "now");
  });
  document.getElementById("openingStepFind").textContent = t("player_opening_step_find", "Finding a source");
  document.getElementById("openingStepConnect").textContent = t("player_opening_step_connect", "Connecting");
  // No percent here: the logo fill shows progress, and a growing label re-centred the row.
  document.getElementById("openingStepBuffer").textContent = t("player_opening_step_buffer", "Buffering");
  // Player design: "Opening · resuming and switching sources".
  const sourceStatus = String(moments().sourceStatus || "").trim();
  const statusText = sourceStatus || messageText;
  // Kotlin stops sending the resume point once the engine reports the first load, which can come
  // before the opening hides, so this opening keeps the last one it was given.
  const sentResumeMs = Math.max(0, Number(moments().resumePositionMs) || 0);
  if (!showOpening) openingResumeMs = 0;
  else if (sentResumeMs > 0) openingResumeMs = sentResumeMs;
  const resumeMs = openingResumeMs;
  const resumeText = resumeMs > 0
    ? String(moments().resumeTemplate || "Resuming from {time}").replace("{time}", formatTime(resumeMs))
    : "";
  // The old text stays while the pill fades out, so it does not collapse empty first.
  if (resumeText) openingResume.textContent = resumeText;
  openingResume.classList.toggle("concealed", !resumeText);
  const offerSources = Boolean(sourceStatus && state.showSources);
  openingChooseSourceLabel.textContent = moments().chooseSourceLabel || "Choose source";
  openingChooseSource.classList.toggle("concealed", !offerSources);
  openingChooseSource.tabIndex = showOpening && offerSources ? 0 : -1;
  openingExtras.classList.toggle("concealed", !(resumeText || offerSources));
  openingOverlay.classList.toggle("switching-source", Boolean(sourceStatus));
  // Choose source opens the Sources panel over the opening (and over the error card).
  root.classList.toggle("sources-over-moment", activeModal === "sources" && (showOpening || Boolean(playbackErrorText())));
  if (statusText) openingMessage.textContent = statusText;
  openingStatus.classList.toggle("concealed", !(statusText || showHorizontalProgress));
  openingProgressTrack.classList.toggle("concealed", !showHorizontalProgress);
  openingProgressBar.style.width = `${(progress || 0) * 100}%`;

  maybeReportFirstPaint(showOpening, artworkUrl, logoUrl);
  return showOpening;
};

const renderPlaybackError = () => {
  const messageText = playbackErrorText();
  const showError = Boolean(messageText);
  const titleText = String(state.playbackErrorTitle || "Playback error").trim();
  const actionText = String(state.playbackErrorActionLabel || "Go back").trim();

  root.classList.toggle("error-active", showError);
  playbackError.classList.toggle("visible", showError);
  playbackError.setAttribute("aria-hidden", showError ? "false" : "true");
  playbackError.setAttribute("aria-label", titleText || "Playback error");
  playbackErrorTitle.textContent = titleText || "Playback error";
  playbackErrorMessage.textContent = messageText;
  playbackErrorActionLabel.textContent = actionText || "Go back";
  playbackErrorAction.setAttribute("aria-label", actionText || "Go back");
  // Player design: "Playback error". Try next source names the source and keeps the position.
  const tryNextIndex = Number(moments().tryNextSourceIndex);
  const tryNextText = String(moments().tryNextSourceLabel || "").trim();
  const canTryNext = Boolean(state.showSources && tryNextText && tryNextIndex >= 0);
  playbackErrorTryNext.hidden = !canTryNext;
  playbackErrorTryNextLabel.textContent = tryNextText;
  playbackErrorTryNext.dataset.index = canTryNext ? String(tryNextIndex) : "";
  playbackErrorChooseSource.hidden = !state.showSources;
  playbackErrorChooseSourceLabel.textContent = moments().chooseSourceLabel || "Choose source";
  playbackErrorRetry.hidden = false;
  playbackErrorRetryLabel.textContent = moments().retryLabel || "Retry";
  // Without a next source, Retry takes the primary place.
  playbackErrorRetry.classList.toggle("playback-error-primary", !canTryNext);
  playbackErrorRetry.classList.toggle("playback-error-ghost", canTryNext);
  const errorRow = playbackErrorAction.parentElement;
  if (!canTryNext && playbackErrorRetry.parentElement === errorRow) {
    errorRow.parentElement.insertBefore(playbackErrorRetry, errorRow);
  } else if (canTryNext && playbackErrorRetry.parentElement !== errorRow) {
    errorRow.insertBefore(playbackErrorRetry, playbackErrorAction);
  }

  return showError;
};

const resetSkipPromptAutoHide = () => {
  window.clearTimeout(skipPromptAutoHideTimer);
  skipPromptAutoHideTimer = 0;
  skipPromptAutoHideActive = false;
  skipPromptAutoHidden = false;
  skipPromptProgress.style.transition = "none";
  skipPromptProgress.style.width = "0%";
};

const startSkipPromptAutoHide = () => {
  if (skipPromptAutoHideActive || skipPromptAutoHidden) return;
  skipPromptAutoHideActive = true;
  // Reduce motion leaves out the draining fill; the pill still waits its 8 seconds.
  if (!prefersReducedMotion) {
    skipPromptProgress.style.transition = "none";
    skipPromptProgress.style.width = "100%";
    window.requestAnimationFrame(() => {
      window.requestAnimationFrame(() => {
        skipPromptProgress.style.transition = "width 8000ms linear";
        skipPromptProgress.style.width = "0%";
      });
    });
  }
  skipPromptAutoHideTimer = window.setTimeout(() => {
    skipPromptAutoHideActive = false;
    skipPromptAutoHidden = true;
    renderNativePlaybackPrompts();
  }, 8000);
};

const syncSkipPromptPlacement = showSkip => {
  const currentLift = Math.max(0, Number.parseFloat(
    skipPrompt.style.getPropertyValue("--skip-prompt-lift"),
  ) || 0);
  let targetLift = 0;
  // The title block is hidden under the end shelf (folded too): nothing to clear, and a hidden
  // block measures at the top of the page, which would send Skip there.
  if (showSkip && root.classList.contains("next-episode-showing") && state.controlsVisible &&
      (title.textContent || episode.textContent) && playbackMetadata.getClientRects().length > 0) {
    const rootTop = root.getBoundingClientRect().top;
    const metadataTop = playbackMetadata.getBoundingClientRect().top - rootTop;
    const promptBottom = skipPrompt.offsetTop + skipPrompt.offsetHeight + currentLift;
    const requiredLift = Math.max(0, Math.ceil(promptBottom - metadataTop + 14));
    const availableLift = Math.max(0, skipPrompt.offsetTop + currentLift - 12);
    targetLift = Math.min(requiredLift, availableLift);
  }

  window.clearTimeout(skipPromptLiftTimer);
  const animateDown = showSkip && targetLift < currentLift;
  skipPrompt.classList.toggle("lift-down", animateDown);
  skipPrompt.style.setProperty("--skip-prompt-lift", `${targetLift}px`);
  if (animateDown) {
    skipPromptLiftTimer = window.setTimeout(() => {
      skipPromptLiftTimer = 0;
      skipPrompt.classList.remove("lift-down");
    }, 240);
  }
};

const movieRecommendationPrevious = document.getElementById("movieRecommendationPrevious");
const movieRecommendationNext = document.getElementById("movieRecommendationNext");
let movieRecommendationSession = "";
let movieRecommendationDismissedLocally = false;
// The chevron's choice, shown at once until the app's state agrees (null: follow the app).
let movieRecommendationCollapsedLocally = null;

const syncMovieRecommendationScroll = () => {
  const { scrollLeft, scrollWidth, clientWidth } = movieRecommendationItems;
  movieRecommendationPrevious.hidden = scrollLeft <= 1;
  movieRecommendationNext.hidden = scrollLeft + clientWidth >= scrollWidth - 1;
  if (document.activeElement === movieRecommendationPrevious && movieRecommendationPrevious.hidden ||
      document.activeElement === movieRecommendationNext && movieRecommendationNext.hidden) {
    const items = movieRecommendationItems.children;
    (scrollLeft <= 1 ? items[0] : items[items.length - 1])?.focus({ preventScroll: true });
  }
};

const scrollMovieRecommendations = direction => {
  movieRecommendationItems.scrollBy({
    left: direction * movieRecommendationItems.clientWidth * .8,
    behavior: prefersReducedMotion ? "instant" : "smooth",
  });
};

movieRecommendationPrevious.addEventListener("click", () => scrollMovieRecommendations(-1));
movieRecommendationNext.addEventListener("click", () => scrollMovieRecommendations(1));
movieRecommendationItems.addEventListener("scroll", syncMovieRecommendationScroll);
new ResizeObserver(syncMovieRecommendationScroll).observe(movieRecommendationItems);
movieRecommendationCard.addEventListener("wheel", event => {
  event.stopPropagation();
  if (Math.abs(event.deltaX) >= Math.abs(event.deltaY)) return;
  event.preventDefault();
  const unit = event.deltaMode === 1 ? 16 : event.deltaMode === 2 ? movieRecommendationItems.clientWidth : 1;
  movieRecommendationItems.scrollLeft += event.deltaY * unit;
}, { passive: false });
let movieRecommendationListKey = "";


const movieRecommendationsCollapsed = () =>
  movieRecommendationCollapsedLocally ?? Boolean(state.movieRecommendationCollapsed);

// The shelf folds down to its header instead of closing, so the chevron can always bring it back.
const setMovieRecommendationsCollapsed = collapsed => {
  movieRecommendationCollapsedLocally = collapsed;
  send(`collapseMovieRecommendations:${state.movieRecommendationSessionKey}`, collapsed ? 1 : 0);
  renderMovieRecommendations();
  if (collapsed) focusShortcutRoot();
};

const renderMovieRecommendations = () => {
  const stage = Number(state.movieRecommendationStage) || 0;
  if (state.movieRecommendationSessionKey !== movieRecommendationSession || stage === 0) {
    movieRecommendationDismissedLocally = false;
    movieRecommendationCollapsedLocally = null;
    if (state.movieRecommendationSessionKey !== movieRecommendationSession) {
      movieRecommendationItems.scrollLeft = 0;
    }
    movieRecommendationSession = state.movieRecommendationSessionKey;
  }
  const items = state.movieRecommendationItems || [];
  const listKey = JSON.stringify(items);
  if (listKey !== movieRecommendationListKey) {
    const focusedKey = document.activeElement?.dataset?.recommendationKey;
    movieRecommendationListKey = listKey;
    movieRecommendationItems.replaceChildren();
    items.forEach(item => {
      const button = document.createElement("button");
      button.type = "button";
      button.className = "movie-recommendation-item";
      button.dataset.recommendationKey = item.actionKey;
      button.setAttribute("aria-label", item.title);
      const image = document.createElement("img");
      image.alt = "";
      image.loading = "lazy";
      setImageSource(image, item.poster);
      image.addEventListener("error", () => image.removeAttribute("src"), { once: true });
      button.title = item.title;
      button.append(image);
      button.addEventListener("click", event => {
        event.stopPropagation();
        send(`openMovieRecommendation:${item.actionKey}`);
      });
      movieRecommendationItems.append(button);
      if (focusedKey === item.actionKey) button.focus({ preventScroll: true });
    });
    if (focusedKey && !movieRecommendationItems.contains(document.activeElement)) focusShortcutRoot();
  }
  movieRecommendationLabel.textContent = t("player_ui_up_next_for_you", "Up next for you");
  movieRecommendationEyebrow.textContent = state.movieRecommendationLabel || "More like this";
  if (movieRecommendationCollapsedLocally === Boolean(state.movieRecommendationCollapsed)) {
    movieRecommendationCollapsedLocally = null;
  }
  const collapsed = movieRecommendationsCollapsed();
  const toggleLabel = collapsed
    ? t("player_ui_expand_recommendations", "Expand recommendations")
    : t("player_ui_collapse_recommendations", "Collapse recommendations");
  movieRecommendationToggle.setAttribute("aria-label", toggleLabel);
  movieRecommendationToggle.setAttribute("aria-expanded", collapsed ? "false" : "true");
  movieRecommendationToggle.title = toggleLabel;
  const visible = stage > 0 && items.length > 0 && !state.isInPip && !state.lineupsActive &&
    !activeModal && !playbackErrorText() && !isOpeningOverlayActive() &&
    !state.movieRecommendationDismissed && !movieRecommendationDismissedLocally;
  if (!visible && movieRecommendationCard.contains(document.activeElement)) focusShortcutRoot();
  movieRecommendationCard.inert = !visible;
  movieRecommendationCard.setAttribute("aria-hidden", visible ? "false" : "true");
  if (collapsed && movieRecommendationRow.contains(document.activeElement)) movieRecommendationToggle.focus({ preventScroll: true });
  movieRecommendationRow.inert = collapsed;
  movieRecommendationCard.classList.toggle("visible", visible);
  movieRecommendationCard.classList.toggle("collapsed", collapsed);
  root.classList.toggle("recommendations-open", visible);
  root.classList.toggle("recommendations-collapsed", visible && collapsed);
  if (visible) syncMovieRecommendationScroll();
};

movieRecommendationCard.addEventListener("click", event => {
  event.stopPropagation();
  const button = event.target.closest("button");
  if (button === movieRecommendationToggle) {
    setMovieRecommendationsCollapsed(!movieRecommendationsCollapsed());
  } else if (!button && movieRecommendationsCollapsed()) {
    setMovieRecommendationsCollapsed(false);
  }
});
movieRecommendationCard.addEventListener("keydown", event => {
  if (event.key === "ArrowLeft" || event.key === "ArrowRight") {
    event.preventDefault();
    event.stopPropagation();
    const poster = event.target.closest(".movie-recommendation-item");
    if (poster) {
      const adjacent = event.key === "ArrowLeft" ? poster.previousElementSibling : poster.nextElementSibling;
      adjacent?.focus();
    } else {
      scrollMovieRecommendations(event.key === "ArrowLeft" ? -1 : 1);
    }
  } else if (event.key === "Enter" || event.code === "Space") {
    event.stopPropagation();
  }
});
movieRecommendationCard.addEventListener("keyup", event => {
  if (event.key === "Enter" || event.code === "Space") event.stopPropagation();
});

const renderNativePlaybackPrompts = () => {
  const nextSkipKey = [
    state.skipPromptStartMs || 0,
    state.skipPromptEndMs || 0,
    state.skipPromptLabel || "",
  ].join(":");
  if (
    nextSkipKey !== skipPromptKey ||
    !state.skipPromptVisible ||
    (skipPromptWasDismissed && !state.skipPromptDismissed)
  ) {
    skipPromptKey = nextSkipKey;
    resetSkipPromptAutoHide();
  }
  skipPromptWasDismissed = Boolean(state.skipPromptDismissed);

  const shouldShowSkip = Boolean(state.skipPromptVisible && (!state.skipPromptDismissed || state.controlsVisible));
  const showSkip = Boolean(shouldShowSkip && (!skipPromptAutoHidden || state.controlsVisible));
  const showSkipProgress = Boolean(showSkip && !state.controlsVisible && !skipPromptAutoHidden && !state.skipPromptDismissed);
  // While it fades out the app sends no label any more: keep the last one instead of a bare "Skip".
  if (showSkip && state.skipPromptLabel) {
    skipPromptLabel.textContent = state.skipPromptLabel;
    skipPrompt.setAttribute("aria-label", state.skipPromptLabel);
  }
  skipPrompt.setAttribute("aria-hidden", showSkip ? "false" : "true");
  skipPrompt.classList.toggle("visible", showSkip);
  skipPrompt.classList.toggle("show-progress", showSkipProgress);
  syncSkipPromptPlacement(showSkip);
  if (showSkipProgress) {
    startSkipPromptAutoHide();
  } else if (!showSkip || state.controlsVisible || state.skipPromptDismissed) {
    window.clearTimeout(skipPromptAutoHideTimer);
    skipPromptAutoHideTimer = 0;
    skipPromptAutoHideActive = false;
  }

  // Hide keeps the card away for this episode (Player design: "Up next").
  const nextEpisodeKey = String(state.nextEpisodeTitle || "");
  if (nextEpisodeHiddenFor && nextEpisodeHiddenFor !== nextEpisodeKey) nextEpisodeHiddenFor = "";
  const showNextEpisode = Boolean(state.nextEpisodeVisible) && nextEpisodeHiddenFor !== nextEpisodeKey;
  root.classList.toggle("next-episode-showing", showNextEpisode);
  syncNextEpisodeCountdown(showNextEpisode ? Number(moments().nextEpisodeCountdown) || 0 : 0);
  nextEpisodePlay.disabled = !state.nextEpisodePlayable;
  const nextThumbUrl = setImageSource(nextEpisodeThumb, state.nextEpisodeThumbnail);
  const blurNextThumb = Boolean(nextThumbUrl) && Boolean(state.nextEpisodeThumbnailBlurred);
  nextEpisodeHeader.textContent = state.nextEpisodeHeaderLabel || "Next episode";
  nextEpisodeTitle.textContent = state.nextEpisodeTitle || "";
  nextEpisodeStatus.textContent = state.nextEpisodeStatus || "";
  nextEpisodeStatus.hidden = !state.nextEpisodeStatus;
  nextEpisodeAction.textContent = state.nextEpisodeActionLabel || "Play";
  nextEpisodeCard.setAttribute("aria-hidden", showNextEpisode ? "false" : "true");
  nextEpisodeCard.classList.toggle("visible", showNextEpisode);
  nextEpisodeCard.classList.toggle("playable", Boolean(state.nextEpisodePlayable));
  nextEpisodeCard.classList.toggle("has-thumb", Boolean(nextThumbUrl));
  nextEpisodeCard.classList.toggle("blur-thumb", blurNextThumb);
};

let nextEpisodeHiddenFor = "";

// The app sends the whole seconds left (3, 2, 1, then 0). The ring starts filling at the first
// one and runs smoothly to full over the time left, so later ticks don't restart it.
let nextEpisodeCountdownRunning = false;
const syncNextEpisodeCountdown = secondsLeft => {
  const arc = document.getElementById("nextEpisodeCountdownArc");
  const counting = secondsLeft > 0;
  nextEpisodeCard.classList.toggle("counting-down", counting);
  if (!arc || counting === nextEpisodeCountdownRunning) return;
  nextEpisodeCountdownRunning = counting;
  if (!counting) {
    // Freeze the arc where it is and let it fade out with the class.
    const offset = getComputedStyle(arc).strokeDashoffset;
    arc.style.transition = "opacity .2s ease";
    arc.style.strokeDashoffset = offset;
    return;
  }
  arc.style.transition = "none";
  arc.style.strokeDashoffset = "1";
  void arc.getBoundingClientRect();
  arc.style.transition = `stroke-dashoffset ${secondsLeft}s linear, opacity .2s ease`;
  arc.style.strokeDashoffset = "0";
};

const isOpeningOverlayActive = () =>
  Boolean(openingHeld || (!openingDoneForLoad && (!hasReceivedPlayerControls || state.showOpeningOverlay) && state.isLoading));

const isChromeInteractionTarget = target =>
  Boolean(target && target.closest && target.closest(chromeInteractionSelector));

// Query actual CSS hover as well: native WebView focus changes can clear the
// cached pointer flag even while the stationary pointer remains over the toolbar.
const isChromeHovered = () => Array.from(document.querySelectorAll(chromeInteractionSelector))
  .some(element => element.matches(":hover"));
const isInteractingWithChrome = () =>
  Boolean(isChromeHovered() || isChromePointerInside || isChromePointerDown || isChromeFocusInside);

const canAutoHideChrome = showOpening => Boolean(
  state.controlsVisible && !state.qualityBusy &&
  !state.isLoading &&
  !activeModal &&
  !isScrubbing &&
  !isInteractingWithChrome() &&
  !playbackErrorText() &&
  !showOpening,
);

const currentChromeAutoHideKey = showOpening => {
  if (!canAutoHideChrome(showOpening)) return "";
  return [
    chromeAutoHideActivity,
    state.controlsVisible ? "visible" : "hidden",
    state.isPlaying ? "playing" : "paused",
    state.isLoading ? "loading" : "ready",
    activeModal || "none",
    isScrubbing ? "scrubbing" : "idle",
    isInteractingWithChrome() ? "interacting" : "idle-controls",
    showOpening ? "opening" : "ready",
  ].join(":");
};

const clearChromeAutoHideTimer = () => {
  window.clearTimeout(chromeAutoHideTimer);
  chromeAutoHideTimer = 0;
  chromeAutoHideKey = "";
};

const shouldHideCursorForIdleChrome = () => Boolean(
  !playbackErrorText() &&
  !state.controlsVisible && !root.classList.contains("recommendations-open"),
);

const clearHiddenCursorTimer = () => {
  window.clearTimeout(hiddenCursorTimer);
  hiddenCursorTimer = 0;
};

const syncHiddenCursor = () => {
  if (!shouldHideCursorForIdleChrome()) {
    clearHiddenCursorTimer();
    hiddenCursorTemporarilyVisible = false;
    root.classList.remove("cursor-hidden");
    return;
  }
  root.classList.toggle("cursor-hidden", !hiddenCursorTemporarilyVisible);
};

const noteCursorActivity = () => {
  // Hidden controls cannot receive hover events (pointer-events:none). Reveal
  // from the player surface itself, including the first movement after re-entry.
  if (!state.controlsVisible && !playbackErrorText()) {
    state = { ...state, controlsVisible: true };
    chromeAutoHideActivity += 1;
    renderChrome();
    send("keepChromeVisible", 0);
  }
  if (!shouldHideCursorForIdleChrome()) {
    syncHiddenCursor();
    return;
  }

  const now = window.performance ? window.performance.now() : Date.now();
  hiddenCursorTemporarilyVisible = true;
  syncHiddenCursor();
  clearHiddenCursorTimer();
  hiddenCursorTimer = window.setTimeout(() => {
    hiddenCursorTimer = 0;
    hiddenCursorTemporarilyVisible = false;
    syncHiddenCursor();
  }, hiddenCursorHideDelayMs);

  if (now - cursorActivityLastSentAt >= cursorActivityThrottleMs) {
    cursorActivityLastSentAt = now;
    send("cursorActivity", 0);
  }
};

const hideChromeFromAutoTimer = () => {
  if (!canAutoHideChrome(isOpeningOverlayActive())) return;
  state = { ...state, controlsVisible: false };
  renderChrome();
  send("hideChrome", 0);
};

const syncChromeAutoHideTimer = showOpening => {
  const key = currentChromeAutoHideKey(showOpening);
  if (!key) {
    clearChromeAutoHideTimer();
    return;
  }
  if (chromeAutoHideKey === key) return;

  window.clearTimeout(chromeAutoHideTimer);
  chromeAutoHideKey = key;
  chromeAutoHideTimer = window.setTimeout(() => {
    chromeAutoHideTimer = 0;
    if (currentChromeAutoHideKey(isOpeningOverlayActive()) !== key) return;
    chromeAutoHideKey = "";
    hideChromeFromAutoTimer();
  }, chromeAutoHideDelayMs);
};

const noteChromeActivity = (force = false) => {
  if (!state.controlsVisible) return;
  const now = window.performance ? window.performance.now() : Date.now();
  if (!force && now - chromeInteractionLastNotedAt < chromeActivityThrottleMs) {
    syncChromeAutoHideTimer(isOpeningOverlayActive());
    return;
  }
  chromeInteractionLastNotedAt = now;
  chromeAutoHideActivity += 1;
  syncChromeAutoHideTimer(isOpeningOverlayActive());
  send("keepChromeVisible", 0);
};

const updateChromePointerInside = inside => {
  if (isChromePointerInside === inside) return;
  isChromePointerInside = inside;
  noteChromeActivity(true);
};

const finishChromePointerInteraction = event => {
  isChromePointerDown = false;
  if (event && event.type !== "pointercancel") {
    isChromePointerInside = isChromeInteractionTarget(event.target);
  } else {
    isChromePointerInside = false;
  }
  clearPressedButton();
  noteChromeActivity(true);
};

let bufferingSince = 0;
let bufferingRevealTimer = 0;

const renderChrome = () => {
  const durationMs = Math.max(0, Number(state.durationMs) || 0);
  const positionMs = isScrubbing ? scrubPositionMs : Math.max(0, Number(state.positionMs) || 0);
  const bufferedPositionMs = Math.max(0, Number(state.bufferedPositionMs) || 0);
  const isPlaying = Boolean(state.isPlaying);
  const showError = renderPlaybackError();
  root.classList.toggle("pip-mode", Boolean(state.isInPip));
  // In PiP the same button brings the video back, so it shows the design's Restore icon.
  const pipIcon = document.getElementById("pipIcon");
  if (pipIcon) setAttr(pipIcon, "href", state.isInPip ? "#icon-restore" : "#icon-pip");
  root.classList.toggle("lineups-mode", Boolean(state.lineupsActive));
  const lineupButton = document.querySelector('[data-command="lineups"]');
  if (lineupButton) {
    lineupButton.hidden = !state.lineupsAvailable;
    lineupButton.setAttribute("aria-pressed", String(Boolean(state.lineupsActive)));
  }
  if (!state.isInPip && isPipLocked) setPipLocked(false);
  root.classList.toggle("chrome-hidden", Boolean(showError || (!state.controlsVisible && !state.qualityBusy)));
  root.classList.toggle("modal-open", Boolean(activeModal));
  root.classList.toggle("popover-open", activeModal === "tvHandoff" || activeModal === "chapters");
  root.classList.toggle("side-open", activeModal === "sources" || activeModal === "episodes" || (activeModal === "subtitles" && tracksView === "style"));
  root.classList.toggle("style-panel-open", activeModal === "subtitles" && tracksView === "style");
  renderStreamInfoOverlay();
  root.classList.toggle("source-visible", Boolean(!showError && !isPlaying && !state.isLoading && (state.streamTitle || state.providerName)));
  syncHiddenCursor();
  const showOpening = renderOpeningOverlay(showError);
  if (state.pauseOverlayEnabled || showError) renderPauseMetadataOverlay(showOpening || showError);
  syncParentalGuide(showOpening || showError);

  setTextContent(title, state.title || "");
  setText(episode, state.episodeText);
  setText(streamTitle, state.streamTitle);
  setText(providerName, state.providerName);
  renderPlayerBadges();
  renderTitleBlock();
  root.classList.toggle("settings-open", activeModal === "settings");
  if ((!state.controlsVisible || activeModal) && controlTip.classList.contains("visible")) controlTip.classList.remove("visible");
  setAttr(settingsButton, "aria-expanded", activeModal === "settings" ? "true" : "false");
  setAttr(subtitlesButton, "aria-expanded", activeModal === "subtitles" ? "true" : "false");
  setTextContent(resizeLabel, state.resizeModeLabel || "Fit");
  setTextContent(speedLabel, state.playbackSpeedLabel || "1x");
  // The badge owns the session selection; decoded dimensions remain in the Quality panel.
  // A delayed snapshot from the outgoing renderer must not overwrite the committed tier.
  const currentQuality = Number(state.qualityRequestedHeight || state.qualityActualHeight) || 0;
  const qualityButton = settingsQualityRow;
  settingsButton.classList.toggle("quality-loading", !!state.qualityBusy);
  setAttr(settingsButton, "aria-busy", String(!!state.qualityBusy));
  qualityButton.setAttribute("aria-busy", String(!!state.qualityBusy));
  qualityButton.title = state.qualityBusy ? t("player_ui_loading_quality", "Loading %1$s", qualityName(Number(state.qualityRequestedHeight) || qualityLoadingTarget || currentQuality)) : t("player_ui_playback_quality", "Playback quality");
  document.getElementById("qualityIconText").textContent = state.qualityBusy ? qualityName(Number(state.qualityRequestedHeight) || qualityLoadingTarget || currentQuality) : currentQuality > 0 ? qualityName(currentQuality) : "HD";
  document.getElementById("qualityLabel").textContent = state.qualityBusy ? qualityName(Number(state.qualityRequestedHeight) || qualityLoadingTarget || currentQuality) : currentQuality > 0 ? qualityName(currentQuality) : (state.qualityLabel || "Quality");
  setTextContent(subtitlesLabel, state.subtitlesLabel || "Subs");
  setTextContent(nightModeLabel, state.nightModeLabel || "Night Mode");
  nightModeButton.setAttribute("aria-pressed", String(Boolean(state.nightModeActive)));
  setActionButtonLabel("nightMode", nightModeLabel.textContent);
  renderBrightness();
  if (window.nuvioRenderSleep) window.nuvioRenderSleep();
  // Settings rows reuse the panels' localized titles; a generic track label adds nothing as a value.
  setTextContent(document.getElementById("settingsQualityTitle"), state.qualityLabel || "Quality");
  setTextContent(document.getElementById("settingsSpeedTitle"), state.speedPanelTitle || "Playback Speed");
  setTextContent(document.getElementById("submitIntroRowLabel"), state.submitIntroLabel || "Submit Intro");
  setTextContent(sourcesLabel, state.sourcesLabel || "Sources");
  document.getElementById("tvHandoffButton").style.display = state.showTvHandoff ? "" : "none";
  document.getElementById("tvHandoffLabel").textContent = state.tvHandoffLabel || "Continue on TV";
  setAttr(document.getElementById("tvHandoffButton"), "aria-label", state.tvHandoffLabel || "Continue on TV");
  setActionButtonLabel("continueOnTv", state.tvHandoffLabel || "Continue on TV");
  setTextContent(episodesLabel, state.episodesLabel || "Episodes");
  setActionButtonLabel("resize", state.resizeModeLabel || "Fit");
  setActionButtonLabel("speed", state.playbackSpeedLabel || "1x");
  setActionButtonLabel("subtitles", subtitlesButton.dataset.tipLabel || "Audio & subtitles");
  setActionButtonLabel("audio", state.audioLabel || "Audio");
  setActionButtonLabel("sources", state.sourcesLabel || "Sources");
  setActionButtonLabel("episodes", state.episodesLabel || "Episodes");
  if (pipButton) {
    const pipLabel = String(state.pipLabel || "").trim();
    setAttr(pipButton, "aria-label", pipLabel);
    setAttr(pipButton, "title", pipLabel);
    pipButton.hidden = !pipLabel;
  }
  syncPipLockLabels();
  // Short stalls show nothing; the ring appears after 1 s (Player design: "Buffering").
  const wantsBuffering = Boolean(!showError && state.isLoading && !activeModal && !showOpening);
  if (wantsBuffering && !bufferingSince) {
    bufferingSince = Date.now();
    window.clearTimeout(bufferingRevealTimer);
    bufferingRevealTimer = window.setTimeout(() => renderChrome(), 1050);
  } else if (!wantsBuffering) {
    bufferingSince = 0;
    window.clearTimeout(bufferingRevealTimer);
  }
  const showBuffering = wantsBuffering && Date.now() - bufferingSince >= 1000;
  const bufferPercent = Number(bufferingInfo.percent);
  bufferingLabel.textContent = bufferPercent >= 0
    ? String(moments().bufferingPercentTemplate || "Buffering {percent} %").replace("{percent}", String(Math.round(bufferPercent)))
    : t("player_ui_buffering", "Buffering");
  const speedText = formatTransferSpeed(bufferingInfo.bytesPerSecond);
  // The speed line fades and collapses instead of popping; the last text stays while it fades out.
  if (speedText) bufferingDetail.textContent = speedText;
  bufferingDetail.classList.toggle("has-speed", Boolean(speedText));
  bufferingStatus.classList.toggle("visible", showBuffering);
  setAttr(bufferingStatus, "aria-hidden", showBuffering ? "false" : "true");
  bufferingLoadingIndicator.setActive(showBuffering);

  setVisible(submitIntroButton, Boolean(state.showSubmitIntro));
  setVisible(videoSettingsButton, Boolean(state.showVideoSettings));
  setVisible(sourcesButton, Boolean(state.showSources));
  setVisible(settingsQualityRow, Boolean(state.showSources));
  setTextContent(document.getElementById("settingsPictureTitle"), state.pictureLabel || "Picture");
  setVisible(episodesButton, Boolean(state.showEpisodes));
  const hasChapters = Array.isArray(state.chapters) && state.chapters.length > 0;
  setVisible(chaptersButton, hasChapters);
  setTextContent(chaptersLabel, state.chaptersLabel || "Chapters");
  setActionButtonLabel("chapters", state.chaptersLabel || "Chapters");
  setTextContent(streamInfoLabel, state.streamInfoLabel || "Stream info");
  setActionButtonLabel("streamInfo", state.streamInfoLabel || "Stream info");
  renderChapterMarks();
  renderChapterMask();
  if (!hasChapters && activeModal === "chapters") closePlayerModal(false);
  syncActionFocusState();

  const playPauseLabel = isPlaying ? state.pauseLabel : state.playLabel;
  if (toggle) {
    setAttr(toggle, "aria-label", playPauseLabel || (isPlaying ? "Pause" : "Play"));
  }
  if (toggleIcon) {
    setAttr(toggleIcon, "href", isPlaying ? "#icon-pause" : "#icon-play");
  }
  if (toggleLabel) {
    setTextContent(toggleLabel, playPauseLabel || (isPlaying ? "Pause" : "Play"));
  }
  if (nextEpisodeButton) {
    nextEpisodeButton.hidden = !state.nextEpisodePlayable;
    const nextLabel = state.nextEpisodeHeaderLabel || "Next episode";
    setAttr(nextEpisodeButton, "aria-label", nextLabel);
    setAttr(nextEpisodeButton, "title", nextLabel);
    if (nextEpisodeButtonLabel) nextEpisodeButtonLabel.textContent = nextLabel;
  }
  syncFullscreenButtons();
  setAttr(backButton, "aria-label", state.backLabel || "Back");
  setAttr(submitIntroButton, "aria-label", state.submitIntroLabel || "Submit Intro");
  setAttr(videoSettingsButton, "aria-label", state.videoSettingsLabel || "Video settings");
  setProgress(positionMs, durationMs, bufferedPositionMs);
  // Chrome updates can move the bar (chapter title, metadata rows).
  invalidateSeekGeometry();
  renderSeekPreview();
  syncSeekPreviewThumbnails();
  if (showError) {
    skipPrompt.classList.remove("visible", "show-progress");
    setAttr(skipPrompt, "aria-hidden", "true");
    nextEpisodeCard.classList.remove("visible");
    setAttr(nextEpisodeCard, "aria-hidden", "true");
  } else {
    renderNativePlaybackPrompts();
  }
  renderMovieRecommendations();
  renderPartyChrome();
  syncPartyChatDock();
  renderPartyFeed();
  syncChromeAutoHideTimer(showOpening);
};

const render = (modalOpened = false) => {
  applyStaticText();
  applyTheme();
  renderChrome();
  renderActiveModal(modalOpened);
  if (partyColumnOpen) renderPartyModal();
};

const focusShortcutRoot = () => {
  if (document.activeElement !== root) {
    root.focus({ preventScroll: true });
  }
};

const isTextEntryTarget = target => {
  const element = target && target.closest && target.closest("input, textarea, select, [contenteditable='true']");
  return Boolean(element && element.type !== "range");
};

const requestPlaybackState = (eventType, revealControls) => {
  const currentIsPlaying = pendingIsPlaying === null
    ? Boolean(state.isPlaying)
    : pendingIsPlaying;
  const nextIsPlaying = !currentIsPlaying;
  pendingIsPlaying = nextIsPlaying;
  state = {
    ...state,
    isPlaying: nextIsPlaying,
    controlsVisible: revealControls ? true : state.controlsVisible,
  };
  renderChrome();
  send(eventType, nextIsPlaying ? 1 : 0);

  window.clearTimeout(pendingPlaybackTimer);
  pendingPlaybackTimer = window.setTimeout(() => {
    pendingPlaybackTimer = 0;
    pendingIsPlaying = null;
    state = { ...state, isPlaying: lastNativeIsPlaying };
    renderChrome();
  }, 1500);
};

const isInteractiveControlTarget = target => Boolean(
  target && target.closest && target.closest("button, input, textarea, select, a, [contenteditable='true']"),
);
const shortcutCommandForEvent = event => {
  if (event.metaKey || event.ctrlKey || event.altKey) return "";
  const isShift = Boolean(event.shiftKey);
  switch (event.code) {
    case "KeyK":
      return "keyboardToggle";
    case "ArrowLeft":
    case "KeyJ":
      return isShift ? "keyboardFineSeekBack" : "keyboardSeekBack";
    case "ArrowRight":
    case "KeyL":
      return isShift ? "keyboardFineSeekForward" : "keyboardSeekForward";
    case "ArrowUp":
      return isShift ? "keyboardBrightnessUp" : "keyboardVolumeUp";
    case "ArrowDown":
      return isShift ? "keyboardBrightnessDown" : "keyboardVolumeDown";
    default:
      return "";
  }
};

const visibleActionButtons = () =>
  Array.from(document.querySelectorAll(".action-pill .action"))
    .filter(button => !button.hidden && !button.disabled && window.getComputedStyle(button).display !== "none");

const setFocusedActionButton = (button, { focus = true } = {}) => {
  if (!button || button.hidden || button.disabled) return false;
  visibleActionButtons().forEach(control => {
    if (control !== button) control.classList.remove("focused");
  });
  focusedActionCommand = button.dataset.command || "";
  button.classList.add("focused");
  if (focus) {
    button.focus({ preventScroll: true });
  }
  return true;
};

const ensureActionFocus = ({ focus = true } = {}) => {
  const controls = visibleActionButtons();
  if (!controls.length) {
    focusedActionCommand = "";
    return false;
  }
  const current = controls.find(button => button.classList.contains("focused"));
  const preferred = current ||
    controls.find(button => button.dataset.command === focusedActionCommand) ||
    controls[0];
  return setFocusedActionButton(preferred, { focus });
};

const syncActionFocusState = () => {
  const controls = visibleActionButtons();
  const visibleSet = new Set(controls);
  document.querySelectorAll(".action-pill .action.focused").forEach(button => {
    if (!visibleSet.has(button)) button.classList.remove("focused");
  });
  if (controls.some(button => button.classList.contains("focused"))) return;
  if (!focusedActionCommand) return;
  const preferred = controls.find(button => button.dataset.command === focusedActionCommand);
  if (preferred) {
    setFocusedActionButton(preferred, { focus: false });
  }
};

const moveActionFocus = delta => {
  const controls = visibleActionButtons();
  if (!controls.length) return false;
  const current = controls.find(button => button.classList.contains("focused"));
  const currentIndex = Math.max(0, current ? controls.indexOf(current) : 0);
  const nextIndex = Math.max(0, Math.min(controls.length - 1, currentIndex + delta));
  return setFocusedActionButton(controls[nextIndex], { focus: true });
};

const performActionCommand = command => {
  if (!command) return false;
  const button = visibleActionButtons().find(control => control.dataset.command === command);
  if (!button) return false;
  setFocusedActionButton(button, { focus: true });
  button.click();
  return true;
};

const actionShortcutCommandForEvent = event => {
  if (event.metaKey || event.ctrlKey || event.altKey) return "";
  switch (event.code) {
    case "KeyS":
      return "subtitles";
    case "KeyT":
      return "audio";
    case "KeyC":
      return "sources";
    case "KeyE":
      return "episodes";
    default:
      return "";
  }
};

const keepChromeVisibleFromKeyboard = () => {
  noteChromeActivity(true);
};

let fineSeekTimer = 0;
let fineSeekAccumulatedMs = 0;
let fineSeekDirection = null;
let partySeekTimer = 0;
const partySeekSettleMs = 300;

const finishPartySeek = () => {
  partySeekTimer = 0;
  isScrubbing = false;
  state.positionMs = scrubPositionMs;
  send("scrubFinish", scrubPositionMs);
  render();
};

const fineSeek = (isForward, stepMsOverride) => {
  const direction = isForward ? "forward" : "backward";
  const step = Math.max(500, Number(stepMsOverride) || 1000);
  const stepMs = isForward ? step : -step;

  if (fineSeekDirection === direction) {
    fineSeekAccumulatedMs += stepMs;
  } else {
    fineSeekDirection = direction;
    fineSeekAccumulatedMs = stepMs;
  }

  const partySeek = Boolean(partySeekTimer || currentParty().synced);
  const currentPosMs = Math.max(0, Number(partySeekTimer ? scrubPositionMs : state.positionMs) || 0);
  const durationMs = Math.max(0, Number(state.durationMs) || 0);
  const bufferedPositionMs = Math.max(0, Number(state.bufferedPositionMs) || 0);
  const targetPosMs = Math.max(0, durationMs > 0 ? Math.min(durationMs, currentPosMs + stepMs) : currentPosMs + stepMs);

  state.positionMs = targetPosMs;
  setProgress(targetPosMs, durationMs, bufferedPositionMs);

  const deltaSec = Math.round(fineSeekAccumulatedMs / 1000);
  const sign = deltaSec > 0 ? "+" : "";
  showPlayerToast(`${sign}${deltaSec}s`);

  if (partySeek) {
    isScrubbing = true;
    scrubPositionMs = targetPosMs;
    send("scrubChange", targetPosMs);
    window.clearTimeout(partySeekTimer);
    partySeekTimer = window.setTimeout(finishPartySeek, partySeekSettleMs);
  } else {
    send("scrubFinish", targetPosMs);
  }

  if (fineSeekTimer) {
    window.clearTimeout(fineSeekTimer);
  }
  fineSeekTimer = window.setTimeout(() => {
    fineSeekAccumulatedMs = 0;
    fineSeekDirection = null;
  }, 800);
};

// ---- Brightness: video only, 20 % to 150 %. Below 100 % the dim layer under the controls darkens
// the picture and its subtitles; above 100 % Kotlin lifts the picture through mpv's gamma.
const brightnessMin = 0.2;
const brightnessMax = 1.5;
const brightnessKeyStep = 0.1;
const brightnessWheelIntervalMs = 120;
let brightnessLevel = 1;
let brightnessPendingUntil = 0;
let brightnessWheelAt = 0;

const clampBrightness = level => {
  const value = Number(level);
  if (!Number.isFinite(value)) return 1;
  return Math.round(Math.min(brightnessMax, Math.max(brightnessMin, value)) * 100) / 100;
};

const brightnessPercentLabel = level => `${Math.round(clampBrightness(level) * 100)} %`;

const renderBrightness = () => {
  // While a change is on its way to Kotlin, an older echo must not move the slider back.
  if (Date.now() >= brightnessPendingUntil && typeof state.brightness === "number") {
    brightnessLevel = clampBrightness(state.brightness);
  }
  const percent = Math.round(brightnessLevel * 100);
  const label = state.brightnessLabel || "Brightness";
  if (videoDim) videoDim.style.opacity = String(Math.max(0, 1 - brightnessLevel));
  if (brightnessSlider && document.activeElement !== brightnessSlider) brightnessSlider.value = String(percent);
  if (brightnessSlider) {
    const position = (percent - brightnessMin * 100) / ((brightnessMax - brightnessMin) * 100) * 100;
    brightnessSlider.style.setProperty("--brightness-position", `${position}%`);
  }
  setTextContent(brightnessValue, `${percent} %`);
  setTextContent(settingsBrightnessTitle, label);
  if (settingsBrightnessRow) {
    settingsBrightnessRow.setAttribute("aria-label", label);
    settingsBrightnessRow.setAttribute("aria-valuenow", String(percent));
    settingsBrightnessRow.setAttribute("aria-valuetext", `${percent} %`);
  }
};

const setBrightness = (level, { toast = false } = {}) => {
  const next = clampBrightness(level);
  brightnessPendingUntil = Date.now() + 600;
  const changed = next !== brightnessLevel;
  brightnessLevel = next;
  renderBrightness();
  if (toast) showPlayerToast(`${state.brightnessLabel || "Brightness"} ${brightnessPercentLabel(next)}`, { icon: "icon-sun" });
  if (changed) send("setBrightness", next);
};

// Keys and the wheel move in 10 % steps, landing on whole tens.
const stepBrightness = (direction, options) => {
  const next = Math.round((brightnessLevel + direction * brightnessKeyStep) * 10) / 10;
  setBrightness(next, options);
};

const wheelBrightness = direction => {
  const now = Date.now();
  if (now - brightnessWheelAt < brightnessWheelIntervalMs) return;
  brightnessWheelAt = now;
  stepBrightness(direction, { toast: true });
};

const sendKeyboardVolume = delta => {
  const currentLevel = typeof state.volumeLevel === "number" && Number.isFinite(state.volumeLevel)
    ? state.volumeLevel
    : 1;
  if (delta > 0 && currentLevel >= standardMaxVolumeLevel) {
    showPlayerToast(volumeToastLabel(delta));
    return;
  }
  const adjustedLevel = currentLevel + (delta * volumeStepLevel);
  const nextLevel = delta > 0
    ? Math.min(standardMaxVolumeLevel, clampVolumeLevel(adjustedLevel))
    : clampVolumeLevel(adjustedLevel);
  state.volumeLevel = nextLevel;
  if (nextLevel > 0) {
    preMuteVolumeLevel = nextLevel;
  }
  syncVolumeControl();
  showPlayerToast(volumeToastLabel(delta));
  send("volumeChange", nextLevel);
};

const setChromeVisibleFromKeyboard = (visible, { focusAction = false } = {}) => {
  if (playbackErrorText()) return false;
  const nextVisible = Boolean(visible);
  if (state.controlsVisible !== nextVisible) {
    state = { ...state, controlsVisible: nextVisible };
    renderChrome();
    send(nextVisible ? "toggleChrome" : "hideChrome", 0);
  }
  if (nextVisible) {
    keepChromeVisibleFromKeyboard();
    if (focusAction) {
      ensureActionFocus({ focus: true });
    }
  } else {
    clearChromeAutoHideTimer();
    focusShortcutRoot();
  }
  return true;
};

const toggleChrome = () => {
  if (playbackErrorText()) return;
  const nextControlsVisible = !state.controlsVisible;
  if (nextControlsVisible) {
    chromeAutoHideActivity += 1;
  } else {
    clearChromeAutoHideTimer();
  }
  state = { ...state, controlsVisible: nextControlsVisible };
  renderChrome();
  send("toggleChrome", 0);
};

const clearPressedButton = () => {
  if (!pressedButton) return;
  pressedButton.classList.remove("is-pressed");
  pressedButton = null;
};

document.addEventListener("pointerdown", event => {
  if (event.button === 3) {
    showCommandToast("seekBack");
    send("seekBack", 0);
    return;
  } else if (event.button === 4) {
    showCommandToast("seekForward");
    send("seekForward", 0);
    return;
  }
  const interactingWithChrome = isChromeInteractionTarget(event.target);
  if (interactingWithChrome) {
    isChromePointerDown = true;
    isChromePointerInside = true;
    noteChromeActivity(true);
  }
  if (!isTextEntryTarget(event.target) && !isInteractiveControlTarget(event.target)) {
    focusShortcutRoot();
    if (!interactingWithChrome) {
      noteChromeActivity(true);
    }
  }
  const button = event.target.closest("button");
  if (!button || button.disabled) return;
  clearPressedButton();
  pressedButton = button;
  button.classList.add("is-pressed");
}, true);

document.addEventListener("pointermove", event => {
  noteCursorActivity();
  const inside = isChromeInteractionTarget(event.target);
  updateChromePointerInside(inside);
  if (inside) {
    noteChromeActivity();
  }
}, true);

document.addEventListener("pointerup", finishChromePointerInteraction, true);
document.addEventListener("pointercancel", finishChromePointerInteraction, true);
document.addEventListener("dragend", clearPressedButton, true);
document.addEventListener("pointerleave", () => {
  updateChromePointerInside(false);
}, true);
document.addEventListener("focusin", event => {
  isChromeFocusInside = isChromeInteractionTarget(event.target);
  const actionButton = event.target.closest && event.target.closest(".action-pill .action");
  if (actionButton) {
    setFocusedActionButton(actionButton, { focus: false });
  }
  if (isChromeFocusInside) {
    noteChromeActivity(true);
  }
}, true);
document.addEventListener("focusout", () => {
  window.setTimeout(() => {
    isChromeFocusInside = isChromeInteractionTarget(document.activeElement);
    noteChromeActivity(true);
  }, 0);
}, true);
window.addEventListener("blur", () => {
  isChromePointerInside = false;
  isChromePointerDown = false;
  isChromeFocusInside = false;
  clearPressedButton();
  syncChromeAutoHideTimer(isOpeningOverlayActive());
  clearSpeedBoostTimers();
  releaseFilterRowPointerCaptures();
  if (isHoldSpeedActive || isSpaceBoosting || isSpeedBoosting) {
    suppressNextRootClick = true;
    stopSpeedBoost();
  }
});

document.querySelectorAll("[data-command]").forEach(button => {
  button.addEventListener("click", event => {
    event.stopPropagation();
    if (button.closest(".action-pill")) {
      setFocusedActionButton(button, { focus: false });
    }
    noteChromeActivity(true);
    const command = button.dataset.command;
    if (command === "toggle") {
      if (event.detail !== 0 && suppressNextPointerToggleClick) {
        suppressNextPointerToggleClick = false;
        return;
      }
      requestPlaybackState("setPlaybackState", true);
      return;
    }
    if (command === "continueOnTv") {
      openPlayerModal("tvHandoff");
      send("continueOnTv", 0);
      return;
    }
    if (command === "audio") {
      openPlayerModal("audio");
      return;
    }
    if (command === "subtitles") {
      if (activeModal === "subtitles") closePlayerModal(true);
      else openPlayerModal("subtitles");
      return;
    }
    if (command === "sources") {
      sourceFilterId = "";
      openPlayerModal("sources");
      send("sources", 0);
      return;
    }
    if (command === "episodes") {
      episodeStreamFilterId = "";
      openPlayerModal("episodes");
      send("episodes", 0);
      return;
    }
    if (command === "chapters") {
      openPlayerModal("chapters");
      return;
    }
    if (command === "settings") {
      if (activeModal === "settings") {
        closePlayerModal(true);
      } else {
        resetSettingsPage();
        openPlayerModal("settings");
        focusSettingsRow(0, event.detail === 0);
      }
      return;
    }
    if (command === "streamInfo") {
      setStreamInfoOn(!streamInfoOn);
      return;
    }
    if (command === "submitIntro") {
      openPlayerModal("submitIntro");
      return;
    }
    if (command === "toggleFullscreen") {
      togglePlayerFullscreen();
      return;
    }
    showCommandToast(command);
    send(command, 0);
  });
});

toggle.addEventListener("pointerdown", event => {
  if (!event.isPrimary || event.button !== 0) return;
  suppressNextPointerToggleClick = true;
  requestPlaybackState("setPlaybackState", true);
});

openingOverlay.addEventListener("click", event => {
  event.stopPropagation();
  if (!event.target.closest("button,input")) {
    toggleChrome();
  }
});

modalElements.forEach(modal => {
  modal.addEventListener("click", event => {
    event.stopPropagation();
    if (event.target === modal) closePlayerModal(true);
  });
});

// Delay steps repeat while held (Player design: "hold to repeat"); keyboard presses step once.
const bindRepeatingStep = (button, step) => {
  let delayTimer = 0;
  let repeatTimer = 0;
  const stop = () => {
    window.clearTimeout(delayTimer);
    window.clearInterval(repeatTimer);
    delayTimer = 0;
    repeatTimer = 0;
  };
  button.addEventListener("pointerdown", event => {
    if (event.button !== 0 || button.disabled) return;
    event.stopPropagation();
    stop();
    step();
    delayTimer = window.setTimeout(() => {
      repeatTimer = window.setInterval(step, 90);
    }, 420);
  });
  ["pointerup", "pointerleave", "pointercancel", "blur"].forEach(type => button.addEventListener(type, stop));
  button.addEventListener("click", event => {
    event.stopPropagation();
    if (event.detail === 0) step();
  });
};
bindRepeatingStep(subtitleDelayMinus, () => send("subtitleDelayDelta", -100));
bindRepeatingStep(subtitleDelayPlus, () => send("subtitleDelayDelta", 100));
secondSubtitleRow.addEventListener("click", event => {
  event.stopPropagation();
  setSecondPickerOpen(true);
});

subtitleStyleOpen.addEventListener("click", event => {
  event.stopPropagation();
  setTracksView("style");
});
subtitleStyleBack.addEventListener("click", event => {
  event.stopPropagation();
  setTracksView("tracks");
});
subtitleStyleClose.addEventListener("click", event => {
  event.stopPropagation();
  closePlayerModal(true);
});
backgroundToggle.addEventListener("click", event => {
  event.stopPropagation();
  const style = state.subtitleStyle || {};
  const on = parseArgb(style.backgroundColor).alpha > 0;
  send("subtitleBackgroundOpacity", on ? 0 : 60);
});
subtitleDelayReset.addEventListener("click", event => {
  event.stopPropagation();
  send("subtitleDelayReset", 0);
});
autoSyncReload.addEventListener("click", event => {
  event.stopPropagation();
  send("subtitleAutoSyncReload", 0);
});
autoSyncCapture.addEventListener("click", event => {
  event.stopPropagation();
  if (autoSyncOpen) {
    setAutoSyncOpen(false);
    return;
  }
  setAutoSyncOpen(true);
  send("subtitleAutoSyncCapture", 0);
});
fontSizeMinus.addEventListener("click", event => {
  event.stopPropagation();
  send("subtitleFontSizeDelta", -2);
});
fontSizePlus.addEventListener("click", event => {
  event.stopPropagation();
  send("subtitleFontSizeDelta", 2);
});
outlineToggle.addEventListener("click", event => {
  event.stopPropagation();
  send("subtitleOutlineToggle", 0);
});
boldToggle.addEventListener("click", event => {
  event.stopPropagation();
  send("subtitleBoldToggle", 0);
});
bottomOffsetMinus.addEventListener("click", event => {
  event.stopPropagation();
  send("subtitleBottomOffsetDelta", -5);
});
bottomOffsetPlus.addEventListener("click", event => {
  event.stopPropagation();
  send("subtitleBottomOffsetDelta", 5);
});
textOpacityMinus.addEventListener("click", event => {
  event.stopPropagation();
  const style = state.subtitleStyle || {};
  const next = Math.max(0, Math.round((parseArgb(style.textColor).alpha / 255) * 100) - 5);
  send("subtitleTextOpacity", next);
});
textOpacityPlus.addEventListener("click", event => {
  event.stopPropagation();
  const style = state.subtitleStyle || {};
  const next = Math.min(100, Math.round((parseArgb(style.textColor).alpha / 255) * 100) + 5);
  send("subtitleTextOpacity", next);
});
backgroundOpacityMinus.addEventListener("click", event => {
  event.stopPropagation();
  const style = state.subtitleStyle || {};
  send("subtitleBackgroundOpacity", Math.max(0, Math.round((parseArgb(style.backgroundColor).alpha / 255) * 100) - 5));
});
backgroundOpacityPlus.addEventListener("click", event => {
  event.stopPropagation();
  const style = state.subtitleStyle || {};
  send("subtitleBackgroundOpacity", Math.min(100, Math.round((parseArgb(style.backgroundColor).alpha / 255) * 100) + 5));
});
subtitleFontRow.addEventListener("click", event => {
  event.stopPropagation();
  setFontPickerOpen(true);
});
subtitleFontDone.addEventListener("click", event => {
  event.stopPropagation();
  setFontPickerOpen(false);
});
subtitleFontImport.addEventListener("click", event => {
  event.stopPropagation();
  send("subtitleFontImport", 0);
});
subtitleFontModal.addEventListener("click", event => {
  event.stopPropagation();
  if (event.target === subtitleFontModal) setFontPickerOpen(false);
});
shadowToggle.addEventListener("click", event => {
  event.stopPropagation();
  send("subtitleShadowToggle", 0);
});
shadowOpacityMinus.addEventListener("click", event => {
  event.stopPropagation();
  send("subtitleShadowOpacityDelta", -5);
});
shadowOpacityPlus.addEventListener("click", event => {
  event.stopPropagation();
  send("subtitleShadowOpacityDelta", 5);
});
shadowSizeMinus.addEventListener("click", event => {
  event.stopPropagation();
  send("subtitleShadowSizeDelta", -1);
});
shadowSizePlus.addEventListener("click", event => {
  event.stopPropagation();
  send("subtitleShadowSizeDelta", 1);
});
subtitleStyleReset.addEventListener("click", event => {
  event.stopPropagation();
  send("subtitleStyleReset", 0);
});

sourceReloadButton.addEventListener("click", event => {
  event.stopPropagation();
  send("reloadSources", 0);
});
sourceCloseButton.addEventListener("click", event => {
  event.stopPropagation();
  closePlayerModal();
});
// PiP Close pauses and brings the video back to the main window (Player design: "Picture in picture").
pipCloseButton.addEventListener("click", event => {
  event.stopPropagation();
  const playing = pendingIsPlaying === null ? Boolean(state.isPlaying) : pendingIsPlaying;
  if (playing) requestPlaybackState("setPlaybackState", false);
  send("pictureInPicture", 0);
});
tvHandoffSend.addEventListener("click", event => {
  event.stopPropagation();
  if (tvHandoffPickedIndex >= 0) send("selectHandoffTv", tvHandoffPickedIndex);
});
tvHandoffResume.addEventListener("click", event => {
  event.stopPropagation();
  send("resumeTvHandoff", 0);
  closePlayerModal();
});
sourceList.addEventListener("scroll", () => {
  if (activeModal === "sources") {
    requestSourceVirtualRender();
  }
}, { passive: true });

episodesCloseButton.addEventListener("click", event => {
  event.stopPropagation();
  closePlayerModal();
});
episodeStreamsCloseButton.addEventListener("click", event => {
  event.stopPropagation();
  closePlayerModal();
});
episodeBackButton.addEventListener("click", event => {
  event.stopPropagation();
  episodeStreamFilterId = "";
  currentEpisodeStreamItems = [];
  send("backToEpisodes", 0);
});
episodeReloadButton.addEventListener("click", event => {
  event.stopPropagation();
  currentEpisodeStreamItems = [];
  send("reloadEpisodeStreams", 0);
});

const updateSubmitSegment = segment => {
  submitIntroDraft.segmentType = segment;
  submitIntroDraft.status = "";
  renderSubmitIntroModal();
};

[segmentIntroButton, segmentRecapButton, segmentOutroButton].forEach(button => {
  button.addEventListener("click", event => {
    event.stopPropagation();
    updateSubmitSegment(button.dataset.segment || "intro");
  });
});

const currentTimeText = () => formatTime(isScrubbing ? scrubPositionMs : state.positionMs);

captureStartButton.addEventListener("click", event => {
  event.stopPropagation();
  submitIntroDraft.startTime = currentTimeText();
  submitIntroDraft.status = "";
  renderSubmitIntroModal();
});
captureEndButton.addEventListener("click", event => {
  event.stopPropagation();
  submitIntroDraft.endTime = currentTimeText();
  submitIntroDraft.status = "";
  renderSubmitIntroModal();
});

submitIntroStartInput.addEventListener("input", () => {
  submitIntroDraft.startTime = submitIntroStartInput.value;
});

submitIntroEndInput.addEventListener("input", () => {
  submitIntroDraft.endTime = submitIntroEndInput.value;
});

submitIntroCloseButton.addEventListener("click", event => {
  event.stopPropagation();
  closePlayerModal();
});
submitIntroCancelButton.addEventListener("click", event => {
  event.stopPropagation();
  closePlayerModal();
});

const parseIntroTime = raw => {
  const value = String(raw || "").trim();
  if (!value) return null;
  const separator = value.includes(":") ? ":" : (value.includes(".") ? "." : "");
  if (separator) {
    const parts = value.split(separator);
    if (parts.length !== 2) return null;
    const minutes = Number(parts[0]);
    const seconds = Number(parts[1]);
    if (!Number.isFinite(minutes) || !Number.isFinite(seconds) || seconds < 0 || seconds >= 60) return null;
    return minutes * 60 + seconds;
  }
  const seconds = Number(value);
  return Number.isFinite(seconds) && seconds >= 0 ? seconds : null;
};

submitIntroSubmitButton.addEventListener("click", event => {
  event.stopPropagation();
  submitIntroDraft.startTime = submitIntroStartInput.value;
  submitIntroDraft.endTime = submitIntroEndInput.value;
  const start = parseIntroTime(submitIntroDraft.startTime);
  const end = parseIntroTime(submitIntroDraft.endTime);
  if (start == null || end == null || end <= start) {
    submitIntroDraft.status = t("player_ui_check_intro_times", "Check the start and end times.");
    renderSubmitIntroModal();
    return;
  }
  const segmentIndex = submitIntroDraft.segmentType === "recap" ? 1 : (submitIntroDraft.segmentType === "outro" ? 2 : 0);
  submitIntroDraft.status = "";
  send("submitIntroSegment", segmentIndex);
  send("submitIntroStart", start);
  send("submitIntroEnd", end);
  send("submitIntroCommit", 0);
});

const cancelP2pConsent = () => {
  send("cancelP2pForPlayerControls", 0);
  closePlayerModal();
};

p2pConsentCloseButton.addEventListener("click", event => {
  event.stopPropagation();
  cancelP2pConsent();
});
p2pConsentCancelButton.addEventListener("click", event => {
  event.stopPropagation();
  cancelP2pConsent();
});
p2pConsentEnableButton.addEventListener("click", event => {
  event.stopPropagation();
  send("enableP2pForPlayerControls", 0);
});

skipPrompt.addEventListener("click", event => {
  event.stopPropagation();
  send("skipInterval", 0);
});

// The still and its play ring are the card's main action, like Play now. Hide has its own handler.
nextEpisodeCard.addEventListener("click", event => {
  event.stopPropagation();
  if (event.target.closest("#nextEpisodeHide")) return;
  if (state.nextEpisodePlayable) send("playNextEpisode", 0);
});
nextEpisodePlay.addEventListener("click", event => {
  event.stopPropagation();
  if (state.nextEpisodePlayable) send("playNextEpisode", 0);
});
playbackErrorTryNext.addEventListener("click", event => {
  event.stopPropagation();
  const index = Number(playbackErrorTryNext.dataset.index);
  if (Number.isInteger(index) && index >= 0) send("tryNextSource", index);
});
playbackErrorRetry.addEventListener("click", event => {
  event.stopPropagation();
  send("retryPlayback", 0);
});
nextEpisodeHide.addEventListener("click", event => {
  event.stopPropagation();
  nextEpisodeHiddenFor = String(state.nextEpisodeTitle || "");
  renderNativePlaybackPrompts();
});

seek.addEventListener("input", () => {
  noteChromeActivity();
  isScrubbing = true;
  scrubPositionMs = rangePositionMs();
  setProgress(scrubPositionMs, state.durationMs, state.bufferedPositionMs);
  renderSeekPreview();
  send("scrubChange", scrubPositionMs);
});

seek.addEventListener("change", () => {
  noteChromeActivity();
  scrubPositionMs = rangePositionMs();
  isScrubbing = false;
  seekPointerActive = false;
  if (!seek.matches(":hover")) seekHoverFraction = null;
  send("scrubFinish", scrubPositionMs);
  state.positionMs = scrubPositionMs;
  render();
});

const updateSeekHover = event => {
  seekHoverFraction = seekFractionFromClientX(event.clientX);
  renderSeekPreview();
};
seek.addEventListener("pointerenter", event => {
  invalidateSeekGeometry();
  updateSeekHover(event);
});
seek.addEventListener("pointermove", updateSeekHover);
seek.addEventListener("pointerdown", event => {
  seekPointerActive = true;
  updateSeekHover(event);
});
seek.addEventListener("pointerleave", () => {
  seekHoverFraction = null;
  renderSeekPreview();
});
const endSeekPointer = () => {
  if (!seekPointerActive) return;
  seekPointerActive = false;
  // WKWebView does not capture the pointer to the range input, so a drag
  // released over the video sends `click` to #playerRoot, which would toggle
  // playback. The press belonged to the seek bar: swallow that one click.
  setSuppressNextRootClick();
  renderSeekPreview();
};
document.addEventListener("pointerup", endSeekPointer, true);
document.addEventListener("pointercancel", endSeekPointer, true);

volumeSlider.addEventListener("input", event => {
  if (event && !event.isTrusted) return;
  noteChromeActivity();
  const percent = Math.max(0, Math.min(maxVolumeLevel * 100, Number(volumeSlider.value) || 0));
  const nextLevel = percent / 100;
  state.volumeLevel = nextLevel;
  if (nextLevel > 0) {
    preMuteVolumeLevel = nextLevel;
  }
  syncVolumeControl();
  showPlayerToast(volumeToastLabel());
  send("volumeChange", nextLevel);
});

let preMuteVolumeLevel = 1.0;
let subtitlesHidden = false;

function showHiddenSubtitles() {
  if (!subtitlesHidden) return;
  subtitlesHidden = false;
  send("subtitleVisibility", 1);
  renderSecondSubtitleLine();
}

// The second subtitle's text, pushed by Kotlin while one is on (window.playerSecondSubtitle).
let secondSubtitleCue = { text: "", mainLines: 0 };

// Draws the second subtitle above the main one, from the same mpv mapping as the style sample:
// 0.77 of the main size, in a quieter colour, rising with the main subtitle's line count.
function renderSecondSubtitleLine() {
  const second = state.secondSubtitle || {};
  const text = String(secondSubtitleCue.text || "");
  const on = Boolean(second.supported) && Boolean(secondOptionId()) && !subtitlesHidden && !state.isInPip;
  const visible = on && text.length > 0;
  secondSubtitleLine.classList.toggle("visible", visible);
  if (!visible) return;
  if (secondSubtitleText.textContent !== text) secondSubtitleText.textContent = text;
  const style = state.subtitleStyle || {};
  const scale = Math.max(1, window.innerHeight) / 720;
  const mainPx = Math.max(18, Math.min(96, (Number(style.fontSizeSp) || 18) * 3)) * scale;
  const subPos = Math.max(0, Math.min(150, 100 - (Number(style.bottomOffset) || 0) / 2));
  const mainOn = normalizeTracks(state.subtitleTracks).some(track => track.selected) || Boolean(state.useCustomSubtitles);
  // A fixed spot with room for a two-line main subtitle, so the second line never moves between
  // cues. Only a rarer three-line main cue lifts it.
  const mainLines = mainOn ? Math.max(2, Number(secondSubtitleCue.mainLines) || 0) : 0;
  const rise = mainLines * mainPx * 1.22 + (mainLines ? mainPx * 0.28 : 0);
  secondSubtitleLine.style.setProperty("--second-size", `${(mainPx * 0.77).toFixed(1)}px`);
  secondSubtitleLine.style.setProperty("--second-bottom", `calc(${(100 - Math.min(100, subPos)).toFixed(1)}% + ${(22 * scale + rise).toFixed(1)}px)`);
  secondSubtitleLine.style.setProperty("--second-scale", scale.toFixed(3));
}

window.playerSecondSubtitle = cue => {
  const next = {
    text: String((cue && cue.text) || ""),
    mainLines: Math.max(0, Number(cue && cue.mainLines) || 0),
  };
  if (next.text === secondSubtitleCue.text && next.mainLines === secondSubtitleCue.mainLines) return;
  secondSubtitleCue = next;
  renderSecondSubtitleLine();
};

window.addEventListener("resize", () => renderSecondSubtitleLine());

volumeButton.addEventListener("click", () => {
  noteChromeActivity();
  if (state.volumeLevel > 0) {
    preMuteVolumeLevel = state.volumeLevel;
    state.volumeLevel = 0;
  } else {
    state.volumeLevel = preMuteVolumeLevel > 0 ? preMuteVolumeLevel : 1.0;
  }
  syncVolumeControl();
  send("volumeChangeTemporary", state.volumeLevel);
});

timeLabel.addEventListener("click", () => {
  noteChromeActivity();
  timeLabelShowRemaining = !timeLabelShowRemaining;
  renderChrome();
});

const formatTransferSpeed = bytesPerSecond => {
  const value = Number(bytesPerSecond) || 0;
  if (value <= 0) return "";
  if (value >= 1e6) return `${(value / 1e6).toFixed(1)} MB/s`;
  return `${Math.max(1, Math.round(value / 1e3))} kB/s`;
};

window.playerBuffering = update => {
  const percent = Number(update && update.percent);
  const bytesPerSecond = Number(update && update.bytesPerSecond);
  const next = {
    percent: Number.isFinite(percent) ? percent : -1,
    bytesPerSecond: Number.isFinite(bytesPerSecond) ? bytesPerSecond : 0,
  };
  if (next.percent === bufferingInfo.percent && next.bytesPerSecond === bufferingInfo.bytesPerSecond) return;
  bufferingInfo = next;
  renderChrome();
};

window.playerUpdate = update => {
  const durationMs = Math.round((Number(update.duration) || 0) * 1000);
  const positionMs = Math.round((Number(update.position) || 0) * 1000);
  window.nuvioSleepPositionMs = positionMs;
  const bufferedPositionMs = Math.round((Number(update.bufferedPosition) || 0) * 1000);
  const reportedVolumeLevel = Number(update.volumeLevel);
  const volumeLevel = Number.isFinite(reportedVolumeLevel)
    ? clampVolumeLevel(reportedVolumeLevel)
    : state.volumeLevel;
  const audioTracks = normalizeTracks(update.audioTracks);
  const subtitleTracks = normalizeTracks(update.subtitleTracks);
  const audioTracksChanged = trackListSignature(audioTracks) !== trackListSignature(state.audioTracks);
  const subtitleTracksChanged = trackListSignature(subtitleTracks) !== trackListSignature(state.subtitleTracks);
  const nativeIsPlaying = !Boolean(update.paused);
  lastNativeIsPlaying = nativeIsPlaying;
  if (pendingIsPlaying !== null && nativeIsPlaying === pendingIsPlaying) {
    pendingIsPlaying = null;
    window.clearTimeout(pendingPlaybackTimer);
    pendingPlaybackTimer = 0;
  }
  const nextIsPlaying = pendingIsPlaying === null ? nativeIsPlaying : pendingIsPlaying;
  const nextIsLoading = Boolean(update.loading || update.isLoading);
  const nextStartHeld = Boolean(update.startHeld);
  const startHeldChanged = nextStartHeld !== nativeStartHeld;
  nativeStartHeld = nextStartHeld;
  nativeAudioStartLeadMs = Math.max(0, Number(update.audioStartLeadMs) || 0);
  if (!nativeStartHeld) {
    startPlaybackRequested = false;
    window.clearTimeout(startPlaybackTimer);
    startPlaybackTimer = 0;
  }
  if (!nextIsLoading) bufferingInfo = { percent: -1, bytesPerSecond: 0 };
  const unchanged = state.durationMs === durationMs &&
    Math.floor(state.positionMs / 1000) === Math.floor(positionMs / 1000) &&
    Math.floor(state.bufferedPositionMs / 1000) === Math.floor(bufferedPositionMs / 1000) &&
    state.isPlaying === nextIsPlaying &&
    state.isLoading === nextIsLoading &&
    state.volumeLevel === volumeLevel &&
    !startHeldChanged &&
    !audioTracksChanged &&
    !subtitleTracksChanged;
  state = {
    ...state,
    durationMs,
    positionMs,
    bufferedPositionMs,
    isPlaying: nextIsPlaying,
    isLoading: nextIsLoading,
    volumeLevel,
    audioTracks,
    subtitleTracks,
  };
  if (!appliedRememberedVolume) {
    appliedRememberedVolume = true;
    syncVolumeControl();
  }
  if (typeof volumeLevel === "number" && volumeLevel > 0) {
    preMuteVolumeLevel = volumeLevel;
  }
  if (subtitleTracksChanged && activeModal === "subtitles") {
    const selected = selectedSubtitleOption(subtitleSelectionOptions());
    if (selected) {
      activeSubtitleLanguageKey = selected.languageKey;
      pendingSubtitleOptionId = selected.id;
    }
  }
  trackOpeningPlayback(positionMs, nextIsLoading, nextIsPlaying);
  if (unchanged && !(openingHeld && openingPlaybackConfirmed)) return;
  renderChrome();
  if (((audioTracksChanged || subtitleTracksChanged) && activeModal === "subtitles") ||
      (nativeIsPlaying && activeModal === "chapters")) {
    renderActiveModal();
  }
};

window.playerControls = nextState => {
  const previousCloseToken = Number(state.closeModalsToken) || 0;
  const previousSubmitIntroSuccessToken = Number(state.submitIntroSuccessToken) || 0;
  const previousNotificationToken = Number(state.notificationToken) || 0;
  const previousNightModeErrorToken = Number(state.nightModeErrorToken) || 0;
  const previousResizeLabel = state.resizeModeLabel || "";
  const previousSpeedLabel = state.playbackSpeedLabel || "";
  const previousEpisodeStreamsVisible = Boolean(state.episodeStreamsVisible);
  const previousSelectedSubtitleLanguageKey = state.selectedSubtitleLanguageKey || "__off__";
  const previousSelectedSubtitleOptionId = state.selectedSubtitleOptionId || "";
  const previousParty = state.party;
  const replayingParty = !hasReceivedPlayerControls;
  const currentPlaybackState = pendingIsPlaying === null
    ? state.isPlaying
    : pendingIsPlaying;
  const currentVolumeLevel = hasReceivedPlayerControls ? state.volumeLevel : undefined;
  state = {
    ...state,
    ...nextState,
    isPlaying: currentPlaybackState,
    volumeLevel: currentVolumeLevel ?? nextState.volumeLevel,
  };
  if (typeof state.volumeLevel === "number" && state.volumeLevel > 0) {
    preMuteVolumeLevel = state.volumeLevel;
  }
  hasReceivedPlayerControls = true;
  const closeToken = Number(state.closeModalsToken) || 0;
  const submitIntroSuccessToken = Number(state.submitIntroSuccessToken) || 0;
  if (closeToken !== previousCloseToken) {
    closePlayerModal();
  }
  if (submitIntroSuccessToken !== previousSubmitIntroSuccessToken) {
    submitIntroDraft.segmentType = "intro";
    submitIntroDraft.startTime = "00:00";
    submitIntroDraft.endTime = "00:00";
    submitIntroDraft.status = "";
  }
  const notificationToken = Number(state.notificationToken) || 0;
  if (notificationToken !== previousNotificationToken) {
    showPlayerToast(state.notificationMessage);
  }
  if ((Number(state.nightModeErrorToken) || 0) !== previousNightModeErrorToken) {
    showPlayerToast(state.nightModeErrorLabel, { icon: "icon-moon" });
  }
  if (!replayingParty) applyPartyControls(previousParty);
  if (state.showP2pConsent && activeModal !== "p2pConsent") {
    openPlayerModal("p2pConsent");
  } else if (!state.showP2pConsent && activeModal === "p2pConsent") {
    closePlayerModal();
  } else if (state.episodeStreamsVisible && !previousEpisodeStreamsVisible && activeModal !== "episodes") {
    openPlayerModal("episodes");
  }
  if (
    activeModal === "subtitles" &&
    ((state.selectedSubtitleLanguageKey || "__off__") !== previousSelectedSubtitleLanguageKey ||
      (state.selectedSubtitleOptionId || "") !== previousSelectedSubtitleOptionId)
  ) {
    resetSubtitleSelectionState();
  }
  const second = state.secondSubtitle || {};
  if (pendingSecondOptionId !== null && String(second.optionId || "") === pendingSecondOptionId) pendingSecondOptionId = null;
  if (!second.supported) secondPickerOpen = false;
  renderSecondSubtitleLine();
  const preventModalAutoScrolling = activeModal === "sources" || activeModal === "episodes";
  render(preventModalAutoScrolling);
  if (pendingSettingToastCommand === "resize" && (state.resizeModeLabel || "") !== previousResizeLabel) {
    pendingSettingToastCommand = "";
    showPlayerToast(settingToastLabel("resize"), { icon: "icon-aspect" });
  } else if (pendingSettingToastCommand === "speed" && (state.playbackSpeedLabel || "") !== previousSpeedLabel) {
    pendingSettingToastCommand = "";
    showPlayerToast(settingToastLabel("speed"), { icon: "icon-speed" });
  }
};


const isControlsSurfaceEvent = event => {
  if (activeModal) return true;
  if (event.target.closest("button, input, textarea, select, a, .action-pill, .volume-control, .modal-layer, .skip-prompt, .next-episode-card, .movie-recommendation-card")) {
    return true;
  }

  const seekEl = document.getElementById("seek");
  if (seekEl && event.clientY >= seekEl.getBoundingClientRect().top - 6) {
    return true;
  }

  // The redesign replaced .meta-row with #metaLine; a missing element used to throw here, which
  // stopped every click on the video from pausing or playing.
  const mediaInfo = [title, episode, document.getElementById("metaLine"), document.getElementById("titleLogo"), playerBadges, chapterTitle];

  const infoClick = mediaInfo.some(info => info && info.checkVisibility() && info.contains(event.target));
  if (infoClick) return true;

  const header = document.querySelector(".header");
  if (header && event.clientY <= header.getBoundingClientRect().bottom + 10) {
    return true;
  }

  return false;
};

let preSpeedBoostRate = null;
let isSpeedBoosting = false;
let speedBoostHoldTimer = null;
let isHoldSpeedActive = false;
let suppressNextRootClick = false;
let suppressClickTimer = null;

const setSuppressNextRootClick = () => {
  suppressNextRootClick = true;
  if (suppressClickTimer) {
    window.clearTimeout(suppressClickTimer);
  }
  suppressClickTimer = window.setTimeout(() => {
    suppressNextRootClick = false;
    suppressClickTimer = null;
  }, 250);
};

const clearSuppressNextRootClick = () => {
  suppressNextRootClick = false;
  if (suppressClickTimer) {
    window.clearTimeout(suppressClickTimer);
    suppressClickTimer = null;
  }
};

window.nuvioNativeViewportChanged = () => {
  root.classList.add("native-resizing");
};

window.nuvioNativeResizeEnded = () => {
  pipPointerDown = false;
  clearSuppressNextRootClick();
  root.classList.remove("native-resizing");
  if (document.body.style.cursor && document.body.style.cursor.includes("resize")) {
    document.body.style.cursor = "";
  }
};

let rootPointerStartX = 0;
let rootPointerStartY = 0;
let pipPointerStartX = 0;
let pipPointerStartY = 0;
let pipPointerDown = false;
let spaceHoldTimer = null;
let isSpaceBoosting = false;
let pausedBeforeSpeedBoosting = false;

const clearSpeedBoostHoldTimer = () => {
  if (speedBoostHoldTimer) {
    window.clearTimeout(speedBoostHoldTimer);
    speedBoostHoldTimer = null;
  }
}

const clearSpaceHoldTimer = () => {
  if (spaceHoldTimer) {
    window.clearTimeout(spaceHoldTimer);
    spaceHoldTimer = null;
  }
}

const clearSpeedBoostTimers = () => {
  clearSpeedBoostHoldTimer();
  clearSpaceHoldTimer();
}

const preventClickAndStopSpeedBoost = () => {
  if (isHoldSpeedActive) {
    suppressNextRootClick = true;
    isHoldSpeedActive = false;
    stopSpeedBoost();
  }
}

const clearSpaceHoldTimerAndStopSpeedBoost = () => {
  clearSpaceHoldTimer();
  if (isSpaceBoosting || isSpeedBoosting) {
    isSpaceBoosting = false;
    stopSpeedBoost();
    return true;
  }
  return false;
}

const normalizedSpeedBoost = () => {
  const speedValue = Number(state.holdToSpeedValue);
  return Number.isFinite(speedValue) ? Math.max(1.0, Math.min(4.0, speedValue)) : 2.0;
};

const formatSpeedBoostString = (speedValue) => {
  return Number.isSafeInteger(speedValue) ? speedValue.toPrecision(1) : speedValue;
};

const getCurrentPlaybackSpeed = () => {
  const currentSpeedStr = String(state.playbackSpeedLabel || "1x");
  return parseFloat(currentSpeedStr.replace("x", "")) || 1.0;
};

const canSpeedBoostStart = () => {
  return state.holdToSpeedEnabled && (getCurrentPlaybackSpeed() !== normalizedSpeedBoost());
};

const startSpeedBoost = () => {
  if (isSpeedBoosting) return;
  isSpeedBoosting = true;
  if (preSpeedBoostRate == null) preSpeedBoostRate = getCurrentPlaybackSpeed();
  if (!state.isPlaying) {
    pausedBeforeSpeedBoosting = true;
    requestPlaybackState("setPlaybackStateQuiet", false);
  }
  const speedBoostValue = normalizedSpeedBoost();
  showPlayerToast(`${formatSpeedBoostString(speedBoostValue)}x`, { icon: "icon-speed", persistent: true });
  send("setPlaybackSpeed", speedBoostValue);
};

const stopSpeedBoost = () => {
  clearSpeedBoostTimers();
  if (!isSpeedBoosting) return;
  isSpeedBoosting = false;
  isHoldSpeedActive = false;
  isSpaceBoosting = false;
  const restoreSpeed = preSpeedBoostRate != null ? preSpeedBoostRate : 1.0;
  preSpeedBoostRate = null;
  if (pausedBeforeSpeedBoosting) {
    pausedBeforeSpeedBoosting = false;
    requestPlaybackState("setPlaybackStateQuiet", false);
  }
  send("setPlaybackSpeed", restoreSpeed);
  hidePlayerToast();
};

root.addEventListener("contextmenu", event => {
  event.preventDefault();
});

root.addEventListener("pointerdown", event => {
  if (root.classList.contains("recommendations-open") || !canSpeedBoostStart() || state.isInPip || playbackErrorText() || isControlsSurfaceEvent(event)) return;
  if (event.button !== 0) return;

  rootPointerStartX = event.clientX;
  rootPointerStartY = event.clientY;
  isHoldSpeedActive = false;
  suppressNextRootClick = false;

  clearSpeedBoostHoldTimer();
  speedBoostHoldTimer = window.setTimeout(() => {
    isHoldSpeedActive = true;
    suppressNextRootClick = true;
    startSpeedBoost();
  }, 220);
});

const PIP_RESIZE_BORDER = 8;

const getPipEdgeHit = (clientX, clientY) => {
  if (!state.isInPip || isPipLocked) return null;
  const w = window.innerWidth;
  const h = window.innerHeight;
  if (w <= 0 || h <= 0) return null;
  const left = clientX < PIP_RESIZE_BORDER;
  const right = clientX >= w - PIP_RESIZE_BORDER;
  const top = clientY < PIP_RESIZE_BORDER;
  const bottom = clientY >= h - PIP_RESIZE_BORDER;

  if (top && left) return { hit: 13, cursor: "nwse-resize" };
  if (top && right) return { hit: 14, cursor: "nesw-resize" };
  if (bottom && left) return { hit: 16, cursor: "nesw-resize" };
  if (bottom && right) return { hit: 17, cursor: "nwse-resize" };
  if (left) return { hit: 10, cursor: "ew-resize" };
  if (right) return { hit: 11, cursor: "ew-resize" };
  if (top) return { hit: 12, cursor: "ns-resize" };
  if (bottom) return { hit: 15, cursor: "ns-resize" };
  return null;
};

window.addEventListener("pointermove", event => {
  if (speedBoostHoldTimer && !isHoldSpeedActive) {
    const dx = Math.abs(event.clientX - rootPointerStartX);
    const dy = Math.abs(event.clientY - rootPointerStartY);
    if (dx > 12 || dy > 12) clearSpeedBoostHoldTimer();
  }
  if (state.isInPip && !isPipLocked) {
    if (event.target && event.target.closest && event.target.closest("button, input, select, textarea, [data-command], a, #seek, .volume-control, .pip-lock-badge, .modal")) {
      if (document.body.style.cursor && document.body.style.cursor.includes("resize")) {
        document.body.style.cursor = "";
      }
    } else {
      const edge = getPipEdgeHit(event.clientX, event.clientY);
      if (edge) {
        document.body.style.cursor = edge.cursor;
      } else if (document.body.style.cursor && document.body.style.cursor.includes("resize")) {
        document.body.style.cursor = "";
      }
    }
  }
  if (pipPointerDown && state.isInPip) {
    const dx = Math.abs(event.clientX - pipPointerStartX);
    const dy = Math.abs(event.clientY - pipPointerStartY);
    if (dx > 6 || dy > 6) {
      pipPointerDown = false;
      setSuppressNextRootClick();
      if (event.target && event.target.releasePointerCapture) {
        try { event.target.releasePointerCapture(event.pointerId); } catch (_) {}
      }
      send("dragWindow", 0);
    }
  }
});

window.addEventListener("pointerup", () => {
  pipPointerDown = false;
  clearSpeedBoostHoldTimer();
  preventClickAndStopSpeedBoost();
});

window.addEventListener("pointercancel", () => {
  pipPointerDown = false;
  clearSuppressNextRootClick();
  clearSpeedBoostHoldTimer();
  preventClickAndStopSpeedBoost();
});

window.addEventListener("blur", () => {
  pipPointerDown = false;
  clearSuppressNextRootClick();
  if (document.body.style.cursor && document.body.style.cursor.includes("resize")) {
    document.body.style.cursor = "";
  }
});

root.addEventListener("click", event => {
  if (event.button !== 0) return;
  if (isPipLocked) return;
  if (suppressNextRootClick) {
    clearSuppressNextRootClick();
    window.clearTimeout(tapTimer);
    event.stopPropagation();
    event.preventDefault();
    return;
  }
  // A click on the picture folds the open shelf down. A folded one leaves clicks to the player.
  if (root.classList.contains("recommendations-open") && !movieRecommendationsCollapsed() &&
      !event.target.closest(chromeInteractionSelector)) {
    window.clearTimeout(tapTimer);
    setMovieRecommendationsCollapsed(true);
    return;
  }
  if (playbackErrorText() || isControlsSurfaceEvent(event)) return;
  window.clearTimeout(tapTimer);
  tapTimer = window.setTimeout(() => {
    requestPlaybackState("setPlaybackStateQuiet", false);
  }, 220);
});

root.addEventListener("pointerdown", event => {
  if (!state.isInPip || event.button !== 0) return;
  if (activeModal) return;

  if (event.target.closest("button, input, select, textarea, [data-command], a, #seek, .volume-control, .pip-lock-badge, .modal")) return;

  if (!isPipLocked) {
    const edge = getPipEdgeHit(event.clientX, event.clientY);
    if (edge) {
      event.preventDefault();
      event.stopPropagation();
      setSuppressNextRootClick();
      pipPointerDown = false;
      root.classList.add("native-resizing");
      if (event.target && event.target.releasePointerCapture) {
        try { event.target.releasePointerCapture(event.pointerId); } catch (_) {}
      }
      send("resizeWindow", edge.hit);
      return;
    }
  }

  pipPointerStartX = event.clientX;
  pipPointerStartY = event.clientY;
  pipPointerDown = true;
});

if (pipLockButton) {
  pipLockButton.addEventListener("click", () => {
    setPipLocked(!isPipLocked);
  });
}

if (pipLockBadge) {
  pipLockBadge.addEventListener("click", event => {
    event.stopPropagation();
    setPipLocked(false);
  });
}


root.addEventListener("dblclick", event => {
  if (event.button !== 0) return;
  if (isPipLocked) return;
  if (playbackErrorText() || isControlsSurfaceEvent(event)) return;
  event.preventDefault();
  window.clearTimeout(tapTimer);
  if (state.isInPip) {
    send("pictureInPicture", 0);
    return;
  }
  togglePlayerFullscreen();
});

root.addEventListener("wheel", event => {
  if (playbackErrorText() || activeModal) return;
  const isProgressTarget = Boolean(event.target.closest("#seek, .time-row, .time-pill, .scrub"));
  const delta = event.deltaY !== 0 ? Math.sign(event.deltaY) * -1 : Math.sign(event.deltaX);
  if (delta === 0) return;
  event.preventDefault();
  noteChromeActivity();
  // Shift + scroll: left half of the picture changes brightness, right half fine-seeks.
  if (event.shiftKey && !isProgressTarget && event.clientX < window.innerWidth / 2) {
    wheelBrightness(delta);
    return;
  }
  if (isProgressTarget || event.shiftKey) {
    fineSeek(delta > 0, 5000);
    return;
  }
  sendKeyboardVolume(delta);
}, { passive: false });

document.addEventListener("keyup", event => {
  if (event.key === "Alt" || event.key === "Control" || event.key === "Meta" || event.metaKey || event.ctrlKey || event.altKey) {
    clearSpaceHoldTimerAndStopSpeedBoost();
    return;
  }
  if (event.code === "Space") {
    if (clearSpaceHoldTimerAndStopSpeedBoost()) return;
    if (event.metaKey || event.ctrlKey || event.altKey) return;
    if (activeModal || isTextEntryTarget(event.target)) return;
    event.preventDefault();
    focusShortcutRoot();
    noteChromeActivity();
    requestPlaybackState("setPlaybackStateQuiet", false);
  }
});

// PiP Tab order (NUVIO-BUG-33). macOS WKWebView tabs only between form fields by default, so in
// PiP Tab skipped Lock, Restore, Close and the transport and landed on the seek bar (or a hidden
// input further down, which scrolled the overlay). PiP cycles through its visible controls in
// the order they appear: top-left Lock, Restore and Close, back 10 / Play / forward 10, the bar.
const PIP_TAB_ORDER = [
  "#pipLockButton",
  "#pipButton",
  "#pipCloseButton",
  ".action-pill.transport [data-command=\"seekBack\"]",
  "#toggle",
  ".action-pill.transport [data-command=\"seekForward\"]",
  "#seek",
  "#timeLabel"
];

const isTabbable = element => Boolean(element) && !element.disabled && !element.hidden &&
  element.getClientRects().length > 0 && getComputedStyle(element).visibility !== "hidden";

const pipTabTargets = () => (isPipLocked ? [pipLockBadge] : PIP_TAB_ORDER.map(selector => document.querySelector(selector)))
  .filter(isTabbable);

const movePipTabFocus = backwards => {
  const targets = pipTabTargets();
  if (!targets.length) return false;
  const index = targets.indexOf(document.activeElement);
  const next = index < 0
    ? (backwards ? targets.length - 1 : 0)
    : (index + (backwards ? -1 : 1) + targets.length) % targets.length;
  targets[next].focus({ preventScroll: true });
  // WebKit does not match :focus-visible for focus moved by script, so the ring had no trigger
  // in the real PiP window (it showed in Chromium). The class draws the same ring; it goes on blur.
  document.querySelectorAll(".pip-key-focus").forEach(element => element.classList.remove("pip-key-focus"));
  targets[next].classList.add("pip-key-focus");
  targets[next].addEventListener("blur", () => targets[next].classList.remove("pip-key-focus"), { once: true });
  return true;
};

document.addEventListener("keydown", event => {
  if (event.key === "Tab" && state.isInPip && !activeModal && !event.metaKey && !event.ctrlKey && !event.altKey) {
    if (movePipTabFocus(event.shiftKey)) event.preventDefault();
    return;
  }
  if (event.key === "Escape" && isPartyConfirmOpen()) {
    event.preventDefault();
    closePartyConfirm();
    return;
  }
  if (event.key === "Escape" && activeModal) {
    clearSpaceHoldTimerAndStopSpeedBoost();
    event.preventDefault();
    if (activeModal === "settings" && settingsPage !== "root") {
      showSettingsPage("root");
      return;
    }
    if (activeModal === "subtitles" && fontPickerOpen) {
      setFontPickerOpen(false);
      subtitleFontRow.focus({ preventScroll: true });
      return;
    }
    if (activeModal === "subtitles" && tracksView === "style") {
      setTracksView("tracks");
      return;
    }
    if (activeModal === "subtitles" && secondPickerOpen) {
      setSecondPickerOpen(false);
      return;
    }
    if (activeModal === "subtitles" && autoSyncOpen) {
      setAutoSyncOpen(false);
      autoSyncCapture.focus({ preventScroll: true });
      return;
    }
    closePlayerModal(true);
    focusShortcutRoot();
    return;
  }
  if (event.key === "Escape" && partyColumnOpen) {
    event.preventDefault();
    closePartyColumn();
    return;
  }
  if (event.key === "Escape" && state.lineupsActive) { send("lineups"); event.preventDefault(); return; }
  if (event.key === "Escape" && root.classList.contains("recommendations-open") && !movieRecommendationsCollapsed()) {
    event.preventDefault();
    setMovieRecommendationsCollapsed(true);
    return;
  }
  if (event.key === "Escape" && streamInfoOn && !state.isInPip) {
    event.preventDefault();
    setStreamInfoOn(false);
    return;
  }
  if (event.key === "Escape") {
    clearSpaceHoldTimerAndStopSpeedBoost();
    event.preventDefault();
    if (state.isInPip) {
      send("pictureInPicture", 0);
    } else if (state.isFullscreen) {
      togglePlayerFullscreen(true);
    } else {
      send("back", 0);
    }
    return;
  }
  if (playbackErrorText()) return;
  const isMacFullscreenShortcut = event.code === "KeyF" && event.metaKey && event.ctrlKey && !event.altKey;
  const isPlainKeyF = event.code === "KeyF" && !event.metaKey && !event.ctrlKey && !event.altKey;
  if (event.code === "F11" || isMacFullscreenShortcut || (isPlainKeyF && !isTextEntryTarget(event.target))) {
    clearSpaceHoldTimerAndStopSpeedBoost();
    event.preventDefault();
    focusShortcutRoot();
    togglePlayerFullscreen();
    return;
  }
  if (event.metaKey || event.ctrlKey || event.altKey || event.key === "Alt" || event.key === "Control" || event.key === "Meta") {
    clearSpaceHoldTimerAndStopSpeedBoost();
    return;
  }
  if (isTextEntryTarget(event.target)) {
    return;
  }
  // In a party, Enter opens a one-line chat reply, unless it would press a focused button or skip.
  if (event.key === "Enter" && !event.shiftKey && !event.target.closest?.("button, a, input, [role]") && !skipPrompt.classList.contains("visible") && canOpenPartyQuickReply()) {
    event.preventDefault();
    openPartyQuickReply();
    return;
  }

  if (activeModal === "settings") {
    if (settingsBrightnessRow && settingsBrightnessRow.contains(document.activeElement) && (event.code === "ArrowLeft" || event.code === "ArrowRight")) {
      event.preventDefault();
      stepBrightness(event.code === "ArrowRight" ? 1 : -1);
      return;
    }
    if (event.code === "ArrowLeft" && settingsPage !== "root") {
      event.preventDefault();
      showSettingsPage("root");
      return;
    }
    if (event.code === "ArrowRight" && settingsPage === "root" && document.activeElement && document.activeElement.dataset.settingsPage) {
      event.preventDefault();
      document.activeElement.click();
      return;
    }
    if (event.code === "ArrowUp" || event.code === "ArrowDown") {
      event.preventDefault();
      const rows = settingsRows();
      const index = rows.indexOf(document.activeElement);
      const next = index < 0
        ? (event.code === "ArrowDown" ? 0 : rows.length - 1)
        : (index + (event.code === "ArrowDown" ? 1 : -1) + rows.length) % rows.length;
      focusSettingsRow(next, true);
      return;
    }
    if (event.key === "Enter" || event.code === "Space") {
      event.preventDefault();
      if (document.activeElement && settingsMenu.contains(document.activeElement)) document.activeElement.click();
      return;
    }
  }

  if ((activeModal === "episodes" || activeModal === "sources") && (event.code === "ArrowLeft" || event.code === "ArrowRight")) {
    const chips = Array.from(document.querySelectorAll('.filter-chip:not([hidden])')).filter(el => el.offsetWidth > 0 || el.offsetHeight > 0);
    if (chips.length > 0) {
      let selectedIndex = chips.findIndex(el => el.classList.contains('selected'));
      if (selectedIndex === -1) selectedIndex = 0;
      let nextIndex = selectedIndex;
      if (event.code === "ArrowRight") {
        nextIndex = selectedIndex < chips.length - 1 ? selectedIndex + 1 : 0;
      } else {
        nextIndex = selectedIndex > 0 ? selectedIndex - 1 : chips.length - 1;
      }
      if (nextIndex !== selectedIndex) {
        event.preventDefault();
        chips[nextIndex].click();
      }
      return;
    }
  }

  // Audio & subtitles: Up/Down move within a column, Left/Right jump between Audio and Subtitles.
  if (activeModal === "subtitles" && tracksView === "tracks" && !fontPickerOpen && event.code.startsWith("Arrow")) {
    const focused = document.activeElement;
    const column = focused && focused.closest ? focused.closest(".tracks-column") : null;
    const list = column ? column.querySelector(".tracks-list") : null;
    if (list) {
      // The Subtitles column also holds the pinned Second subtitle row under its list.
      const rows = Array.from(column.querySelectorAll(".tracks-row:not([disabled]), .tracks-note.action"))
        .filter(row => row.tabIndex >= 0);
      const index = rows.indexOf(focused);
      if (event.code === "ArrowUp" || event.code === "ArrowDown") {
        event.preventDefault();
        const next = rows[Math.max(0, Math.min(rows.length - 1, index + (event.code === "ArrowDown" ? 1 : -1)))];
        if (next) {
          next.focus({ preventScroll: true });
          if (list.contains(next)) keepRowVisible(next, list);
        }
        return;
      }
      event.preventDefault();
      if (secondPickerOpen && list === subtitleTrackList && event.code === "ArrowLeft" && focused === subtitleTrackList.querySelector(".tracks-back")) {
        setSecondPickerOpen(false);
        return;
      }
      focusTracksColumn(list === audioTrackList ? "subtitles" : "audio");
      return;
    }
    if (!focused || focused === document.body || focused === root) {
      event.preventDefault();
      focusTracksColumn("subtitles");
      return;
    }
  }

  if (activeModal && event.code.startsWith("Arrow") && (!document.activeElement || document.activeElement.tagName === "BODY" || document.activeElement === root)) {
    let items;
    if (activeModal === "subtitles") {
      items = Array.from(subtitleModal.querySelectorAll('.tracks-row:not([disabled])'))
        .filter(el => el.offsetWidth > 0 || el.offsetHeight > 0);
    } else {
      items = Array.from(document.querySelectorAll('.track-row:not([disabled]):not([hidden])'))
        .filter(el => el.offsetWidth > 0 || el.offsetHeight > 0);
    }
    if (items.length) {
      let selectedIndex = items.findIndex(el => el.classList.contains('selected'));
      if (selectedIndex === -1) selectedIndex = 0;
      let nextIndex = selectedIndex;
      if (event.code === 'ArrowDown' || event.code === 'ArrowRight') {
        nextIndex = selectedIndex < items.length - 1 ? selectedIndex + 1 : 0;
      } else if (event.code === 'ArrowUp' || event.code === 'ArrowLeft') {
        nextIndex = selectedIndex > 0 ? selectedIndex - 1 : items.length - 1;
      }
      event.preventDefault();
      items[nextIndex].focus();
      return;
    }
  }

  if (activeModal && event.code.startsWith("Arrow") && document.activeElement && document.activeElement.tagName !== "BODY" && document.activeElement !== root) {
    const modalEl = isPartyConfirmOpen() ? partyConfirm : modalByName[activeModal];
    if (!modalEl) return;
    const focusable = Array.from(modalEl.querySelectorAll('button:not([disabled]):not([hidden]), input:not([disabled]):not([hidden]), [tabindex]:not([tabindex="-1"])'))
      .filter(el => el.offsetWidth > 0 || el.offsetHeight > 0);
    if (focusable.length) {
      const currentIndex = focusable.indexOf(document.activeElement);
      if (currentIndex >= 0) {
        if (event.code === 'ArrowRight' || event.code === 'ArrowDown') {
          event.preventDefault();
          const next = (currentIndex + 1) % focusable.length;
          focusable[next].focus();
          return;
        }
        if (event.code === 'ArrowLeft' || event.code === 'ArrowUp') {
          event.preventDefault();
          const next = currentIndex > 0 ? currentIndex - 1 : focusable.length - 1;
          focusable[next].focus();
          return;
        }
      }
    }
  }

  if (event.code === "Backquote") {
    event.preventDefault();
    if (activeModal === "settings" && settingsPage === "speed") closePlayerModal(true);
    else openSettingsAt("speed");
    return;
  }

  if ((event.code === "KeyA" || event.code === "KeyT") && !event.metaKey && !event.ctrlKey && !event.altKey) {
    event.preventDefault();
    if (activeModal === "subtitles") closePlayerModal(true);
    else openPlayerModal("audio");
    return;
  }
  if (event.code === "KeyS") {
    event.preventDefault();
    if (activeModal === "subtitles") closePlayerModal(true);
    else openPlayerModal("subtitles");
    return;
  }
  if (event.code === "KeyE") {
    event.preventDefault();
    if (activeModal === "episodes") {
      closePlayerModal(true);
    } else {
      episodeStreamFilterId = "";
      openPlayerModal("episodes");
      send("episodes", 0);
    }
    return;
  }
  if (event.code === "KeyQ") {
    event.preventDefault();
    if (activeModal === "sources") {
      closePlayerModal(true);
    } else {
      sourceFilterId = "";
      openPlayerModal("sources");
      send("sources", 0);
    }
    return;
  }

  if (activeModal) {
    return;
  }

  if (event.code === "Enter" && state.skipPromptVisible) {
    const activeEl = document.activeElement;
    if (!activeEl || activeEl.tagName === "BODY" || activeEl === root) {
      event.preventDefault();
      send("skipInterval", 0);
      return;
    }
  }
  if (event.shiftKey && event.code === "KeyN") {
    event.preventDefault();
    send("playNextEpisode", 0);
    return;
  }
  if (event.code === "KeyB") {
    event.preventDefault();
    if (state.audioTracks && state.audioTracks.length > 0) {
      const currentIndex = state.audioTracks.findIndex(t => t.selected);
      const nextIndex = currentIndex >= 0 ? (currentIndex + 1) % state.audioTracks.length : 0;
      send("selectAudioTrack", trackIdValue(state.audioTracks[nextIndex]));
    }
    return;
  }
  if (event.code === "KeyV") {
    event.preventDefault();
    const isOff = !normalizeTracks(state.subtitleTracks).some(t => t.selected);
    if (subtitlesHidden && !isOff) {
      showHiddenSubtitles();
    } else if (isOff) {
      showHiddenSubtitles();
      if (window.lastActiveSubtitle) {
        if (window.lastActiveSubtitle.kind === "builtIn") send("selectBuiltInSubtitleTrack", window.lastActiveSubtitle.index);
        else send("selectAddonSubtitle", window.lastActiveSubtitle.index);
      } else {
        const options = subtitleSelectionOptions();
        if (options.length > 0) {
          if (options[0].kind === "builtIn") send("selectBuiltInSubtitleTrack", options[0].index);
          else send("selectAddonSubtitle", options[0].index);
        } else if (state.subtitleTracks && state.subtitleTracks.length > 0) {
          send("selectBuiltInSubtitleTrack", state.subtitleTracks[0].index);
        }
      }
    } else {
      subtitlesHidden = true;
      send("subtitleVisibility", 0);
      renderSecondSubtitleLine();
    }
    return;
  }
  if (event.code === "KeyG") {
    event.preventDefault();
    send("subtitleDelayDelta", -100);
    return;
  }
  if (event.code === "KeyH") {
    event.preventDefault();
    send("subtitleDelayDelta", 100);
    return;
  }
  if (event.code === "KeyM") {
    event.preventDefault();
    if (state.volumeLevel > 0) {
      preMuteVolumeLevel = state.volumeLevel;
      state.volumeLevel = 0;
    } else {
      state.volumeLevel = preMuteVolumeLevel > 0 ? preMuteVolumeLevel : 1.0;
    }
    syncVolumeControl();
    send("volumeChangeTemporary", state.volumeLevel);
    showPlayerToast(volumeToastLabel(0), { icon: state.volumeLevel > 0 ? "icon-volume" : "icon-volume-muted" });
    return;
  }
  if (event.code === "KeyO") {
    event.preventDefault();
    const style = state.subtitleStyle || {};
    const currentOpacity = Math.round((parseArgb(style.textColor).alpha / 255) * 100);
    if (currentOpacity > 50) {
      window.lastSubtitleOpacity = currentOpacity;
      send("subtitleTextOpacity", 50);
    } else {
      send("subtitleTextOpacity", window.lastSubtitleOpacity && window.lastSubtitleOpacity > 50 ? window.lastSubtitleOpacity : 100);
    }
    return;
  }
  if (event.code === "KeyZ" && !event.metaKey && !event.ctrlKey && !event.altKey && sleepSupported()) {
    event.preventDefault();
    cycleSleepOption();
    return;
  }
  if (event.code === "KeyP") {
    event.preventDefault();
    send("pictureInPicture", 0);
    return;
  }
  if (event.code === "KeyI") {
    event.preventDefault();
    const style = state.subtitleStyle || {};
    const currentOpacity = Math.round((parseArgb(style.textColor).alpha / 255) * 100);
    send("subtitleTextOpacity", Math.max(0, currentOpacity - 10));
    return;
  }
  if (event.shiftKey && event.code === "Comma") {
    event.preventDefault();
    const currentSpeedStr = String(state.playbackSpeedLabel || "1x");
    let currentIndex = pendingSpeedIndex !== null ? pendingSpeedIndex : speedOptions.findIndex(o => currentSpeedStr.startsWith(o.label.split(" ")[0]));
    if (currentIndex > 0) {
      pendingSpeedIndex = currentIndex - 1;
      window.clearTimeout(pendingSpeedTimer);
      pendingSpeedTimer = window.setTimeout(() => pendingSpeedIndex = null, 1000);
      queueSettingToast("speed");
      send("setPlaybackSpeed", speedOptions[pendingSpeedIndex].value);
    }
    return;
  }
  if (event.shiftKey && event.code === "Period") {
    event.preventDefault();
    const currentSpeedStr = String(state.playbackSpeedLabel || "1x");
    let currentIndex = pendingSpeedIndex !== null ? pendingSpeedIndex : speedOptions.findIndex(o => currentSpeedStr.startsWith(o.label.split(" ")[0]));
    if (currentIndex >= 0 && currentIndex < speedOptions.length - 1) {
      pendingSpeedIndex = currentIndex + 1;
      window.clearTimeout(pendingSpeedTimer);
      pendingSpeedTimer = window.setTimeout(() => pendingSpeedIndex = null, 1000);
      queueSettingToast("speed");
      send("setPlaybackSpeed", speedOptions[pendingSpeedIndex].value);
    }
    return;
  }
  if (event.code === "Slash") {
    event.preventDefault();
    pendingSpeedIndex = speedOptions.findIndex(o => o.value === 1.0);
    window.clearTimeout(pendingSpeedTimer);
    pendingSpeedTimer = window.setTimeout(() => pendingSpeedIndex = null, 1000);
    queueSettingToast("speed");
    send("setPlaybackSpeed", 1.0);
    return;
  }

  if (canSpeedBoostStart() && event.code === "Space") {
    event.preventDefault();
    if (event.repeat) {
      if (!isSpeedBoosting) {
        isSpaceBoosting = true;
        startSpeedBoost();
      }
      return;
    }
    clearSpaceHoldTimer();
    isSpaceBoosting = false;
    spaceHoldTimer = window.setTimeout(() => {
      isSpaceBoosting = true;
      startSpeedBoost();
    }, 220);
    return;
  }
  const command = shortcutCommandForEvent(event);
  if (!command) {
    return;
  }
  event.preventDefault();
  focusShortcutRoot();
  noteChromeActivity();
  if (command === "keyboardVolumeUp") {
    sendKeyboardVolume(1);
    return;
  }
  if (command === "keyboardVolumeDown") {
    sendKeyboardVolume(-1);
    return;
  }
  if (command === "keyboardBrightnessUp" || command === "keyboardBrightnessDown") {
    stepBrightness(command === "keyboardBrightnessUp" ? 1 : -1, { toast: true });
    return;
  }
  if (command === "keyboardToggle") {
    requestPlaybackState("setPlaybackStateQuiet", false);
    return;
  }
  if (command === "keyboardFineSeekForward") {
    fineSeek(true);
    return;
  }
  if (command === "keyboardFineSeekBack") {
    fineSeek(false);
    return;
  }
  showCommandToast(command);
  send(command, 0);
});

const overlayDirtyBridge = window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.overlayDirty;
if (overlayDirtyBridge) {
  let overlayDirtyQueued = false;
  const markOverlayDirty = () => {
    if (overlayDirtyQueued) return;
    overlayDirtyQueued = true;
    window.setTimeout(() => {
      overlayDirtyQueued = false;
      overlayDirtyBridge.postMessage(0);
    }, 0);
  };
  const isOverlayMutationVisible = record => {
    if (record.type === "attributes" &&
        record.oldValue === record.target.getAttribute(record.attributeName)) {
      return false;
    }
    if (record.type === "childList" &&
        record.addedNodes.length === 1 &&
        record.removedNodes.length === 1 &&
        record.addedNodes[0].nodeType === Node.TEXT_NODE &&
        record.removedNodes[0].nodeType === Node.TEXT_NODE &&
        record.addedNodes[0].data === record.removedNodes[0].data) {
      return false;
    }
    const node = record.type === "childList" ? record.target : record.target.parentElement;
    if (!node || typeof node.checkVisibility !== "function") return true;
    return node.checkVisibility({ opacityProperty: true, visibilityProperty: true });
  };
  new MutationObserver(records => {
    if (records.some(isOverlayMutationVisible)) markOverlayDirty();
  }).observe(document.documentElement, {
    subtree: true,
    childList: true,
    attributes: true,
    attributeOldValue: true,
    characterData: true,
  });
  [
    "transitionrun",
    "transitionend",
    "transitioncancel",
    "animationstart",
    "animationiteration",
    "animationend",
    "animationcancel",
    "load",
    "error",
    "scroll",
    "input",
    "focusin",
    "focusout",
    "pointerover",
    "pointerout",
    "pointerdown",
    "pointerup",
  ].forEach(type => document.addEventListener(type, markOverlayDirty, true));
  if (document.fonts) document.fonts.addEventListener("loadingdone", markOverlayDirty);
}

setProgress(0, 0, 0);
focusShortcutRoot();
render();
send("controlsReady", 0);


// ---- Settings menu (redesign): anchored above the gear, keyboard-navigable.
const settingsRows = () => Array.from((settingsPage === "root" ? settingsRoot : settingsSubpage).querySelectorAll(".settings-row, .settings-option"))
  .filter(row => !row.hidden && !row.disabled && window.getComputedStyle(row).display !== "none");

const focusSettingsRow = (index, showFocus) => {
  const rows = settingsRows();
  const row = rows[Math.max(0, Math.min(rows.length - 1, index))];
  if (!row) return;
  settingsMenu.classList.toggle("keyboard-focus", Boolean(showFocus));
  window.requestAnimationFrame(() => row.focus({ preventScroll: true }));
};

settingsMenu.addEventListener("pointermove", () => settingsMenu.classList.remove("keyboard-focus"));

// Dragging the slider changes the picture live; keyboard focus stays on the row, which takes ← →.
if (brightnessSlider && settingsBrightnessRow) {
  brightnessSlider.addEventListener("input", () => setBrightness(Number(brightnessSlider.value) / 100));
  brightnessSlider.addEventListener("change", () => settingsBrightnessRow.focus({ preventScroll: true }));
}

// ---- Tooltips: name (and key) of a control after a short hover. Bottom-bar tips sit above the
// seek row so they never hide the playhead; header tips sit under their button.
const controlTipDelayMs = 400;
let controlTipTimer = 0;
let controlTipTarget = null;

const controlTipText = button => {
  if (button === toggle) return toggleLabel.textContent || button.getAttribute("aria-label") || "";
  return button.dataset.tipLabel || button.getAttribute("aria-label") ||
    (button.querySelector("span") ? button.querySelector("span").textContent : "") || "";
};

const hideControlTip = () => {
  window.clearTimeout(controlTipTimer);
  controlTipTimer = 0;
  controlTipTarget = null;
  controlTip.classList.remove("visible");
  setAttr(controlTip, "aria-hidden", "true");
};

const showControlTip = button => {
  const label = String(controlTipText(button) || "").trim();
  if (!label || activeModal || !state.controlsVisible) return;
  controlTipLabel.textContent = label;
  const key = button.dataset.tipKey || "";
  controlTipKey.textContent = key;
  controlTipKey.hidden = !key;
  const rect = button.getBoundingClientRect();
  const width = controlTip.offsetWidth;
  const height = controlTip.offsetHeight;
  const left = Math.max(8, Math.min(window.innerWidth - width - 8, rect.left + rect.width / 2 - width / 2));
  let top;
  if (button.closest(".progress")) {
    const seekRow = document.querySelector(".seek-row").getBoundingClientRect();
    top = seekRow.top - height - 10;
  } else {
    top = rect.bottom + 8;
  }
  controlTip.style.transform = `translate3d(${Math.round(left)}px, ${Math.round(top)}px, 0)`;
  controlTip.classList.add("visible");
  setAttr(controlTip, "aria-hidden", "false");
};

document.querySelectorAll(".header-button, .action-row .action, .volume-button, .chapter-pill").forEach(button => {
  button.addEventListener("pointerenter", () => {
    window.clearTimeout(controlTipTimer);
    controlTipTarget = button;
    const visible = controlTip.classList.contains("visible");
    controlTipTimer = window.setTimeout(() => {
      if (controlTipTarget === button) showControlTip(button);
    }, visible ? 0 : controlTipDelayMs);
  });
  button.addEventListener("pointerleave", () => {
    if (controlTipTarget === button) hideControlTip();
  });
  button.addEventListener("pointerdown", hideControlTip);
});


// ---- Settings pages: Quality, Speed and Picture open their options in place. The menu keeps its
// anchor; its height animates between pages and the new page slides in (Player design · Settings).
let settingsPage = "root";
let settingsOpenedFrom = null;
let settingsHeightTimer = 0;
let settingsCloseTimer = 0;

const animateSettingsHeight = change => {
  const from = settingsMenu.getBoundingClientRect().height;
  change();
  const to = settingsMenu.scrollHeight + 2;
  window.clearTimeout(settingsHeightTimer);
  if (!from || Math.abs(from - to) < 1) return;
  settingsMenu.style.height = `${from}px`;
  void settingsMenu.offsetHeight;
  settingsMenu.style.height = `${to}px`;
  settingsHeightTimer = window.setTimeout(() => { settingsMenu.style.height = ""; }, 220);
};

const showSettingsPage = (page, { focus = true } = {}) => {
  const next = page === "quality" || page === "speed" || page === "picture" || page === "sleep" ? page : "root";
  const previous = settingsPage;
  if (next !== "root" && previous === "root") settingsOpenedFrom = document.activeElement;
  animateSettingsHeight(() => {
    settingsPage = next;
    settingsRoot.hidden = next !== "root";
    settingsSubpage.hidden = next === "root";
    settingsMenu.dataset.page = next;
    settingsMenu.classList.remove("page-enter-forward", "page-enter-back");
    void settingsMenu.offsetWidth;
    settingsMenu.classList.add(next === "root" ? "page-enter-back" : "page-enter-forward");
    if (next !== "root") renderSettingsSubpage();
  });
  if (!focus) return;
  if (next === "root") {
    const opener = settingsRoot.querySelector(`[data-settings-page="${previous}"]`);
    window.requestAnimationFrame(() => (opener || settingsRows()[0])?.focus({ preventScroll: true }));
  } else {
    window.requestAnimationFrame(() => {
      const selected = settingsOptionList.querySelector(".settings-option.selected:not(:disabled)") ||
        settingsOptionList.querySelector(".settings-option:not(:disabled)") || settingsBack;
      selected.focus({ preventScroll: true });
    });
  }
};

const resetSettingsPage = () => {
  window.clearTimeout(settingsCloseTimer);
  window.clearTimeout(settingsHeightTimer);
  settingsMenu.style.height = "";
  settingsPage = "root";
  settingsRoot.hidden = false;
  settingsSubpage.hidden = true;
  settingsMenu.dataset.page = "root";
  settingsMenu.classList.remove("page-enter-forward", "page-enter-back");
};

const openSettingsAt = page => {
  if (activeModal !== "settings") {
    resetSettingsPage();
    openPlayerModal("settings");
  }
  if (page === "quality") send("quality", 0);
  showSettingsPage(page);
};

const closeSettingsSoon = () => {
  window.clearTimeout(settingsCloseTimer);
  settingsCloseTimer = window.setTimeout(() => {
    if (activeModal === "settings") closePlayerModal(false);
  }, 140);
};

const settingsOptionButton = ({ key, label, detail = "", selected = false, disabled = false, onPick }) => {
  const row = document.createElement("button");
  row.type = "button";
  row.className = `settings-option${selected ? " selected" : ""}`;
  row.dataset.optionKey = key;
  row.disabled = disabled;
  row.setAttribute("role", "menuitemradio");
  row.setAttribute("aria-checked", selected ? "true" : "false");
  const text = document.createElement("span");
  text.className = "settings-row-label";
  const name = document.createElement("span");
  name.textContent = label;
  text.appendChild(name);
  if (detail) {
    const hint = document.createElement("span");
    hint.className = "settings-row-hint";
    hint.textContent = detail;
    text.appendChild(hint);
  }
  row.appendChild(text);
  const tick = buildCheckIcon();
  tick.classList.add("settings-option-check");
  row.appendChild(tick);
  row.addEventListener("click", event => {
    event.stopPropagation();
    if (row.disabled) return;
    onPick();
  });
  return row;
};

let settingsSubpageSignature = "";
const renderSettingsSubpage = () => {
  if (settingsPage === "root") return;
  const options = [];
  let title = "";
  let value = "";
  let note = "";
  if (settingsPage === "quality") {
    title = state.qualityLabel || "Quality";
    const actual = Number(state.qualityActualHeight) || 0;
    const selectedHeight = Number(state.qualityActualHeight || state.qualityRequestedHeight) || 0;
    value = actual > 0
      ? (state.qualityPlayingLabelFormat || "Playing {quality}").replace("{quality}", qualityName(actual)).replace("{height}", String(actual))
      : "";
    note = String(state.qualityStatus || "");
    (state.qualityItems || []).forEach(item => {
      options.push({
        key: `q${item.height}`,
        label: qualityName(item.height),
        detail: item.reason || "",
        selected: selectedHeight === item.height,
        disabled: !item.enabled || Boolean(state.qualityBusy),
        onPick: () => {
          qualityLoadingTarget = item.height;
          closePlayerModal(false);
          send("selectQuality", item.height);
        },
      });
    });
  } else if (settingsPage === "speed") {
    title = state.speedPanelTitle || "Playback Speed";
    const currentSpeed = parseFloat(String(state.playbackSpeedLabel || "1x").replace("x", "")) || 1.0;
    value = state.playbackSpeedLabel || "1x";
    speedOptions.forEach(opt => {
      options.push({
        key: `s${opt.value}`,
        label: opt.label,
        selected: Math.abs(currentSpeed - opt.value) < 0.05,
        onPick: () => {
          queueSettingToast("speed");
          send("setPlaybackSpeed", opt.value);
          closeSettingsSoon();
        },
      });
    });
  } else if (settingsPage === "sleep") {
    title = t("player_ui_sleep_timer", "Sleep timer");
    value = "";
    note = t("player_ui_sleep_note", "The sound fades out over the last 30 seconds, then the player pauses and saves your place.");
    options.push(...sleepSettingsOptions());
  } else if (settingsPage === "picture") {
    title = state.pictureLabel || "Picture";
    value = state.resizeModeLabel || "";
    (Array.isArray(state.resizeModeOptions) ? state.resizeModeOptions : []).forEach(opt => {
      options.push({
        key: `p${opt.value}`,
        label: opt.label,
        selected: Number(state.resizeModeValue) === Number(opt.value),
        onPick: () => {
          queueSettingToast("resize");
          send("setResizeMode", Number(opt.value));
          closeSettingsSoon();
        },
      });
    });
  }
  setTextContent(settingsSubpageTitle, title);
  setTextContent(settingsSubpageValue, value);
  settingsSubpageValue.hidden = !value;
  setTextContent(settingsSubpageNote, note);
  settingsSubpageNote.hidden = !note;
  const signature = JSON.stringify([settingsPage, options.map(o => [o.key, o.label, o.detail, o.selected, Boolean(o.disabled)])]);
  if (signature === settingsSubpageSignature) return;
  settingsSubpageSignature = signature;
  const focusedKey = settingsOptionList.contains(document.activeElement) ? document.activeElement.dataset.optionKey : "";
  settingsOptionList.textContent = "";
  options.forEach(option => settingsOptionList.appendChild(settingsOptionButton(option)));
  if (focusedKey) {
    const again = settingsOptionList.querySelector(`[data-option-key="${focusedKey}"]:not(:disabled)`);
    if (again) again.focus({ preventScroll: true });
  }
};

settingsRoot.querySelectorAll("[data-settings-page]").forEach(row => {
  row.addEventListener("click", event => {
    event.stopPropagation();
    noteChromeActivity(true);
    const page = row.dataset.settingsPage;
    if (page === "quality") send("quality", 0);
    showSettingsPage(page, { focus: event.detail === 0 || settingsMenu.classList.contains("keyboard-focus") });
  });
});

settingsBack.addEventListener("click", event => {
  event.stopPropagation();
  showSettingsPage("root", { focus: event.detail === 0 || settingsMenu.classList.contains("keyboard-focus") });
});

// ---- Sleep timer and Still watching? (Player design · Settings → Sleep timer, Moments → Sleep).
// Kotlin owns the timer (state.sleep): the option, its phase, and when it ends (a wall clock time
// for minutes, a playback position for End of this episode). The page counts down from those, dims
// the picture and fades the sound over the last 30 s (`sleepFade` scales mpv's volume only).
const sleepOptionKeys = ["off", "end", "15", "30", "45", "60", "90"];
const sleepFadeMs = 30000;
const sleepChip = document.getElementById("sleepChip");
const sleepChipLabel = document.getElementById("sleepChipLabel");
const settingsSleepRow = document.getElementById("settingsSleepRow");
const sleepRowValue = document.getElementById("sleepRowValue");
const sleepCardLayer = document.getElementById("sleepCardLayer");
const sleepCardTitle = document.getElementById("sleepCardTitle");
const sleepCardText = document.getElementById("sleepCardText");
const sleepCardBar = document.getElementById("sleepCardBar");
const sleepCardPrimary = document.getElementById("sleepCardPrimary");
const sleepCardExtend = document.getElementById("sleepCardExtend");
const stillWatchingLayer = document.getElementById("stillWatchingLayer");
const stillWatchingImage = document.getElementById("stillWatchingImage");
let sleepTicker = 0;
let sleepFadeSent = 1;
let sleepPendingOption = null;
let sleepPendingTimer = 0;
let sleepCardWasVisible = false;
let stillWatchingWasVisible = false;

const sleepState = () => state.sleep || {};
const sleepSupported = () => Boolean(sleepState().supported);
const sleepOption = () => sleepPendingOption || String(sleepState().option || "off");
const sleepPhase = () => String(sleepState().phase || "off");

const sleepOptionLabel = key => {
  if (key === "off") return t("player_ui_sleep_off", "Off");
  if (key === "end") {
    return sleepState().isEpisode === false
      ? t("player_ui_sleep_end_of_film", "End of this film")
      : t("player_ui_sleep_end_of_episode", "End of this episode");
  }
  return t("player_ui_sleep_minutes", "%1$s min", key);
};

/** Time left, or null when off or not known yet. */
const sleepRemainingMs = () => {
  const sleep = sleepState();
  const option = String(sleep.option || "off");
  if (option === "off") return null;
  if (option === "end") {
    const end = Number(sleep.endPositionMs) || 0;
    return end > 0 ? Math.max(0, end - (Number(window.nuvioSleepPositionMs) || 0)) : null;
  }
  return Math.max(0, (Number(sleep.endsAtEpochMs) || 0) - Date.now());
};

const sleepClock = ms => {
  const total = Math.ceil(Math.max(0, ms) / 1000);
  return `${Math.floor(total / 60)}:${String(total % 60).padStart(2, "0")}`;
};

/** "23 min" for the chip and the option row, m:ss in the last minute. */
const sleepLeftLabel = ms => (ms >= 60000
  ? t("player_ui_sleep_minutes", "%1$s min", String(Math.ceil(ms / 60000)))
  : sleepClock(ms));

const sleepEndsAtLabel = ms => {
  try {
    return new Date(Date.now() + ms).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
  } catch (error) {
    return "";
  }
};

const sendSleepFade = factor => {
  const next = Math.max(0, Math.min(1, factor));
  if (Math.abs(next - sleepFadeSent) < 0.02 && !(next === 1 && sleepFadeSent !== 1)) return;
  sleepFadeSent = next;
  send("sleepFade", next);
};

const syncSleepTicker = needed => {
  if (needed && !sleepTicker) sleepTicker = window.setInterval(renderSleep, 250);
  else if (!needed && sleepTicker) {
    window.clearInterval(sleepTicker);
    sleepTicker = 0;
  }
};

function renderSleep() {
  const supported = sleepSupported();
  const sleep = sleepState();
  const option = String(sleep.option || "off");
  // The page works out "ending" from the time left itself, so Keep watching, +15 min or a new
  // option change the card at once instead of after the app's next phase update.
  const reported = supported ? sleepPhase() : "off";
  const remaining = sleepRemainingMs();
  const phase = reported === "paused" ? "paused"
    : option === "off" ? "off"
      : remaining !== null && remaining <= sleepFadeMs && reported !== "off" ? "ending"
        : reported === "off" ? "off" : "running";
  // A card button hides its card at once, until the app answers with a new timer state.
  const stateKey = sleepCardStateKey(sleep);
  if (sleepCardDismissedFor !== null && sleepCardDismissedFor !== stateKey) sleepCardDismissedFor = null;
  const dismissed = sleepCardDismissedFor !== null;
  if (settingsSleepRow) settingsSleepRow.hidden = !supported;
  setTextContent(sleepRowValue, sleepOptionLabel(sleepOption()));

  const running = phase === "running" || phase === "ending";
  if (sleepChip) {
    sleepChip.hidden = !running;
    const chipText = option === "end"
      ? (sleep.isEpisode === false ? t("player_ui_sleep_chip_film", "End of film") : t("player_ui_sleep_chip_episode", "End of episode"))
      : (remaining === null ? "" : sleepLeftLabel(remaining));
    setTextContent(sleepChipLabel, chipText);
    setAttr(sleepChip, "aria-label", `${t("player_ui_sleep_timer", "Sleep timer")} · ${chipText}`);
  }

  // Running out: the card counts down, the picture dims and the sound fades to the end.
  const ending = phase === "ending" && remaining !== null && !dismissed;
  const paused = phase === "paused" && !dismissed;
  const fraction = ending ? Math.max(0, Math.min(1, remaining / sleepFadeMs)) : 1;
  root.classList.toggle("sleep-ending", ending);
  root.classList.toggle("sleep-paused", paused);
  root.style.setProperty("--sleep-dim", String(((1 - fraction) * 0.6).toFixed(3)));
  sendSleepFade(ending ? fraction : 1);
  const cardVisible = ending || paused;
  if (cardVisible) {
    setTextContent(sleepCardTitle, paused
      ? t("player_ui_sleep_paused", "Paused by the sleep timer")
      : t("player_ui_sleep_pausing_in", "Pausing in %1$s", sleepClock(remaining)));
    setTextContent(sleepCardText, paused
      ? t("player_ui_sleep_paused_text", "Your place is saved.")
      : t("player_ui_sleep_fading", "The sound is fading out. Move the mouse or press any key to keep watching."));
    sleepCardBar.hidden = paused;
    // The bar fills over the last 30 s, as in the frame.
    sleepCardBar.style.setProperty("--sleep-elapsed", String((1 - fraction).toFixed(4)));
    setTextContent(sleepCardPrimary, paused ? t("player_ui_resume", "Resume") : t("player_ui_keep_watching", "Keep watching"));
    sleepCardExtend.hidden = paused;
  }
  sleepCardLayer.classList.toggle("visible", cardVisible);
  setAttr(sleepCardLayer, "aria-hidden", cardVisible ? "false" : "true");
  if (paused && !sleepCardWasVisible) window.requestAnimationFrame(() => sleepCardPrimary.focus({ preventScroll: true }));
  sleepCardWasVisible = paused;

  // Still watching?: the next episode waits for an answer.
  if (!sleep.stillWatching) stillWatchingDismissed = false;
  const asking = supported && Boolean(sleep.stillWatching) && !stillWatchingDismissed;
  root.classList.toggle("still-watching", asking);
  if (asking) {
    setTextContent(document.getElementById("stillWatchingTitle"), sleep.stillWatchingTitle || "");
    setTextContent(document.getElementById("stillWatchingText"), sleep.stillWatchingText || "");
    const imageUrl = setImageSource(stillWatchingImage, sleep.stillWatchingImage || "");
    stillWatchingImage.hidden = !imageUrl;
  }
  stillWatchingLayer.classList.toggle("visible", asking);
  setAttr(stillWatchingLayer, "aria-hidden", asking ? "false" : "true");
  if (asking && !stillWatchingWasVisible) {
    window.requestAnimationFrame(() => document.getElementById("stillWatchingKeep").focus({ preventScroll: true }));
  }
  stillWatchingWasVisible = asking;

  if (activeModal === "settings" && settingsPage === "sleep") renderSettingsSubpage();
  syncSleepTicker(supported && (running || (activeModal === "settings" && settingsPage === "sleep")));
}

let sleepCardDismissedFor = null;
let stillWatchingDismissed = false;
const sleepCardStateKey = sleep => `${sleep.option}|${sleep.endsAtEpochMs}|${sleep.phase}`;
const dismissSleepCard = () => {
  sleepCardDismissedFor = sleepCardStateKey(sleepState());
  renderSleep();
};
const dismissStillWatching = () => {
  stillWatchingDismissed = true;
  renderSleep();
};

const setSleepOption = (key, { toast = false } = {}) => {
  const index = sleepOptionKeys.indexOf(key);
  if (index < 0) return;
  sleepPendingOption = key;
  window.clearTimeout(sleepPendingTimer);
  sleepPendingTimer = window.setTimeout(() => {
    sleepPendingOption = null;
    renderSleep();
  }, 1000);
  send("setSleepTimer", index);
  if (toast) showPlayerToast(`${t("player_ui_sleep_timer", "Sleep timer")} · ${sleepOptionLabel(key)}`, { icon: "icon-timer" });
  renderSleep();
};

/** Z: the next option, with the pill ("Sleep timer · 30 min"). */
const cycleSleepOption = () => {
  const current = sleepOptionKeys.indexOf(sleepOption());
  setSleepOption(sleepOptionKeys[(Math.max(0, current) + 1) % sleepOptionKeys.length], { toast: true });
};

/** The options page: the chosen row shows the time left and when it ends. */
const sleepSettingsOptions = () => {
  const remaining = sleepRemainingMs();
  const current = sleepOption();
  return sleepOptionKeys.map(key => ({
    key: `sleep-${key}`,
    label: sleepOptionLabel(key),
    detail: key === current && key !== "off" && remaining !== null && !sleepPendingOption
      ? t("player_ui_sleep_left", "{left} left · ends at {time}")
        .replace("{left}", sleepLeftLabel(remaining))
        .replace("{time}", sleepEndsAtLabel(remaining))
      : "",
    selected: key === current,
    onPick: () => {
      setSleepOption(key, { toast: true });
      closeSettingsSoon();
    },
  }));
};

// Any mouse, key or wheel input: resets Still watching's count, and keeps watching while the timer
// runs out. Sent at once, then at most every 3 s (every 250 ms while the timer runs out).
let userInputSentAt = 0;
const noteUserInput = () => {
  if (!sleepSupported()) return;
  const now = Date.now();
  const interval = sleepPhase() === "ending" ? 250 : 3000;
  if (now - userInputSentAt < interval) return;
  userInputSentAt = now;
  send("userInput", 0);
};
window.addEventListener("pointermove", event => {
  if (event.movementX || event.movementY) noteUserInput();
}, { passive: true, capture: true });
["pointerdown", "keydown", "wheel"].forEach(type => window.addEventListener(type, noteUserInput, { passive: true, capture: true }));

sleepChip.addEventListener("click", event => {
  event.stopPropagation();
  noteChromeActivity(true);
  openSettingsAt("sleep");
});
sleepCardPrimary.addEventListener("click", event => {
  event.stopPropagation();
  send(sleepPhase() === "paused" ? "sleepTimerResume" : "sleepTimerKeep", 0);
  dismissSleepCard();
});
sleepCardExtend.addEventListener("click", event => {
  event.stopPropagation();
  send("sleepTimerExtend", 0);
  dismissSleepCard();
});
document.getElementById("stillWatchingKeep").addEventListener("click", event => {
  event.stopPropagation();
  send("stillWatchingKeep", 0);
  dismissStillWatching();
});
document.getElementById("stillWatchingStop").addEventListener("click", event => {
  event.stopPropagation();
  send("stillWatchingStop", 0);
  dismissStillWatching();
});

// Wired last: renderChrome and playerUpdate run before this part of the file has loaded.
window.nuvioRenderSleep = renderSleep;
renderSleep();
