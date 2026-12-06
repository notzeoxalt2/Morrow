const root = document.getElementById("playerRoot");
const seek = document.getElementById("seek");
const positionLabel = document.getElementById("position");
const durationLabel = document.getElementById("duration");
const timeLabel = document.getElementById("timeLabel");
const volumeControl = document.getElementById("volumeControl");
const volumeButton = document.getElementById("volumeButton");
const volumeIcon = document.getElementById("volumeIcon");
const bufferingStatus = document.getElementById("bufferingStatus");
const centerControls = document.getElementById("centerControls");
const centerToggle = document.getElementById("centerToggle");
const centerToggleIcon = document.getElementById("centerToggleIcon");
const playbackError = document.getElementById("playbackError");
const playbackErrorTitle = document.getElementById("playbackErrorTitle");
const playbackErrorMessage = document.getElementById("playbackErrorMessage");
const playbackErrorAction = document.getElementById("playbackErrorAction");
const playbackErrorActionLabel = document.getElementById("playbackErrorActionLabel");
const pauseMetadataOverlay = document.getElementById("pauseMetadataOverlay");
const pauseWatchingLabel = document.getElementById("pauseWatchingLabel");
const pauseStateLabel = document.getElementById("pauseStateLabel");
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
const episodeClassification = document.getElementById("episodeClassification");
const playbackMetadata = document.querySelector(".metadata");
const resizeLabel = document.getElementById("resizeLabel");
const speedLabel = document.getElementById("speedLabel");
const subtitlesLabel = document.getElementById("subtitlesLabel");
const audioLabel = document.getElementById("audioLabel");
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
const openingStatus = document.getElementById("openingStatus");
const openingMessage = document.getElementById("openingMessage");
const openingProgressTrack = document.getElementById("openingProgressTrack");
const openingProgressBar = document.getElementById("openingProgressBar");
const parentalGuide = document.getElementById("parentalGuide");
const parentalGuideLine = document.getElementById("parentalGuideLine");
const parentalGuideList = document.getElementById("parentalGuideList");
const skipPrompt = document.getElementById("skipPrompt");
const skipPromptLabel = document.getElementById("skipPromptLabel");
const nextEpisodeCard = document.getElementById("nextEpisodeCard");
const nextEpisodeThumb = document.getElementById("nextEpisodeThumb");
const nextEpisodeHeader = document.getElementById("nextEpisodeHeader");
const nextEpisodeTitle = document.getElementById("nextEpisodeTitle");
const nextEpisodeStatus = document.getElementById("nextEpisodeStatus");
const nextEpisodeAction = document.getElementById("nextEpisodeAction");
const sourcesButton = document.getElementById("sourcesButton");
const episodesButton = document.getElementById("episodesButton");
const audioModal = document.getElementById("audioModal");
const subtitleModal = document.getElementById("subtitleModal");
const speedModal = document.getElementById("speedModal");
const speedOptionList = document.getElementById("speedOptionList");
const speedPanelTitle = document.getElementById("speedPanelTitle");
const audioPanelTitle = document.getElementById("audioPanelTitle");
const audioTrackList = document.getElementById("audioTrackList");
const subtitleTrackList = document.getElementById("subtitleTrackList");
const subtitlePanelTitle = document.getElementById("subtitlePanelTitle");
const subtitleLanguageRailTitle = document.getElementById("subtitleLanguageRailTitle");
const subtitleOptionsRailTitle = document.getElementById("subtitleOptionsRailTitle");
const subtitleStyleRail = document.getElementById("subtitleStyleRail");
const subtitleStyleRailTitle = document.getElementById("subtitleStyleRailTitle");
const addonSubtitleList = document.getElementById("addonSubtitleList");
const subtitleStylePanel = document.getElementById("subtitleStylePanel");
const customSubtitleStyleLabel = document.getElementById("customSubtitleStyleLabel");
const customSubtitleStyleToggle = document.getElementById("customSubtitleStyleToggle");
const customSubtitleStyleControls = document.getElementById("customSubtitleStyleControls");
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
const episodeViewToggle = document.getElementById("episodeViewToggle");
let episodeGridView = (() => {
  // The player's side panel always uses the original thumbnail list
  // (numbered boxes live on the details page instead).
  return false;
})();
episodeViewToggle?.addEventListener("click", event => {
  event.stopPropagation();
  episodeGridView = !episodeGridView;
  try { window.localStorage.setItem("morrow.episodeView", episodeGridView ? "grid" : "list"); } catch (_) {}
  renderEpisodeList();
});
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
  episodeClassificationLabel: "",
  episodeClassificationIsFiller: false,
  streamTitle: "",
  providerName: "",
  pauseOverlayWatchingLabel: "You're watching",
  pauseOverlayLogo: "",
  pauseOverlayEpisodeInfo: "",
  pauseOverlayEpisodeTitle: "",
  pauseOverlayDescription: "",
  resizeModeLabel: "Fit",
  playbackSpeedLabel: "1x",
  isFullscreen: false,
  volumeLevel: null,
  subtitlesLabel: "Audio & Subtitles",
  audioLabel: "Audio",
  sourcesLabel: "Quality",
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
  customSubtitleStyleLabel: "Use custom styling",
  forcedLabel: "Forced",
  noneLabel: "None",
  fetchSubtitlesLabel: "Tap to fetch subtitles",
  subtitleDelayLabel: "Subtitle Delay",
  resetLabel: "Reset",
  autoSyncLabel: "Auto Sync",
  reloadSmallLabel: "Reload",
  captureLineLabel: "Capture",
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
  themeAccentStrongColor: "#3c7bff",
  themeOnAccentColor: "#fff",
  themeFocusColor: "#9ecaff",
  themeSelectedSurfaceColor: "#26384f",
  themeSelectedSurfaceHoverColor: "#2d4565",
  themeSelectedRingColor: "rgba(47, 111, 237, .35)",
  themeTimelineFillColor: "#fff",
  themeTimelineTrackColor: "rgba(255, 255, 255, .28)",
  themeBufferingColor: "#fff",
  themeBufferingTrackColor: "rgba(255, 255, 255, .28)",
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
  nextEpisodeVisible: false,
  nextEpisodeHeaderLabel: "Next episode",
  nextEpisodeTitle: "",
  nextEpisodeThumbnail: "",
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
  customSubtitleStylingEnabled: true,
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
let selectedEpisodeSeason = null;
let episodeStreamFilterId = "";
let activeSubtitleLanguageKey = "";
let pendingSubtitleOptionId = "";
let pendingIsPlaying = null;
let pendingPlaybackTimer = 0;
let lastNativeIsPlaying = true;
let suppressNextPointerToggleClick = false;
let pendingCustomSubtitleStyling = null;
let pendingCustomSubtitleStylingTimer = 0;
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
let isPipLocked = false;
const pipLockButton = document.getElementById("pipLockButton");
const pipLockOverlay = document.getElementById("pipLockOverlay");
const pipLockBadge = document.getElementById("pipLockBadge");
const pipLockLabel = () => String(state.lockLabel || "Lock player controls").trim();
const pipUnlockLabel = () => String(state.unlockLabel || "Unlock player controls").trim();
const syncPipLockLabels = () => {
  const lockLabel = isPipLocked ? pipUnlockLabel() : pipLockLabel();
  if (pipLockButton) {
    pipLockButton.setAttribute("aria-label", lockLabel);
    pipLockButton.setAttribute("title", lockLabel);
  }
  if (pipLockBadge) {
    const unlockLabel = pipUnlockLabel();
    pipLockBadge.setAttribute("aria-label", unlockLabel);
    pipLockBadge.setAttribute("title", unlockLabel);
  }
};
const setPipLocked = locked => {
  isPipLocked = locked;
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
};
const prefersReducedMotion = window.matchMedia &&
  window.matchMedia("(prefers-reduced-motion: reduce)").matches;
const modalTransitionMs = prefersReducedMotion ? 1 : 240;
const chromeAutoHideDelayMs = 3000;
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
  ".center-controls",
  ".progress",
  ".modal-layer",
  ".skip-prompt",
  ".next-episode-card",
  ".hover-popover",
  ".window-controls",
].join(",");

const RELATIVE_SEEK_OFFSETS_MS = {
  seekBack: -10000,
  keyboardSeekBack: -10000,
  seekForward: 10000,
  keyboardSeekForward: 10000,
};
const send = (type, value = 0) => {
  // Optimistic +/-10s: move the timeline immediately (stacking rapid presses)
  // instead of waiting for the next native position tick.
  const offset = RELATIVE_SEEK_OFFSETS_MS[type];
  if (offset) window.__morrowSeekFeedback?.(offset);
  if (offset && state.durationMs > 0) {
    const base = pendingSeekTargetMs !== null && performance.now() < pendingSeekUntil
      ? pendingSeekTargetMs
      : (Number(state.positionMs) || 0);
    pendingSeekTargetMs = Math.max(0, Math.min(state.durationMs, base + offset));
    pendingSeekUntil = performance.now() + 8000;
    pendingSeekIssuedAt = performance.now();
    state.positionMs = pendingSeekTargetMs;
    setProgress(pendingSeekTargetMs, state.durationMs);
  }
  const bridge = window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.player;
  if (bridge) {
    bridge.postMessage({ type, value });
    return;
  }
  const webViewBridge = window.chrome && window.chrome.webview;
  if (webViewBridge) webViewBridge.postMessage({ type, value });
};

const syncFullscreenButtons = () => {
  const isFullscreen = Boolean(state.isFullscreen);
  const icon = isFullscreen ? "#icon-fullscreen-exit" : "#icon-fullscreen";
  const label = isFullscreen ? "Exit fullscreen" : "Enter fullscreen";
  if (fullscreenIcon) fullscreenIcon.setAttribute("href", icon);
  if (openingFullscreenIcon) openingFullscreenIcon.setAttribute("href", icon);
  if (fullscreenButton) fullscreenButton.setAttribute("aria-label", label);
  if (openingFullscreenButton) openingFullscreenButton.setAttribute("aria-label", label);
};

const togglePlayerFullscreen = () => {
  send("toggleFullscreen", 0);
};

const hidePlayerToast = token => {
  if (!playerToast || (token != null && token !== playerToastToken)) return;
  if (isSpeedBoosting) {
    showPlayerToast("2x", { icon: "icon-speed", persistent: true });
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
const volumeStepLevel = 0.05;

const clampVolumeLevel = level => Math.max(0, Math.min(maxVolumeLevel, level));

const volumeToastLabel = (fallbackDelta = 0) => {
  const volumeLevel = state.volumeLevel;
  if (typeof volumeLevel === "number" && Number.isFinite(volumeLevel)) {
    const percent = Math.round(clampVolumeLevel(volumeLevel) * 100);
    const mutedStr = state.mutedLabel || "Muted";
    const volumeFormat = state.volumeLevelLabelFormat || "Volume %s";
    return percent === 0 ? mutedStr : volumeFormat.replace("%s", `${percent}%`).replace("%1$s", `${percent}%`);
  }
  return "";
};

const syncVolumeControl = () => {
  if (!volumeControl || !volumeIcon) return;
  const volumeLevel = state.volumeLevel;
  const hasLevel = typeof volumeLevel === "number" && Number.isFinite(volumeLevel);
  const clampedLevel = hasLevel ? clampVolumeLevel(volumeLevel) : 1;
  const percent = Math.round(clampedLevel * 100);
  const mutedStr = state.mutedLabel || "Muted";
  const volumeFormat = state.volumeLevelLabelFormat || "Volume %s";
  const label = percent === 0 ? mutedStr : volumeFormat.replace("%s", `${percent}%`).replace("%1$s", `${percent}%`);
  volumeIcon.setAttribute("href", percent === 0 ? "#icon-volume-muted" : "#icon-volume");
  if (volumeButton) {
    const btnLabel = percent === 0 ? "Unmute" : "Mute";
    volumeButton.setAttribute("aria-label", btnLabel);
    volumeButton.setAttribute("title", `${btnLabel} · ${label}. Use ↑/↓ or the scroll wheel to adjust.`);
  }
  window.__morrowHoverPopovers?.syncVolume();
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
  // Wide windows show Netflix's side indicator instead (see __morrowSeekFeedback).
  const sideIndicator = /seek(Back|Forward)$/i.test(command) && window.matchMedia &&
    window.matchMedia("(min-width: 761px)").matches;
  if (seekLabel && !sideIndicator) {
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

const animationDelay = ms => new Promise(resolve => {
  window.setTimeout(resolve, prefersReducedMotion ? 1 : ms);
});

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

// Netflix-style age badge: a red bar on the left, "RATED <age>" in bold on the
// first line and the reasons in lower case on the second. The guide carries no
// age value today, so the strongest severity label stands in for it.
const parentalRatingText = warnings => {
  const age = String(
    state.ageRating || state.contentRating || state.certification || state.parentalRating || "",
  ).trim();
  // No age from the guide: derive one from the strongest warning (same rule as phone/TV).
  const severities = warnings.map(warning => String(warning.severity || "").toLowerCase());
  const derived = severities.some(s => s.includes("severe")) ? "18+"
    : severities.some(s => s.includes("moderate")) ? "16+"
    : severities.length ? "13+" : "";
  const value = age || derived;
  return `RATED${value ? ` ${value}` : ""}`.toUpperCase();
};

const renderParentalGuideRows = warnings => {
  parentalGuideList.innerHTML = "";
  parentalGuideLine.style.height = "";

  const heading = document.createElement("div");
  heading.className = "parental-guide-row parental-guide-rating";
  heading.textContent = parentalRatingText(warnings);
  parentalGuideList.appendChild(heading);

  const reasons = warnings
    .map(warning => warning.label.toLocaleLowerCase())
    .filter(Boolean)
    .filter((label, index, all) => all.indexOf(label) === index);
  if (reasons.length) {
    const row = document.createElement("div");
    row.className = "parental-guide-row parental-guide-reasons";
    row.textContent = reasons.join(", ");
    parentalGuideList.appendChild(row);
  }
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

  await animationDelay(5000);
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
  setColor("--theme-timeline-track", state.themeTimelineTrackColor, "rgba(255, 255, 255, .28)");
  setColor("--theme-buffering", state.themeBufferingColor, "#fff");
  setColor("--theme-buffering-track", state.themeBufferingTrackColor, "rgba(255, 255, 255, .28)");
  setColor("--theme-control-foreground", state.themeControlForegroundColor, "#fff");
  setColor("--theme-surface-elevated", state.themeSurfaceElevatedColor, "#16171d");
  setColor("--theme-surface-card", state.themeSurfaceCardColor, "rgba(255, 255, 255, .08)");
  setColor("--theme-surface-popover", state.themeSurfacePopoverColor, "rgba(255, 255, 255, .08)");
  setColor("--theme-text-primary", state.themeTextPrimaryColor, "#fff");
  setColor("--theme-text-secondary", state.themeTextSecondaryColor, "rgba(255, 255, 255, .72)");
  setColor("--theme-text-muted", state.themeTextMutedColor, "rgba(255, 255, 255, .6)");
  setColor("--theme-border-default", state.themeBorderDefaultColor, "rgba(255, 255, 255, .12)");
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

const setProgress = (positionMs, durationMs, bufferedMs = state.bufferedPositionMs) => {
  const percent = durationMs > 0 ? Math.max(0, Math.min(100, positionMs / durationMs * 100)) : 0;
  const bufferedPercent = durationMs > 0 ? Math.max(percent, Math.min(100, (bufferedMs || 0) / durationMs * 100)) : 0;
  seek.value = Math.round(percent * 10);
  // A range thumb's centre travels from r to (width - r), not 0..width; align the red fill
  // with it so the line never pokes out to the left of (or past) the dot. r = 8px (16px thumb).
  const thumbAligned = fraction => `calc(8px + (100% - 16px) * ${(fraction / 100).toFixed(5)})`;
  seek.style.setProperty("--progress", thumbAligned(percent));
  seek.style.setProperty("--buffered", thumbAligned(bufferedPercent));
  positionLabel.textContent = formatTime(positionMs);
  durationLabel.textContent = formatTime(durationMs);
  if (timeLabel) {
    // Netflix shows the time remaining next to the timeline.
    timeLabel.textContent = durationMs > 0 ? formatTime(Math.max(0, durationMs - positionMs)) : formatTime(positionMs);
  }
  syncVolumeControl();
};

const setText = (element, text) => {
  element.textContent = text || "";
  element.hidden = !text;
};

const setVisible = (element, visible) => {
  element.hidden = !visible;
};

const setActionButtonLabel = (command, label) => {
  const button = document.querySelector(`.action[data-command="${command}"]`);
  if (!button) return;
  const text = String(label || "").trim();
  if (!text) return;
  button.setAttribute("aria-label", text);
  button.setAttribute("title", text);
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

// True once the video has played to its end (mpv keeps the last frame, often black,
// and pauses). The controls then stay up with the cursor visible, and the "You're
// watching" pause screen (which hides the back button and timeline) is not used, so
// the viewer always has Back / Replay / Next instead of a black screen.
let playbackEnded = false;
const PLAYBACK_END_TOLERANCE_MS = 1500;
const isPlaybackAtEnd = (durationMs, positionMs, paused, loading) => Boolean(
  durationMs > 0 && paused && !loading && positionMs >= durationMs - PLAYBACK_END_TOLERANCE_MS,
);

const resetPauseMetadataTimer = () => {
  window.clearTimeout(pauseMetadataTimer);
  pauseMetadataTimer = 0;
  pauseMetadataReady = false;
  pauseMetadataEligibilityKey = "";
};

const syncPauseMetadataTimer = showOpening => {
  const durationMs = Math.max(0, Number(state.durationMs) || 0);
  const eligible = Boolean(!state.isPlaying && !state.isLoading && durationMs > 0 && !showOpening && !playbackEnded);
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
  }, prefersReducedMotion ? 1 : PAUSE_SCREEN_IDLE_MS);
};

// "You're watching": only after ~5 s paused with no mouse movement. Any movement hides it and
// starts the 5 s over; unpausing hides it (eligibility drops and the timer resets).
const PAUSE_SCREEN_IDLE_MS = 5000;
const restartPauseMetadataIdle = () => {
  if (!pauseMetadataEligibilityKey) return;
  const wasVisible = pauseMetadataOverlay.classList.contains("visible");
  window.clearTimeout(pauseMetadataTimer);
  pauseMetadataReady = false;
  if (wasVisible) {
    pauseMetadataOverlay.classList.remove("visible");
    pauseMetadataOverlay.setAttribute("aria-hidden", "true");
    root.classList.remove("pause-screen-active");
  }
  pauseMetadataTimer = window.setTimeout(() => {
    pauseMetadataTimer = 0;
    pauseMetadataReady = true;
    renderChrome();
  }, prefersReducedMotion ? 1 : PAUSE_SCREEN_IDLE_MS);
};
document.addEventListener("pointermove", restartPauseMetadataIdle, { passive: true });
document.addEventListener("pointerdown", restartPauseMetadataIdle, { passive: true });
document.addEventListener("wheel", restartPauseMetadataIdle, { passive: true });

const renderPauseMetadataOverlay = showOpening => {
  syncPauseMetadataTimer(showOpening);

  const logoUrl = setImageSource(pauseLogo, state.pauseOverlayLogo);
  const titleText = String(state.title || "").trim();
  const episodeInfo = String(state.pauseOverlayEpisodeInfo || "").trim();
  const episodeTitleText = String(state.pauseOverlayEpisodeTitle || "").trim();
  const descriptionText = String(state.pauseOverlayDescription || "").trim();
  const showOverlay = Boolean(
    pauseMetadataReady &&
    !activeModal &&
    !(window.__morrowHoverPopovers && window.__morrowHoverPopovers.isOpen()) &&
    !showOpening,
  );
  root.classList.toggle("pause-screen-active", showOverlay);

  pauseWatchingLabel.textContent = state.pauseOverlayWatchingLabel || "You're watching";
  pauseStateLabel.textContent = state.pauseOverlayPausedLabel || "Paused";
  // Netflix shows the show's name as text here, not the logo art.
  pauseLogo.hidden = Boolean(titleText || !logoUrl);
  pauseTitle.textContent = titleText;
  pauseTitle.hidden = !titleText;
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
  audio: audioModal,
  subtitles: subtitleModal,
  speed: speedModal,
  sources: sourceModal,
  episodes: episodesModal,
  submitIntro: submitIntroModal,
  p2pConsent: p2pConsentModal,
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
    // Commit the closed (transparent, offset) style first; otherwise the browser jumps
    // straight from display:none to the open state and the fade/slide never plays.
    void modal.offsetWidth;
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
  modalElements.forEach(modal => {
    setModalVisibility(modal, false, animated);
  });
  if (notifyDismiss && closingModal === "p2pConsent") {
    send("cancelP2pForPlayerControls", 0);
  }
  renderChrome();
};

const openPlayerModal = modal => {
  if (modal === "audio") modal = "subtitles";
  const targetModal = modalByName[modal];
  if (!targetModal) {
    closePlayerModal(false);
    return;
  }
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
  if (modal === "subtitles") {
    // Leaving the stand-alone appearance page: back to the normal Audio & Subtitles layout.
    if (subtitleModal.classList.contains("appearance-only")) {
      subtitleModal.classList.remove("appearance-only", "show-track-settings");
    }
    resetSubtitleSelectionState();
  }
  renderActiveModal();
  modalElements.forEach(modalElement => {
    setModalVisibility(modalElement, modalElement === targetModal);
  });
  renderChrome();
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

const appendEmptyTrackState = (container, label) => {
  const empty = document.createElement("div");
  empty.className = "track-empty";
  empty.textContent = label;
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

const renderSpeedOptionList = () => {
  if (!speedOptionList) return;
  speedOptionList.textContent = "";
  if (speedPanelTitle) {
    speedPanelTitle.textContent = state.speedPanelTitle || "Playback Speed";
  }

  const currentSpeedStr = String(state.playbackSpeedLabel || "1x");
  const currentSpeedNum = parseFloat(currentSpeedStr.replace("x", "")) || 1.0;

  speedOptions.forEach(opt => {
    const isSelected = Math.abs(currentSpeedNum - opt.value) < 0.05;
    const row = document.createElement("button");
    row.type = "button";
    row.className = `track-row${isSelected ? " selected" : ""}`;
    row.addEventListener("click", event => {
      event.stopPropagation();
      send("setPlaybackSpeed", opt.value);
      window.setTimeout(closePlayerModal, 120);
    });
    const labelElement = document.createElement("span");
    labelElement.className = "track-label";
    labelElement.textContent = opt.label;
    row.appendChild(labelElement);
    row.appendChild(buildCheckIcon());
    speedOptionList.appendChild(row);
  });
};

const renderAudioTrackList = () => {
  audioPanelTitle.textContent = state.audioLabel || "Audio";
  audioTrackList.textContent = "";
  const tracks = normalizeTracks(state.audioTracks);
  if (tracks.length === 0) {
    appendEmptyTrackState(audioTrackList, state.noAudioTracksLabel || "No audio tracks available");
    return;
  }
  tracks.forEach(track => {
    const row = document.createElement("button");
    row.type = "button";
    row.className = `track-row audio-track-row${track.selected ? " selected" : ""}`;
    row.addEventListener("click", event => {
      event.stopPropagation();
      send("selectAudioTrack", trackIdValue(track));
    });
    const copy = document.createElement("span");
    copy.className = "audio-track-copy";
    const name = document.createElement("span");
    name.className = "audio-track-name";
    const language = normalizedLanguageCode(track.language);
    name.textContent = language && language !== "und" && language !== "__unknown__"
      ? displayLanguageName(language)
      : (track.label || `Track ${Number(track.index || 0) + 1}`);
    copy.appendChild(name);
    row.appendChild(copy);
    row.appendChild(buildCheckIcon());
    audioTrackList.appendChild(row);
  });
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

const appendSubtitleLanguageRow = item => {
  const row = document.createElement("button");
  row.type = "button";
  row.className = `track-row subtitle-language-row${item.key === activeSubtitleLanguageKey ? " selected" : ""}`;
  row.addEventListener("click", event => {
    event.stopPropagation();
    activeSubtitleLanguageKey = item.key;
    const options = subtitleSelectionOptions().filter(option => option.languageKey === item.key);
    pendingSubtitleOptionId = options.some(option => option.id === pendingSubtitleOptionId) ? pendingSubtitleOptionId : "";
    if (item.key === "__off__") send("selectBuiltInSubtitleTrack", -1);
    renderSubtitleModal();
    if (event.detail === 0 && item.key !== "__off__") {
      window.requestAnimationFrame(() => {
        const firstOption = addonSubtitleList.querySelector('.track-row:not([disabled]):not([hidden])');
        if (firstOption) firstOption.focus();
      });
    }
  });
  const label = document.createElement("span");
  label.className = "track-label";
  label.textContent = item.label;
  row.appendChild(label);
  if (item.count > 0) {
    const count = document.createElement("span");
    count.className = "subtitle-count";
    count.textContent = String(item.count);
    row.appendChild(count);
  }
  subtitleTrackList.appendChild(row);
};

const appendSubtitleOptionRow = option => {
  const selected = option.id === pendingSubtitleOptionId || (!pendingSubtitleOptionId && option.selected);
  const row = document.createElement("button");
  row.type = "button";
  row.className = `track-row subtitle-option-row${selected ? " selected" : ""}`;
  row.addEventListener("click", event => {
    event.stopPropagation();
    activeSubtitleLanguageKey = option.languageKey;
    pendingSubtitleOptionId = option.id;
    if (option.kind === "builtIn") send("selectBuiltInSubtitleTrack", option.index);
    else send("selectAddonSubtitle", option.index);
    renderSubtitleModal();
  });
  const copy = document.createElement("span");
  copy.className = "subtitle-option-copy";
  const source = document.createElement("span");
  source.className = "subtitle-source-chip";
  source.textContent = option.sourceLabel;
  copy.appendChild(source);
  const title = document.createElement("span");
  title.className = "subtitle-option-title";
  title.textContent = option.title;
  copy.appendChild(title);
  if (option.metadata) {
    const metadata = document.createElement("span");
    metadata.className = "subtitle-option-metadata";
    metadata.textContent = option.metadata;
    copy.appendChild(metadata);
  }
  row.appendChild(copy);
  row.appendChild(buildCheckIcon());
  addonSubtitleList.appendChild(row);
};

const appendSubtitleOptionsEmptyState = (label, fetch = false) => {
  if (!fetch) {
    appendEmptyTrackState(addonSubtitleList, label);
    return;
  }
  const row = document.createElement("button");
  row.type = "button";
  row.className = "track-row subtitle-fetch-row";
  row.addEventListener("click", event => {
    event.stopPropagation();
    send("fetchAddonSubtitles", 0);
  });
  const labelElement = document.createElement("span");
  labelElement.className = "track-label";
  labelElement.textContent = label;
  row.appendChild(labelElement);
  addonSubtitleList.appendChild(row);
};

const renderSubtitleSelectionRails = () => {
  const options = subtitleSelectionOptions();
  const languages = subtitleLanguages();
  const selected = selectedSubtitleOption(options);
  if (!languages.some(language => language.key === activeSubtitleLanguageKey)) {
    const selectedLanguage = languages.find(language => language.selected);
    activeSubtitleLanguageKey = selectedLanguage ? selectedLanguage.key : (selected ? selected.languageKey : "__off__");
  }
  if (!pendingSubtitleOptionId && selected && selected.languageKey === activeSubtitleLanguageKey) {
    pendingSubtitleOptionId = selected.id;
  }
  subtitleTrackList.textContent = "";
  languages.forEach(appendSubtitleLanguageRow);
  addonSubtitleList.textContent = "";
  const off = document.createElement("button");
  off.type = "button";
  off.className = "track-row" + (activeSubtitleLanguageKey === "__off__" ? " selected" : "");
  off.textContent = state.noneLabel || "Off";
  off.appendChild(buildCheckIcon());
  off.addEventListener("click", event => {
    event.stopPropagation();
    activeSubtitleLanguageKey = "__off__";
    pendingSubtitleOptionId = "";
    send("selectBuiltInSubtitleTrack", -1);
    renderSubtitleModal();
  });
  addonSubtitleList.appendChild(off);
  options.forEach(appendSubtitleOptionRow);
  if (options.length === 0) appendSubtitleOptionsEmptyState(
    state.isLoadingAddonSubtitles ? "Loading subtitles..." : (state.fetchSubtitlesLabel || "Fetch subtitles"),
    !state.isLoadingAddonSubtitles,
  );
  const styleVisible = subtitleModal.classList.contains("show-track-settings");
  subtitleStyleRail.hidden = !styleVisible;
  subtitleStyleRail.parentElement.classList.toggle("style-visible", styleVisible);
  if (styleVisible) renderSubtitleStylePanel();
};

const formatDelay = delayMs => {
  const value = Number(delayMs) || 0;
  const sign = value >= 0 ? "+" : "-";
  const absolute = Math.abs(value);
  const seconds = Math.floor(absolute / 1000);
  const millis = absolute % 1000;
  return `${sign}${seconds}.${String(millis).padStart(3, "0")}s`;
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
    swatch.className = `swatch${parsed.alpha === 0 ? " transparent" : ""}${sameRgb(color, selectedColor) ? " selected" : ""}`;
    swatch.style.setProperty("--swatch", parsed.css);
    swatch.addEventListener("click", event => {
      event.stopPropagation();
      send(eventType, index);
    });
    container.appendChild(swatch);
  });
};

const renderAutoSyncCues = () => {
  autoSyncCueList.textContent = "";
  autoSyncReload.disabled = !state.hasSelectedAddonSubtitle;
  autoSyncCapture.disabled = !state.hasSelectedAddonSubtitle;
  if (!state.hasSelectedAddonSubtitle) {
    autoSyncStatus.textContent = state.selectAddonSubtitleFirstLabel || "Select an addon subtitle first";
    return;
  }
  if (state.subtitleAutoSyncIsLoading) {
    autoSyncStatus.textContent = state.loadingSubtitleLinesLabel || "Loading subtitle lines...";
  } else if (state.subtitleAutoSyncErrorMessage) {
    autoSyncStatus.textContent = state.subtitleAutoSyncErrorMessage;
  } else if (Number(state.subtitleAutoSyncCapturedPositionMs) >= 0 && normalizeItems(state.subtitleAutoSyncCues).length === 0) {
    autoSyncStatus.textContent = state.noSubtitleLinesFoundLabel || "No subtitle lines found";
  } else {
    autoSyncStatus.textContent = "";
  }
  normalizeItems(state.subtitleAutoSyncCues).forEach(cue => {
    const row = document.createElement("button");
    row.type = "button";
    row.className = "sync-cue";
    row.addEventListener("click", event => {
      event.stopPropagation();
      send("subtitleAutoSyncCue", Number(cue.index) || 0);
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

const renderSubtitleStylePanel = () => {
  const style = state.subtitleStyle || {};
  const storedCustomStyling = state.customSubtitleStylingEnabled !== false;
  if (pendingCustomSubtitleStyling !== null && pendingCustomSubtitleStyling === storedCustomStyling) {
    pendingCustomSubtitleStyling = null;
    window.clearTimeout(pendingCustomSubtitleStylingTimer);
    pendingCustomSubtitleStylingTimer = 0;
  }
  const customStylingEnabled = pendingCustomSubtitleStyling ?? storedCustomStyling;
  subtitleDelayLabel.textContent = state.subtitleDelayLabel || "Subtitle Delay";
  subtitleDelayValue.textContent = formatDelay(state.subtitleDelayMs);
  subtitleDelayReset.textContent = state.resetLabel || "Reset";
  autoSyncLabel.textContent = state.autoSyncLabel || "Auto Sync";
  autoSyncReload.textContent = state.reloadSmallLabel || "Reload";
  autoSyncCapture.textContent = state.captureLineLabel || "Capture";
  customSubtitleStyleLabel.textContent = state.customSubtitleStyleLabel || "Use custom styling";
  customSubtitleStyleToggle.textContent = customStylingEnabled
    ? (state.onLabel || "On")
    : (state.offLabel || "Off");
  customSubtitleStyleToggle.classList.toggle("primary", customStylingEnabled);
  customSubtitleStyleToggle.setAttribute("aria-pressed", customStylingEnabled ? "true" : "false");
  customSubtitleStyleControls.classList.toggle("disabled", !customStylingEnabled);
  customSubtitleStyleControls.setAttribute("aria-disabled", customStylingEnabled ? "false" : "true");
  fontSizeLabel.textContent = state.fontSizeLabel || "Font Size";
  fontSizeValue.textContent = `${Number(style.fontSizeSp) || 18}sp`;
  outlineLabel.textContent = state.outlineLabel || "Outline";
  outlineToggle.textContent = style.outlineEnabled ? (state.onLabel || "On") : (state.offLabel || "Off");
  outlineToggle.classList.toggle("primary", Boolean(style.outlineEnabled));
  boldLabel.textContent = state.boldLabel || "Bold";
  boldToggle.textContent = style.bold ? (state.onLabel || "On") : (state.offLabel || "Off");
  boldToggle.classList.toggle("primary", Boolean(style.bold));
  bottomOffsetLabel.textContent = state.bottomOffsetLabel || "Bottom Offset";
  bottomOffsetValue.textContent = String(Number(style.bottomOffset) || 0);
  subtitleColorLabel.textContent = state.colorLabel || "Color";
  textOpacityLabel.textContent = state.textOpacityLabel || "Text Opacity";
  const textAlpha = Math.round((parseArgb(style.textColor).alpha / 255) * 100);
  textOpacityValue.textContent = `${textAlpha}%`;
  outlineColorLabel.textContent = state.outlineColorLabel || "Outline Color";
  subtitleStyleReset.textContent = state.resetDefaultsLabel || "Reset Defaults";
  renderSwatches(subtitleColorSwatches, state.subtitleColorSwatches, style.textColor, "subtitleTextColor");
  renderSwatches(outlineColorSwatches, state.subtitleOutlineColorSwatches, style.outlineColor, "subtitleOutlineColor");
  renderAutoSyncCues();
  renderSubtitleAppearance(style, customStylingEnabled);
};

// ----- Subtitle appearance (preview, style presets, size) -----
// Presets only use values the existing commands can set: text colour (from the colour
// swatches), text opacity, bold, outline on/off and outline colour. There is no command
// for a drop shadow or a background box, so those looks are left out.
const SUBTITLE_PRESETS = [
  { id: "default", label: "Default", text: "#FFFFFF", bold: false, outline: true, outlineColor: "#000000", opacity: 100 },
  { id: "bold", label: "Bold", text: "#FFFFFF", bold: true, outline: true, outlineColor: "#000000", opacity: 100 },
  { id: "yellow", label: "Yellow", text: "#FFD700", bold: false, outline: true, outlineColor: "#000000", opacity: 100 },
  { id: "plain", label: "No outline", text: "#FFFFFF", bold: false, outline: false, outlineColor: "#000000", opacity: 100 },
];
const SUBTITLE_SIZES = [
  { label: "Small", sp: 14 },
  { label: "Medium", sp: 18 },
  { label: "Large", sp: 24 },
];
const subtitlePresetRow = document.getElementById("subtitlePresetRow");
const subtitleSizeRow = document.getElementById("subtitleSizeRow");
const subtitleAppearance = document.getElementById("subtitleAppearance");
const subtitlePreviewText = document.getElementById("subtitlePreviewText");
let subtitlePresetRunId = 0;

const subtitleTextAlphaPercent = style => Math.round((parseArgb(style.textColor).alpha / 255) * 100);

const subtitleOutlineShadow = (color, px) => {
  const offsets = [[-1, -1], [0, -1], [1, -1], [-1, 0], [1, 0], [-1, 1], [0, 1], [1, 1]];
  return offsets.map(([x, y]) => `${x * px}px ${y * px}px 0 ${color}`).join(", ");
};

const applySubtitleLook = (element, look, fontPx) => {
  const text = parseArgb(look.textColor);
  element.style.color = text.css;
  element.style.fontWeight = look.bold ? "700" : "500";
  element.style.textShadow = look.outlineEnabled
    ? subtitleOutlineShadow(parseArgb(look.outlineColor).css, Math.max(1, Math.round(fontPx / 14)))
    : "none";
  element.style.fontSize = `${fontPx}px`;
};

const presetLook = preset => ({
  textColor: `#${Math.round(preset.opacity * 2.55).toString(16).padStart(2, "0")}${preset.text.slice(1)}`,
  bold: preset.bold,
  outlineEnabled: preset.outline,
  outlineColor: `#FF${preset.outlineColor.slice(1)}`,
});

const presetMatches = (preset, style) =>
  sameRgb(style.textColor, preset.text) &&
  Math.abs(subtitleTextAlphaPercent(style) - preset.opacity) <= 2 &&
  Boolean(style.bold) === preset.bold &&
  Boolean(style.outlineEnabled) === preset.outline &&
  (!preset.outline || sameRgb(style.outlineColor, preset.outlineColor));

const swatchIndex = (swatches, color) =>
  (Array.isArray(swatches) ? swatches : []).findIndex(swatch => sameRgb(swatch, color));

// Each command changes one value on the native side, so the steps run one at a time and
// each waits for the new value to come back before the next one is sent.
const runSubtitleSteps = async steps => {
  const runId = ++subtitlePresetRunId;
  for (const step of steps) {
    if (runId !== subtitlePresetRunId) return;
    if (step.done()) continue;
    step.run();
    const startedAt = performance.now();
    while (!step.done() && performance.now() - startedAt < 1200) {
      await new Promise(resolve => window.setTimeout(resolve, 40));
      if (runId !== subtitlePresetRunId) return;
    }
  }
};

const applySubtitlePreset = preset => {
  const textIndex = swatchIndex(state.subtitleColorSwatches, preset.text);
  const outlineIndex = swatchIndex(state.subtitleOutlineColorSwatches, preset.outlineColor);
  const style = () => state.subtitleStyle || {};
  runSubtitleSteps([
    { done: () => sameRgb(style().textColor, preset.text), run: () => send("subtitleTextColor", textIndex) },
    { done: () => Math.abs(subtitleTextAlphaPercent(style()) - preset.opacity) <= 2, run: () => send("subtitleTextOpacity", preset.opacity) },
    { done: () => Boolean(style().bold) === preset.bold, run: () => send("subtitleBoldToggle", 0) },
    preset.outline
      ? {
          done: () => Boolean(style().outlineEnabled) && sameRgb(style().outlineColor, preset.outlineColor),
          run: () => send("subtitleOutlineColor", outlineIndex),
        }
      : { done: () => !style().outlineEnabled, run: () => send("subtitleOutlineToggle", 0) },
  ]);
};

const renderSubtitleAppearance = (style, customStylingEnabled) => {
  if (!subtitleAppearance) return;
  const fontSize = Number(style.fontSizeSp) || 18;
  applySubtitleLook(subtitlePreviewText, style, Math.round(fontSize * 1.25));

  subtitlePresetRow.textContent = "";
  subtitlePresetRow.classList.toggle("disabled", !customStylingEnabled);
  SUBTITLE_PRESETS.forEach(preset => {
    if (swatchIndex(state.subtitleColorSwatches, preset.text) < 0) return;
    if (preset.outline && swatchIndex(state.subtitleOutlineColorSwatches, preset.outlineColor) < 0) return;
    const selected = presetMatches(preset, style);
    const card = document.createElement("button");
    card.type = "button";
    card.className = `sub-preset${selected ? " selected" : ""}`;
    card.setAttribute("role", "radio");
    card.setAttribute("aria-checked", selected ? "true" : "false");
    card.disabled = !customStylingEnabled;
    const sample = document.createElement("span");
    sample.className = "sub-preset-sample";
    const sampleText = document.createElement("span");
    sampleText.textContent = "Aa";
    applySubtitleLook(sampleText, presetLook(preset), 24);
    sample.appendChild(sampleText);
    card.appendChild(sample);
    const label = document.createElement("span");
    label.className = "sub-preset-label";
    label.textContent = preset.label;
    card.appendChild(label);
    card.addEventListener("click", event => {
      event.stopPropagation();
      subtitlePresetRow.querySelectorAll(".sub-preset.selected").forEach(other => other.classList.remove("selected"));
      card.classList.add("selected");
      applySubtitlePreset(preset);
    });
    subtitlePresetRow.appendChild(card);
  });

  subtitleSizeRow.textContent = "";
  SUBTITLE_SIZES.forEach(size => {
    const selected = fontSize === size.sp;
    const option = document.createElement("button");
    option.type = "button";
    option.className = `sub-size${selected ? " selected" : ""}`;
    option.setAttribute("role", "radio");
    option.setAttribute("aria-checked", selected ? "true" : "false");
    const sample = document.createElement("span");
    sample.className = "sub-size-sample";
    sample.textContent = "Aa";
    sample.style.fontSize = `${Math.round(size.sp * 0.9)}px`;
    option.appendChild(sample);
    const label = document.createElement("span");
    label.textContent = size.label;
    option.appendChild(label);
    option.addEventListener("click", event => {
      event.stopPropagation();
      const current = Number((state.subtitleStyle || {}).fontSizeSp) || 18;
      if (current === size.sp) return;
      subtitleSizeRow.querySelectorAll(".sub-size.selected").forEach(other => other.classList.remove("selected"));
      option.classList.add("selected");
      send("subtitleFontSizeDelta", size.sp - current);
    });
    subtitleSizeRow.appendChild(option);
  });
};

const renderSubtitleModal = () => {
  subtitlePanelTitle.textContent = `${state.audioLabel || "Audio"} & ${state.subtitlesPanelTitle || "Subtitles"}`;
  renderAudioTrackList();
  subtitleLanguageRailTitle.textContent = state.subtitleLanguagesLabel || "Languages";
  subtitleOptionsRailTitle.textContent = state.subtitlesPanelTitle || "Subtitles";
  subtitleStyleRailTitle.textContent = state.subtitleStyleTabLabel || "Style";
  renderSubtitleSelectionRails();
  const appearanceOnly = subtitleModal.classList.contains("appearance-only");
  const settingsButton = document.getElementById("trackSettingsButton");
  if (appearanceOnly) subtitlePanelTitle.textContent = "Subtitle appearance";
  if (settingsButton) settingsButton.textContent = appearanceOnly ? (state.panelCloseLabel || "Done") : "Subtitle settings";
};

const normalizeItems = items =>
  Array.isArray(items) ? items.filter(item => item && typeof item === "object") : [];

const appendFilterChip = (container, label, selected, onSelect, isLoading = false, hasError = false) => {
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
  chip.addEventListener("click", event => {
    event.stopPropagation();
    onSelect();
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

const buildSourceRow = (item, onSelect) => {
  const row = document.createElement("button");
  row.type = "button";
  row.className = `track-row stream-row source-row${item.isCurrent ? " selected" : ""}${item.isEnabled === false ? " disabled" : ""}`;
  row.disabled = item.isEnabled === false;
  row.addEventListener("click", event => {
    event.stopPropagation();
    onSelect(item);
  });

  const copy = document.createElement("span");
  copy.className = "track-copy";

  const top = document.createElement("span");
  top.className = "track-row-top";
  const name = document.createElement("span");
  name.className = "stream-name";
  name.textContent = item.label || "Stream";
  top.appendChild(name);
  if (item.isCurrent) {
    const chip = document.createElement("span");
    chip.className = "status-chip";
    chip.textContent = state.playingLabel || "Playing";
    top.appendChild(chip);
  }

  let subtitle = null;
  if (item.subtitle) {
    subtitle = document.createElement("span");
    subtitle.className = "stream-subtitle";
    subtitle.textContent = item.subtitle;
  }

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

  const isTopPlacement = (item.badgePlacement || "").toUpperCase() === "TOP";
  const badges = Array.isArray(item.badges) ? item.badges.filter(b => b && b.imageURL) : [];
  const hasSize = Boolean(item.formattedSize);
  let badgeRow = null;
  if (badges.length > 0 || hasSize) {
    badgeRow = document.createElement("span");
    badgeRow.className = `stream-badge-row${isTopPlacement ? " badge-placement-top" : ""}`;

    badges.forEach(badge => {
      const container = document.createElement("span");
      container.className = "stream-badge-chip-container";
      
      const tagStyle = (badge.tagStyle || "").trim().toLowerCase();
      const isFilled = tagStyle === "filled";
      
      if (badge.tagColor && isFilled) {
        const bg = formatCssColor(badge.tagColor);
        if (bg) container.style.backgroundColor = bg;
      }
      
      if (badge.borderColor) {
        const borderCol = formatCssColor(badge.borderColor);
        if (borderCol) container.style.border = `1px solid ${borderCol}`;
      }

      const img = document.createElement("img");
      img.className = "stream-badge-chip-img";
      img.alt = badge.name || "";
      img.loading = "lazy";
      setImageSource(img, badge.imageURL);
      container.appendChild(img);
      badgeRow.appendChild(container);
    });

    if (hasSize) {
      const sizeBadge = document.createElement("span");
      sizeBadge.className = "stream-size-badge";
      sizeBadge.textContent = item.formattedSize;
      badgeRow.appendChild(sizeBadge);
    }
  }

  if (isTopPlacement) {
    if (badgeRow) copy.appendChild(badgeRow);
    copy.appendChild(top);
    if (subtitle) copy.appendChild(subtitle);
  } else {
    copy.appendChild(top);
    if (subtitle) copy.appendChild(subtitle);
    if (badgeRow) copy.appendChild(badgeRow);
  }

  row.appendChild(copy);

  if (item.showAddonLogo && (item.addonLogo || item.addonName)) {
    const addonCol = document.createElement("span");
    addonCol.className = "stream-addon-col";

    if (item.addonLogo) {
      const logoImg = document.createElement("img");
      logoImg.className = "stream-addon-logo";
      logoImg.alt = item.addonName || "";
      setImageSource(logoImg, item.addonLogo);
      addonCol.appendChild(logoImg);
    }

    if (item.addonName) {
      const addonLabel = document.createElement("span");
      addonLabel.className = "stream-addon-label";
      addonLabel.textContent = item.addonName;
      addonCol.appendChild(addonLabel);
    }

    row.appendChild(addonCol);
  }

  return row;
};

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
    const item = sourceVirtualItems[index];
    const wrapper = document.createElement("div");
    wrapper.className = "source-virtual-row";
    wrapper.style.transform = `translateY(${sourceVirtualOffsets[index]}px)`;
    const row = buildSourceRow(item, selected => {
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

// Video quality chips (ids match Kotlin VideoQuality; index = enum ordinal).
const VIDEO_QUALITIES = [
  { id: "auto", label: "Auto" },
  { id: "max", label: "Max" },
  { id: "high", label: "720p" },
  { id: "mid", label: "480p" },
  { id: "low", label: "360p" },
];
const qualityChipRow = document.getElementById("qualityChipRow");
const renderQualityChips = () => {
  if (!qualityChipRow) return;
  const current = String(state.videoQualityId || "max");
  qualityChipRow.textContent = "";
  const label = document.createElement("span");
  label.className = "quality-row-label";
  label.textContent = "Quality";
  qualityChipRow.appendChild(label);
  VIDEO_QUALITIES.forEach((quality, index) => {
    const chip = document.createElement("button");
    chip.type = "button";
    chip.className = "quality-chip" + (quality.id === current ? " selected" : "");
    chip.textContent = quality.label;
    chip.addEventListener("click", event => {
      event.stopPropagation();
      state.videoQualityId = quality.id;
      renderQualityChips();
      send("selectVideoQuality", index);
    });
    qualityChipRow.appendChild(chip);
  });
};

const renderSourceModal = () => {
  renderQualityChips();
  sourcePanelTitle.textContent = state.sourcesPanelTitle || "Sources";
  sourceReloadButton.textContent = state.reloadLabel || "Reload";
  sourceCloseButton.textContent = state.panelCloseLabel || "Close";
  sourceContextLabel.textContent = state.episodeText || state.title || "";
  sourceContextLabel.hidden = !sourceContextLabel.textContent;

  const filters = normalizeItems(state.sourceFilters);
  if (sourceFilterId && !filters.some(filter => String(filter.id || "") === sourceFilterId)) {
    sourceFilterId = "";
  }
  renderFilterRow(sourceFilterList, filters, sourceFilterId, id => {
    sourceFilterId = id;
    sourceList.scrollTop = 0;
    renderSourceModal();
  });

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
    );
    return;
  }
  const nextKey = sourceKeyForItems(items);
  if (nextKey !== sourceVirtualKey) {
    resetSourceVirtualState(items, nextKey);
    sourceList.scrollTop = 0;
  } else {
    sourceVirtualItems = items;
  }
  sourceList.classList.add("virtualized");
  sourceVirtualSpacer = document.createElement("div");
  sourceVirtualSpacer.className = "source-virtual-spacer";
  sourceList.appendChild(sourceVirtualSpacer);
  rebuildSourceVirtualLayout();
  renderSourceVirtualRows();
};

const appendEpisodeRow = (container, item) => {
  const row = document.createElement("button");
  row.type = "button";
  row.className = `track-row episode-row${item.isCurrent ? " selected" : ""}`;
  if (item.isCurrent) row.setAttribute("aria-current", "true");
  row.addEventListener("click", event => {
    event.stopPropagation();
    send("selectEpisode", Number(item.index) || 0);
  });

  const thumb = document.createElement("span");
  thumb.className = `episode-thumb${state.blurUnwatchedEpisodes && !item.isWatched && !item.isCurrent ? " blurred" : ""}`;
  if (item.thumbnail) {
    const image = document.createElement("img");
    image.alt = "";
    image.loading = "lazy";
    setImageSource(image, item.thumbnail);
    thumb.appendChild(image);
  }
  if (item.code) {
    const code = document.createElement("span");
    code.className = "episode-code";
    code.textContent = item.code;
    thumb.appendChild(code);
  }
  if (item.isWatched) {
    const watched = document.createElement("span");
    watched.className = "episode-watched";
    watched.appendChild(buildCheckIcon());
    thumb.appendChild(watched);
  }
  row.appendChild(thumb);

  const copy = document.createElement("span");
  copy.className = "episode-copy";
  const name = document.createElement("span");
  name.className = "episode-name";
  name.textContent = item.title || item.code || "Episode";
  copy.appendChild(name);
  if (item.released) {
    const released = document.createElement("span");
    released.className = "episode-release";
    released.textContent = item.released;
    copy.appendChild(released);
  }
  if (item.overview) {
    const overview = document.createElement("span");
    overview.className = "episode-overview";
    overview.textContent = item.overview;
    copy.appendChild(overview);
  }
  row.appendChild(copy);
  container.appendChild(row);
};

// Episode name tooltip for the number boxes, shown almost immediately on hover.
const EPISODE_TOOLTIP_DELAY_MS = 250;
let episodeTooltipEl = null;
let episodeTooltipTimer = null;
const hideEpisodeTooltip = () => {
  if (episodeTooltipTimer) { clearTimeout(episodeTooltipTimer); episodeTooltipTimer = null; }
  if (episodeTooltipEl) episodeTooltipEl.classList.remove("visible");
};
const attachEpisodeTooltip = (box, item) => {
  const title = String(item.title || "").trim();
  const code = String(item.code || "").trim();
  if (!title && !code) return;
  box.setAttribute("aria-label", [code, title].filter(Boolean).join(" · "));
  box.addEventListener("mouseenter", () => {
    hideEpisodeTooltip();
    episodeTooltipTimer = setTimeout(() => {
      if (!episodeTooltipEl) {
        episodeTooltipEl = document.createElement("div");
        episodeTooltipEl.className = "episode-box-tooltip";
        document.body.appendChild(episodeTooltipEl);
      }
      episodeTooltipEl.textContent = "";
      const meta = document.createElement("span");
      meta.className = "tip-meta";
      meta.textContent = [code, item.isFiller ? "FILLER" : ""].filter(Boolean).join(" · ");
      if (meta.textContent) episodeTooltipEl.appendChild(meta);
      episodeTooltipEl.appendChild(document.createTextNode(title || code));
      const rect = box.getBoundingClientRect();
      episodeTooltipEl.style.left = "0px";
      episodeTooltipEl.style.top = "0px";
      episodeTooltipEl.classList.add("visible");
      const tip = episodeTooltipEl.getBoundingClientRect();
      const left = Math.min(Math.max(8, rect.left + rect.width / 2 - tip.width / 2), window.innerWidth - tip.width - 8);
      const top = rect.top - tip.height - 8 >= 8 ? rect.top - tip.height - 8 : rect.bottom + 8;
      episodeTooltipEl.style.left = `${left}px`;
      episodeTooltipEl.style.top = `${top}px`;
    }, EPISODE_TOOLTIP_DELAY_MS);
  });
  box.addEventListener("mouseleave", hideEpisodeTooltip);
  box.addEventListener("click", hideEpisodeTooltip);
};

// Vertical mouse wheel scrolls horizontal chip rows (seasons, sources).
document.addEventListener("wheel", event => {
  const row = event.target && event.target.closest ? event.target.closest(".filter-row") : null;
  if (!row || row.scrollWidth <= row.clientWidth) return;
  if (Math.abs(event.deltaY) <= Math.abs(event.deltaX)) return;
  row.scrollLeft += event.deltaY;
  event.preventDefault();
}, { passive: false });

const appendEpisodeBox = (container, item) => {
  const box = document.createElement("button");
  box.type = "button";
  const classes = ["episode-box"];
  if (item.isFiller) classes.push("filler");
  if (item.isCurrent) classes.push("current");
  else if (item.isWatched) classes.push("watched");
  box.className = classes.join(" ");
  const number = Number(item.episode);
  box.textContent = Number.isFinite(number) && number > 0 ? String(number) : (item.code || String((Number(item.index) || 0) + 1));
  attachEpisodeTooltip(box, item);
  if (item.isCurrent) box.setAttribute("aria-current", "true");
  box.addEventListener("click", event => {
    event.stopPropagation();
    send("selectEpisode", Number(item.index) || 0);
  });
  container.appendChild(box);
};

const ensureEpisodeSeason = () => {
  const seasons = normalizeItems(state.episodeSeasons);
  if (seasons.length === 0) {
    selectedEpisodeSeason = null;
    return null;
  }
  if (
    selectedEpisodeSeason == null ||
    !seasons.some(season => Number(season.season) === Number(selectedEpisodeSeason))
  ) {
    const preferred = seasons.find(season => Boolean(season.isSelected)) || seasons[0];
    selectedEpisodeSeason = Number(preferred.season) || 0;
  }
  return selectedEpisodeSeason;
};

const renderEpisodeList = () => {
  episodesPanelTitle.textContent = state.episodesPanelTitle || "Episodes";
  episodesCloseButton.textContent = state.panelCloseLabel || "Close";

  const selectedSeason = ensureEpisodeSeason();
  const seasons = normalizeItems(state.episodeSeasons);
  renderFilterRow(
    seasonFilterList,
    seasons.map(season => ({ id: String(season.season), label: season.label })),
    selectedSeason == null ? "" : String(selectedSeason),
    id => {
      selectedEpisodeSeason = Number(id);
      renderEpisodeList();
    },
  );

  episodeList.textContent = "";
  episodeList.classList.toggle("episode-grid", episodeGridView);
  if (episodeViewToggle) episodeViewToggle.textContent = episodeGridView ? "List" : "Grid";
  let items = normalizeItems(state.episodeItems);
  if (selectedSeason != null) {
    items = items.filter(item => Number(item.season) === Number(selectedSeason));
  }
  if (items.length === 0) {
    appendEmptyTrackState(episodeList, state.noEpisodesLabel || "No episodes available");
    return;
  }
  if (episodeGridView) {
    items.forEach(item => appendEpisodeBox(episodeList, item));
    const current = episodeList.querySelector(".episode-box.current");
    if (current) window.requestAnimationFrame(() => current.scrollIntoView({ block: "center" }));
  } else {
    items.forEach(item => appendEpisodeRow(episodeList, item));
  }
};

const renderEpisodeStreams = () => {
  streamsPanelTitle.textContent = state.streamsPanelTitle || "Streams";
  episodeBackButton.textContent = state.backLabel || "Back";
  episodeReloadButton.textContent = state.reloadLabel || "Reload";
  episodeStreamsCloseButton.textContent = state.panelCloseLabel || "Close";
  episodeStreamContextLabel.textContent = state.selectedEpisodeLabel || "";
  episodeStreamContextLabel.hidden = !episodeStreamContextLabel.textContent;

  const filters = normalizeItems(state.episodeStreamFilters);
  if (episodeStreamFilterId && !filters.some(filter => String(filter.id || "") === episodeStreamFilterId)) {
    episodeStreamFilterId = "";
  }
  renderFilterRow(episodeStreamFilterList, filters, episodeStreamFilterId, id => {
    episodeStreamFilterId = id;
    renderEpisodeStreams();
  });

  episodeStreamList.textContent = "";
  let items = normalizeItems(state.episodeStreamItems);
  if (episodeStreamFilterId) {
    items = items.filter(item => String(item.filterId || "") === episodeStreamFilterId);
  }
  if (items.length === 0) {
    appendEmptyTrackState(
      episodeStreamList,
      state.episodeStreamsIsLoading ? "Loading streams..." : (state.noStreamsLabel || "No streams found"),
    );
    return;
  }
  items.forEach(item => {
    episodeStreamList.appendChild(buildSourceRow(item, selected => {
      send("selectEpisodeStream", Number(selected.index) || 0);
      window.setTimeout(closePlayerModal, 120);
    }));
  });
};

const renderEpisodesModal = () => {
  const showStreams = Boolean(state.episodeStreamsVisible);
  episodeListView.hidden = showStreams;
  episodeStreamsView.hidden = !showStreams;
  if (showStreams) {
    renderEpisodeStreams();
  } else {
    renderEpisodeList();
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

const renderActiveModal = () => {
  if (activeModal === "audio") renderAudioTrackList();
  if (activeModal === "subtitles") renderSubtitleModal();
  if (activeModal === "speed") renderSpeedOptionList();
  if (activeModal === "sources") renderSourceModal();
  if (activeModal === "episodes") renderEpisodesModal();
  if (activeModal === "submitIntro") renderSubmitIntroModal();
  if (activeModal === "p2pConsent") renderP2pConsentModal();
};

window.nuvioNativeViewportChanged = () => {
  root.classList.add("native-resizing");
  window.clearTimeout(nativeViewportTimer);
  nativeViewportTimer = window.setTimeout(() => {
    root.classList.remove("native-resizing");
  }, 180);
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

const renderOpeningOverlay = suppress => {
  const progress = normalizedOpeningProgress();
  const artworkUrl = setImageSource(openingArtwork, state.openingArtwork);
  const logoUrl = setImageSource(openingLogoBase, state.openingLogo);
  setImageSource(openingLogoFill, state.openingLogo);

  const hasProgress = progress !== null;
  const openingBootstrap = !hasReceivedPlayerControls;
  const wantsOpening = Boolean(openingBootstrap || state.showOpeningOverlay);
  const showOpening = Boolean(!suppress && wantsOpening && state.isLoading);
  const titleText = String(state.openingTitle || state.title || "").trim();
  const messageText = String(state.openingMessage || "").trim();
  const showHorizontalProgress = hasProgress && !logoUrl;

  root.classList.toggle("opening-active", showOpening);
  openingOverlay.classList.toggle("visible", showOpening);
  openingOverlay.classList.toggle("has-artwork", Boolean(artworkUrl));
  openingOverlay.classList.toggle("has-progress", hasProgress);
  openingOverlay.setAttribute("aria-hidden", showOpening ? "false" : "true");
  openingBackButton.setAttribute("aria-label", state.closeLabel || "Close player");
  syncFullscreenButtons();

  openingLogoSlot.hidden = !logoUrl;
  openingLogoFillClip.style.width = `${(progress || 0) * 100}%`;

  openingTitle.textContent = titleText;
  openingTitle.hidden = Boolean(logoUrl || !titleText);
  openingSpinner.hidden = Boolean(logoUrl || titleText);

  openingMessage.textContent = messageText;
  openingStatus.hidden = !(messageText || showHorizontalProgress);
  openingProgressTrack.hidden = !showHorizontalProgress;
  openingProgressBar.style.width = `${(progress || 0) * 100}%`;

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

  return showError;
};

const syncSkipPromptPlacement = showSkip => {
  const currentLift = Math.max(0, Number.parseFloat(
    skipPrompt.style.getPropertyValue("--skip-prompt-lift"),
  ) || 0);
  let targetLift = 0;
  if (showSkip && state.controlsVisible && (title.textContent || episode.textContent)) {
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

const renderNativePlaybackPrompts = () => {
  // The prompt remains available throughout the interval and disappears on
  // dismissal or when playback leaves that interval.
  // Like Netflix: once "Next Episode" is up (credits), it replaces Skip Outro/Credits.
  const showSkip = Boolean(state.skipPromptVisible && !state.skipPromptDismissed && !state.nextEpisodeVisible);
  skipPromptLabel.textContent = state.skipPromptLabel || "Skip";
  skipPrompt.setAttribute("aria-label", state.skipPromptLabel || "Skip");
  skipPrompt.setAttribute("aria-hidden", showSkip ? "false" : "true");
  skipPrompt.classList.toggle("visible", showSkip);
  syncSkipPromptPlacement(showSkip);

  const showNextEpisode = Boolean(state.nextEpisodeVisible);
  const nextThumbUrl = setImageSource(nextEpisodeThumb, state.nextEpisodeThumbnail);
  nextEpisodeHeader.textContent = state.nextEpisodeHeaderLabel || "Next episode";
  nextEpisodeTitle.textContent = state.nextEpisodeTitle || "";
  nextEpisodeStatus.textContent = state.nextEpisodeStatus || "";
  nextEpisodeStatus.hidden = !state.nextEpisodeStatus;
  nextEpisodeAction.textContent = state.nextEpisodeActionLabel || "Play";
  nextEpisodeCard.setAttribute("aria-hidden", showNextEpisode ? "false" : "true");
  nextEpisodeCard.classList.toggle("visible", showNextEpisode);
  nextEpisodeCard.classList.toggle("playable", Boolean(state.nextEpisodePlayable));
  nextEpisodeCard.classList.toggle("has-thumb", Boolean(nextThumbUrl));
};

const isOpeningOverlayActive = () =>
  Boolean((!hasReceivedPlayerControls || state.showOpeningOverlay) && state.isLoading);

const isChromeInteractionTarget = target =>
  Boolean(target && target.closest && target.closest(chromeInteractionSelector));

const isInteractingWithChrome = () =>
  Boolean(
    isChromePointerInside || isChromePointerDown || isChromeFocusInside ||
    (window.__morrowHoverPopovers && window.__morrowHoverPopovers.isOpen())
  );

// Like Netflix: the controls hide after ~3 s idle while playing and stay up while paused
// (the "You're watching" screen takes over after 5 s idle instead).
const canAutoHideChrome = showOpening => Boolean(
  state.controlsVisible &&
  state.isPlaying &&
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
  !playbackEnded &&
  !state.controlsVisible,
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

const renderEpisodeClassification = state => {
  const label = state.episodeClassificationLabel || "";
  const showBadge = Boolean(label);
  episodeClassification.textContent = showBadge ? label : "";
  episodeClassification.hidden = !showBadge;
  episodeClassification.classList.toggle("filler", showBadge && Boolean(state.episodeClassificationIsFiller));
};

const renderChrome = () => {
  const durationMs = Math.max(0, Number(state.durationMs) || 0);
  const positionMs = isScrubbing ? scrubPositionMs : Math.max(0, Number(state.positionMs) || 0);
  const isPlaying = Boolean(state.isPlaying);
  const showError = renderPlaybackError();
  root.classList.toggle("pip-mode", Boolean(state.isInPip));
  if (!state.isInPip && isPipLocked) setPipLocked(false);
  root.classList.toggle("playback-ended", playbackEnded);
  root.classList.toggle("chrome-hidden", Boolean(showError || !state.controlsVisible));
  syncHiddenCursor();
  const showOpening = renderOpeningOverlay(showError);
  renderPauseMetadataOverlay(showOpening || showError);
  syncParentalGuide(showOpening || showError);

  title.textContent = state.title || "";
  setText(episode, state.episodeText);
  renderEpisodeClassification(state);
  resizeLabel.textContent = state.resizeModeLabel || "Fit";
  speedLabel.textContent = state.playbackSpeedLabel || "1x";
  subtitlesLabel.textContent = state.subtitlesLabel || "Audio & Subtitles";
  audioLabel.textContent = state.audioLabel || "Audio";
  sourcesLabel.textContent = state.sourcesLabel || "Quality";
  episodesLabel.textContent = state.episodesLabel || "Episodes";
  setActionButtonLabel("resize", state.resizeModeLabel || "Fit");
  setActionButtonLabel("speed", state.playbackSpeedLabel || "1x");
  setActionButtonLabel("subtitles", `${state.audioLabel || "Audio"} & ${state.subtitlesPanelTitle || "Subtitles"}`);
  setActionButtonLabel("audio", state.audioLabel || "Audio");
  setActionButtonLabel("sources", state.sourcesLabel || "Quality");
  setActionButtonLabel("episodes", state.episodesLabel || "Episodes");
  if (pipButton) {
    const pipLabel = String(state.pipLabel || "").trim();
    pipButton.setAttribute("aria-label", pipLabel);
    pipButton.setAttribute("title", pipLabel);
    pipButton.hidden = !pipLabel;
  }
  syncPipLockLabels();
  const showBuffering = Boolean(!showError && state.isLoading && !activeModal && !showOpening);
  bufferingStatus.classList.toggle("visible", showBuffering);
  bufferingStatus.setAttribute("aria-hidden", showBuffering ? "false" : "true");
  const showCenterControls = Boolean(
    !isPlaying &&
    !state.isLoading &&
    state.controlsVisible &&
    !activeModal &&
    !showError &&
    !showOpening,
  );
  centerControls.classList.toggle("visible", showCenterControls);
  centerControls.setAttribute("aria-hidden", showCenterControls ? "false" : "true");

  setVisible(submitIntroButton, Boolean(state.showSubmitIntro));
  setVisible(videoSettingsButton, Boolean(state.showVideoSettings));
  setVisible(sourcesButton, Boolean(state.showSources));
  setVisible(episodesButton, Boolean(state.showEpisodes));
  syncActionFocusState();

  const playPauseLabel = isPlaying ? state.pauseLabel : state.playLabel;
  if (toggle) {
    toggle.setAttribute("aria-label", playPauseLabel || (isPlaying ? "Pause" : "Play"));
  }
  if (toggleIcon) {
    toggleIcon.setAttribute("href", isPlaying ? "#icon-pause" : "#icon-play");
  }
  if (toggleLabel) {
    toggleLabel.textContent = playPauseLabel || (isPlaying ? "Pause" : "Play");
  }
  if (centerToggle) {
    centerToggle.setAttribute("aria-label", playPauseLabel || (isPlaying ? "Pause" : "Play"));
    centerToggle.setAttribute("title", playPauseLabel || (isPlaying ? "Pause" : "Play"));
  }
  if (centerToggleIcon) {
    centerToggleIcon.setAttribute("href", isPlaying ? "#icon-pause" : "#icon-play");
  }
  if (nextEpisodeButton) {
    nextEpisodeButton.hidden = !state.nextEpisodePlayable;
    const nextLabel = state.nextEpisodeHeaderLabel || "Next episode";
    nextEpisodeButton.setAttribute("aria-label", nextLabel);
    nextEpisodeButton.setAttribute("title", nextLabel);
    if (nextEpisodeButtonLabel) nextEpisodeButtonLabel.textContent = nextLabel;
  }
  syncFullscreenButtons();
  backButton.setAttribute("aria-label", state.closeLabel || "Close player");
  submitIntroButton.setAttribute("aria-label", state.submitIntroLabel || "Submit Intro");
  videoSettingsButton.setAttribute("aria-label", state.videoSettingsLabel || "Video settings");
  setProgress(positionMs, durationMs);
  if (showError) {
    skipPrompt.classList.remove("visible", "show-progress");
    skipPrompt.setAttribute("aria-hidden", "true");
    nextEpisodeCard.classList.remove("visible");
    nextEpisodeCard.setAttribute("aria-hidden", "true");
  } else {
    renderNativePlaybackPrompts();
  }
  window.__morrowHoverPopovers?.refresh();
  syncChromeAutoHideTimer(showOpening);
};

const render = () => {
  applyTheme();
  renderChrome();
  renderActiveModal();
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
      return "keyboardVolumeUp";
    case "ArrowDown":
      return "keyboardVolumeDown";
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

const fineSeek = isForward => {
  const direction = isForward ? "forward" : "backward";
  const stepMs = isForward ? 1000 : -1000;

  if (fineSeekDirection === direction) {
    fineSeekAccumulatedMs += stepMs;
  } else {
    fineSeekDirection = direction;
    fineSeekAccumulatedMs = stepMs;
  }

  const currentPosMs = Math.max(0, Number(state.positionMs) || 0);
  const durationMs = Math.max(0, Number(state.durationMs) || 0);
  const targetPosMs = Math.max(0, durationMs > 0 ? Math.min(durationMs, currentPosMs + stepMs) : currentPosMs + stepMs);

  state.positionMs = targetPosMs;
  setProgress(targetPosMs, durationMs);

  const deltaSec = Math.round(fineSeekAccumulatedMs / 1000);
  const sign = deltaSec > 0 ? "+" : "";
  showPlayerToast(`${sign}${deltaSec}s`);

  send("scrubFinish", targetPosMs);

  if (fineSeekTimer) {
    window.clearTimeout(fineSeekTimer);
  }
  fineSeekTimer = window.setTimeout(() => {
    fineSeekAccumulatedMs = 0;
    fineSeekDirection = null;
  }, 800);
};

const sendKeyboardVolume = delta => {
  const currentLevel = typeof state.volumeLevel === "number" && Number.isFinite(state.volumeLevel)
    ? state.volumeLevel
    : 1;
  const adjustedLevel = currentLevel + (delta * volumeStepLevel);
  const nextLevel = clampVolumeLevel(adjustedLevel);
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
  const nextVisible = Boolean(visible || playbackEnded);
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
  const nextControlsVisible = !state.controlsVisible || playbackEnded;
  if (nextControlsVisible === Boolean(state.controlsVisible)) return;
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
    if (window.__morrowHoverPopovers?.handleButtonClick(command, event)) return;
    if (command === "toggle") {
      if (event.detail !== 0 && suppressNextPointerToggleClick) {
        suppressNextPointerToggleClick = false;
        return;
      }
      requestPlaybackState("setPlaybackState", true);
      return;
    }
    if (command === "audio") {
      openPlayerModal("audio");
      return;
    }
    if (command === "subtitles") {
      openPlayerModal("subtitles");
      return;
    }
    if (command === "speed") {
      openPlayerModal("speed");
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
    if (modal.classList.contains("player-rail-modal")) {
      if (event.target === modal) closePlayerModal(true);
      return;
    }
    if (event.target === modal) closePlayerModal(true);
  });
});

subtitleDelayMinus.addEventListener("click", event => {
  event.stopPropagation();
  send("subtitleDelayDelta", -100);
});
subtitleDelayPlus.addEventListener("click", event => {
  event.stopPropagation();
  send("subtitleDelayDelta", 100);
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
  send("subtitleAutoSyncCapture", 0);
});
customSubtitleStyleToggle.addEventListener("click", event => {
  event.stopPropagation();
  if (pendingCustomSubtitleStyling !== null) return;
  pendingCustomSubtitleStyling = !(state.customSubtitleStylingEnabled !== false);
  renderSubtitleStylePanel();
  send("subtitleCustomStyleToggle", 0);
  window.clearTimeout(pendingCustomSubtitleStylingTimer);
  pendingCustomSubtitleStylingTimer = window.setTimeout(() => {
    pendingCustomSubtitleStyling = null;
    pendingCustomSubtitleStylingTimer = 0;
    renderSubtitleStylePanel();
  }, 1500);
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
  const next = Math.max(0, Math.round((parseArgb(style.textColor).alpha / 255) * 100) - 10);
  send("subtitleTextOpacity", next);
});
textOpacityPlus.addEventListener("click", event => {
  event.stopPropagation();
  const style = state.subtitleStyle || {};
  const next = Math.min(100, Math.round((parseArgb(style.textColor).alpha / 255) * 100) + 10);
  send("subtitleTextOpacity", next);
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
  send("backToEpisodes", 0);
});
episodeReloadButton.addEventListener("click", event => {
  event.stopPropagation();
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
    submitIntroDraft.status = "Check the start and end times.";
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

nextEpisodeCard.addEventListener("click", event => {
  event.stopPropagation();
  if (state.nextEpisodePlayable) {
    send("playNextEpisode", 0);
  }
});

// Smooth scrubbing: the thumb follows the pointer locally every frame, the
// host only hears about it ~8x/sec (each message recomposes the Compose
// player), and after release we hold the target position until mpv's ticks
// catch up so the thumb never snaps back to the pre-seek time.
let scrubSendTimer = 0;
let lastScrubSentAt = 0;
let pendingSeekTargetMs = null;
let pendingSeekUntil = 0;
let pendingSeekIssuedAt = 0;
// Some hosts (e.g. Google "10Gbps" links) ignore byte ranges, so mpv can't jump there and keeps
// playing from where it was. Detect that instead of showing a target the video never reaches.
const showSeekUnsupportedNotice = () => {
  let notice = document.getElementById("seekUnsupportedNotice");
  if (!notice) {
    notice = document.createElement("div");
    notice.id = "seekUnsupportedNotice";
    notice.style.cssText = "position:fixed;left:50%;bottom:120px;transform:translateX(-50%);" +
      "background:rgba(20,20,20,.92);color:#fff;padding:12px 18px;border-radius:8px;" +
      "font:600 15px/1.35 var(--player-font, system-ui, sans-serif);z-index:9999;pointer-events:none;" +
      "border:1px solid rgba(255,255,255,.25);max-width:80vw;text-align:center;transition:opacity .3s";
    document.body.appendChild(notice);
  }
  notice.textContent = "This source can't skip ahead. Open Sources (☁) and pick another one to jump anywhere.";
  notice.style.opacity = "1";
  window.clearTimeout(notice._hideTimer);
  notice._hideTimer = window.setTimeout(() => { notice.style.opacity = "0"; }, 6000);
};
const SCRUB_SEND_INTERVAL_MS = 120;
const flushScrubChange = () => {
  scrubSendTimer = 0;
  lastScrubSentAt = performance.now();
  send("scrubChange", scrubPositionMs);
};
seek.addEventListener("input", () => {
  noteChromeActivity();
  isScrubbing = true;
  scrubPositionMs = rangePositionMs();
  setProgress(scrubPositionMs, state.durationMs);
  const since = performance.now() - lastScrubSentAt;
  if (since >= SCRUB_SEND_INTERVAL_MS) {
    window.clearTimeout(scrubSendTimer);
    flushScrubChange();
  } else if (!scrubSendTimer) {
    scrubSendTimer = window.setTimeout(flushScrubChange, SCRUB_SEND_INTERVAL_MS - since);
  }
});

seek.addEventListener("change", () => {
  noteChromeActivity();
  window.clearTimeout(scrubSendTimer);
  scrubSendTimer = 0;
  scrubPositionMs = rangePositionMs();
  isScrubbing = false;
  pendingSeekTargetMs = scrubPositionMs;
  pendingSeekIssuedAt = performance.now();
  // A far jump in a 4K file needs a new connection + buffering; keep the thumb on the
  // chosen spot until mpv actually gets there (it used to snap back after 2.5 s).
  pendingSeekUntil = performance.now() + 20000;
  send("scrubFinish", scrubPositionMs);
  state.positionMs = scrubPositionMs;
  setProgress(scrubPositionMs, state.durationMs);
});

// Timeline hover tooltip ("sneak peek"): a time pill that follows the pointer at once, a thin
// white tick on the bar and, when the host can make them, a real frame from that moment.
// Frames come from window.playerPreviewFrame (Windows bridge: a hidden second mpv handle);
// requests are debounced and cached per 10 s bucket. Without frames only the pill shows.
const seekHoverPreview = (() => {
  const row = seek.closest(".seek-row");
  if (!row) return null;
  const BUCKET_SECONDS = 10;
  const REQUEST_DEBOUNCE_MS = 150;
  const REQUEST_RETRY_MS = 5000;
  const MAX_CACHED_FRAMES = 160;
  const wideQuery = window.matchMedia ? window.matchMedia("(min-width: 761px)") : null;

  const tooltip = document.createElement("div");
  tooltip.className = "seek-hover-tooltip";
  tooltip.setAttribute("aria-hidden", "true");
  const frame = document.createElement("img");
  frame.className = "seek-hover-frame";
  frame.alt = "";
  const pill = document.createElement("span");
  pill.className = "seek-hover-time";
  tooltip.append(frame, pill);
  const tick = document.createElement("span");
  tick.className = "seek-hover-tick";
  tick.setAttribute("aria-hidden", "true");
  row.append(tooltip, tick);

  const frames = new Map();
  const requestedAt = new Map();
  let cacheOwner = "";
  let hoverBucket = -1;
  let requestTimer = 0;
  let visible = false;

  const ownerKey = () => `${state.title || ""}|${state.episode || ""}|${Math.round((Number(state.durationMs) || 0) / 1000)}`;
  const syncOwner = () => {
    const owner = ownerKey();
    if (owner === cacheOwner) return;
    cacheOwner = owner;
    frames.clear();
    requestedAt.clear();
  };

  const showFrame = bucket => {
    const dataUrl = frames.get(bucket);
    if (dataUrl) {
      if (frame.getAttribute("src") !== dataUrl) frame.src = dataUrl;
      tooltip.classList.add("has-frame");
    } else {
      tooltip.classList.remove("has-frame");
    }
  };

  const requestFrame = bucket => {
    window.clearTimeout(requestTimer);
    if (frames.has(bucket)) return;
    const last = requestedAt.get(bucket) || 0;
    if (performance.now() - last < REQUEST_RETRY_MS) return;
    requestTimer = window.setTimeout(() => {
      requestTimer = 0;
      if (!visible || hoverBucket !== bucket) return;
      requestedAt.set(bucket, performance.now());
      send("previewFrame", bucket * BUCKET_SECONDS);
    }, REQUEST_DEBOUNCE_MS);
  };

  const hide = () => {
    visible = false;
    hoverBucket = -1;
    window.clearTimeout(requestTimer);
    tooltip.classList.remove("visible");
    tick.classList.remove("visible");
  };

  const move = clientX => {
    const durationMs = Number(state.durationMs) || 0;
    if (!(durationMs > 0) || (wideQuery && !wideQuery.matches) || row.closest(".chrome-hidden")) {
      hide();
      return;
    }
    syncOwner();
    const seekRect = seek.getBoundingClientRect();
    const rowRect = row.getBoundingClientRect();
    // Same geometry as the range thumb: its centre runs from 8px to width - 8px.
    const start = seekRect.left + 8;
    const span = Math.max(1, seekRect.width - 16);
    const fraction = Math.max(0, Math.min(1, (clientX - start) / span));
    const x = start + fraction * span - rowRect.left;
    const positionMs = fraction * durationMs;
    pill.textContent = formatTime(positionMs);
    const bucket = Math.floor(positionMs / 1000 / BUCKET_SECONDS);
    if (bucket !== hoverBucket) {
      hoverBucket = bucket;
      showFrame(bucket);
      requestFrame(bucket);
    }
    const width = tooltip.offsetWidth;
    const maxLeft = Math.max(0, rowRect.width - width);
    tooltip.style.transform = `translateX(${Math.round(Math.max(0, Math.min(maxLeft, x - width / 2)))}px)`;
    tick.style.transform = `translateX(${Math.round(x - 1)}px)`;
    tick.style.top = `${Math.round(seekRect.top - rowRect.top + seekRect.height / 2)}px`;
    tooltip.style.bottom = `${Math.round(rowRect.bottom - seekRect.top + 4)}px`;
    if (!visible) {
      visible = true;
      tooltip.classList.add("visible");
      tick.classList.add("visible");
    }
  };

  seek.addEventListener("pointermove", event => move(event.clientX));
  seek.addEventListener("pointerdown", event => move(event.clientX));
  seek.addEventListener("pointerleave", hide);
  seek.addEventListener("blur", hide);

  window.playerPreviewFrame = (seconds, dataUrl) => {
    try {
      if (typeof dataUrl !== "string" || !dataUrl.startsWith("data:image/")) return;
      const bucket = Math.round(Number(seconds) / BUCKET_SECONDS);
      if (!Number.isFinite(bucket)) return;
      frames.delete(bucket);
      frames.set(bucket, dataUrl);
      while (frames.size > MAX_CACHED_FRAMES) frames.delete(frames.keys().next().value);
      if (visible && bucket === hoverBucket) showFrame(bucket);
    } catch (_) {
      // A bad frame must never break the controls.
    }
  };

  return { hide };
})();

let preMuteVolumeLevel = 1.0;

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

window.playerUpdate = update => {
  syncWindowControls(update.windowChrome);
  const durationMs = Math.round((Number(update.duration) || 0) * 1000);
  let positionMs = Math.round((Number(update.position) || 0) * 1000);
  if (isScrubbing) {
    positionMs = scrubPositionMs;
  } else if (pendingSeekTargetMs !== null) {
    const seekLoading = Boolean(update.loading || update.isLoading);
    const sinceSeek = performance.now() - pendingSeekIssuedAt;
    if (Math.abs(positionMs - pendingSeekTargetMs) < 3000 || performance.now() > pendingSeekUntil) {
      pendingSeekTargetMs = null;
    } else if (sinceSeek > 6000 && !seekLoading && !update.paused &&
        Math.abs(positionMs - pendingSeekTargetMs) > 15000) {
      // Playing normally but nowhere near the target: the host doesn't support seeking.
      // Morrow switches to another copy that can skip and starts it at the target.
      const failedTarget = pendingSeekTargetMs;
      pendingSeekTargetMs = null;
      showSeekUnsupportedNotice();
      send("seekUnsupported", failedTarget);
    } else {
      positionMs = pendingSeekTargetMs;
    }
  }
  // The native bridge sends bufferedPositionMs in ms (the whole duration for local or fully
  // cached files); older fields may be seconds or ms.
  const nativeBufferedMs = Number(update.bufferedPositionMs);
  const reportedBuffered = Number(update.buffered ?? update.demuxerCacheTime ?? update.cacheTime);
  const bufferedPositionMs = Number.isFinite(nativeBufferedMs) && nativeBufferedMs >= 0
    ? Math.round(nativeBufferedMs)
    : Number.isFinite(reportedBuffered)
      ? (reportedBuffered > 10000 ? Math.round(reportedBuffered) : Math.round(reportedBuffered * 1000))
      : state.bufferedPositionMs;
  const reportedVolumeLevel = Number(update.volumeLevel);
  const volumeLevel = Number.isFinite(reportedVolumeLevel)
    ? clampVolumeLevel(reportedVolumeLevel)
    : state.volumeLevel;
  const audioTracks = normalizeTracks(update.audioTracks);
  const subtitleTracks = normalizeTracks(update.subtitleTracks);
  const audioTracksChanged = trackListSignature(audioTracks) !== trackListSignature(state.audioTracks);
  const subtitleTracksChanged = trackListSignature(subtitleTracks) !== trackListSignature(state.subtitleTracks);
  const durationChanged = durationMs !== state.durationMs;
  const nativeIsPlaying = !Boolean(update.paused);
  const isPlaying = pendingIsPlaying === null ? nativeIsPlaying : pendingIsPlaying;
  const loading = Boolean(update.loading || update.isLoading);
  const playbackStateChanged = isPlaying !== Boolean(state.isPlaying);
  const loadingChanged = loading !== Boolean(state.isLoading);
  const nativePositionMs = Math.round((Number(update.position) || 0) * 1000);
  const ended = isPlaybackAtEnd(durationMs, nativePositionMs, !nativeIsPlaying, loading);
  const endedChanged = ended !== playbackEnded;
  playbackEnded = ended;
  const forceChromeForEnd = ended && !state.isLocked && !state.controlsVisible;
  lastNativeIsPlaying = nativeIsPlaying;
  if (pendingIsPlaying !== null && nativeIsPlaying === pendingIsPlaying) {
    pendingIsPlaying = null;
    window.clearTimeout(pendingPlaybackTimer);
    pendingPlaybackTimer = 0;
  }
  state = {
    ...state,
    durationMs,
    positionMs,
    bufferedPositionMs,
    isPlaying,
    isLoading: loading,
    volumeLevel,
    audioTracks,
    subtitleTracks,
    controlsVisible: forceChromeForEnd ? true : state.controlsVisible,
  };
  if (endedChanged || forceChromeForEnd) {
    if (ended) {
      clearChromeAutoHideTimer();
      resetPauseMetadataTimer();
      root.classList.remove("pause-screen-active");
      pauseMetadataOverlay.classList.remove("visible");
      pauseMetadataOverlay.setAttribute("aria-hidden", "true");
      if (forceChromeForEnd) send("keepChromeVisible", 0);
    }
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
  // Native playback ticks arrive twice a second. Keep those ticks to the seek
  // bar and clock; rebuilding all player chrome on every tick makes clicks,
  // fullscreen transitions and scrubbing feel delayed on slower PCs.
  if (durationChanged || playbackStateChanged || loadingChanged || audioTracksChanged || subtitleTracksChanged ||
      endedChanged || forceChromeForEnd) {
    renderChrome();
  } else {
    setProgress(positionMs, durationMs, bufferedPositionMs);
  }
  if ((audioTracksChanged && (activeModal === "audio" || activeModal === "subtitles")) ||
      (subtitleTracksChanged && activeModal === "subtitles")) {
    renderActiveModal();
  }
};

window.playerControls = nextState => {
  const previousCloseToken = Number(state.closeModalsToken) || 0;
  const previousSubmitIntroSuccessToken = Number(state.submitIntroSuccessToken) || 0;
  const previousNotificationToken = Number(state.notificationToken) || 0;
  const previousResizeLabel = state.resizeModeLabel || "";
  const previousSpeedLabel = state.playbackSpeedLabel || "";
  const previousEpisodeStreamsVisible = Boolean(state.episodeStreamsVisible);
  const previousSelectedSubtitleLanguageKey = state.selectedSubtitleLanguageKey || "__off__";
  const previousSelectedSubtitleOptionId = state.selectedSubtitleOptionId || "";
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
  if (playbackEnded && !state.isLocked && !state.controlsVisible) {
    state = { ...state, controlsVisible: true };
  }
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
  render();
  if (pendingSettingToastCommand === "resize" && (state.resizeModeLabel || "") !== previousResizeLabel) {
    pendingSettingToastCommand = "";
    showPlayerToast(settingToastLabel("resize"), { icon: "icon-aspect" });
  } else if (pendingSettingToastCommand === "speed" && (state.playbackSpeedLabel || "") !== previousSpeedLabel) {
    pendingSettingToastCommand = "";
    showPlayerToast(settingToastLabel("speed"), { icon: "icon-speed" });
  }
};


// ---- Window buttons (Windows custom title bar: the app has no system caption) ----
// The bridge sends windowChrome flags with every update: 8 = custom title bar active (not
// fullscreen), 4 = maximized. With 0 the system caption is there and these stay hidden.
const windowControls = document.getElementById("windowControls");
let windowChromeFlags = -1;
const syncWindowControls = flags => {
  if (flags === undefined || flags === null) return;  // update without window info
  const value = Number(flags) || 0;
  if (value === windowChromeFlags || !windowControls) return;
  windowChromeFlags = value;
  const active = (value & 8) !== 0;
  const maximized = (value & 4) !== 0;
  windowControls.hidden = !active;
  root.classList.toggle("window-chrome", active);
  root.classList.toggle("window-maximized", maximized);
  const maximizeButton = document.getElementById("windowMaximizeButton");
  if (maximizeButton) maximizeButton.setAttribute("aria-label", maximized ? "Restore" : "Maximize");
};
[
  ["windowMinimizeButton", "windowMinimize"],
  ["windowMaximizeButton", "windowToggleMaximize"],
  ["windowCloseButton", "windowClose"],
].forEach(([id, message]) => {
  const button = document.getElementById(id);
  if (!button) return;
  button.addEventListener("click", event => {
    event.stopPropagation();
    send(message, 0);
  });
  button.addEventListener("dblclick", event => event.stopPropagation());
});
// Empty space along the top edge moves the window (like a title bar).
root.addEventListener("pointerdown", event => {
  if (state.isInPip || event.button !== 0 || !root.classList.contains("window-chrome")) return;
  if (event.clientY > 44) return;
  if (event.target.closest("button, input, select, textarea, [data-command], a, .modal-layer, .hover-popover, .window-controls")) return;
  if (activeModal) return;
  event.preventDefault();
  send("dragWindow", 0);
});

const isControlsSurfaceEvent = event => {
  if (activeModal) return true;
  if (event.target.closest("button, input, textarea, select, a, .action-pill, .volume-control, .modal-layer, .skip-prompt, .next-episode-card")) {
    return true;
  }

  const seekEl = document.getElementById("seek");
  if (seekEl && event.clientY >= seekEl.getBoundingClientRect().top - 6) {
    return true;
  }

  const titleEl = document.getElementById("title");
  const episodeEl = document.getElementById("episode");
  if (titleEl) {
    const titleRect = titleEl.getBoundingClientRect();
    const episodeRect = episodeEl && !episodeEl.hidden ? episodeEl.getBoundingClientRect() : titleRect;
    const textTop = Math.min(titleRect.top, episodeRect.top);
    const textBottom = Math.max(titleRect.bottom, episodeRect.bottom);
    const textRight = titleRect.left + Math.max(titleEl.scrollWidth, episodeEl && !episodeEl.hidden ? episodeEl.scrollWidth : 0) + 16;

    if (
        event.clientX >= titleRect.left &&
        event.clientX <= textRight &&
        event.clientY >= textTop &&
        event.clientY <= textBottom
    ) {
      return true;
    }
  }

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
let rootPointerStartX = 0;
let rootPointerStartY = 0;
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

const startSpeedBoost = () => {
  if (isSpeedBoosting) return;
  isSpeedBoosting = true;
  if (preSpeedBoostRate == null) {
    const currentSpeedStr = String(state.playbackSpeedLabel || "1x");
    const currentSpeedNum = parseFloat(currentSpeedStr.replace("x", "")) || 1.0;
    preSpeedBoostRate = currentSpeedNum === 2.0 ? 1.0 : currentSpeedNum;
  }
  if (!state.isPlaying) {
    pausedBeforeSpeedBoosting = true;
    requestPlaybackState("setPlaybackStateQuiet", false);
  }
  showPlayerToast("2x", { icon: "icon-speed", persistent: true });
  send("setPlaybackSpeed", 2.0);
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
  if (state.isInPip || playbackErrorText() || isControlsSurfaceEvent(event)) return;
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

window.addEventListener("pointermove", event => {
  if (speedBoostHoldTimer && !isHoldSpeedActive) {
    const dx = Math.abs(event.clientX - rootPointerStartX);
    const dy = Math.abs(event.clientY - rootPointerStartY);
    if (dx > 12 || dy > 12) clearSpeedBoostHoldTimer();
  }
});

window.addEventListener("pointerup", () => {
  clearSpeedBoostHoldTimer();
  preventClickAndStopSpeedBoost();
});

window.addEventListener("pointercancel", () => {
  clearSpeedBoostHoldTimer();
  preventClickAndStopSpeedBoost();
});

root.addEventListener("click", event => {
  if (event.button !== 0) return;
  if (isPipLocked) return;
  if (suppressNextRootClick) {
    suppressNextRootClick = false;
    window.clearTimeout(tapTimer);
    event.stopPropagation();
    event.preventDefault();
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
  if (event.target.closest("button, input, select, textarea, [data-command], a, #seek, .volume-control, .pip-lock-badge")) return;
  event.preventDefault();
  if (event.target && event.target.releasePointerCapture) {
    try { event.target.releasePointerCapture(event.pointerId); } catch (_) {}
  }
  send("dragWindow", 0);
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
  if (isProgressTarget || event.shiftKey) {
    event.preventDefault();
    noteChromeActivity();
    const delta = event.deltaY !== 0 ? Math.sign(event.deltaY) * -1 : Math.sign(event.deltaX);
    if (delta !== 0) {
      fineSeek(delta > 0);
    }
    return;
  }
  event.preventDefault();
  const delta = Math.sign(event.deltaY) * -1;
  if (delta !== 0) {
    sendKeyboardVolume(delta);
  }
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

document.addEventListener("keydown", event => {
  if (event.key === "Escape" && window.__morrowHoverPopovers?.isOpen()) {
    event.preventDefault();
    window.__morrowHoverPopovers.close(true);
    return;
  }
  if (event.key === "Escape" && activeModal) {
    clearSpaceHoldTimerAndStopSpeedBoost();
    event.preventDefault();
    closePlayerModal(true);
    focusShortcutRoot();
    return;
  }
  if (event.key === "Escape") {
    clearSpaceHoldTimerAndStopSpeedBoost();
    event.preventDefault();
    if (state.isInPip) {
      send("pictureInPicture", 0);
    } else if (state.isFullscreen) {
      togglePlayerFullscreen();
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

  if (activeModal === "audio" && (event.code === "ArrowUp" || event.code === "ArrowDown")) {
    event.preventDefault();
    if (state.audioTracks && state.audioTracks.length > 0) {
      const currentIndex = state.audioTracks.findIndex(t => t.selected);
      let nextIndex = currentIndex;
      if (event.code === "ArrowUp") {
        nextIndex = currentIndex > 0 ? currentIndex - 1 : state.audioTracks.length - 1;
      } else {
        nextIndex = currentIndex >= 0 && currentIndex < state.audioTracks.length - 1 ? currentIndex + 1 : 0;
      }
      if (nextIndex !== currentIndex && nextIndex >= 0) {
        send("selectAudioTrack", trackIdValue(state.audioTracks[nextIndex]));
      }
    }
    return;
  }

  if (activeModal === "speed" && (event.code === "ArrowUp" || event.code === "ArrowDown")) {
    event.preventDefault();
    const currentSpeedStr = String(state.playbackSpeedLabel || "1x");
    let currentIndex = pendingSpeedIndex !== null ? pendingSpeedIndex : speedOptions.findIndex(o => currentSpeedStr.startsWith(o.label.split(" ")[0]));
    if (currentIndex >= 0) {
      if (event.code === "ArrowUp") {
        currentIndex = currentIndex > 0 ? currentIndex - 1 : speedOptions.length - 1;
      } else {
        currentIndex = currentIndex < speedOptions.length - 1 ? currentIndex + 1 : 0;
      }
      pendingSpeedIndex = currentIndex;
      window.clearTimeout(pendingSpeedTimer);
      pendingSpeedTimer = window.setTimeout(() => pendingSpeedIndex = null, 1000);
      queueSettingToast("speed");
      send("setPlaybackSpeed", speedOptions[currentIndex].value);
    }
    return;
  }

  if (activeModal && event.code.startsWith("Arrow") && (!document.activeElement || document.activeElement.tagName === "BODY" || document.activeElement === root)) {
    let items;
    if (activeModal === "subtitles") {
      items = Array.from(document.querySelectorAll('.subtitle-language-row:not([disabled]):not([hidden])'))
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
    const modalEl = modalByName[activeModal];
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
    if (activeModal === "speed") closePlayerModal(true);
    else openPlayerModal("speed");
    return;
  }

  if (event.code === "KeyA") {
    event.preventDefault();
    if (activeModal === "audio") closePlayerModal(true);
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

  if (event.code === "Enter" && state.skipPromptVisible && !state.skipPromptDismissed) {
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
    if (isOff) {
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
      const activeOption = selectedSubtitleOption(subtitleSelectionOptions());
      if (activeOption) {
        window.lastActiveSubtitle = activeOption;
      } else {
        const activeTrack = normalizeTracks(state.subtitleTracks).find(t => t.selected);
        if (activeTrack) window.lastActiveSubtitle = { kind: "builtIn", index: activeTrack.index };
      }
      send("selectBuiltInSubtitleTrack", -1);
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

  if (event.code === "Space") {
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

// ===== Desktop hover popovers (volume, audio & subtitles, speed, next episode, episodes) =====
// Wide desktop windows only (>= 1001px). Hovering a control opens a small panel above the
// control bar; the pointer can travel from the icon onto the panel without it closing.
// Clicking the buttons keeps its old behaviour (mute, open the full panel, play next).
// Everything is driven from the existing `state` fields and the existing `send` commands.
// Netflix-style +/-10 s feedback (button or arrow keys): a translucent circle with the
// matching icon on that side of the picture, shown at once and faded out over ~600 ms
// (a new press restarts it), and the clicked button's arrow turning ~40 degrees.
window.__morrowSeekFeedback = (() => {
  const make = side => {
    const node = document.createElement("div");
    node.className = `seek-indicator seek-indicator-${side}`;
    node.setAttribute("aria-hidden", "true");
    node.innerHTML = `<svg><use href="#icon-${side === "back" ? "replay10" : "forward10"}"></use></svg>`;
    root.appendChild(node);
    return node;
  };
  const nodes = {};
  const fades = {};
  const spins = {};
  return offsetMs => {
    try {
      if (!window.matchMedia || !window.matchMedia("(min-width: 761px)").matches) return;
      const side = offsetMs < 0 ? "back" : "forward";
      const node = nodes[side] || (nodes[side] = make(side));
      if (fades[side]) fades[side].cancel();
      fades[side] = node.animate([{ opacity: 1 }, { opacity: 1, offset: 0.15 }, { opacity: 0 }], {
        duration: prefersReducedMotion ? 1 : 700,
        easing: "ease-out",
        fill: "forwards",
      });
      const icon = document.querySelector(
        `.transport-controls .action[data-command="${side === "back" ? "seekBack" : "seekForward"}"] svg`,
      );
      if (icon && !prefersReducedMotion) {
        if (spins[side]) spins[side].cancel();
        spins[side] = icon.animate(
          [{ transform: "rotate(0deg)" }, { transform: `rotate(${side === "back" ? -40 : 40}deg)` }],
          { duration: 300, easing: "ease-out" },
        );
      }
    } catch (_) {
      // Purely cosmetic; never let it break a seek.
    }
  };
})();

window.__morrowHoverPopovers = (() => {
  const desktopQuery = window.matchMedia ? window.matchMedia("(min-width: 1001px)") : null;
  // Open only after the pointer rests on a button, so sliding along the bar
  // doesn't pop panels open one after another. Volume is a small box, so it's quicker.
  const OPEN_DELAY_MS = 450;
  const VOLUME_OPEN_DELAY_MS = 200;
  // Leaving the button or the panel only closes it after this long; entering either again
  // cancels it. The open panel "wins" for that time: other buttons crossed on the way up
  // don't start their own dwell until it has really closed.
  const CLOSE_DELAY_MS = 350;
  const KEEP_ALIVE_MS = 1000;
  const EDGE_MARGIN_PX = 16;
  const ANCHOR_GAP_PX = 10;
  const SVG_NS = "http://www.w3.org/2000/svg";

  const anchors = {
    volume: volumeButton,
    subtitles: document.querySelector('.action-pill .action[data-command="subtitles"]'),
    speed: document.querySelector('.action-pill .action[data-command="speed"]'),
    next: nextEpisodeButton,
    // Episodes opens the original side panel (renderEpisodesModal), not a hover popover.
  };
  const popovers = {};
  const signatures = {};
  let openKind = "";
  let pendingKind = "";
  let hoveredKind = "";  // button the pointer is on right now (mouse only)
  let openTimer = 0;
  let closeTimer = 0;
  let hideTimer = 0;
  let keepAliveTimer = 0;
  let volumeDragging = false;
  let volumeSendAt = 0;
  let episodeSeasonView = null;
  let showSeasonList = false;
  // Episodes panel: the row the pointer last rested on, and a row the user clicked open.
  let episodeHoverKey = "";
  let episodePinnedKey = "";
  let episodeHoverTimer = 0;
  // A popover opened (or kept) by a click stays until the user clicks outside it,
  // clicks its button again or presses Esc.
  let pinned = false;
  const kindForCommand = {
    subtitles: "subtitles",
    speed: "speed",
    // Next Episode: hover shows the peek card, a click plays it straight away (Netflix).
  };

  const isDesktop = () => Boolean(desktopQuery && desktopQuery.matches);

  const canShow = () => Boolean(
    isDesktop() &&
    state.controlsVisible &&
    !activeModal &&
    !playbackErrorText() &&
    !state.isInPip &&
    !isPipLocked &&
    !isOpeningOverlayActive(),
  );

  const anchorAvailable = kind => {
    const anchor = anchors[kind];
    if (!anchor || anchor.hidden || anchor.disabled) return false;
    if (anchor.closest("[hidden]")) return false;
    return anchor.getClientRects().length > 0;
  };

  const el = (tag, className, text) => {
    const node = document.createElement(tag);
    if (className) node.className = className;
    if (text != null) node.textContent = text;
    return node;
  };

  const icon = (id, className) => {
    const svg = document.createElementNS(SVG_NS, "svg");
    svg.setAttribute("class", className || "hp-icon");
    svg.setAttribute("aria-hidden", "true");
    const use = document.createElementNS(SVG_NS, "use");
    use.setAttribute("href", `#${id}`);
    svg.appendChild(use);
    return svg;
  };

  const ensurePopover = kind => {
    if (popovers[kind]) return popovers[kind];
    const pop = el("div", `hover-popover hp-${kind}`);
    pop.hidden = true;
    pop.setAttribute("role", "dialog");
    pop.addEventListener("pointerenter", () => {
      window.clearTimeout(closeTimer);
      closeTimer = 0;
    });
    pop.addEventListener("pointerleave", event => {
      if (event.pointerType && event.pointerType !== "mouse") return;
      // Chromium also fires pointerleave on the panel when the pointer crosses from its
      // ::before hover bridge into one of its own rows. That isn't leaving the panel.
      if (event.relatedTarget && pop.contains(event.relatedTarget)) return;
      if (volumeDragging || pinned) return;
      scheduleClose();
    });
    // Keep clicks inside the panel from reaching the player (play/pause, chrome toggle).
    pop.addEventListener("click", event => event.stopPropagation());
    pop.addEventListener("dblclick", event => event.stopPropagation());
    document.body.appendChild(pop);
    popovers[kind] = pop;
    if (kind === "volume") setupVolumePopover(pop);
    return pop;
  };

  // ---------- Volume ----------
  const volumeFraction = () => {
    const level = typeof state.volumeLevel === "number" && Number.isFinite(state.volumeLevel)
      ? state.volumeLevel
      : 1;
    return Math.max(0, Math.min(1, level));
  };

  const paintVolume = () => {
    const pop = popovers.volume;
    if (!pop) return;
    const percent = Math.round(volumeFraction() * 100);
    pop.style.setProperty("--hp-volume", `${percent}%`);
    const track = pop.querySelector(".hp-volume-track");
    if (track) {
      track.setAttribute("aria-valuenow", String(percent));
      track.setAttribute("aria-valuetext", volumeToastLabel() || `${percent}%`);
    }
  };

  const setVolumeFromPointer = (event, track, final) => {
    const rect = track.getBoundingClientRect();
    if (rect.height <= 0) return;
    const fraction = 1 - (event.clientY - rect.top) / rect.height;
    const level = Math.round(Math.max(0, Math.min(1, fraction)) * 100) / 100;
    state.volumeLevel = level;
    if (level > 0) preMuteVolumeLevel = level;
    syncVolumeControl();
    paintVolume();
    const now = performance.now();
    if (final || now - volumeSendAt > 50) {
      volumeSendAt = now;
      send("volumeChange", level);
    }
  };

  const setupVolumePopover = pop => {
    const track = el("div", "hp-volume-track");
    track.setAttribute("role", "slider");
    track.setAttribute("aria-orientation", "vertical");
    track.setAttribute("aria-valuemin", "0");
    track.setAttribute("aria-valuemax", "100");
    track.setAttribute("aria-label", "Volume");
    track.appendChild(el("div", "hp-volume-rail"));
    track.appendChild(el("div", "hp-volume-fill"));
    track.appendChild(el("div", "hp-volume-knob"));
    pop.appendChild(track);
    pop.addEventListener("pointerdown", event => {
      if (event.button !== 0) return;
      event.preventDefault();
      event.stopPropagation();
      volumeDragging = true;
      try { pop.setPointerCapture(event.pointerId); } catch (_) {}
      setVolumeFromPointer(event, track, false);
    });
    pop.addEventListener("pointermove", event => {
      if (!volumeDragging) return;
      setVolumeFromPointer(event, track, false);
      noteChromeActivity();
    });
    const finish = event => {
      if (!volumeDragging) return;
      volumeDragging = false;
      setVolumeFromPointer(event, track, true);
      try { pop.releasePointerCapture(event.pointerId); } catch (_) {}
      const rect = pop.getBoundingClientRect();
      const inside = event.clientX >= rect.left && event.clientX <= rect.right &&
        event.clientY >= rect.top && event.clientY <= rect.bottom;
      const overAnchor = anchors.volume && anchors.volume.matches(":hover");
      if (!inside && !overAnchor) scheduleClose();
    };
    pop.addEventListener("pointerup", finish);
    pop.addEventListener("pointercancel", finish);
    pop.addEventListener("wheel", event => {
      event.preventDefault();
      event.stopPropagation();
      const delta = Math.sign(event.deltaY) * -1;
      if (delta !== 0) sendKeyboardVolume(delta);
      paintVolume();
    }, { passive: false });
  };

  // ---------- Audio & subtitles ----------
  const audioTrackName = track => {
    const language = normalizedLanguageCode(track.language);
    const label = String(track.label || "").trim();
    if (language && language !== "und" && language !== "__unknown__") {
      const name = displayLanguageName(language);
      if (label && label.length <= 40 && label.toLowerCase().includes(name.toLowerCase())) {
        return { name: label, detail: "" };
      }
      return label && label.toLowerCase() !== name.toLowerCase() && label.length <= 40 && !/^track \d+$/i.test(label)
        ? { name, detail: label }
        : { name, detail: "" };
    }
    return { name: label || `Track ${Number(track.index || 0) + 1}`, detail: "" };
  };

  const trackRow = (label, detail, selected, onSelect) => {
    const row = el("button", `hp-row${selected ? " selected" : ""}`);
    row.type = "button";
    row.appendChild(icon("icon-check", "hp-check"));
    const text = el("span", "hp-row-label", label);
    row.appendChild(text);
    if (detail) row.appendChild(el("span", "hp-row-detail", detail));
    row.addEventListener("click", event => {
      event.stopPropagation();
      row.parentElement?.querySelectorAll(".hp-row.selected").forEach(other => other.classList.remove("selected"));
      row.classList.add("selected");
      onSelect();
      noteChromeActivity(true);
    });
    return row;
  };

  const renderSubtitles = pop => {
    pop.textContent = "";
    const grid = el("div", "hp-tracks");

    const audioCol = el("section", "hp-col");
    audioCol.appendChild(el("h3", "hp-col-title", state.audioLabel || "Audio"));
    const audioList = el("div", "hp-list");
    const tracks = normalizeTracks(state.audioTracks);
    if (tracks.length === 0) {
      audioList.appendChild(el("div", "hp-empty", state.noAudioTracksLabel || "No audio tracks available"));
    }
    tracks.forEach(track => {
      const { name, detail } = audioTrackName(track);
      audioList.appendChild(trackRow(name, detail, Boolean(track.selected), () => {
        send("selectAudioTrack", trackIdValue(track));
      }));
    });
    audioCol.appendChild(audioList);
    grid.appendChild(audioCol);

    const subCol = el("section", "hp-col");
    subCol.appendChild(el("h3", "hp-col-title", state.subtitlesPanelTitle || "Subtitles"));
    const subList = el("div", "hp-list");
    const options = subtitleSelectionOptions();
    const selected = options.find(option => option.selected) ||
      options.find(option => option.id && option.id === String(state.selectedSubtitleOptionId || ""));
    const offSelected = !selected;
    subList.appendChild(trackRow(state.offLabel || "Off", "", offSelected, () => {
      send("selectBuiltInSubtitleTrack", -1);
    }));
    const groups = [
      options.filter(option => option.kind === "builtIn"),
      options.filter(option => option.kind !== "builtIn"),
    ].filter(group => group.length > 0);
    groups.forEach(group => {
      subList.appendChild(el("div", "hp-divider"));
      group.forEach(option => {
        const label = option.title || displayLanguageName(option.languageKey, option.sourceLabel || "Subtitles");
        const detailParts = [];
        if (option.kind !== "builtIn" && option.sourceLabel && option.sourceLabel !== label) detailParts.push(option.sourceLabel);
        if (option.metadata) detailParts.push(option.metadata);
        subList.appendChild(trackRow(label, detailParts.join(" · "), selected === option, () => {
          if (option.kind === "builtIn") send("selectBuiltInSubtitleTrack", option.index);
          else send("selectAddonSubtitle", option.index);
        }));
      });
    });
    if (options.length === 0) {
      subList.appendChild(el("div", "hp-divider"));
      if (state.isLoadingAddonSubtitles) {
        subList.appendChild(el("div", "hp-empty", "Loading subtitles..."));
      } else {
        const fetchRow = el("button", "hp-row hp-fetch-row");
        fetchRow.type = "button";
        fetchRow.appendChild(el("span", "hp-row-label", state.fetchSubtitlesLabel || "Fetch subtitles"));
        fetchRow.addEventListener("click", event => {
          event.stopPropagation();
          send("fetchAddonSubtitles", 0);
        });
        subList.appendChild(fetchRow);
      }
    }
    subCol.appendChild(subList);
    grid.appendChild(subCol);
    pop.appendChild(grid);
    const footer = el("div", "hp-tracks-footer");
    const appearance = el("button", "hp-link", state.subtitleStyleTabLabel && state.subtitleStyleTabLabel !== "Style"
      ? state.subtitleStyleTabLabel
      : "Subtitle appearance");
    appearance.type = "button";
    appearance.addEventListener("click", event => {
      event.stopPropagation();
      openSubtitleAppearance();
    });
    footer.appendChild(appearance);
    pop.appendChild(footer);
    window.requestAnimationFrame(() => {
      pop.querySelectorAll(".hp-list").forEach(list => {
        const current = list.querySelector(".hp-row.selected");
        if (current && current.offsetTop + current.offsetHeight > list.clientHeight) {
          list.scrollTop = current.offsetTop - list.clientHeight / 3;
        }
      });
    });
  };

  // ---------- Speed ----------
  const currentSpeed = () => parseFloat(String(state.playbackSpeedLabel || "1x").replace(/[^\d.]/g, "")) || 1;

  const renderSpeed = pop => {
    pop.textContent = "";
    pop.appendChild(el("h3", "hp-title", state.speedPanelTitle || "Playback Speed"));
    const scale = el("div", "hp-speed-scale");
    scale.style.setProperty("--hp-speed-count", String(speedOptions.length));
    scale.appendChild(el("div", "hp-speed-line"));
    const speed = currentSpeed();
    let selectedIndex = 0;
    speedOptions.forEach((option, index) => {
      if (Math.abs(option.value - speed) < Math.abs(speedOptions[selectedIndex].value - speed)) selectedIndex = index;
    });
    speedOptions.forEach((option, index) => {
      const stop = el("button", `hp-speed-stop${index === selectedIndex ? " selected" : ""}`);
      stop.type = "button";
      stop.setAttribute("aria-pressed", index === selectedIndex ? "true" : "false");
      stop.appendChild(el("span", "hp-speed-dot"));
      stop.appendChild(el("span", "hp-speed-label", option.label));
      stop.addEventListener("click", event => {
        event.stopPropagation();
        scale.querySelectorAll(".hp-speed-stop.selected").forEach(other => {
          other.classList.remove("selected");
          other.setAttribute("aria-pressed", "false");
        });
        stop.classList.add("selected");
        stop.setAttribute("aria-pressed", "true");
        send("setPlaybackSpeed", option.value);
        noteChromeActivity(true);
      });
      scale.appendChild(stop);
    });
    pop.appendChild(scale);
  };

  // ---------- Episodes data ----------
  const episodeItemsList = () => normalizeItems(state.episodeItems);
  const currentEpisodeItem = items => items.find(item => item.isCurrent);
  const episodeNumberText = item => {
    const number = Number(item.episode);
    return Number.isFinite(number) && number > 0 ? String(number) : String(item.code || "");
  };

  const nextEpisodeItem = () => {
    const items = episodeItemsList();
    const index = items.findIndex(item => item.isCurrent);
    return index >= 0 && index + 1 < items.length ? items[index + 1] : null;
  };

  // ---------- Next episode ----------
  const renderNext = pop => {
    pop.textContent = "";
    const next = nextEpisodeItem();
    pop.appendChild(el("div", "hp-next-header", state.nextEpisodeHeaderLabel || "Next Episode"));
    const body = el("button", "hp-next-body");
    body.type = "button";
    const thumbUrl = String(state.nextEpisodeThumbnail || (next && next.thumbnail) || "").trim();
    const thumb = el("span", `hp-next-thumb${thumbUrl ? "" : " empty"}`);
    if (thumbUrl) {
      const image = el("img");
      image.alt = "";
      setImageSource(image, thumbUrl);
      thumb.appendChild(image);
    }
    const play = el("span", "hp-play-badge");
    play.appendChild(icon("icon-play", "hp-play-icon"));
    thumb.appendChild(play);
    body.appendChild(thumb);
    const copy = el("span", "hp-next-copy");
    const heading = el("span", "hp-next-title");
    if (next) {
      const number = episodeNumberText(next);
      if (number) heading.appendChild(el("span", "hp-next-number", number));
      heading.appendChild(el("span", "", next.title || state.nextEpisodeTitle || ""));
    } else {
      heading.textContent = state.nextEpisodeTitle || "";
    }
    copy.appendChild(heading);
    const description = String((next && next.overview) || "").trim();
    if (description) copy.appendChild(el("span", "hp-next-description", description));
    else if (state.nextEpisodeStatus) copy.appendChild(el("span", "hp-next-description", state.nextEpisodeStatus));
    body.appendChild(copy);
    body.addEventListener("click", event => {
      event.stopPropagation();
      close(true);
      send("playNextEpisode", 0);
    });
    pop.appendChild(body);
  };

  // ---------- Episodes ----------
  const seasonsList = () => normalizeItems(state.episodeSeasons);

  const activeEpisodeSeason = () => {
    const seasons = seasonsList();
    if (episodeSeasonView != null && seasons.some(season => Number(season.season) === Number(episodeSeasonView))) {
      return Number(episodeSeasonView);
    }
    const current = currentEpisodeItem(episodeItemsList());
    if (current && current.season != null) return Number(current.season);
    const preferred = seasons.find(season => season.isSelected) || seasons[0];
    return preferred ? Number(preferred.season) : null;
  };

  const seasonLabel = seasonNumber => {
    const match = seasonsList().find(season => Number(season.season) === Number(seasonNumber));
    return match && match.label ? match.label : `Season ${seasonNumber}`;
  };

  const episodeProgress = item => {
    if (item.isCurrent) {
      const duration = Number(state.durationMs) || 0;
      return duration > 0 ? Math.max(0, Math.min(1, (Number(state.positionMs) || 0) / duration)) : 0;
    }
    return item.isWatched ? 1 : 0;
  };

  const episodeKey = item => String(item.id || `${item.season}:${item.episode}:${item.index}`);

  // Expands/collapses rows while keeping `anchorRow` where it is on screen, so rows above it
  // growing or shrinking never slide a different row under the pointer.
  const applyEpisodeExpansion = (list, anchorRow) => {
    const before = anchorRow ? anchorRow.getBoundingClientRect().top : 0;
    list.querySelectorAll(".hp-ep-row").forEach(row => {
      const key = row.dataset.key || "";
      row.classList.toggle("expanded", key === episodeHoverKey || key === episodePinnedKey);
    });
    if (anchorRow) {
      const after = anchorRow.getBoundingClientRect().top;
      if (Math.abs(after - before) > 0.5) list.scrollTop += after - before;
    }
  };

  const playEpisodeItem = item => {
    if (item.isCurrent) return;
    close(true);
    send("selectEpisode", Number(item.index) || 0);
  };

  const renderEpisodes = pop => {
    pop.textContent = "";
    window.clearTimeout(episodeHoverTimer);
    const seasons = seasonsList();
    const header = el("div", "hp-episodes-header");
    const showTitle = state.title || state.episodesPanelTitle || "Episodes";
    if (showSeasonList && seasons.length > 1) {
      // Season picker: the show title on top, one row per season.
      header.appendChild(el("h3", "hp-title", showTitle));
      pop.appendChild(header);
      const list = el("div", "hp-episode-list hp-season-list");
      const active = activeEpisodeSeason();
      seasons.forEach(season => {
        const row = el("button", `hp-season-row${Number(season.season) === active ? " selected" : ""}`);
        row.type = "button";
        row.appendChild(el("span", "hp-season-name", season.label || `Season ${season.season}`));
        const count = episodeItemsList().filter(item => Number(item.season) === Number(season.season)).length;
        if (count > 0) row.appendChild(el("span", "hp-season-count", `${count} Episodes`));
        row.addEventListener("click", event => {
          event.stopPropagation();
          episodeSeasonView = Number(season.season);
          showSeasonList = false;
          episodeHoverKey = "";
          episodePinnedKey = "";
          renderEpisodes(pop);
          place("episodes");
        });
        list.appendChild(row);
      });
      pop.appendChild(list);
      return;
    }

    const season = activeEpisodeSeason();
    if (seasons.length > 1 && season != null) {
      // Several seasons: the header is a "< Season N" control that opens the season list.
      const back = el("button", "hp-season-back");
      back.type = "button";
      back.setAttribute("aria-label", `${seasonLabel(season)}, choose season`);
      back.appendChild(icon("icon-chevron-left", "hp-back-icon"));
      back.appendChild(el("span", "", seasonLabel(season)));
      back.addEventListener("click", event => {
        event.stopPropagation();
        showSeasonList = true;
        renderEpisodes(pop);
        place("episodes");
      });
      header.appendChild(back);
    } else {
      header.appendChild(el("h3", "hp-title", showTitle));
    }
    pop.appendChild(header);

    const list = el("div", "hp-episode-list");
    let items = episodeItemsList();
    if (season != null) items = items.filter(item => Number(item.season) === Number(season));
    if (items.length === 0) {
      list.appendChild(el("div", "hp-empty", state.episodeItems && state.episodeItems.length === 0 && state.showEpisodes
        ? "Loading episodes..."
        : (state.noEpisodesLabel || "No episodes available")));
    }
    items.forEach(item => {
      const key = episodeKey(item);
      const row = el("div", `hp-ep-row${item.isCurrent ? " current" : ""}`);
      row.dataset.key = key;
      const head = el("div", "hp-ep-head");
      head.appendChild(el("span", "hp-ep-number", episodeNumberText(item)));
      const title = el("button", "hp-ep-title", item.title || item.code || "Episode");
      title.type = "button";
      head.appendChild(title);
      const progress = episodeProgress(item);
      if (progress > 0.005) {
        const bar = el("span", "hp-ep-progress");
        const fill = el("span", "hp-ep-progress-fill");
        fill.style.width = `${Math.round(progress * 1000) / 10}%`;
        bar.appendChild(fill);
        head.appendChild(bar);
      } else {
        head.appendChild(el("span", "hp-ep-progress-spacer"));
      }
      row.appendChild(head);

      const detail = el("div", "hp-ep-detail");
      const blurred = state.blurUnwatchedEpisodes && !item.isWatched && !item.isCurrent;
      const thumb = el("button", `hp-ep-thumb${blurred ? " blurred" : ""}${item.thumbnail ? "" : " empty"}`);
      thumb.type = "button";
      thumb.setAttribute("aria-label", item.isCurrent ? "Now Playing" : `Play ${item.title || "episode"}`);
      if (item.thumbnail) {
        const image = el("img");
        image.alt = "";
        image.loading = "lazy";
        image.addEventListener("error", () => thumb.classList.add("empty"));
        setImageSource(image, item.thumbnail);
        thumb.appendChild(image);
      }
      if (item.isCurrent) {
        const badge = el("span", "hp-now-playing");
        const eq = el("span", "hp-eq");
        for (let bar = 0; bar < 3; bar += 1) eq.appendChild(el("i", ""));
        badge.appendChild(eq);
        badge.appendChild(el("span", "", "Now Playing"));
        thumb.appendChild(badge);
      } else {
        const badge = el("span", "hp-play-badge");
        badge.appendChild(icon("icon-play", "hp-play-icon"));
        thumb.appendChild(badge);
      }
      detail.appendChild(thumb);
      const overview = String(item.overview || "").trim();
      const released = String(item.released || "").trim();
      const copy = el("div", "hp-ep-copy");
      // Only a real description goes in the main text; the air date is a small grey line.
      if (overview && overview !== released) {
        copy.appendChild(el("p", `hp-ep-overview${blurred ? " blurred" : ""}`, overview));
      }
      if (released) copy.appendChild(el("span", "hp-ep-date", released));
      detail.appendChild(copy);
      row.appendChild(detail);

      const playFrom = target => target.addEventListener("click", event => {
        event.stopPropagation();
        playEpisodeItem(item);
      });
      playFrom(title);
      playFrom(thumb);
      // Clicking the rest of the row opens it (and keeps it open); a second click closes it.
      row.addEventListener("click", event => {
        event.stopPropagation();
        window.clearTimeout(episodeHoverTimer);
        episodePinnedKey = episodePinnedKey === key ? "" : key;
        episodeHoverKey = key;
        applyEpisodeExpansion(list, row);
        if (episodePinnedKey === key) row.scrollIntoView({ block: "nearest" });
      });
      // Resting on a row opens it; it stays open until another row is hovered.
      row.addEventListener("pointerenter", () => {
        window.clearTimeout(episodeHoverTimer);
        if (episodeHoverKey === key) return;
        episodeHoverTimer = window.setTimeout(() => {
          if (!row.isConnected) return;
          episodeHoverKey = key;
          applyEpisodeExpansion(list, row);
        }, 160);
      });
      row.addEventListener("pointerleave", () => window.clearTimeout(episodeHoverTimer));
      list.appendChild(row);
    });
    pop.appendChild(list);
    applyEpisodeExpansion(list, null);
    // Bring the episode that's playing into view (pop is laid out by the time this runs).
    window.requestAnimationFrame(() => {
      const current = list.querySelector(".hp-ep-row.current");
      if (!current) return;
      const target = current.offsetTop - Math.max(0, (list.clientHeight - current.offsetHeight) / 2);
      list.scrollTop = Math.max(0, target);
    });
  };

  // ---------- Generic open / close ----------
  const renderers = {
    volume: paintVolume,
    subtitles: renderSubtitles,
    speed: renderSpeed,
    next: renderNext,
    episodes: renderEpisodes,
  };

  const signatureFor = kind => {
    switch (kind) {
      case "subtitles":
        return JSON.stringify([
          normalizeTracks(state.audioTracks).map(track => [track.id, track.selected, track.label, track.language]),
          state.subtitleOptionItems,
          state.selectedSubtitleOptionId,
          state.selectedSubtitleLanguageKey,
          state.isLoadingAddonSubtitles,
          state.audioLabel,
          state.subtitlesPanelTitle,
        ]);
      case "speed":
        return String(state.playbackSpeedLabel || "");
      case "next":
        return JSON.stringify([state.nextEpisodeTitle, state.nextEpisodeThumbnail, state.nextEpisodeStatus, state.nextEpisodeHeaderLabel, nextEpisodeItem()]);
      case "episodes":
        return JSON.stringify([state.title, state.episodeItems, state.episodeSeasons, state.blurUnwatchedEpisodes, episodeSeasonView, showSeasonList]);
      default:
        return "";
    }
  };

  const renderKind = (kind, force) => {
    const pop = ensurePopover(kind);
    const signature = signatureFor(kind);
    if (!force && signatures[kind] === signature) return false;
    signatures[kind] = signature;
    renderers[kind](pop);
    return true;
  };

  const place = kind => {
    const pop = popovers[kind];
    const anchor = anchors[kind];
    if (!pop || !anchor) return;
    const row = anchor.closest(".action-row") || anchor;
    const rowRect = row.getBoundingClientRect();
    const anchorRect = anchor.getBoundingClientRect();
    const viewportWidth = window.innerWidth;
    // Episodes (Netflix): the timeline hides and the panel comes down to just above the
    // icons, 10px (at 1568 wide) from the right edge.
    const unit = window.innerWidth / 1568;
    const anchorMiddle = anchorRect.top + anchorRect.height / 2;
    const bottom = kind === "episodes"
      ? Math.max(EDGE_MARGIN_PX, window.innerHeight - anchorMiddle + 22 * unit)
      : Math.max(EDGE_MARGIN_PX, window.innerHeight - rowRect.top + ANCHOR_GAP_PX);
    pop.style.bottom = `${bottom}px`;
    pop.style.setProperty("--hp-bridge", `${Math.max(4, anchorRect.top - (window.innerHeight - bottom)) + 4}px`);
    if (kind === "episodes") {
      // Freeze the height so rows expanding on hover don't move the panel's top edge
      // out from under the pointer (the panel is anchored at its bottom). Switching to the
      // season list and back keeps the same size for the same reason; open() resets it.
      if (!pop.style.height) pop.style.height = `${pop.offsetHeight}px`;
    }
    const width = pop.offsetWidth;
    const center = anchorRect.left + anchorRect.width / 2;
    let left;
    if (kind === "volume") left = center - width / 2;
    else if (kind === "next") left = center - width * 0.62;
    else if (kind === "episodes") left = viewportWidth - Math.round(10 * unit) - width;
    else left = viewportWidth - EDGE_MARGIN_PX - width;
    if (kind !== "episodes") left = Math.max(EDGE_MARGIN_PX, Math.min(viewportWidth - EDGE_MARGIN_PX - width, left));
    pop.style.left = `${Math.round(left)}px`;
    // Widen the bridge so it also spans the button when the button sits past the panel's edge.
    // (8px of slack each side: the button grows on hover and its corners are rounded.)
    pop.style.setProperty("--hp-bridge-left", `${Math.round(Math.min(0, anchorRect.left - 8 - left))}px`);
    pop.style.setProperty("--hp-bridge-right", `${Math.round(Math.min(0, (left + width) - anchorRect.right - 8))}px`);
  };

  const stopKeepAlive = () => {
    window.clearInterval(keepAliveTimer);
    keepAliveTimer = 0;
  };

  const hideImmediately = kind => {
    const pop = popovers[kind];
    if (!pop) return;
    pop.classList.remove("visible");
    pop.hidden = true;
    anchors[kind]?.classList.remove("popover-open");
  };

  const open = kind => {
    openTimer = 0;
    pendingKind = "";
    if (!canShow() || !anchorAvailable(kind)) return;
    if (openKind === kind) return;
    window.clearTimeout(hideTimer);
    Object.keys(popovers).forEach(other => {
      if (other !== kind) hideImmediately(other);
    });
    if (kind === "episodes") {
      episodeSeasonView = null;
      showSeasonList = false;
      episodeHoverKey = "";
      episodePinnedKey = "";
    }
    if ((kind === "episodes" || kind === "next") && state.showEpisodes && episodeItemsList().length === 0) {
      // Same request the Episodes button makes: loads the season list if it isn't there yet.
      send("episodes", 0);
    }
    const pop = ensurePopover(kind);
    pop.style.height = "";
    renderKind(kind, true);
    pop.hidden = false;
    place(kind);
    openKind = kind;
    anchors[kind]?.classList.add("popover-open");
    root.classList.toggle("episodes-popover-open", kind === "episodes");
    window.requestAnimationFrame(() => {
      if (openKind === kind) pop.classList.add("visible");
    });
    noteChromeActivity(true);
    stopKeepAlive();
    keepAliveTimer = window.setInterval(() => {
      if (!openKind) return stopKeepAlive();
      noteChromeActivity(true);
    }, KEEP_ALIVE_MS);
  };

  // keepPending: the timed close of one panel must not cancel the dwell on another button.
  const close = (immediate = false, keepPending = false) => {
    if (!keepPending) {
      window.clearTimeout(openTimer);
      openTimer = 0;
      pendingKind = "";
    }
    window.clearTimeout(closeTimer);
    closeTimer = 0;
    volumeDragging = false;
    pinned = false;
    const kind = openKind;
    if (!kind) return;
    openKind = "";
    root.classList.remove("episodes-popover-open");
    stopKeepAlive();
    const pop = popovers[kind];
    anchors[kind]?.classList.remove("popover-open");
    if (pop) {
      pop.classList.remove("visible");
      window.clearTimeout(hideTimer);
      if (immediate || prefersReducedMotion) {
        pop.hidden = true;
      } else {
        // Hide only after the 200 ms fade-out has finished, so it is never cut short.
        hideTimer = window.setTimeout(() => {
          if (openKind !== kind) pop.hidden = true;
        }, 230);
      }
    }
    noteChromeActivity(true);
  };

  const scheduleOpen = kind => {
    if (pinned) return;
    if (openKind === kind) {
      window.clearTimeout(closeTimer);
      closeTimer = 0;
      return;
    }
    // Another panel is open (maybe closing): it keeps priority. If it does close while the
    // pointer rests here, the close timer starts this button's dwell then.
    if (openKind) return;
    if (pendingKind === kind && openTimer) return;
    window.clearTimeout(openTimer);
    pendingKind = kind;
    // Every button needs the same dwell, even when another panel is already open.
    openTimer = window.setTimeout(() => open(kind), kind === "volume" ? VOLUME_OPEN_DELAY_MS : OPEN_DELAY_MS);
  };

  const scheduleClose = () => {
    window.clearTimeout(openTimer);
    openTimer = 0;
    pendingKind = "";
    if (!openKind || pinned) return;
    window.clearTimeout(closeTimer);
    closeTimer = window.setTimeout(() => {
      closeTimer = 0;
      const closedKind = openKind;
      // The pointer came back onto the panel or its button: stay open (no flicker).
      if (popovers[closedKind]?.matches(":hover") || anchors[closedKind]?.matches(":hover")) return;
      close(false, true);
      if (hoveredKind && hoveredKind !== closedKind && !openTimer) scheduleOpen(hoveredKind);
    }, CLOSE_DELAY_MS);
  };

  Object.entries(anchors).forEach(([kind, anchor]) => {
    if (!anchor) return;
    anchor.addEventListener("pointerenter", event => {
      if (event.pointerType && event.pointerType !== "mouse") return;
      // Checked again when the dwell ends (open() bails if the bar is hidden by then),
      // so a pointer that lands while the controls are fading back in still counts.
      hoveredKind = kind;
      if (!isDesktop()) return;
      scheduleOpen(kind);
    });
    anchor.addEventListener("pointerleave", event => {
      if (event.pointerType && event.pointerType !== "mouse") return;
      if (hoveredKind === kind) hoveredKind = "";
      if (volumeDragging) return;
      // Leaving a button that isn't the open panel's must not start closing that panel
      // (the pointer is just crossing it on the way up); only drop its own pending dwell.
      if (openKind && openKind !== kind) {
        if (pendingKind === kind) {
          window.clearTimeout(openTimer);
          openTimer = 0;
          pendingKind = "";
        }
        return;
      }
      scheduleClose();
    });
    // Volume keeps its click job (mute); its box stays open and follows the new level.
    // The other buttons' clicks are routed through handleButtonClick below.
    if (kind === "volume") {
      anchor.addEventListener("click", () => window.requestAnimationFrame(paintVolume));
    }
  });

  // A pinned popover closes when the user presses anywhere outside it and its button.
  document.addEventListener("pointerdown", event => {
    if (!openKind || !pinned) return;
    const target = event.target;
    if (popovers[openKind]?.contains(target)) return;
    if (anchors[openKind]?.contains(target)) return;
    close(false);
  }, true);

  // Mouse clicks on Episodes, Audio & Subtitles, Speed and Next Episode open (and pin) the
  // same popover the hover shows; clicking again closes it. Returns false when the popover
  // can't be used (narrow window, keyboard activation, PiP...), so the old modal opens.
  const handleButtonClick = (command, event) => {
    // Next Episode plays on click; drop its peek so it doesn't linger over the new episode.
    if (command === "playNextEpisode") {
      if (openKind === "next") close(true);
      return false;
    }
    const kind = kindForCommand[command];
    if (!kind || !isDesktop()) return false;
    if (event && event.detail === 0) return false;
    if (openKind === kind) {
      if (pinned) {
        close(false);
      } else {
        pinned = true;
        window.clearTimeout(closeTimer);
        closeTimer = 0;
      }
      return true;
    }
    window.clearTimeout(openTimer);
    openTimer = 0;
    pendingKind = "";
    open(kind);
    if (openKind !== kind) return false;
    pinned = true;
    return true;
  };

  // Subtitle appearance lives in the existing subtitle modal; open it on its own page.
  const openSubtitleAppearance = () => {
    close(true);
    openPlayerModal("subtitles");
    subtitleModal.classList.add("show-track-settings", "appearance-only");
    renderSubtitleModal();
  };

  window.addEventListener("resize", () => close(true));
  window.addEventListener("blur", () => {
    if (!volumeDragging) close(true);
  });
  if (desktopQuery && desktopQuery.addEventListener) {
    desktopQuery.addEventListener("change", () => close(true));
  }

  return {
    isOpen: () => Boolean(openKind),
    close,
    handleButtonClick,
    syncVolume: () => {
      if (openKind === "volume" && !volumeDragging) paintVolume();
    },
    refresh: () => {
      if (!openKind) return;
      if (!canShow() || !anchorAvailable(openKind)) {
        close(true);
        return;
      }
      if (openKind === "volume") {
        paintVolume();
        return;
      }
      const pop = popovers[openKind];
      // A panel opened while its list was still loading grows to fit once the list arrives.
      const wasPlaceholder = Boolean(pop && pop.querySelector(".hp-empty"));
      if (renderKind(openKind, false)) {
        if (wasPlaceholder) pop.style.height = "";
        place(openKind);
      }
    },
  };
})();

setProgress(0, 0);
focusShortcutRoot();
render();
send("controlsReady", 0);

 document.getElementById("trackSettingsButton").addEventListener("click", event => {
  event.stopPropagation();
  if (subtitleModal.classList.contains("appearance-only")) {
    closePlayerModal(true);
    return;
  }
  subtitleModal.classList.toggle("show-track-settings");
  renderSubtitleModal();
});
