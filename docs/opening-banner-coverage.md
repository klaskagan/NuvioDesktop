# Playback opening covers the update banner (NUVIO-BUG-23)

The desktop opening measures and places itself up over the update banner using
`LocalAppBannerHeightPx`, so it covers the whole window like the native player while
Home keeps its layout. `DesktopHistoryNavigationHost` used to `clipToBounds()`, which
cut that extra area off: banner pixels stayed above the opening, and a click where
Release notes was still reached the banner.

## How it works

- The opening calls `AllowDesktopHistoryTopOverflow(bannerHeightPx)`. While any opening
  asks, the history host draws the area above it too. Sides and bottom stay clipped for
  drawing. Hit testing is unclipped meanwhile, which is safe because the opaque opening
  sits on top of everything there. With no opening, the host clips as before, so ordinary
  pages stay under the banner.
- A clipped container inside the host that holds an opening uses
  `Modifier.clipToBoundsAllowingOpeningOverflow()` instead of `clipToBounds()`. The player
  root needs it: every start pops the stream screen, so the player's own copy of the opening
  is the one left on screen until the native page paints.
- Each opening registers as its own owner, so the outgoing and incoming openings
  (stream screen, then player) can overlap without one leaving ending the other's
  request. Normal clipping returns when the last owner leaves.
- The opening's background has a tap detector, so covered updater actions get no
  clicks. Its own Back and Fullscreen buttons keep their handlers. On desktop the detector
  only reacts to the primary button, so the mouse Back button still reaches the app's
  Back handler.
- The updater stays in the layout. Its state and settings do not change.

## Tests

`OpeningBannerCoverageTest` drives the real updater host, history host, `NavDisplay` and
opening with an injected update (no GitHub, no download, no playback). It checks the
first painted frame, a pointer click on the covered Release notes, overlapping openings,
the real Back button inside the old banner area, and the banner and normal clipping
after Back. Full-app UI tests turn the updater off (NUVIO-BUG-48), so this test opts back
in with the `nuvio.test.updaterBanner` system property and clears it when done.

```sh
scripts/gradle-locked.sh :composeApp:desktopTest -I scripts/desktop-ui-tests.init.gradle --rerun \
  --tests 'com.nuvio.app.features.player.OpeningBannerCoverageTest' \
  --tests 'com.nuvio.app.features.player.Opening*' \
  --tests 'com.nuvio.app.navigation.*History*' \
  --tests 'com.nuvio.app.HistoryNavigationTest'
```

## Seeing the banner in a review launch

Fork builds have no desktop updater (NUVIO-BUG-150): they never check for a release, so a
review launch never shows the banner, whatever its version. Only `OpeningBannerCoverageTest`
shows it, with its injected update. The updater comes back only with the fork's own signed
releases (`forkPublishesSignedReleases` in `AppUpdaterPlatform.desktop.kt`).
