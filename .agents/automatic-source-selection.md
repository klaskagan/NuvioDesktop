# Automatic source selection

The selector in `features/streams/StreamAutoPlaySelector.kt` is the shared policy
for initial Play, episode changes and automatic fallback. Keep eligibility and
source/addon/plugin restrictions ahead of preference ranking.

- HTTP is a transport, not proof that debrid media is ready. Torrentio returns
  `[TB download]` links as HTTP, and those must never enter automatic candidates.
  `StreamItem.requiresDebridDownload` is shared with quick quality availability.
  Explicit NOT_CACHED results and debrid client-resolve `isCached=false` are also
  download-only. An UNKNOWN local debrid check cannot fall through to P2P while
  that resolver is enabled. Ordinary direct links and configured P2P remain eligible.
- An addon's cached marker is a claim, not proof. Torrentio marks debrid results
  `[TB+]` (cached) or `[TB download]` (same for RD, AD, PM, DL, ED, OC), but a `[TB+]`
  link can still answer with the 30 s "Torrent is being downloaded to debrid" clip
  (NUVIO-BUG-122). When the auto-selected source's duration is a short placeholder
  (`isShortPlaceholderDuration`) and it is a debrid link (`isDebridServiceLink`),
  `tryFallbackFromDebridStatusClip` plays the next ready source once, even with
  fallback on failure off. Manual picks, Manual mode and the external player are
  untouched. With no other ready source the clip keeps playing. Reuse last link
  never reuses a saved `[.. download]` link. Regression: `PlayerDebridStatusClipFallbackTest`.
- Prefer Binge Group tries the current source profile before normal autoplay
  rules, including regex. Reuse Binge Group remembers that profile across sessions
  when enabled together with Prefer Binge Group. Do not make regex override a
  configured binge preference, or silently change the stored regex.
- Remembered filename/hash matches refine selection within the allowed, ready
  binge-group pool. They cannot bypass source filters, download exclusions or
  fallback eligibility. Previously `StreamsRepository` selected these directly
  and queued the entire unfiltered list as fallbacks.
- Both the native desktop `selectEpisode` event and Compose episode clicks use
  `selectEpisodeForPlayback`, which shares Next Episode's orchestration. A clicked
  episode starts once selected, with no countdown. Automatic Next Episode keeps its existing
  three-second countdown. Explicit Next Episode also starts without a countdown. Downloaded episodes take priority and manual mode follows
  its existing binge/next-episode/fallback settings.
- Every new episode request invalidates and cancels the previous one. Dismissal,
  Back, Reload and manual source selection invalidate pending selection too.
  Guard asynchronous source preparation with the request generation and playback
  identity so a late result cannot override a newer choice or reopen a closed panel.

Regression references: `StreamAutoPlaySelectorTest`, `PlayerDebridStatusClipFallbackTest`,
`PlayerScreenRuntimeStateTest`, `PlayerEpisodeSelectionIntegrationTest`, and
`PlayerNextEpisodeStreamSelectionTest`. Run desktop checks with the isolated
profile/authentication init script through `scripts/gradle-locked.sh`.

Regex remains a text filter, not a strict decoded-resolution restriction. Verify
the saved pattern and whether a binge preference was active before treating a
4K selection as a regex bug. Java Properties escapes backslashes on disk.

## Verification commands

Run these through `scripts/gradle-locked.sh`. The desktop init script isolates profile
files and authentication/preferences. No live addons or account fixtures are needed.

```sh
scripts/gradle-locked.sh -I scripts/desktop-ui-tests.init.gradle :composeApp:desktopTest \
  --tests 'com.nuvio.app.features.streams.StreamAutoPlaySelectorTest' \
  --tests 'com.nuvio.app.features.streams.StreamAutoPlayLoadingPolicyTest' \
  --tests 'com.nuvio.app.features.streams.StreamSheetModelTest' \
  --tests 'com.nuvio.app.features.player.PlayerEpisodeSelectionIntegrationTest' \
  --tests 'com.nuvio.app.features.player.PlayerScreenRuntimeStateTest' \
  --tests 'com.nuvio.app.features.player.PlayerNextEpisodeStreamSelectionTest' \
  --tests 'com.nuvio.app.features.player.QuickQualitySourcesTest' \
  --tests 'com.nuvio.app.features.player.PlayerDebridStatusClipFallbackTest'
./gradlew :composeApp:compileKotlinIosSimulatorArm64
```

Validation on 2026-11-29: all 100 selected desktop tests passed, with zero failures
or skips. The default-distribution iOS simulator compilation passed. Before the
fix, two download eligibility tests and the native episode-click regression failed.
The review app was launched with
`./gradlew :composeApp:run -Pnuvio.desktop.devName="auto source selection"`.
Computer use listed the Java review app but rejected its bundle ID, display name
and executable path, so real-title playback and visual verification remain
unverified. No real title was played during this investigation. The reported 4K
incident was not reproduced, and regex semantics were not changed.
