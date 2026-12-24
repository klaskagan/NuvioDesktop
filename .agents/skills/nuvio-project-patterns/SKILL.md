---
name: nuvio-project-patterns
description: Implement or review NuvioDesktop features using its existing Compose settings, navigation, theme tokens, and native player overlay patterns. Use for UI additions, settings pages, playback menus, and their state integration in this repository.
---

# Nuvio project patterns

Use the existing product as the reference. Before editing, locate the nearest
screen or interaction and inspect both its caller and shared components. A user
screenshot or explicit design choice takes precedence over these defaults.

## Choose the actual UI surface

Paths below are relative to the NuvioDesktop repository root.

- **Settings:** `composeApp/src/commonMain/kotlin/com/nuvio/app/features/settings/SettingsComponents.kt`.
  Reuse `SettingsSection`, `SettingsGroup`, `SettingsGroupDivider`, and
  `SettingsNavigationRow` where their behavior fits. Compare against
  `MediaServersSettingsPage.kt` in the same directory for layout and grouping.
  Route a subpage through `SettingsModels.kt` and `SettingsScreen.kt`; let the
  existing page header own the title and back navigation. Avoid nesting a second
  heading, Back footer, or unrelated rectangular panel inside that page.
- **Player selectors on desktop:** `composeApp/src/desktopMain/resources/player-ui/controls.html`
  and `controls.js`. The player is being redesigned (see "Player redesign" below):
  settings-like options belong in the Settings menu (`#settingsModal`, rows are
  `.settings-row` buttons with `data-command`), not new bottom-bar icons. Audio and subtitle
  tracks live in one frosted popover (`#subtitleModal`, `.tracks-popover`, `.tracks-row`) with the
  Subtitle style side panel (`.subtitle-style-panel`). Extend these patterns for comparable menus,
  including keyboard focus, outside-click/Escape dismissal, scrolling, selected
  state, and hidden empty status areas. Inspect the linked stylesheet rather
  than approximating the appearance with Compose or a native system dialog.
  The macOS controls run in WKWebView, which ignores `scrollIntoView`'s
  `container` option and scrolls the overlay document itself (opening Episodes
  pushed the panel and control bar ~330 px up). Scroll lists/chip rows with
  `scrollIntoContainer(element, container, …)`; check by opening Episodes on a
  later episode of a long season — the panel must stay full height.
- **Provider details:** reuse `DesktopDetailBackdrop`, `DetailActionButtons` and
  the desktop `NuvioBackButton` configuration in `MetaDetailsScreen.kt`. Keep
  viewport-filling artwork and the existing circular 48 dp back control; do not
  substitute capped thumbnails or a text arrow. Scope native navigation ownership
  when necessary so the actual shared button remains visible.
- **Compose appearance:** `composeApp/src/commonMain/kotlin/com/nuvio/app/core/ui/Tokens.kt`,
  `Theme.kt`, and `AppTheme.kt`. Prefer `MaterialTheme.nuvio` tokens and existing
  typography/shapes. Follow the reference's responsive layout; do not assume
  every screen has the same desktop/tablet dimensions.
- **Icon actions:** compare
  `composeApp/src/commonMain/kotlin/com/nuvio/app/features/collection/CollectionManagementScreen.kt`
  when adding edit actions. Reuse its icon family, sizing, and accessible labeling
  where appropriate. Keep labels when an icon would be unclear.

Confirm these references still exist and represent the current design. Search for
an updated implementation if the repository has moved; do not copy obsolete code.

For changes to layout, loading states, scrolling, gestures, or date presentation,
read [UI consistency](../../ui-consistency.md). It records confirmed cross-screen
failure patterns and the behavior/tests that prevent recurrence. For Calendar
work, also read [the Calendar contract](../../../CALENDAR.md); its six-row grid,
orientation setting, and navigation choices are feature-specific.

## Details redesign: design doc and build status

Applies to any change or bug on the desktop Details page: the board, its tabs, Rate,
Watch it your way and the windows it opens (TV picker, party lobby), Quick pick, the
Sources sheet and the person (actor) page, whose board is the doc's "Person page" section
(`PersonBoard.kt`; mobile and windows under 1000 dp keep the older person layout). The title's own
board stays down to 640 dp beside the sidebar: see "Narrow windows keep the board" in
`.agents/ui-consistency.md`. It applies even when the request only says "match the design" or "doesn't
match the design".

- **Source of truth:** the Details design artifact,
  https://claude.ai/artifact/PguAGFQv9PsdVdSPwksUGw. Read the live artifact first. Find
  the frame by its name in the page's contents; its caption is the spec. If the request
  names no frame, map it to one (for example "watch party window" → Party lobby,
  "rate button" → Rate · inline and Rate B · states) and say which.
- **Build status:** the Notion database Design frames, Details view (Notion connector).
  One row per frame: Status, Gap, Code, Checked, and a page body saying what is built.
  The old tracker artifact is a frozen snapshot since 8 Dec 2026: never republish it.
- **Sources:** `~/Documents/Nuvio/design/details-redesign/` (its README has the edit
  routine). `gen_gaps.py` builds `art/page.html` only as the source `gen_design.py` cuts the
  design page from. Its `V1_STATUS` is frozen: never edit it. `gen_design.py` also writes
  `art/frames.txt` (every frame in doc order).
- **Before coding:** name the frame(s) and list what differs, from the row's Gap and
  your own look at the running app. Read a frame's layout from its CSS too, not only its
  markup: shared classes live in `art/base.html` (`.kv` is a two-column `1fr 1fr` grid, so
  Details facts sit two to a row). Reading only the `kv(...)` rows once shipped one column.
  Regression: `DetailBoardTabsContentUiTest.movieDetailsFollowTheFilmFrame`.
  Don't trust a Gap to be complete: list every element of the frame yourself.
  "A · Trailer expanded" said only the height was missing, but the picked-clip overlay
  (title, play/pause, Play, times) was missing too. Regression: `DetailBoardExpandedTrailerUiTest`.
- **Finish, every time:**
  1. Check the result in the running app against the frame.
  2. Update that frame's Design frames row: Status, Gap, Checked (today) and the page body.
     Only frames you actually checked, never a commit or push state (Nuvio Work row).
  3. Only if a frame changed: `cd ~/Documents/Nuvio/design/details-redesign && python3 gen_gaps.py art`,
     preview `art/design.html`, republish the design doc, and match the rows to `art/frames.txt`.
  4. In the handoff, say which rows changed.
- **Design changes** (only when the user asks): change the frame in `gen_gaps.py` /
  `gen_design.py` first, then build to it. The pages hold design frames only: never
  build renders, test snapshots or other implementation screenshots; gaps are text.
- **Visual checks:** computer use with full-screen control (background `app_*` clicks
  don't reach MainKt). Hover and open only: never click Rate stars or ♥ (the strip opens
  under the pointer and saves), Play/Resume, or Watch party (it creates a real party).
  Close layers by clicking an empty spot or the on-screen Back, never Esc through computer use
  (see `nuvio-review-launch`). Every Nuvio dev app is the same `net.java.openjdk.java` bundle, so
  computer use may only reach another session's window: front your own by process id
  (`osascript -e 'tell application "System Events" to set frontmost of (first process whose
  unix id is <pid>) to true'`, pid from `ps` with `-Dnuvio.desktop.devName=<task>`), and never
  click another session's app. Running `desktopTest` while the review app is open rebuilds its
  jar under it ("ZipFile invalid LOC header"): relaunch the app after tests. Never drive the
  app with computer use while full-app UI tests run (`desktop-ui-tests.init.gradle`): the test
  windows take keyboard focus, so typed text lands in "GradleWorkerMain" and the typing can break
  tests (2 Dec QA). Do the in-app checks first, then run the suite.
- **Watch it your way windows** (TV picker, Shuffle, Save to list) open through
  `BoardAnchoredPopover` / `BoardPopoverPanel` (`BoardPopover.kt`): the frosted panel over the
  lightly dimmed board, Esc or a click on the dim closes it, placed `Below` the tile, `Beside`
  the action (just left of the cell itself, as in the frames; not left of the whole column) or
  `Under` an action-row button. Sources opens Quick pick under its own cell (`onClickAt`). Quick pick has the arrow too
  (`Modifier.popoverNub`, first in the panel's modifier, placed by `quickPickPlacement`). Give a new action `popup` +
  `popupPlacement` on `DetailSecondaryAction`; don't hand-roll a `Popup`. Call `BoardAnchoredPopover`
  outside any spaced `Row`/`Column` (in a `Box` beside it): an open Popup is a zero-size child that still
  gets the row's spacing, so Save to list slid Watched, Trailer, Rate and ⋯ sideways. Regression:
  `DetailBoardSideColumnUiTest.movieSideTilesKeepTheirBottomPadding`. The tile's action
  subtitles are hidden in the design (`.wg6 span small{display:none}`): icon and name only.
  The panel's arrow is drawn outside the caller's modifier, because `animateContentSize` clips
  to bounds and hid it. Build popover content synchronously where it is cheap: an async load
  opened Shuffle short, then it grew and re-centred.
  Regressions: `DetailBoardSideColumnUiTest`, `WatchItYourWayPopoverTest`.
- **Ambient backdrops** (`ShellBackdrop`): create the page's `BackdropFocusController(artwork)` with
  the artwork it already knows. Without it the page opened on black and faded in (party page,
  returning to Details), even with the blurred image cached.
  When the destination artwork is uncached, retain the previous rendered bitmap until the
  destination's blur is ready. Cinematic Details also retains that bitmap while metadata is
  pending, since a slow load can outlast the normal mesh fallback timer. Regression:
  `ShellBackdropUiTest.cinematicBackdropKeepsRenderedArtworkAcrossSlowMetadataAndUncachedEntry`.
  A redesigned surface still honours the feature's own settings: the Details board ignored
  Settings → Details page → Background Mode from the board redesign until 29 Nov 2026. On the
  board Cinematic = blurred artwork, Dominant Color = the artwork's main colour, Normal = the
  shell background (Layout → Background) without artwork. Check: switch each mode on a wide
  Details window and on two different titles.
- **Settings from Details** (Manage TVs and the like): on desktop use
  `openDesktopSettings(page, leavePage = true)`. A bare `SettingsPageRoute`, or the call without
  `leavePage`, kept Details on screen or dropped the top bar. Regression:
  `DesktopNavigationHistoryTest.manageTvsFromDetailsLeavesDetailsAndBackReturns`.
- **Trakt comments:** POST /comments wants the item as Trakt returns it (title, year, ids); a bare
  `{"ids":{"imdb":…}}` show was refused with 400 invalid_request_body, so posting never worked.
  `TraktCommentsRepository.post` looks the show/film up first. Regression: `TraktCommentBodyTest`.
- **TMDB API requests** share an in-flight response by full URL through `TmdbApiRequests`.
  Home prefetch and Details could otherwise fetch the same endpoint concurrently. Keep language
  and credential variants separate, and leave completed results to each caller's metadata cache.
  `TmdbApiRequestsTest` checks overlap, cancellation and retry.
- **One lookup per list item needs a limit.** Search and service pages started a TMDB request for
  every result at once, and hid titles whose lookup timed out (NUVIO-BUG-169). Send them through a
  shared limit (`PlayabilityLookups`, 8 at a time) and treat "no answer in time" as unknown, not as
  "no". Regressions: `SearchPlayabilityLookupBurstTest`, `PlayabilityLookupsTest`.
- **Automatic Trakt refreshes ask before they download** (NUVIO-BUG-167). A return to the window or a
  Details open first reads `last_activities` through `traktActivities` (callers within a few seconds
  share the answer) and downloads only when the times for that data moved, or after 30 minutes. Read
  the times before the download and store them after it worked. A new Trakt download adds its times
  to `TraktLastActivities`. Only a user's own refresh, a sign-in or our own write skips the check.
  Regressions: `TraktRepeatedDownloadTest`, `TraktChangeDetectionTest`.
- **Shared in-flight lookups** (one request per key, a `CompletableDeferred` in a map): the caller
  that starts the request completes it and removes it on every exit: success, early return,
  failure and cancellation (that cleanup under `NonCancellable`). A waiter whose starter was
  cancelled retries; a waiter's own cancellation is rethrown, never turned into an empty result.
  Without this, closing the player a second after an episode started left the show's Trakt
  episode lookup pending, and every later scrobble of that show waited forever (Dec 2026).
  References: `LandscapeArtworkCache.get`, `TraktEpisodeMappingService.loadShared`,
  `MdbListEpisodeMappingService.resolve` (NUVIO-BUG-187). Regressions:
  `TraktEpisodeMappingCancellationTest`, `MdbListEpisodeMappingCancellationTest`.
- **Trailer language follows Settings → Audio, not the TMDB language** (6 Dec 2026). TMDB's
  `/videos` returns only the request's `language`, so English metadata meant English trailers.
  `fetchTrailers` adds `include_video_language` (`TmdbTrailerLanguages.kt`) and stamps
  `MetaTrailer.audioLanguageRank`. `selectHeroTrailer` and `rankDesktopHeroTrailers` put a
  trailer or teaser in the best audio language first. On desktop, trailers and teasers also go
  before every other clip, then the larger upload: ranked by size alone, a 4K interview played
  instead of the official trailer (Godzilla Minus Zero).
  Regressions: `TmdbTrailerLanguagesTest`, `HeroTrailerSelectorTest`.
- **More like this / watched filters:** a filter that hides watched titles must use the same rule as
  the poster ✓ (`MovieRecommendationRules.isWatched`, which counts `fullyWatchedSeriesKeys`). Filtering
  on watched keys alone kept fully watched series, ✓ and all, under "Unwatched only". Cards use the
  clean `rawPosterUrl` (no custom-poster badges). Regression:
  `MovieRecommendationRulesTest.fullyWatchedSeriesAreFilteredLikeThePosterCheckmark`.
- **"This title" in lists from TMDB** (Collection tile): items carry `tmdb:` ids while the page has the
  IMDb one, so match on `alternateIds`, the IMDb id, or name and year, not `item.id == meta.id`.
- **Library button state** reads `LibraryRepository.isSavedByDefault`: in the list its toggle
  adds to (Trakt's watchlist), not in any list. Status trackers (WeTrakr, Simkl) count any status,
  because their toggle clears every status.
  For Trakt, an automatic refresh request can return while an existing refresh is still
  publishing snapshots. Keep the membership write and its rollback under the repository's
  refresh mutex so a pre-write snapshot cannot restore a removed title. To check this,
  hold a mocked watchlist GET with a saved title, request removal, release the GET and
  assert that the removal posts after the refresh and the title stays absent.
- **Cast & crew data:** slow TMDB episode requests used to erase completed cast and network data
  when the shared enrichment deadline expired. Keep completed results from each branch and use
  addon data for the rest. Regression: `TmdbMetadataServiceTest.episode timeout keeps credits and
  show details`.
- **Board-only tab inputs:** anything only the board has (gallery images, the reviews
  source) is added in `boardContentArgs` in `MetaDetailsScreen.kt`. Tab visibility and
  tab content both read those args (`detailBoardItems` takes no separate `hasContent`).
  Gallery once had a hidden or empty tab because the shared `sectionArgs` decided it.
  Check a new board tab in the running app, not only in component tests.
- **Ratings:** Rate reads and saves through `TrackingRatings` to the one tracker picked in
  Settings → Tracking → Ratings (`ratingTarget`; one tracker so scores never disagree).
  A tracker that rates needs a registered `TrackingRatingProvider` (Trakt:
  `TraktRatingsProvider`) and an option in `ratingSourceOptions`; Trakt was missing
  both, so ratings never reached it. Regression: `RatingTargetTest`.
- **Your stats ↔ Episodes:** the stats follow the Episodes season through
  `mapAudienceEpisodes` (addon episode ↔ Trakt episode). Trakt air dates are UTC, a day
  after the addon's local date for US evening premieres, so dates one day apart are the
  same airing; exact matching once mapped 0 of 899 Simpsons episodes and the tab always
  opened on Season 1. Regression: `SeriesAudienceTest.mapsEpisodesWhoseAirDateIsADayApart`.
  Test it on a long show (The Simpsons): picks, keyboard, wheel scroll and resize.
- **Episode scores:** board episode cards show IMDb's ★ where it has one and Trakt's
  (`audienceState` episodes via `mapAudienceEpisodes`) for the rest, loaded with the board so
  Your stats reuses it. IMDb returned nothing for Severance, so the cards showed no score at
  all until the Trakt fill-in. Check a score on a real show, not only the fixture.
- **Trakt progress has no position:** with Trakt as the progress source, an episode in progress
  is Trakt's playback entry: `progressPercent` only, `lastPositionMs` and `durationMs` 0. Read
  `progressFraction` for bars and minutes left (runtime stands in for the duration), and let a
  play with no saved position resume from `storedResumeFraction`. Cards gated on `durationMs`
  lost their bar a moment after playback and Resume restarted at 0 (Severance S2 E1).
  Regression: `WatchProgressRulesTest` ("a Trakt percentage resumes…").
- **Branch:** Details redesign work is on a worktree cut from `nuvio-redesign` and merges
  back there, never into develop.

## Home redesign: design doc and build status

This routine applies to any change or bug on desktop Home:
- the shell's Home tabs (For you, Movies, Shows, My lists);
- the board: featured tile, Resume tile, Up next;
- Continue Watching, catalog rows and the lead card, posters and the poster hover (action strip, Quick look, inline expand setting);
- collection rows, row styles and the Row style picker;
- the right-click / press-and-hold menus;
- the Seasonal spotlight;
- Trailer reels (the featured tile's Trailer reels pill and the feed it opens, `features/reels/`);
- the pages Home rows open: collection folders (with or without artwork, grid or rows), streaming service pages and their row grids, a catalog's See all, and the seasonal Explore folder.

It applies even when the request only says "match the design".

- **Source of truth:** the Home design artifact, https://claude.ai/artifact/NP89sU7XBeUyAr7Zbm79ig.
  - Read the live artifact first. Find the frame by its name in the left table of contents; its caption is the spec.
  - If the request names no frame, map it to one and say which. For example, "right-click on continue watching" → Continue Watching · menu, and "row style popup" → Row style · picker.
- **Build status:** the Notion database Design frames, Home view (Notion connector). One row per frame: Status, Gap (what still differs), Code, Checked, and a page body saying what is built. The build order is in the Home row of Nuvio Work. The old tracker artifact is a frozen snapshot since 8 Dec 2026: never republish it.
- **Sources:** `~/Documents/Nuvio/design/home-redesign/`. Its README has the edit routine.
  - The frames live in `gen_home.py` (Favorites in `fav.py`). It writes `art/design.html` and `art/frames.txt` (every frame in doc order), no tracker page.
  - `crops.py` cuts the real artwork out of the app screenshots in `art/today/`.
- **Before coding:** name the frame(s) and list what differs, from the row's Gap and your own look at the running app. Read a frame's sizes from its CSS in `gen_home.py` too, not only its caption. Frames are dp at a 1360 × 850 window; the running app on a 1792 pt screen is 1.176 pt per dp.
- **Pages a row opens:** See all and every folder open like the streaming service page: the name (and logo) top-left above Home's hero tile, Back in the hero's corner, and the filter row (catalog picker, Sort, Genre, Year, Rating, Watch status, count, Clear, Grid / Rows) under the hero from the start. That row pins like Details' tabs row, with Back and the name sliding in from the left (`HomePageFilterRow`, `HomePageNameBand`); never a bar that fades in on scroll. Exceptions: Seasonal Explore (theme artwork) and pages with no hero (service row grid, empty folder), whose bar shows pinned at once.
- **Brand pages share one body:** a streaming service, and a production company or TV network opened from Details' logos (`TmdbEntityBrowseDesktopScreen`), both draw `TagBrandPage` in `StreamingProviderScreen.kt`. A page passes its Search tag (`SearchDiscovery`: `Provider`, `Studio`, `Network`), its logo (full and compact) and optional details beside the logo. Rows, the ⋯ menu, a row's grid and its filters come with it, and the saved row order, hidden rows and row styles are shared by all of them. Add a new brand page this way, never as a second layout. A brand with one medium passes one scope and gets no tabs (a network has shows only). Phones and tablets keep `TmdbEntityBrowseScreen`. Regression: `EntityBrowseDesktopScreenTest`.
- **Menus:** Home menus build on the Details menu (`BoardContextMenu`, or `RedesignContextMenu` / `RedesignActionMenuPopup` in `core/ui/RedesignControls.kt`), not on `NuvioPosterZoomActionOverlay`, `DialogSurface` or bottom sheets. A menu opens anchored to the clicked item, with the item lifted in place and the page dimmed, and Esc closes the innermost layer first. Posters everywhere on desktop and collection tiles on Home use `HomeCardContextMenu`: posters from `MainAppContent`, tiles from `CollectionTileMenu`. Its Row style row (`homeCardMenuRowStyleAction`) shows the current style and opens `HomeRowStylePicker(beside = …)` next to the menu, which stays under it: Esc goes back to the menu, a pick closes both. Leave the row out for rows with a fixed look (`supportsHomeRowStyle`). A removal passes `disintegrateTag`, except for a Library card, which burns in its own grid. Regression: `HomeCardMenuUiTest`.
- **Poster art:** badges such as "Oscar Winner" and "#2 Today", and the genre · ★ line on posters, are part of the addon's poster image. Never build them as overlays.
- **Finish, every time:**
  1. Check the result in the running app against the frame.
  2. Update that frame's Design frames row: Status, Gap, Checked (today) and the page body. Change only the frames you actually checked, never in bulk, and never name a commit or push state there (those go on the Nuvio Work row).
  3. Only if a frame changed: `cd ~/Documents/Nuvio/design/home-redesign && python3 -I gen_home.py art`, preview `art/design.html`, republish it, and match the rows to `art/frames.txt`.
  4. In the handoff, say which rows changed.
- **Design changes** (only when the user asks): change the frame in `gen_home.py` first, then build to it. The design doc holds design frames only. Never add build renders or test snapshots; the archived "before" screenshots are the only screenshots. Gaps are text in the Design frames rows.
- **Visual checks:** computer use with full-screen control (background `app_*` clicks don't reach MainKt).
  - Run your own instance with the `nuvio-review-launch` skill (`-Pnuvio.desktop.start=home/<tab>`).
  - Use computer-use screenshots, never `screencapture` (it raises a macOS privacy prompt).
  - Hover, right-click and open only. Never Play/Resume, Remove, Mark watched, Add to library or a row style pick, which all save.
  - Close layers by clicking outside them, never Esc through computer use (it can reach Claude and end the turn).
  - If hover never registers in one fixed screen area (clicks still work there), another app's
    window is over it: computer-use screenshots hide other apps, and the Claude app's own floating
    panel (top right, about 520 × 720 pt) caused a false "Home hover dead zone" (26 Nov). List the
    on-screen windows (`CGWindowListCopyWindowInfo` from a short `swift` script) before debugging
    the app, and test hover outside that area.
- **Favorites page** (Home design, "Favorites" section; `features/favorites/FavoritesScreen.kt`): a top-bar
  destination shown only while `TrackingFavorites.observeAvailable()` is true. Titles and people each read and save to
  one source (`favoritesTarget`, Settings → Tracking → Favorites), picked from the providers' capability flags
  (`supportsTitles`, `supportsPeople`, `supportsRank`, `supportsNotes`), never from a fixed tracker list. Trakt ranks
  films and shows as ONE favorites list (films showed ranks 11, 12, 13… with shows in the gaps), so reorder sends
  every list item id at once; reordering only films would hand Trakt an incomplete list. Regressions:
  `FavoritesTargetTest`, `FavoritesModelsTest` ("reorder ids cover films and shows together").
  Lists belong to their source: a switched source starts blank with the loading state (keeping the old list showed
  Trakt's titles under WeTrakr), and a remembered choice the new source can't do (Your rank on WeTrakr) falls back
  to the default. Every person ♥ (person page, Search's person card) goes through `TrackingFavorites.setPersonFavorite`;
  Search's was a no-op placeholder. Check source switches in the running app.
  A refused favorite is reported once, by the caller, through `TrackingFavorites.showSaveFailed(provider)` (the toast
  the Details ♥ always used). A tracker with a reason for the user throws a `UserFacing` error from its provider
  (MDBList's 403 favorite people limit) and that toast shows it instead of the generic text; don't add a second toast.
  MDBList keeps favorite people natively, but films and shows live in its collection ("In Library" on mdblist.com,
  `MdbListFavoritesProvider`, user decision 9 Dec 2026), never the watchlist Nuvio's Library button writes; a provider
  that stores titles somewhere other than its own favorites says where with `titlesStorage` (Settings → Tracking →
  Favorites shows it). Full-app tests answer MDBList in memory with `MdbListTracker.engineOverride`.
  Regressions: `MdbListFavoritesProviderTest`, `MdbListFavoritesUiTest`.
- **Board side column:** sorted by what each title is, never by its place in Continue Watching (`homeBoardSide` in `HomeBoard.kt`). Resume is the latest title partway through, Up next only what starts fresh (next episode, new episode, new season), tagged, uncapped and scrolling, and the row carries on from Resume with the other partly watched titles. Taking items 1 to 4 by position put half-watched titles under Up next and dropped next episodes past the fourth (30 Nov). Up next's list uses `containedScroll()` so its end never scrolls Home (this recurred). On Movies, Up next is the films in the Library source's Save list (`LibraryRepository.saveList()`, found through the provider's `toggledDefaultMembership`, never a tracker name), less watched, in-progress and unreleased films (`homeSavedFilms`); their right-click is the library menu, with Undo on Home's bottom pill (`HomeUndoToast`). Films stop at 5 on Movies and 3 after the episodes on For you, with no count row. Switching tabs swaps the whole side column at once (keyed by tab in `HomeBoard`, no crossfade or fold, user 2026-12-08) and never reorders Up next rows in view: the user does not want to watch it reorganise. Regressions: `HomeBoardTest`, `HomeBoardResumeTileTest`, `HomeHeroResizeUiTest`.
- **Tests:** `HomeBoardTest`, `HomeBoardResumeTileTest`, `NumberedRankingShelfTest`, `SeasonalSpotlightSectionTest`, `LandscapeMediaCardTest`, `MainAppTabNavigationTest`, `SeasonalCollectionNavigationTest`, `PosterZoomNativeReturnTest` (for when the zoom overlay is replaced).
- **Branch:** Home redesign work is on a worktree cut from `nuvio-redesign` and merges back there, never into develop.

## Player redesign: design doc and build status

Applies to any change or bug in the desktop player's controls (`player-ui/controls.*`, `party.*`):
the top row, title block, seek bar, button row, Settings, Audio & subtitles, the side panels,
the opening screen, the moments (skip, up next, buffering, errors) and picture in picture.

- **Source of truth:** the Player design artifact, https://claude.ai/artifact/8o7wRewrNvbFd6PDcGBa12.
  Read it and its comment threads first (a resolved thread is approved). Name the frame you build.
- **Build status:** the Notion database Design frames, Player view (Notion connector): one row
  per frame with Status, Gap, Code and Checked. The build order is in the Player row of Nuvio Work.
  The old tracker artifact is frozen since 8 Dec 2026. Sources: `~/Documents/Nuvio/design/player-redesign/`
  (README has the edit routine, `gen_player.py` writes the design doc and `art/frames.txt`).
- **Approved new features** (27 Nov 2026): video-only Brightness, Sleep timer with "Still watching?",
  previous/next subtitle line keys, Two subtitles, Watch party reactions. Other ideas were dropped.
- **Structure built so far:** round Back top left (`#backButton`), On TV in the top cluster, logo
  title block (`renderTitleBlock`), chapter-segmented track (`.seek-track` masked by
  `--chapter-mask`; the range input stays on top for input and the preview mapping), the chapter
  pill (`#chapterPill`), four right-hand buttons, the Settings menu and key tooltips (`data-tip-key`),
  the Audio & subtitles popover and the Subtitle style panel (`tracksView`: Esc closes font list →
  style panel → sync list → popover). Episodes, Sources and Watch party share one side panel shell
  (`.side-layer` > `.side-panel`, `.side-head`, `.side-pills`, `.side-list`); Chapters and On TV are
  popovers (`.popover-layer`, placed by `anchorPopover`). Source rows read the Details sheet's
  `streamRowInfo` fields (`headline`, `details`, `releaseName`, `languages`) added to
  `PlayerControlSourceItem`, grouped by `quality`. Keep the existing keys (S subtitles, T/A audio, C sources,
  E episodes) unless the user changes them.
- **Quality release selection:** keep the current release for its own resolution. Rank other
  playable releases by the configured audio priority using Sources row language tags, then by
  cache availability and provider order. A tagged download-only release cannot win over a
  playable one. The regression in `PlayerRuntimeQualityTest` uses Russian, English and Polish
  releases in one tier and checks that English wins until a playable Russian release is present.
- **Edges and panels (29 Nov 2026):** the top row and the bar share one edge inset, `--hp` (40 from
  1024 wide). Side panels (`.side-panel`, `.subtitle-style-panel`) sit between the top buttons and
  the seek track (`--side-panel-top`, `--side-panel-bottom`) and never cover a control; `side-open`
  keeps the top buttons in view. The Settings, Audio & subtitles and Chapters popovers use the same
  two edges for `bottom` and `max-height`: a hand-picked offset (64) covered the seek bar end at
  every width (NUVIO-BUG-35, `PlayerPopoverPlacementTest`). Measure the running controls before quoting a dp value from the
  design doc: its frames drew the bar at 40 while the app used 24.
- **Brightness is video only (20 % to 150 %):** the Settings slider row (`#settingsBrightnessRow`),
  Shift + ↑/↓ and Shift + scroll on the left half send `setBrightness`. Below 100 % the black
  `#videoDim` layer (first child of `.player`, under every control) dims the picture and subtitles;
  above 100 % Kotlin sets mpv `gamma` (`DesktopPlayerBrightness.kt`, re-applied on every new mpv
  handle). Never dim the display or the controls. Saved per profile as `playback_brightness`.
- **Two subtitles (desktop only, `PlayerPlatformFeatures.secondSubtitle`):** mpv decodes the second
  track as `secondary-sid` with `secondary-sub-visibility=no`. `NativePlayerController` polls
  `secondary-sub-text` and `sub-text` while one is on and pushes `window.playerSecondSubtitle`. The
  controls draw `#secondSubtitle` (under `#videoDim`) above the main cue from the style-sample mapping.
  No transitions on it (the user saw it slide), and it holds a fixed spot with room for a two-line
  main cue, so it never moves between cues.
  A reconcile pass re-adds an addon file (`sub-add … auto`) after the main subtitle's
  `clearExternalSubtitles` drops it. Mask the second track in `getSubtitleTracks` and ignore
  `main-selection` 1 in `readQualityTracks`, because mpv also marks it `selected`. State lives in
  `PlayerControlMoments.secondSubtitle` (constructor limit), and choices persist per title as
  `secondary_*` track-preference keys (`PlayerSecondarySubtitle.kt`).
- **mpv never gets an http(s) subtitle URL (desktop, NUVIO-BUG-139):** the stream's headers are one
  global mpv option (`http-header-fields`), sent with every request that mpv instance makes,
  whatever the host. Every `sub-add` (`setSubtitleUri`, the quality restores, the second-subtitle
  reconcile) loads a local copy from `DesktopSubtitleFiles` (cache folder, 20 MB cap, deleted in
  `dispose`). A Kotlin request to a subtitle URL takes the stream's headers only through
  `streamHeadersForSubtitle` (same scheme, host and port, checked again on each redirect). Any new
  path that hands mpv or an HTTP client a URL from an addon follows the same rule.
  `NativePlayerControllerSubtitleHeadersTest` (fake origins on 127.0.0.1) catches a repeat.
- **mpv and the system opener get only allowed addresses (desktop, NUVIO-BUG-140):** mpv and
  FFmpeg also open local paths, `edl://`, `av://` devices and network shares, and the system opener
  (`LocalUriHandler`, `Desktop.browse`/`open`) also starts programs and other apps' link handlers.
  Every source, separate audio track and subtitle for mpv passes `isAllowedPlaybackUrl`: http(s),
  or a file inside `DesktopPlaybackLocations.appFolders()` (downloads folders, app cache), compared
  as written before anything on disk is touched, then by canonical path. The app's own `edl://`
  (`nativePlaybackUrl`) is built after the check. An addon's `externalUrl` reaches the opener only
  through `isExternalWebLink` (http(s)), in `externalOpenUrl` and again in `openExternalStreamUrl`.
  The external player's system opener (`ExternalPlayerPlatform.open`) takes web links only too,
  never a file from the app's folders.
  Any new path that hands an addon or plugin address to mpv, an external player or the opener uses
  the same check. A live test that plays a local fixture adds its folder to
  `DesktopPlaybackLocations.testFolders`. `NativePlayerControllerPlaybackUrlTest` and
  `StreamExternalLinkSchemeTest` catch a repeat.
- **Sleep timer and Still watching? (desktop only, `PlayerPlatformFeatures.sleepTimer`):** Kotlin owns
  the timer (`PlayerSleepTimer.kt`, `PlayerScreenRuntimeSleepTimer.kt`), session only, never saved.
  Minutes run on the wall clock (`endsAtEpochMs`), End of this episode on the playback position,
  ending where Up next autoplay would start, after a post-credits scene (`sleepTimerEpisodeEndMs`
  with `shouldAutoPlayNextEpisode`, not the card's earlier point), and it holds autoplay
  (`sleepTimerHoldsAutoPlay`). The page counts down from `state.sleep`, dims with `#sleepDim` and
  sends `sleepFade` (0..1), which `NativePlayerController` multiplies into mpv's volume without
  touching the saved volume or the slider: route every new `NativePlayerBridge.setVolume` through
  `sleepFadeFactor`. At 0 the runtime pauses (the pause saves progress). Z cycles the options.
  The page sends `userInput` (throttled) for any mouse, key or wheel input: it resets Still
  watching's count and, in the last 30 s, keeps watching. The count goes up each time an episode
  reaches the Up next point (`allowAutomaticNextEpisode`), and at Settings → Up next → "Ask if I'm
  still watching" (2, 3, 4, Never; `still_watching_after_episodes`) the next episode waits for the
  card. Platforms without the card return true there, so their autoplay never stalls.
  State sits in `PlayerControlMoments.sleep` (constructor limit). Regressions:
  `PlayerSleepTimerTest`, `PlayerSleepTimerRuntimeTest`, `NativePlayerControlsJsonTest`.
- **Stream info is a toggle, not a modal:** `streamInfoOn` + `#streamInfoOverlay`, plain text in the
  top strip beside Back (fits a film's letterbox bar), takes no clicks. JS sends `streamInfo` 1/0;
  Kotlin's `streamInfoLive` refreshes media info once a second (bitrate, `droppedFrames`, buffer).
  The addon description (flags, seeders) is deliberately not shown.
- **Party chat never plays behind the picture:** the Watch party panel (start, Party, Chat) is its
  own column (`partyColumnOpen`, not an `activeModal`), so Settings, Chapters, Episodes and Sources
  open beside it in the narrowed `.content` and Esc closes them first. It docks as a 400 column
  (`chat-docked`) and JS sends `chatDock` (fraction of the width) so Kotlin sets mpv's
  `video-margin-ratio-right` via `setVideoMarginRight`. With the column closed, Kotlin sends
  `chat.recent` and party.js shows new messages bottom right (`#partyFeed`, above Skip / Up next,
  hidden while a menu is open); Enter opens a one-line reply. Seen messages never pop up again.
- **`PlayerControlsState` is at the JVM constructor limit.** Its synthetic default constructor uses
  ~254 of 255 slots; three more fields failed every test with `ClassFormatError: Too many arguments`
  (27 Nov 2026). Group new fields into one nested data class (see `PlayerControlPicture`) and run
  `NativePlayerControlsJsonTest`, which constructs the class.
- **PiP frame matches the trailer tiles** (Quick look / Details board expanded trailer): 18 corners,
  10% hairline, 40 round frosted buttons on a 34% black plate 12 in from the corner. CSS rounds only
  the controls page; the video's corners come from the native window (`setWindowResizable` in
  `player_bridge.mm` clips the content layer; Windows uses DWM round corners with no border colour).
  A CSS-only corner change leaves square video corners under the page, and a shadowed borderless
  NSWindow gets AppKit's light rim, which the user saw as a white border, so PiP has no window
  shadow (28 Nov 2026). In PiP the PiP button shows `#icon-restore`.
- **Keyboard in the controls page (WKWebView):** macOS WKWebView Tabs only between form fields
  by default, so buttons are never reached and Tab lands on range/text inputs. Hidden ones count
  too. PiP cycles its own `PIP_TAB_ORDER` in `controls.js`. Clip with `overflow: clip`, never
  `hidden`: an `overflow: hidden` `.player` is a scroll container that focus scrolls, which shifted
  the whole PiP overlay up and cut Play off (NUVIO-BUG-33). Focus uses the redesign rings
  (`--rd-hairline-focused` inset, or the dark-gap white ring on white controls), never the square
  default outline. Regression: `PipKeyboardFocusTest`. Test Tab in the PiP window itself, not only
  in the main window's placeholder.
- **Windows native bridge:** `windows/player_bridge.cpp` loads libmpv at runtime and declares its
  own subset of the mpv API (`mpv_event_id`, `mpv_format`, function pointers). Shared headers in
  `native/shared/` compile against that subset on Windows, so a new mpv event, format or call used
  there must also be declared in the Windows bridge. macOS/Linux use the full mpv header and never
  catch it: the seek-bar thumbnailer broke the Windows build unnoticed (`MPV_EVENT_END_FILE`,
  `MPV_EVENT_PLAYBACK_RESTART`, fixed b420feda5, 3 Dec 2026). After touching `native/`, build the
  Windows MSI with `git push --force origin <branch>:windows-test-build`
  (`.github/workflows/windows-test-build.yml`) and install it in the Windows 11 VM.
- **Native bridge rules** (all three bridges, `NativeSharedHelpersTest`): text from a file or from mpv
  crosses JNI through UTF-16 (`shared/jni_strings.h`, `javaString` on macOS), never `NewStringUTF` or
  `GetStringUTFChars`, which break on an emoji and emptied the whole track list (NUVIO-BUG-159,
  `NativeEmojiTracksLiveTest`). The Linux and Windows controls tick reads the track lists only after
  mpv's `track-list` event, never every tick (NUVIO-BUG-165). A thread that shutdown gives up on is
  owned by its waiter, and what it may still use is released when it ends (`shared/bounded_join.h`,
  NUVIO-BUG-164). A helper process that must not outlive the app ends with the app's pipe or pid, not
  only through `close()` (`linuxSleepInhibitCommand`, NUVIO-BUG-163). On Linux, libmpv resets the X error
  handler to "exit on any error" while a player closes, so a harmless AWT or GTK error then ended the
  app: the Linux bridge exports `XSetErrorHandler` and keeps the app's handler (NUVIO-BUG-198,
  `NativeXErrorOnCloseLiveTest`). Do not hide or drop that export.
- **Iterate fast:** serve `player-ui/` with `python3 -I -m http.server`, open `controls.html` in the
  browser pane, stub `window.webkit.messageHandlers.player`, then call `window.playerControls(state)`
  and `window.playerUpdate({duration, position, bufferedPosition})`. Then check in MainKt (WKWebView).
  The browser pane is often hidden, which pauses `requestAnimationFrame`: focus moves put behind
  rAF looked broken there (27 Nov 2026). Focus synchronously once the layer is unhidden.
- **Start of playback is one continuous picture** (28 Nov 2026: seconds of black, then a hard cut).
  The Compose `OpeningOverlay` stays up under the player; on macOS the AWT host canvas stays the
  1 dp placeholder and the native video/web views stay at alpha 0 until the page sends `firstPaint`
  (its opening drawn with backdrop), then fade in. The page's opening stays until playback has
  advanced 250 ms past any pending resume seek (`moments.awaitingInitialSeek`), not merely until
  loading ends, and it does not come back for the same load. Do not paint the host canvas black,
  re-suppress the Compose opening when a source arrives, or hide the opening on `isLoading` alone.
  The page fades in over 0.25 s, and `nativeOpeningPainted` (Compose then grows the black host
  canvas to full size) is sent only when that fade completes (`revealAfterFirstPaintAnimated`).
  The macOS first-paint deadline routes to the Compose playback error while the host stays small.
  A timer that revealed the surface without WebKit's acknowledgement could show black before the
  page painted. Late `firstPaint` after the deadline must leave the surface hidden. Regression:
  `NativePlayerControllerTeardownTest.controlsPaintTimeoutReportsStartupErrorWithoutExpandingTheHost`.
  Sent at its start, the black host showed through the half-transparent page as a ~100 ms dark dip
  at the handoff (28 Nov 2026). The Compose opening reveals itself once its backdrop loads, so the
  backdrop uses `openingArtworkRequest` (no crossfade, `OpeningArtworkRequestTest`): the app's
  image loader crossfades by default, and the half-black backdrop dimmed Home for ~150 ms. The
  stream page's frame hides its top bar while it shows the opening
  (`DetailNavigationFrame(topBarHidden)`), so the bar neither covers the opening's Back button
  nor drops out when the player takes over. The opening never covers running sound (4 Dec 2026):
  the page holds its opening until playback is confirmed and then fades, so a video with sound at
  0:00 was heard ~1 s before it was seen. On macOS a fresh start is held (`holdStart` in
  `player_bridge.mm`): mpv loads paused, `MPV_EVENT_PLAYBACK_RESTART` marks the first frame, the
  bridge reports `startHeld` (playing, loading until that frame) and the page sends
  `startPlayback` once its opening has faded out: the still first frame shows through the fade, then
  picture and sound move together. The wait is read from `.opening-overlay`'s computed transition
  (`openingFadeMs`, 400 ms; `OPENING_FADE_MS` is only the fallback), and the opening is hidden after
  it. A hard-coded 180 ms kept matching an overridden rule and released playback halfway through
  the fade (NUVIO-BUG-57); keep one `.opening-overlay` transition (`HeldStartAudioTest`). Sent at the
  start of the fade, the sound still led the picture (NUVIO-BUG-50 QA, 4 Dec 2026). A pause or
  the 3 s timeout ends the hold. A play request does not (the app repeats its play intent), and a
  held start reports no progress (the bridge's position estimate ran on while mpv waited, which
  read as "playing under the opening"). Staging (quality switch) players are never held.
  A held start also waits for the app's audio setup (owner's QA, 5 Dec 2026: "sound cropped, start
  not smooth"). Night mode (`af`, 5.1 to stereo) and the preferred audio track (`alang`, `aid`) are
  applied by `NativePlayerController` once the file is ready, which was 0.2 to 0.5 s after the
  release: mpv rebuilt the audio chain mid-playback, 1.6 s of sound was skipped and 48 frames were
  dropped to catch up. Now the controller sets mpv's `user-data/nuvio/start-configured` to "yes"
  when both are done (`markStartConfiguredIfReady`, 1.2 s wait when the screen chooses no track)
  and the bridge keeps reporting `loading` to the page until then (2.5 s limit). Anything else
  that changes the audio chain at start (a filter, a track, the output) belongs before that
  signal. Before the signal is not enough on its own (NUVIO-BUG-57, 8 Dec 2026): mpv applies an
  `af` change made while paused only once sound flows, so the output still reopened ("AO: ...
  stereo 2ch double") 0.75 s into playback, with an underrun, 2 s of sound skipped and 118 frames
  dropped. A chain changed during the hold is settled by a paused seek in place before the signal
  (`startAudioChainChangedHandle`), and the bridge defers `startPlayback` until that seek's frame
  is up (`_startReleaseAfterFrame`). Check: no "AO:" line after "pause=false" and
  `frame-drop-count` 0. Test: `HeldStartAudioTest.anAudioChainChangedDuringTheHoldIsRebuiltBeforeTheStartIsConfigured`.
  Find such things with mpv's own log (`log-file`, `msg-level=all=v`) on a real 5.1
  title, not the stereo fixture: look for "Trying audio driver" or "Track switched" after
  "Set property: pause=false". Continue watching resumes by a seek after the load, still held:
  `HeldStartLiveTest.httpStreamResumedByProgress`.
  The first sound must not be cut off either (measured, ~0.25 s lost on a cold start). mpv's avfoundation output (kept for spatial audio) starts its clock and stamps the first
  samples "now", and the renderer drops what is due before it is audible, on every cold start. No
  mpv option helps (`audio-stream-silence`, `audio-wait-open` measured, no change). So
  `installAudioStartLead` in the bridge wraps `AVSampleBufferRenderSynchronizer` for the release
  of a held start: the clock starts 60 ms late so samples are queued first (then nothing is
  dropped, the device starts ~175 ms late instead), and until the clock shows that delay
  `currentTime` reports where the sound really is, so mpv keeps the picture on its first frame
  for it (without that the picture ran ahead and froze 0.2 s a second later). The bridge reports
  the lead (`audioStartLeadMs`) and the page asks for playback that much before its fade ends.
  A seek during playback restarts the output the same way and lost 0.1 to 0.2 s (NUVIO-BUG-52), so
  `seekToMilliseconds`/`seekByMilliseconds` arm the same lead (`armAudioStartLeadForSeek`, not
  while held or paused). Any new seek path must go through those two methods. What is audible
  cannot be seen in mpv's properties: measure it with `scripts/tests/held-start-sound.sh` (start)
  and `scripts/tests/seek-sound.sh` (seek to 10 s mid-playback), stepped tone and microphone,
  which must print "first sound is step 0" and two times within ~80 ms.
  Regression: `HeldStartAudioTest`, and the opt-in `HeldStartLiveTest`, which plays a local file
  and samples mpv's `pause` and `time-pos`. Windows and Linux bridges don't hold yet. The picture stays identical from the press of play to
  the first video frame (owner's rule, 28 Nov 2026): only the logo fill, the steps and the Resuming
  pill change. So the page's `.opening-artwork` is static like the Compose copy (no Ken Burns,
  drift or blur-in). Its 20 s zoom made the backdrop shrink ~0.4% at the handoff and then grow.
  Colour: the Compose layer (AWTMetalLayer) and the video layer are tagged sRGB and colour-matched
  to the display. WebKit renders against the window's colour space, which AWT leaves at the
  display profile, so the page's shadows were darker (page/app 0.86 at luma 30). Every web view's
  window is set to sRGB (`useSrgbWindowColorSpace` in `player_bridge.mm`, player and trailers).
  Don't colour-convert Compose images instead: the owner keeps the app's look, and the app was
  already the matched one. The sRGB window is not enough on its own (NUVIO-BUG-5, 4 Dec 2026):
  the backdrop and its vignette must also paint into one layer. `.opening-artwork` had
  `will-change`, so it was its own compositing layer, macOS blended the vignette over it after
  matching each layer to the display, and the page's shadows were darker than the app's (0.85 at
  luma 25, equal above 85): the picture dimmed at the hand-off and stayed dim until the video.
  Keep `will-change`, transforms, filters and animations off the backdrop, and any transition
  off the first opening (`.instant`). Regression: `OpeningBackdropLayerTest`. To measure, compare
  frames before and after the hand-off per brightness level (a tone curve, not a flat dim).
  The opening's Back and fullscreen buttons use
  the page's glyphs (`PlayerOutlineIcons`) at the page's `--header-icon` size (22/24/26 px at
  <1024/<1440/≥1440 wide). Material's arrow showed as a different, smaller icon at the handoff.
  Check with a full-display recording at 30 fps (`ffmpeg -f avfoundation -i "3:none"`, crop out
  the update banner) and per-frame brightness (`signalstats` YAVG), from Home and from a
  percentage resume: no frame darker than both openings. A per-window capture dropped exactly
  those frames. Try a title whose backdrop is not in Coil's memory cache (a cache hit skips the
  crossfade) and one whose stream page shows its own opening before the player.
  On desktop the Compose opening (`DesktopOpeningOverlay` in `OpeningOverlay.kt`) is a copy of the
  page's `.opening-overlay` (sizes measured in the harness at 1389×868: 400×110 logo, 18/28 dp
  gaps, 20/15 sp line heights, 44 dp buttons at 32/28 dp) so the handoff is invisible; change both
  together. It renders at `LocalNuvioPlatformDensity` (the page ignores the app's desktop UI and
  font scale; with them the logo and text shrank at the handoff). The update banner stays (hiding
  it re-laid out Home). The Compose opening is laid out up over it (`LocalAppBannerHeightPx`) and
  asks `DesktopHistoryNavigationHost` for top overflow through `AllowDesktopHistoryTopOverflow`
  (NUVIO-BUG-23: the host's clip cut it off and the banner's Release notes stayed clickable).
  A clipped container that holds an opening (the player root) uses
  `clipToBoundsAllowingOpeningOverflow()`, not `clipToBounds()`: every start pops the stream
  screen, so the player's own opening is what covers the window until the native page paints.
  Ordinary pages keep their clipping, overlapping openings keep coverage until the last one leaves,
  and the opening's background tap detector blocks covered updater actions while its own Back and
  Fullscreen keep their gestures. Keep the first-frame pixel, pointer and restoration checks in
  `OpeningBannerCoverageTest` (real updater + `NavDisplay`, opts in with `nuvio.test.updaterBanner`
  because UI tests turn the updater off), see `docs/opening-banner-coverage.md`. Fork builds have
  no updater (NUVIO-BUG-150), so a review launch never shows the banner: only that test does. The logo fill only moves forward
  across both: 15 % finding, 30 % connecting (Compose), then the page creeps to 40 % and fills the
  rest with P2P progress or mpv's buffer percent; full once mpv is ready.
- **The two openings must load the same logo file** (NUVIO-BUG-51, 5 Dec 2026). The Compose opening
  loads the logo with the app's image loader and the page with WebKit. TMDB keeps some logos as SVG
  (the Russian WandaVision one), which WebKit drew and the app's loader did not, so the plain title
  showed first and the logo crossfaded over it. TMDB serves a PNG copy at every size but `original`:
  `buildImageUrl` asks for it (`tmdbRasterImageUrl`), and `TmdbSvgLogoInterceptor` does the same for
  links saved earlier. Regression: `TmdbImageUrlsTest`. A title that shows text where a logo is
  expected: check the logo's file type first.
- **Auto-skip at the start is part of where playback starts** (5 Dec 2026). With Recap and Intro on
  auto-skip an episode started at 0:00, jumped past the recap, played a few seconds, rebuffered and
  jumped again. The stream screen now fetches the segments while sources are found
  (`SkipIntroRepository.prefetch`), and when they are known before the engine loads,
  `startPastOpeningAutoSkips` moves `activeInitialPositionMs` past them (no "Resuming from" pill,
  `openingAutoSkipStartMs`). Known later, the usual auto-skip chains a recap and intro within 5 s of
  each other into one jump (`openingAutoSkipLanding`). A start from 0:00 also reaches a first
  segment marked up to 10 s in (a studio logo plays before it, From S1 E2). Never hold the load or the opening to wait
  for segment times: the owner wants no added start time. Regression: `AutoSkipSegmentTypeTest`.
- **A segment auto-skip will jump past never shows its Skip button** (8 Dec 2026). The button
  appeared for the frames between entering the intro/recap and the jump (and while the seek
  landed), because the button read `activeSkipInterval` and the jump had its own conditions. Both
  now read one decision, `autoSkipPending` (selected type, not yet skipped, not seeked into, auto-skip
  on, no party lock), and the button also stays hidden for the segments the jump covered until
  playback is out of them (`hidesSkipPrompt`, `activeSkipIntervalAutoSkips`). Seeking back into a
  skipped segment, or a type not on auto-skip, still shows it. New skip UI (Compose `SkipIntroButton`,
  the page's `skipPromptVisible`) reads `shownSkipInterval`, never `activeSkipInterval` directly.
  MPVKit's Swift `skipButton` (`nuvio_player_show_skip_button`) is not called by the app.
  Regression: `AutoSkipSegmentTypeTest.aSegmentAboutToBeAutoSkippedNeverShowsItsSkipButton`.
- **Up next shows with the credits, autoplay waits for the post-credits scene** (8 Dec 2026).
  With a scene after the outro (marked, or a tail of more than 5 s: the cases where Skip reads
  "Skip to post credits") the card waited for the scene's end, so on VisionQuest (IntroDB marks
  only the outro) it appeared in the last seconds of the file. `shouldShowNextEpisodeCard` now
  shows it at the outro start, or the user's threshold if earlier; `shouldAutoPlayNextEpisode`
  keeps the old point for autoplay and the sleep timer, so autoplay never jumps a marked scene.
  The page moves Skip to the left while the card shows (`.player.next-episode-showing .skip-prompt`),
  Compose puts them in opposite corners. Regressions: `PlayerNextEpisodeRulesTest`,
  `PlayerScreenRuntimeStateTest.upNextComesUpWithTheCreditsAndAutoplayWaitsForThePostCreditsScene`.
- **A debrid status clip is not the title** (NUVIO-BUG-13, 5 Dec 2026). An uncached debrid source
  plays a 30 s "downloading" clip that stops on its last frame. The stored addon subtitle was
  attached to it, so its 0:29 line stayed frozen on screen. `refreshTracks` now does no automatic
  track work while `isShortPlaceholderDuration(playbackSnapshot.durationMs)` is true, and takes off
  once what was attached before the length was known (`holdSubtitlesDuringStatusClip`). Any new
  automatic per-title step (tracks, sync, second subtitle) belongs behind the same check, as
  progress saving, scrobbling and Up next already are. Regression: `StatusClipSubtitleTest`.
- **Raw mpv `pause` is not the play state during a held start** (NUVIO-BUG-126, 13 Dec 2026).
  A held start keeps mpv's `pause` at "yes" under the opening and for ~0.4 s after it fades,
  while the bridge reports playing (`NativePlayerBridge.isPaused`, `snapshot()`). Anything that
  asks whether playback is paused uses the bridge's state, not `qualityGet("pause")`:
  `qualityCheckpoint` read the raw value, took a quality switch made then as a user pause, and the
  new quality came out paused. A real pause during the hold ends it, so the bridge still reports
  that one. Test fixtures under 121 s widen the window: the screen chooses no audio track on a
  status clip, so the hold waits out the controller's 1.2 s fallback (about 1.4 s in all, 0.2 s
  for a 180 s file). To check film length, regenerate the fixtures with
  `QUALITY_FIXTURE_SECONDS=180 bash scripts/create-quality-test-fixtures.sh`. Regression:
  `BufferedQualitySurfaceLiveTest` (`NUVIO_QUALITY_NATIVE_TEST=1`), playing and paused switches
  made during the hold.
- **Torrent startup:** metadata or route preparation can remain suspended when no peers are
  reachable. Keep the startup deadline around the engine call so cancellation releases the
  pending start. Carry the automatic-selection flag into the player so the configured fallback
  can skip the failed hash across add-ons and keep the pending resume point. Verify timeout,
  cancellation, successful startup and replacement with `PlayerP2pStartupTest`.
- **The page owns the controls' idle timer, so Kotlin shows them only on a change.** The engine
  repeats its snapshot, and setting `controlsVisible` on every ended snapshot fought the page's
  `hideChrome`: at the end of an episode the controls and the pause screen flickered in turn
  (5 Dec 2026). React to transitions (`handlePlaybackEnded(wasEnded)`), never to a repeated state.
  Regression: `PlayerScreenRuntimeStateTest.endedPlaybackShowsTheControlsOnceSoTheIdleTimerCanHideThem`.
- **Up next ring:** `moments.nextEpisodeCountdown` (seconds left, 0 for none) fills the SVG arc
  once over the time left. With no countdown it is a plain even ring. A click anywhere on a playable
  card plays the next episode (Hide excepted); it used to swallow the click, so only Play now worked.
- **Static player words come from `uiText`:** `t("key", "English")` or `data-i18n`, with the key in
  `playerControlsUiText()`. A `state.fooLabel || "English"` fallback that Kotlin never sends stays
  English in every language: 29 such labels (opening steps, subtitle style, audio, TV handoff, Hide)
  were found on 5 Dec 2026. To check, list `state.*Label || "` fields in `controls.js` that
  `NativePlayerController` never writes.
- **Player CSS colours come from tokens** (NUVIO-BUG-31, 7 Dec 2026). `--theme-*` follow the app
  theme (`controls.js` overwrites them from `state.theme*Color`), so use them only for what should
  change with the theme. Fixed redesign colours are the `--rd-*` tokens in `:root` (named after
  `RedesignColors` where the value is the same: `--rd-fill`, `--rd-hairline`, `--rd-light`,
  `--rd-frost`, …). Reuse one instead of writing `rgba(255, 255, 255, …)`; add a token only for
  a colour that repeats. Don't move a literal onto a `--theme-*` token because its default
  matches: that makes it themed.
- **Old player CSS is a base layer, not dead code** (NUVIO-BUG-32). The redesign overrides only
  some properties of the old rules, so delete a rule only when no markup can match it, or a
  declaration only when a later rule with the same selectors sets the same property. A test that
  reads `controls.css` must read the rule that wins (the last one), not the first: the opening
  fade test read an overridden 180 ms value while 400 ms applied (NUVIO-BUG-57).
- **Removing markup:** grep `controls.js` for its selectors. Click-to-pause died after the redesign
  because the click guard called `checkVisibility()` on the removed `.meta-row` (null) and threw.
- **Finish:** check the frame in the running player, update its Design frames row (Status, Gap,
  Checked, body), regenerate and republish the design doc only if a frame changed, and say which
  rows changed.

## Settings redesign: design doc and build status

Applies to any change or bug in desktop Settings: the rail, Overview (tiles, cards, Add, Edit),
every Settings page, its editors and sign-in dialogs, the live preview, and Settings search.

- **Source of truth:** the Settings design artifact, https://claude.ai/artifact/Na9tMqZ1ybxL6WhrMaAUi7.
  Read it and its comment threads first (a resolved thread is approved). Build to the **Overview page**
  and **Pages** sections (the explored directions were removed on 28 Nov). Name the frame you build.
- **Build status:** the Notion database Design frames, Settings view (Notion connector): one row
  per frame with Status, Gap, Code and Checked. The old tracker artifact is frozen since 8 Dec 2026.
  Sources: `~/Documents/Nuvio/design/settings-redesign/` (README).
  `pages.py` and `pages2.py` hold every page, and `apage()` encodes the layout rules.
- **Decided (28 Nov 2026):**
  - Scope and layout:
    - Desktop only. `MobileSettingsScreen` and `TabletSettingsScreen` stay as they are, and values stay shared.
    - The rail lists every page and keeps Overview pinned under search.
    - One settings column width on every page: 640 dp at 1240 dp and wider, with a right column that always exists: the On this page list, plus the sticky live preview on pages that change a look (no summary or At a glance panels). The right column is 340 dp and grows left into the free space up to 560 dp on wide windows (`SettingsRightColumnMaxWidth`), while the settings column stays put. The preview keeps 340 × 270 proportions at that width (user, 29 Nov: a taller preview looked odd). Below 1240 there's a single column of up to 720 dp, with the preview as a strip. A column that changed width between pages was rejected.
    - Titles scroll away.
  - Overview:
    - Every section can be a tile (generic tile), and any setting can be a card. The five starting tiles can be removed.
    - Add is the only way on (a search popover). Edit is the only time handles show.
    - There is no pin UI anywhere.
  - Copy:
    - New string keys with English fallback.
    - No semicolons in any user-facing text.
- **Old page names must keep working.** Desktop history, deep links and `settingsCategoryForName`
  store `SettingsPage` names. `features/settings/desktop/DesktopSettingsNavigation.kt` maps each
  old name to its rail page (`desktopDestination`, `desktopCanonicalPage`), following the doc's
  "Decisions and motion" table. `NuvioNavigator.openDesktopSettings` canonicalizes on the way in,
  so history only holds rail pages. `DesktopNavigationHistoryTest` covers the whole table and
  checks that every old page is hosted by its rail page (nothing dropped).
- **Keys stay hidden.** A redrawn field keeps today's field's behavior, not just its value. API
  keys, tokens and client IDs use `SettingsTextField(secret = true)` (dots plus a reveal eye, like
  today's `SettingsSecretTextField`). `InlineKeyField` is secret by default. Only plain values
  (the TMDB language) pass `secret = false`. On 1 Dec the redesigned TMDB, Ratings, Integrations
  and Up next pages showed keys in clear text. The eye sits beside the field, not in its
  decoration box (a click there only focused the field). Compose desktop keeps the Password
  semantics after a reveal, so test the eye's action label. Regression check:
  `DesktopServicesPagesTest.apiKeyFieldsAreHiddenUntilRevealed`.
- **Loading, error, saving and offline** (design doc States, `DesktopSettingsStates.kt`). Only values
  that come from the network are skeletons, in the real page's rows (`LocalTrackingPageStatus` for the
  Tracking cards and pickers). A section that failed to load starts with `SettingsNoticeRow` and its
  rows are `dimmed`, never disabled: one dead addon must not lock the list of the others. Home's missing rows
  come from `HomeUiState.failedCatalogKeys` (a manifest that loaded says nothing about its catalogs). A key the
  app can check goes through `KeySaveState` + `SettingsKeyRow` + `InlineKeyField(saving = …)`: white
  Checking…, then the reason in the row and a red outline; typing drops the running check. Services
  pages pass `ServicesOfflineBanner` as `belowDescription` and hide network actions while
  `rememberServicesOffline()`, which is no internet only: with just the Nuvio server down, Trakt and
  the rest still answer. Regression: `DesktopSettingsStatesTest` (PNGs in `build/reports/settings-states`).
- **Shell (build step 1):** `DesktopSettingsShell.kt` draws the rail (search, Overview pinned,
  six groups, auto-scroll to the active page) and switches pages with the hero-carousel fade and
  12 dp lift. Desktop always uses it, at any window width. A rail page not redrawn yet shows
  today's page bodies (`DesktopSettingsDestination.hosts`, via `legacyPageContent` in
  `SettingsScreen.kt`) inside `DesktopSettingsLegacyPageLayout`, which has the same title block
  and column width. To redraw a page, give it a `DesktopSettingsPageLayout` body and drop it from
  `legacyPageContent`. Back on desktop walks visited pages. Only sub-pages (`desktopParentPage`:
  Media server, Supporters, Licenses) have a parent and a back link.
- **Lazy-list effects must wait for layout.** The rail's auto-scroll first ran before the rail
  was measured, saw an empty `visibleItemsInfo`, and scrolled every page to the top
  (`DesktopTabHistoryUiTest` caught it). Wait for `layoutInfo.viewportSize` to be non-zero before
  deciding whether an item is visible.
- **Nothing is dropped.** Every control, action, count, badge, description and confirmation in
  today's Settings keeps a place in the redesign. Only Android or iOS-only rows are hidden on desktop.
  On 28 Nov the first page drafts dropped Addons' overview counts, version, badges, description,
  refresh and remove, plus rows on 14 other pages. Before drawing or building a page, list its
  existing strings and actions from the code and check each one off.
  Check the registry too: every row on the page needs a `settingsSearchEntries` entry, or search,
  Overview's Add and the page's generic tile can't find it. P2P streaming's rows were missing until
  29 Nov (found trying to add "Enable P2P" on Overview). When a page is redrawn, register its rows'
  controls in `rememberOverviewControls` as well, unless the change needs a confirmation on the page
  (turning P2P on asks for consent, so its card opens the page).
- **No side sheets in Settings.** Short lists expand in place under their row. Long lists and
  multi-part editors open as a sub-page in the content column with Back, so the rail and the live
  preview stay visible. Only sign-in, confirmations and the Custom theme editor use a centred
  dialog, built on `SettingsDialogFrame` (fade and settle, close with `closeSettingsDialog`).
  Small choosers are popovers under their pill, like `DesktopAppIconPopover`. An editor that
  changes a look reports its draft so the page's preview repaints, and Cancel drops it
  (`DesktopCustomThemeDialog`). A UI test that captures a dialog or popover writes every
  `isRoot()` node, since `onRoot()` fails once there are two.
- **Drag and drop for every reorderable list:** Addons, Home catalogs and collections, Hero
  catalogs, Details tabs, Collections, Collection folders, seasonal sources, tracker lists that
  support reordering, and Overview in Edit. All use `sh.calvin.reorderable` with Home's row lift
  and Option+↑/↓. No up/down arrow buttons.
- **One setting registry** (id, page, label, control, search words) feeds the rail search, the Add
  popover and Overview card ids. Don't keep a second list. It is `settingsSearchEntries` in
  `SettingsSearch.kt` (mobile search reads it too). `SettingsSearchEntry.desktopDestination` and
  `desktopSettingsSearch` (`desktop/DesktopSettingsSearchIndex.kt`) group it by rail page, and
  `settingsSearchSuggestions` gives the no-match close spellings. New rows go into the registry.
- **Settings search (build step 2):** `DesktopSettingsSearchResults` replaces the page while the
  rail's field has text: rows grouped under "Group › Page", the query marked (`SettingsRow(highlight)`),
  installed addons counted separately with their toggle working in place, and a hand-off row.
  ⌘F finds in the current screen: a screen claims it with `FindShortcutHandler`, and unclaimed it
  falls back to top-bar Search (`AppKeyboardShortcuts.handleFind`, Main.kt). In Settings ⌘F
  focuses the rail's field, and ⌘F again hands the text over (`requestSearchFocus(query)`, which
  SearchScreen types in). ⌘K opens the command palette (see below), whose Tab hands its query to Search the same way. `DesktopSettingsShellTest` covers results,
  close spellings, Esc and the hand-off. A setting row in the results (click or Return) opens its page
  and lands on the row: `DesktopSettingsRowFocus` (`desktop/DesktopSettingsRowFocus.kt`) holds a request
  (rail page, row title, section title), set just before the page opens. `DesktopSettingsPageLayout` takes
  a request for its own page (`LocalDesktopSettingsShownPage`, from the shell) once, waits for layout,
  animate-scrolls to the section whose title matches the registry `section`, then the `SettingsRow` whose
  label matches brings itself into view and flashes (`LocalSettingsRowFocus`, `fillStrong` fading in and
  out over 1.2 s). A row a switch hides (`needs`) lands on that switch. Matching is by visible text, so a
  registry `section` that differs from the page's section titles skips the section scroll (only a row
  already on screen still lands), and a `title` that differs from the row's label only opens the page.
  The Subtitles rows, registered under the old "Subtitle and audio" section, are such a case. Rows don't
  work in place yet.
  `DesktopSettingsRowLandingTest` covers a row below the fold, the `needs` case and the palette's path.
- **Overview (build step 3):** `DesktopSettingsOverview.kt` is a `LazyVerticalStaggeredGrid` (three
  lanes, two below 900 dp of content) so Downloads and Update stack in one lane and Services spans the
  line. The layout is an ordered id list (`DesktopOverviewLayout`: `tile:<DesktopSettingsDestination>`,
  `card:<registry key>`), per profile in `DesktopOverviewLayoutRepository` (bound to the profile it
  loaded, like `HomeCatalogSettingsRepository`), synced as `settings_overview_layout` in the profile
  settings blob. A pulled blob without that field (an older build) keeps the local board. Ids this build
  can't show stay stored but aren't drawn. Tiles and cards are plain data built in the page's own
  composition (`rememberOverviewModel`, `OverviewControl`), never `stringResource` inside grid items.
  A setting works in place on a card when its key is in `rememberOverviewControls`; any other card shows
  Open › to its page. Redrawn pages (step 4) should register their rows there, which also gives search
  rows that work in place. Add reuses `BoardAnchoredPopover` (its own window root: UI tests and captures
  must pick the root, `onAllNodes(isRoot())`). Edit uses `rememberReorderableLazyStaggeredGridState`,
  Option+arrows, Delete, Return/Esc. Edit makes controls inert by consuming pointer events in the
  Initial pass, but never `PointerEventType.Scroll`: swallowing it stopped the board scrolling under the
  pointer (29 Nov, `editRemovesMovesAndResets` checks the wheel). A row named like its page ("P2P
  Streaming") is a setting: only `playback-page-*` keys and addPage entries stand for a whole page. Desktop has no external player, so the design's Play with card is
  replaced by Preferred audio language. `DesktopSettingsOverviewTest` covers the board, Add, Edit and a
  live control, and writes 1360 and 1100 wide PNGs to `build/reports/settings-overview`.
- **Look pages (build step 4, group 1):** Appearance, Home, Posters & hover, Details page and
  Navigation & background are redrawn (`DesktopAppearanceSettingsPage.kt` and siblings in
  `features/settings/desktop/`). A redrawn page joins `DesktopRedesignedPages` in `SettingsScreen.kt` and
  gets its own `when` branch there. Rows that change wording on desktop branch on `isDesktop` in
  `settingsSearchEntries` but keep their registry keys, so Overview cards keep their ids. Each row's live
  control goes into `rememberOverviewControls`. Editors not redrawn yet (Home's catalog list, Details' tabs
  and order) open today's component on a sub-page with Back, a `DesktopSettingsSection(grouped = false)`
  that skips the frosted group. Multi-select is `SettingsToggleChips`, free text is `SettingsTextField`.
  The design sometimes draws options the app doesn't have (Depth effect On hover, a Glow row on desktop,
  Hero trailer With sound, Show all and Hide all). Keep today's options and don't invent behaviour.
  `DesktopAppearanceSettingsPageTest`, `DesktopHomeSettingsPageTest` and `DesktopLookPagesTest` write
  PNGs to `build/reports/settings-look`.
- **Watch pages (build step 4, group 2):** Player, Streams & sources, Up next & skipping, Audio,
  Video, Downloads and P2P streaming are redrawn (`features/settings/desktop/Desktop*SettingsPage(s).kt`).
  Show what desktop has today, not the design's full list. Downmix (Android FFmpeg only), Play with and
  Classic controls (no external player or classic layout on desktop), and the design's Android libmpv and
  iOS video rows stay off desktop. The playback registry rows keep their keys. Their desktop labels
  and sections come from the `desktopWatch` table in `settingsSearchEntries`, where null hides a row.
  Rows desktop's search lacked are added under `if (isDesktop)`. Secret keys (Anime Skip client ID,
  IntroDB key) are inline `SettingsTextField`s with Save (`InlineKeyField`). Football lineups keep
  today's block on Player until Integrations is redrawn. `DesktopWatchPagesTest` covers the group and
  writes PNGs to `build/reports/settings-watch`.
- **You pages (build step 4, group 3):** Account & sync, Profiles and Watch party are redrawn
  (`features/settings/desktop/DesktopYouSettingsPages.kt`). Account keeps today's Sign out and Delete
  confirmations (`NuvioStatusModal`) and the deletion error line. Sync now is `SyncManager.syncNow`, a
  forced full pull whose job the button waits on, and "synced N min ago" is `lastFullSyncAtMs`, which
  is in memory only (no sync time is stored). Profiles switches through `onProfileSelected`, the top
  bar switcher's `selectNavigationProfile`, after `PinEntryDialog` for locked profiles. Add and Edit
  open today's picker (`onSwitchProfile`). PINs stay per profile, so the design's "Lock profiles with
  a PIN" switch isn't built. Remember last profile moved here from Advanced (hidden there on desktop,
  same registry key). Watch party hosting still starts from the player. Join opens `PartyRoute(code)`,
  and the design's reaction and chat switches wait for settings behind them. The join form is today's
  `JoinContent` from `PartyScreen.kt` (user, 1 Dec 2026: keep that UI), not a settings row.
- **Content pages (build step 4, group 4):** Addons, Plugins, Catalogs & discovery, Media servers and
  a server's sub-page are redrawn (`DesktopAddonsSettingsPage.kt`, `DesktopContentSettingsPages.kt`,
  and `desktopMain/.../DesktopPluginsSettingsPage.desktop.kt`, an `expect` because the plugin runtime
  and its settings dialog aren't in commonMain). List rows share `DesktopContentListRow.kt`: logo, name,
  version, status badges, one line that expands in place on click, 32 dp round tools and a toggle with
  its own hit target. Addons reorder with `ReorderableColumn` (a list inside one section item, so not a
  lazy reorder state): the whole row is the handle, Option+↑/↓ moves the focused row and focus follows
  it by index. Catalogs & discovery owns Collections (count, New opens `CollectionEditorRoute(null)` via
  `onNewCollectionClick`) and Search's rows. Its old Sources links are rail pages, and Go3 stays on
  Integrations. Dialogs a page opens (install, consent, remove, country picker, server sign-in) compose
  outside the lazy list, so the country picker is split into `rememberStreamingCountryPicker` and
  `StreamingCountryDialog`. Registry rows desktop added keep search lean: a row's description is
  search text too, and a borrowed description that mentioned "subtitles" pushed the shell test's
  hand-off row out of a "subtit" search. `DesktopContentPagesTest` seeds the repositories in memory
  and writes PNGs to `build/reports/settings-content`.
- **Services pages, part 1 (build step 4, group 5):** TMDB, Ratings and Integrations are redrawn
  (`DesktopServicesSettingsPages.kt`). Keys and the TMDB language stay inline fields with Save
  (`InlineKeyField`). Integrations holds Discord (hidden from Advanced on desktop), Kinopoisk, Go3 and
  the football lineups key, which moved from Player. Its store is desktop code, so commonMain reaches it
  through `expect object FootballLineupsKey` (read, save, validate). The registry hides
  `player-football-lineups` on desktop and adds `integrations-football-lineups`.
  `DesktopServicesPagesTest` writes PNGs to `build/reports/settings-services`.
- **Debrid (redrawn 1 Dec):** `DesktopDebridSettingsPages.kt` has Accounts (rows open today's key or
  device dialogs), Links, Results and Filters as real sections, and the `SettingsPage.DebridFilters`
  sub-page (Back, desktop parent Debrid) that replaces the 23 nested filter dialogs: Preferred,
  Required and Excluded as a segmented control over `DebridFilterCategory` chip rows. A preferred list
  emptied falls back to every option (`normalized()` does the same). Languages show the first 13
  plus selected ones until Show all. A fresh profile has every known resolution Required (legacy
  minimum-quality migration), so More filters reads "7 set": that is today's state, not a bug.
- **Hosting today's page body in the redesign (Tracking):** when a page's logic is large
  (pickers, availability, fallbacks), host today's composables instead of rewriting them.
  `LocalSettingsRedesignRows` (in `SettingsComponents.kt`) makes `SettingsSection`, `SettingsGroup`,
  `SettingsGroupDivider`, `SettingsNavigationRow` and `SettingsSwitchRow` draw with the redesign
  controls, and a page's own value rows can branch on it too (`TrackingPreferenceActionRow`,
  `DebridPreferenceRow`: a value pill that opens today's picker). Tracking hosts its inner composables
  as sections. A page can pass a lazy body as `DesktopSettingsPageLayout(legacyItems = …)` (System pages do).
  Such bodies resolve strings inside the lazy list, which deadlocks in `runResourceBlocking` on first
  load during scroll (Tracking's wheel-scroll test hung, 1 Dec). Call `PreloadSettingsStrings(prefixes)`
  in the page's composition so those loads are cache hits. Regression: the page test's wheel scroll.
- **Tracking brand cards:** every tracker (Trakt, WeTrakr, Simkl, MDBList) goes through
  `TrackingProviderCard`, which hands off to `TrackingBrandCard` under `LocalSettingsRedesignRows`. Add a
  tracker by feeding `TrackingProviderCard`, never a separate card, so it gets the unified layout, the
  in-card sign-in code step and Disconnect's confirmation. Tags are `tracking_card_<brand>[_connect|_sync|…]`.
  `DesktopServicesPagesTest.trackingBrandCardsShowEachStateWithItsActions` covers the states.
- **Sign-in dialogs (media servers):** Plex, Silo and Jellyfin/Emby sign-in open as the design's
  centred dialog from the redesigned Media servers pages (`ServerSignInSheet(dialog = true)`), and
  stay today's bottom sheet on phones and tablets. The flows (`PlexSignInFlow`, `SiloSignInFlow`) are
  shared. Only the surface changes: `ServerSignInDialog.kt` has the host (`rememberSignInHost`,
  `ServerSignInContainer`: 460 dp, 520 for a server list, fade-in, `close` animates out before
  `onConnected`), `SignInSteps` (crossfading steps), `SignInActions` (footer: other routes left,
  Cancel and the white main pill right) and `SignInTextField`. The parts in `ServerSignInParts.kt`
  branch on `LocalSignInDialog`. Add a sign-in step through these, never a sheet-only control.
  Plex's browser and code routes need different PINs, so the dialog shows one at a time with the
  other one click away. `DesktopContentPagesTest.serverSignInOpensAsACentredDialog` covers it.
- **System pages:** Notifications, Advanced and About are redrawn to their frames in
  `DesktopSystemSettingsPages.kt` (1 Dec). Advanced no longer links Paired TVs (it has its own rail
  page). About's footer goes in `legacyItems` (the layout's only slot after the sections). Paired TVs
  and About's sub-pages stay on the shell's fallback branch: `DesktopSettingsPageLayout(sections = emptyList())` hosting
  `legacyPageContent` through `legacyItems`, with `PreloadSettingsStrings` for their string prefixes.
  `DesktopSettingsLegacyPageLayout` is now only used by Settings search results. A page that gets a
  real redraw joins `DesktopRedesignedPages` as before. `DesktopSettingsShellTest.systemPagesUseTheRedesignedLayoutAndScroll`
  writes PNGs to `build/reports/settings-system`.
- **Settings background (1 Dec 2026, user):** Settings sits on plain black by default (the party
  screen's look), not the shell backdrop. `ThemeSettingsRepository.settingsBackground`
  (`SettingsBackground.Black` or `App`) gates the backdrop in `MainTabsDestination`, and the choice is
  a row on Navigation & background (`navigation-settings-background`). `DesktopYouPagesTest`
  seeds auth and profiles in memory and writes PNGs to `build/reports/settings-you`. A dialog is its
  own window root, so captures write every root (`onAllNodes(isRoot())`).
- **Page layout is shared:** `features/settings/desktop/DesktopSettingsPageLayout.kt` (title block,
  640 + 340 columns, scroll-spy "On this page", sticky preview, narrow strip and pills, the faded
  viewport under the bar) and `DesktopSettingsControls.kt` (row, toggle, segmented, dropdown,
  slider, swatches, dependent rows). A page joins by passing its `SettingsPage` to
  `usesDesktopRedesignLayout()` in `SettingsScreen.kt`. The shell backdrop is on for every desktop
  Settings page. Subtitles (`DesktopSubtitlesSettingsPage`) is the reference; `DesktopSubtitlesSettingsPageTest`
  covers scroll-spy, preview updates and the narrow layout, and `SettingsSubtitlesCaptureTest`
  writes 1360 and 1100 wide PNGs to `build/reports/settings-subtitles`.
- **Resolve strings outside lazy items.** A section's rows compose inside scroll handling
  (`performScrollToKey`, a mouse wheel), and a first blocking `stringResource` load there never
  finished: the UI test hung for 40 minutes on line 1 of a not yet shown section. Resolve every
  string in the page's own composition and pass plain text into the section lambdas (formatted
  values: resolve the pattern once with a placeholder). Regression: the page test's wheel scroll.
- **Branch:** a worktree cut from `nuvio-redesign`, merged back there, never into develop.
- **Finish:** check the frame in the running app, update its Design frames row (Status, Gap,
  Checked, body), regenerate and republish the design doc only if a frame changed, and say which
  rows changed.

## Command palette (⌘K)

- **Source of truth:** the Command palette design, https://claude.ai/artifact/3rhoCagjMPftqFKW4oWKNL. Build status
  per frame is in the Notion database Design frames (Area: Command palette, see `~/Documents/Nuvio/nuvio-work.md`),
  not an artifact tracker. Sources: `~/Documents/Nuvio/design/command-palette/` (frames in `gen_palette.py`, README
  has the publish routine). Follow `nuvio-design-doc`.
- **Code:** `composeApp/src/commonMain/kotlin/com/nuvio/app/features/palette/`: `CommandPaletteModels.kt` (scopes,
  ranking, groups), `CommandPalette.kt` (the panel, keys, motion), `CommandPaletteHost.kt` (builds Go to, Settings,
  Titles and Actions rows and runs the app's own handlers), `PaletteRecents.kt` (recent picks, with
  `PalettePlatform.<platform>.kt` actuals in android/ios/desktop: any new expect needs all three), `DevStartScreen.kt`.
  MainAppContent hosts it above the shell (desktop only) and routes `PaletteTarget`s.
- **One ⌘K path:** Main.kt's window `onPreviewKeyEvent` calls `AppKeyboardShortcuts.toggleCommandPalette()`. The macOS
  File menu's Command Palette… item (`DesktopAppMenuBar.kt`) shows ⌘K and calls the same function on click. The
  handler consumes the key, so Swing skips the menu accelerator and a press toggles once.
  `CommandPaletteMenuShortcutLiveTest` (opt-in, `NUVIO_PALETTE_MENU_LIVE_TEST=1`) checks that. Never add another
  key listener for ⌘K. The toggle is ignored on `PlayerRoute`, and the palette closes when the player opens.
- **Never a second list:** settings rows come from `settingsSearchEntries` filtered by `desktopSettingsSearch`, and
  rail pages from `desktopSettingsDestinations` (shared with Settings' rail). A setting the palette can't find is
  missing from that registry: add it there, so Settings search finds it too. ↵ or a click on a settings hit lands on the row:
  `PaletteTarget.Setting(target, row, section)` and MainAppContent calls `DesktopSettingsRowFocus.request`
  before `openDesktopSettings` (see "Settings search" above). Recents keep row and section in the pick's
  `type`/`extra`, and an older pick without them just opens the page (`PaletteSettingRowRecentsTest`).
  A row a desktop page shows only behind a switch (`SettingsDependentRows`) goes in `desktopHiddenRows`
  (SettingsSearch.kt) with its switch, so both searches say "Turn on <switch> to see it" while it is off
  (4 Dec: "Top sheen" opened a page without that row). A row shown only for one option of a choice goes there
  too, through `DesktopHiddenChoices` (`ShownBy`: whether the current option shows it, the option to name), so
  both say "Set <choice> to <option> to see it" (`needsOption`, `needsLine`). Where several options show a row,
  name one (the default) so the sentence stays true. Outer switches come first in the table.
  `SettingsHiddenRowsTest` checks the keys exist and the choice wording.
- **Setting values (6 Dec):** a setting row shows its current value at the right, from Overview's own controls
  (`rememberOverviewControls`, `withSettingValues`), never a second list: a switch says On or Off, a choice its
  label, a menu its selected option, actions nothing. ⌘↵ (after Resume on titles) or a click on the value flips a
  switch or steps a 2 to 4 option choice (wrapping). The palette stays open with the same query and highlight,
  the value crossfades (140 ms), the change is not a recent pick, and the footer shows ⌘↵ Change while such a row
  is highlighted. Menus only show. A row with `needs` (hidden on its page) shows no value, and a control that
  asks first (`OverviewKeyedControl.asksFirst`, turning P2P on) shows its value but can't change. Settings rows
  rank on their crumb, never the "Turn on" line, so a change never moves rows. Tests: `CommandPaletteModelsTest`
  (value and hidden-row cases), `CommandPaletteTest.settingRowsShowTheirValueAndCommandEnterChangesItWithoutClosing`.
  Titles come from `SearchRepository.searchTitles` (Search's own search), Continue watching from
  `HomeContinueWatchingSnapshot` (Home's list, never recomputed), recent searches from `SearchHistoryRepository`.
- **People:** the People group (after Titles, All scope only, up to 3) is `SearchUiState.people` from the same
  `searchTitles` answer (`PaletteTitles.people`), never a second people request. Rows show the round photo and
  Search's `searchPersonSubtitle` line. `PaletteTarget.Person` opens `PersonDetailRoute` like Search's person card,
  is kept in Recent (kind `person`) and ⌘C copies the name. Tests: `CommandPaletteModelsTest` (people*),
  `CommandPaletteTest.typingANameShowsPeopleAndEnterOpensThePerson`.
- **No sliding:** every lazy row, group heading, placeholder and Search everything takes `paletteItemFade()` (a
  140 ms fade in and out, no placement animation). Rows take their new place at once (owner, 2 Dec: sliding was
  "too annoying"). Don't add `animateItem` placement or `AnimatedContent` slides to results.
- **The first row keeps its heading in view:** results arrive in several answers, and a late Top hit (a person) lands
  above the row the list was resting on, which left "Top hit" half cut off (owner, 6 Dec 2026). `PaletteResults`
  sets the list to the top at once while row 0 is highlighted, and scrolls down only for a row that is really cut
  off, never because it is the last row of a short list. The owner confirmed the fix in the app.
  `CommandPaletteTest.aLateTopHitKeepsItsHeadingInView` guards the case but did not fail before the fix.
- **Scopes:** All, Movies, Shows, Settings. ← → switch scope in an empty field unless a row was highlighted with the
  keys, and stop at All and Settings (`PaletteScope.next/previous` clamp, no wrapping). A row the pointer highlighted
  leaves ← → to the scopes, and ← → walk the chips only when ↓ reached them. Hover counts only after the pointer
  moves, measured in window coordinates (`localToRoot`): the panel scales in on open, so panel-local positions
  change under a still pointer and once highlighted the chip under it (4 Dec, `aChipUnderThePointerLeavesTheArrowsToTheScopes`). No tabs or scope label in the field: the
  placeholder and the group heading show the scope. Movies and Shows ask only their type's catalogs, Settings sends
  no request. `>` first means actions only. Episode shuffle is not a palette action in v1 (Surprise me, below, picks a
  title, never an episode).
- **Keys:** the field has focus, so the AWT key dispatcher would move focus with ↑ ↓ and take Enter when keyboard
  navigation is on. The palette claims ↑ ↓ ← → Enter Tab ⌘⌫ through `AppKeyboardShortcuts.claimModalKeys` (checked
  first in `PlatformKeyboardNavigation.desktop.kt`) and the field's `onPreviewKeyEvent` (the path UI tests use).
  Esc goes through `OverlayEscapeHandler`: clear, then close. A click outside keeps the query for 10 s.
- **Empty field and actions:** Continue watching top 3 with Resume (MainAppContent's `openContinueWatching`), recent
  picks per profile in `PaletteRecentsRepository` (bound to the profile it loaded, last 5), recent search chips led
  by the palette's last query. Actions run the app's own handlers (profile switcher, updater,
  `toggleFullscreenAction`). Only Continue watching items get Resume.
- **Surprise me (13 Dec 2026):** an Actions row (`action:surprise`, `PaletteTarget.Surprise`, `PaletteSurprise.kt`)
  that opens the Details of a random title from `LibraryRepository.saveList()`, so it follows the Library source
  and names no tracker. `surprisePool` keeps released titles neither watched (the poster ✓ rule,
  `WatchingState.isPosterWatched`) nor in Continue watching, and falls back to every released title when all are
  watched. The row is absent while the pool is empty (`surpriseActionItem`). `SurprisePicker` (session only, a
  fresh round per profile) gives every title a turn before one repeats. It is never a recent pick. Not in the design doc's frames yet. Test: `PaletteSurpriseTest`.
- **Review launch:** `-Pnuvio.desktop.start=palette` opens the palette at launch.
- **Tests:** `CommandPaletteModelsTest` (ranking, scopes), `CommandPaletteStep3ModelsTest` (empty field, actions,
  recents), `CommandPaletteTest` (the panel: keys, scopes, Esc, titles, empty field, actions), `PaletteSurpriseTest`, `DevStartScreenTest`, and the
  opt-in `CommandPaletteMenuShortcutLiveTest`. Run them with
  `scripts/gradle-locked.sh -I scripts/desktop-ui-tests.init.gradle :composeApp:desktopTest --tests 'com.nuvio.app.features.palette.*'`.

## Integrate state and behavior

Keep shared feature state and contracts in their existing commonMain layer;
put OS/network/player implementations in the matching platform source set.
Follow adjacent feature code for resource strings, persistence, and navigation.

**Caches and the HTTP client (perf audit, 7 Dec 2026).**
- A repository's in-memory cache keyed by title, person or page is a
  `BoundedCacheMap(n)` (`core/cache`), never a bare `mutableMapOf`: those only grew for the whole
  session. It evicts oldest-first and reads don't reorder it. It locks itself: caches are written
  from several coroutines at once, often with no caller lock, and the first unlocked version let
  racing writes corrupt the map so its trim loop spun forever (three threads, 300% CPU, Dec 2026).
  Any loop that shrinks a shared map must be bounded and run under a lock. Its `keys`/`entries`
  are snapshots, so remove through the map, not the view. `BoundedCacheMapTest`,
  `BoundedCacheMapConcurrencyTest` (desktop, hangs on an unlocked map).
- Session-long lists are bounded too: the desktop navigation history keeps the newest
  `DESKTOP_HISTORY_MAX_PAST` (50) places. A cleanup that checks many keys against history builds
  the key set once per pass (`SavedStateRetention`), not once per key: per-key rebuilds of an
  unbounded history made every navigation slower in a long session (NUVIO-BUG-171,
  `DesktopNavigationHistoryCapTest`).

- Size such a cache above the number of keys one pass reads back in a fixed order. Because it
  evicts oldest-first and a read doesn't refresh an entry, a pass over more keys than it holds
  pushes out the entries the same pass needs next, so every later pass misses all of them: the
  details cache held 64 while a Trakt refresh read 110 titles (NUVIO-BUG-166,
  `MetaDetailsCacheCapacityTest`). Better still, don't ask again for what is already complete
  (`traktHydrationContentGroups`), and remember a per-item result with what it was computed from
  when a pass repeats after every change (`WatchedBadgeBulkResolver`, `WatchedBadgeLookupTest`).

- A load that is restarted by a value arriving in steps fetches only what is missing. Each addon
  manifest that arrives restarts Home's row load, which fetched every row again each time, hidden
  rows included, four at a time with the next four waiting for the slowest (NUVIO-BUG-168). Now
  `HomeRepository.refresh` skips rows it has loaded, leaves out rows that are switched off and feed
  no hero, and keeps 6 rows in flight, publishing each as it lands. A reload of everything stays
  for pull to refresh and a removed addon. `HomeRowLoadingTest`.

- Desktop requests go through `desktopHttpClient` (`AddonPlatform.desktop.kt`): one connection
  pool (32 idle), and a 50 MB HTTP cache like Android's `AddonHttpClientProvider`, so addon
  catalogs/metas honour their `Cache-Control: max-age`. Don't build an `OkHttpClient` per call
  (use `newBuilder()` once, lazily). A user-forced refresh sends `Cache-Control: no-cache`
  (`fetchAddonResponseText`). Measure with `HttpClientBenchmarkTest` (`NUVIO_HTTP_BENCH=1`).
- Never wrap a blocking HTTP call in `withContext(Dispatchers.IO)` (`execute()`, a socket read).
  On a network that accepts connections and never answers, each call held an IO thread for the
  60 s timeouts and ignored cancellation, so a busy Home used up all 64 IO threads and everything
  else on IO stalled; Search giving up on its sources didn't free them (NUVIO-BUG-74). Use
  `Call.awaitResponse()` (OkHttp's own threads, cancelling the coroutine cancels the call) and keep
  the client's timeouts at 15 s connect / 30 s read, like `ApiHttpClient`. `DesktopHungRequestTest`
  runs 80 requests against a server that never answers.
- Addon responses are outside data. A loader around one catches `Throwable` (rethrowing
  `CancellationException`), not `Exception`, parses off the UI thread, and the shared catalog
  fetch refuses a body nested deeper than `MAX_CATALOG_JSON_NESTING` before parsing: the JSON
  parser recurses per nested array, so a small deeply nested catalog threw `StackOverflowError`
  (an `Error`) past Search's Top 10 `catch (Exception)` into the window's exception handler
  (NUVIO-BUG-148). `fetchCatalogPage` in `CatalogData.kt` is the reference;
  `SearchTopTenDeepCatalogTest` runs the Top 10 loader in a real window.

**A link from outside the app only opens or asks (NUVIO-BUG-147, Dec 2026).** A `nuvio://`,
`stremio://` or other app link (`AppDeepLinkRepository`, handled in `MainAppContent`) may open a
screen, but never changes the user's data or account by itself: an addon link installed and synced
the addon with no question. A link that would add, change or sync something opens a confirmation
first, filled in with what will happen, and acts only on the user's button. Addon links go through
`AddonLinkInstall` (preview with `AddonRepository.previewAddon`, install on Install with
`installPreviewed`): a newer link replaces an older one and a late answer never reopens a closed
dialog. `AddonInstallLinkTest` drives the link through the full app.

**Saving data files on desktop (NUVIO-BUG-135).** A data file is never rewritten in place: a crash,
force quit or power cut during a truncate-and-write left `.properties` stores empty or cut off, and
the next save made the loss permanent. `DesktopStorage.Store` writes a temporary file in the same
folder, forces it to disk and moves it over the store file (`writeReplacing`). Saves run on one
background writer (reads come from memory, `DesktopStorage.flush()` writes what is queued and
runs on shutdown). A store file that cannot be read is renamed `<name>.properties.corrupt-<time>`,
never replaced by an empty store. Tests that read a store file from disk call `flush()` first.
`DesktopStorageCrashSafetyTest` kills a writer process mid-save and checks the file.

**Desktop data files are owner-only (NUVIO-BUG-146).** Stores hold account tokens and keys, and
the data folder and its files were created with the process umask (often readable by other users).
Write a desktop data file only through `privateWrite` (`core/storage/PrivateFiles.kt`): the temporary
file is created 0600 before content goes in, then moved over the target. `DesktopStorage.rootDir`
is made 0700 and the files already in it lose group and other permissions on first use. Windows has
no POSIX modes; the per-user `%APPDATA%` folder limits access there. `DesktopStoragePrivateFilesTest`
checks the modes.

**Two running copies share one data folder (NUVIO-BUG-136).** A review launch runs beside the
installed app on the same stores, and each copy keeps its own in-memory view. A save that writes the
whole view drops every key the other copy saved since. `DesktopStorage.Store` records the keys it
changed (sets and removals) and a save takes the store's lock file (`<name>.properties.lock`; inside
one JVM a per-file monitor comes first, because a file lock belongs to the whole JVM), re-reads the
file, applies only those keys and writes; `wipe()` deletes store files under the same lock. Never
add a store write that bypasses `savePending`. A packaged app holds `.instance.lock` in the data folder;
a second launch hands its link to the running copy through `.instance-inbox` and exits
(`DesktopSingleInstance`). Development runs take no instance lock; `-Pnuvio.desktop.dataDir` gives
them their own folder. `DesktopStorageTwoCopiesTest` (two stores on one file and a second JVM)
and `DesktopSingleInstanceTest` catch a repeat.

**Plugin host functions (`features/plugins/runtime`) run third-party code's requests (NUVIO-BUG-149).**
- A synchronous host function runs in Kotlin on the plugin's thread: the 60 s coroutine timeout
  stops JavaScript but not it, so a PBKDF2 call or a ksoup `:matches` regex kept a core busy for
  hours. Cap every size that sets a call's time or memory (`CryptoBridge` limits), check
  `ensurePluginRunActive()` in long loops, and never pass plugin input to a regex engine
  (`boundedSelector` refuses ksoup's regex selectors). Plugins run on their own pool
  (`pluginDispatcher`), never `Dispatchers.Default`; `withPluginTimeout` interrupts the run's
  thread when time is up.
- Text a plugin passes to a host function is copied onto the app's heap before Kotlin sees it, so a
  check in Kotlin is too late: an 8 MB string repeated in an array crashed the JVM. `HostCallGuard`
  wraps every `__` function and `console` in JavaScript with a size limit (NUVIO-BUG-188). Register
  host functions before the guard runs, and name them with the `__` prefix. Kotlin still limits
  what a call builds or keeps (`DomBridge`: page text and tags, kept pages, elements, joined text).
  Never build a kept id from text the plugin passed, and end a plugin script in `void 0`, because
  its result is copied too.
- Plugin requests go through `FetchBridge`, which checks every hop (redirects included) with
  `pluginFetchTargetIsPublic`: no loopback, LAN or link-local targets. A new plugin network path
  uses the same check. Plugin code gets only the app's built-in TMDB key.
- `PluginRuntimeLimitsDesktopTest` covers each limit.

**Profile-scoped background work saves only for the profile that started it (NUVIO-BUG-153).**
A plugin repository refresh wrapped its fetch in `runCatching`, so a profile switch's cancel was
swallowed and the job went on to save the emptied state under the new profile's id. In a
repository that keeps per-profile state: catch with `runCatchingUnlessCancelled`, capture the
profile id and persistence generation when the work starts, and skip the state update, save and
push when either changed. A profile switch bumps the generation, like a sign-out clear.
`PluginRepositoryProfileSwitchDesktopTest` switches profile during a held refresh.

**iOS builds from this repository too.** Desktop work broke the iOS compile once
(Nov 2026), and features shipped without iOS settings or UI. Keep it in step:
- In commonMain use multiplatform APIs: `kotlin.concurrent.Volatile`,
  `kotlin.time.Clock`. An unimported `@Volatile` and `System.currentTimeMillis()`
  only resolve on JVM targets.
  Pass named arguments when calling shared composables that gain parameters.
- Don't add new uses of deprecated APIs that have drop-in replacements (warning cleanup, 2026-12-07):
  Ktor `Url.rawSegments` (the same list as `pathSegments`; `segments` drops empty ones),
  `kotlinx.io.IOException`, `LocalDate.day`, `Icons.AutoMirrored.*`, `Canvas.skiaCanvas`.
- Gate a player feature on its `PlayerPlatformFeatures` flag
  (`features/player/PlayerPlatformFeatures.kt`), not `isDesktop`. Keep
  `isDesktop` for desktop-only surfaces (window chrome, the HTML overlay, mouse layouts).
- The desktop player UI is `controls.js`; mobile uses Compose controls fed from the
  same `PlayerScreenRuntime` state. A new overlay feature needs a Compose
  equivalent or an explicit desktop-only flag. `PlayerMovieRecommendationShelf.kt`
  is the reference.
- An end-of-playback overlay that can cover a scene folds down to a strip the user can reopen,
  never a one-way Close: the desktop More like this shelf folded for post-credits scenes after
  Close hid it for good (`docs/movie-recommendations.md`, test
  `MovieRecommendationRulesTest.theShelfFoldsForThePostCreditsSceneAndOpensAgainAtTheEnd`).
- Implement new `PlayerSettingsStorage` keys on iOS with the desktop key name and
  the sync payload, so the setting syncs across devices.
- Regression check: `NUVIO_IOS_DISTRIBUTION=full ./gradlew :composeApp:compileKotlinIosSimulatorArm64`.
  When Swift under `iosApp/` changes, also run `IOS_CONFIGURATION=Debug scripts/build-ios-ipa.sh`
  (unsigned device build; works on Intel). iOS tests and the simulator app need an
  Apple Silicon Mac; on an Intel host report runtime behavior as unverified.
- iOS mpv features go through `NuvioPlayerBridge.getProperty`/`runCommand` and
  shared mpv helpers (`PlayerNightMode.kt`, `MpvQualityPlayback.kt`) rather than
  new per-feature Swift methods.

**Repository state that parallel loads write.** A `MutableStateFlow` that coroutines change from
`Dispatchers.Default` is written only through `update { }`, and whatever is derived from the change
(a merged All tab, a loading flag) is computed inside that same lambda from the state it is given.
A separate `val current = _uiState.value` … `_uiState.value = current.copy(…)` can undo another
load's update that lands in between: a folder tab kept spinning with no titles (NUVIO-BUG-174).
`FolderDetailRepository.updateTab` is the reference; `FolderTabsParallelLoadTest` finishes four tabs
at once 500 times.

**A closed page's cleanup of an app-wide repository.** Pages of one kind share an `object`
repository (`CatalogRepository`, `FolderDetailRepository`), and Back re-enters the page underneath,
which loads itself again, before the closed page's route cleanup (`disposeRouteResources`) runs.
That cleanup clears only what still belongs to the closed page (`CatalogRepository.clear(target)`,
`FolderDetailRepository.clear(collectionId, folderId)`), never the whole repository: Back from a
media-server collection left its library page empty (NUVIO-BUG-175).
`LibraryCollectionBackNavigationTest` opens the collection from the library page and goes Back.

Keep navigation selection live inside retained callbacks and `snapshotFlow`.
Use the `selectedTab` State delegate in `MainAppContent.kt` as the reference:
`derivedStateOf` reads the desktop history or mobile selection, and callbacks read
that delegate when invoked. A plain `val` copied from state can leave a remembered
click handler treating a later click as a reselect, while `snapshotFlow` observes
no state reads. For callbacks that need a changing value without restarting their
owner, use `rememberUpdatedState` where appropriate.

Profile-scoped repositories must bind in-memory state to the profile it was loaded
for. `ProfileRepository.selectProfile` changes the active id before each repository's
`onProfileChanged`, collectors keep syncing in between, and a remote pull can return
after the user switched back. Storage keyed by the *current* active profile then saves
one profile's state under the other: Home hero catalogs from another profile (TorBox)
replaced the user's picks this way. Record the loaded profile, reload when it differs,
save to that profile explicitly, and drop pulls for a non-active profile.
`HomeCatalogSettingsRepository` is the reference; `HomeCatalogSettingsProfileSwitchTest`
replays the switch order.

A pull never replaces synced local state without knowing what was last synced. Pushes wait for a
debounce, so a quit, a crash or no connection leaves a change on this device only, and the next
start's pull put the account's older copy over it (NUVIO-BUG-190). Keep what device and account last
agreed on (written after a successful push or pull, per profile, tagged with the account), carry
settings that differ from it over the pulled copy, then push the result. That record is removed with
the profile and on sign-out, and a store that comes back empty is not a change. `ProfileSettingsSync`
with `mergeProfileSettings` is the reference; `ProfileSettingsSyncRestartTest` and
`ProfileSettingsMergeTest` cover it.

A stored value is never deleted or skipped on load. A size cap on load deleted a large
watched history at every start, and a synced profile pulled it all again (NUVIO-BUG-144).
Load a stored value of any size. One that does not decode loads what it can (field by
field, item by item), stays on disk until the next save, and is logged with its size, never
its content. Make a large value cheaper to store instead: watched history groups its items
per title above the old cap. The desktop dev build shares its data folder with the installed
app, so a new stored shape stays readable by older builds where it can: watched keeps the old
shape while it fits under the old cap. The copy of an unreadable value goes into its own file, never
back into the store it came from, where every start read it and every save wrote it again
(NUVIO-BUG-181, `WatchedStorage.keepUnreadablePayload`). `WatchedHistoryStorageTest` covers all four.

A save that a click can start never encodes or writes on the calling thread. Marks from a
poster, menu or Details run on the UI scope, and the watched history was encoded and written
there on every mark (NUVIO-BUG-145). Copy the state under its lock, then hand it to
`ProfilePayloadWriter` (`core/storage`): it encodes and writes in the background, keeps only
the newest snapshot per profile, and `flush()` writes what is pending. Publishing counts too: a mark
applies its change to the published list (`WatchedRepository.publishChanges`) instead of sorting the
history and building every key again (NUVIO-BUG-186). Flush on profile
switch and in `clearLocalState`; app exit flushes through `PendingProfileWrites`, and the
sign-out wipe runs inside `PendingProfileWrites.discardPendingWhile` so no save lands after
it. Keep one file per profile for a value saved during playback, so one profile's save does
not rewrite the others (watch progress). Moving a value to a new file keeps the old copy, and
merges it in again when an older build changed it since. Tests read the store only after a
flush. `WatchedSaveOffCallerTest`, `WatchProgressProfileStorageTest` and
`ProfilePayloadWriterTest` catch a repeat.

A network refresh that runs on a repository's own scope can end after a profile switch. Give the
repository a profile generation: `onProfileChanged` and `clearLocalState` bump it and cancel the
running refresh job, the refresh captures the generation and the profile id when it is launched,
and it writes neither state nor storage (partial results included) once either changed. It saves
with `ProfileScopedKey.of(key, profileId)`. Cancelling the old job also lets the new profile's
automatic refresh start instead of returning because a refresh "is already running": otherwise
the old profile's lists showed and were saved in the new profile (NUVIO-BUG-154).
`SimklSyncRepository` and `TraktLibraryRepository` are the references;
`TraktLibraryProfileSwitchTest` switches profile while a fake Trakt refresh is held.

Every repository whose storage uses `ProfileScopedKey` is reloaded in
`ProfileRepository.selectProfile` and reset in `LocalAccountDataCleaner.wipe` after the storage
wipe. One that loads once and is missing from either list keeps the previous profile's or the
signed-out account's values, keys included, for the rest of the session, and the credential sync
records them as the next profile's baseline (debrid and Kinopoisk keys, NUVIO-BUG-152). Reload it
before `ProfileSettingsSync.onProfileChanged()`, which stays last. `ProfileProviderKeysLifetimeTest`
switches profile and signs out with fixture keys.

Repository state written from callback threads (a downloader, a player, a socket) changes only
through `MutableStateFlow.update { }` with a side-effect-free transform, never a read of
`.value` followed by a write: a download's progress callbacks run on their own IO thread, and
two downloads at once lost updates, and a finished or paused status can be among them
(NUVIO-BUG-151). Maps of running jobs are locked, and a job's handle is registered before the job
starts, so a fast callback can't run first. A callback that fires per buffer or frame is thinned
before it reaches the screen or storage: the desktop downloader reports every 8 KB, and each
report rewrote the whole downloads file (about 140 saves per MB). `DownloadsRepository`
(`DownloadProgressThrottle`, `updateItems`) is the reference; `DownloadsRepositoryProgressTest`
counts saves per MB and hammers two downloads from two threads.

Work that outlives its screen (a download, an upload, a sync job) belongs to the profile and the
sign-in it started in. It saves with that profile's explicit key (`ProfileScopedKey.of(key, id)`),
never the active one, so a profile switch neither stops it nor sends its progress or completion to
another profile; reloading its profile while it runs keeps it running, not restored as paused, and
a second start of the same item is refused while its job is registered (two writers on one file).
Sign-out stops it: `LocalAccountDataCleaner.wipe` calls the repository's `clearLocalState()`
before the storage wipe, and a generation counter makes late callbacks and saves write nothing,
or they recreate the wiped file and the next account loads the previous one's list
(NUVIO-BUG-142). `DownloadsRepository` (`DownloadOwner`, `mutateOwnedItem`) is the reference;
`DownloadsProfileLifetimeTest` switches profile and signs out during a real download.

A cancelled job stops some time after the cancel, so a job started again meanwhile overlaps it.
Its callbacks count only while its handle is the registered one, and one job at a time writes a
partial file: the next one waits for the file's lock before it reads the length to resume from.
Pause then Resume otherwise left two writers on one file and a running download shown as paused
(NUVIO-BUG-178). `DownloadsPauseResumeTest` holds the first transfer back on a local server.

A store that keeps data per profile (it has `onProfileChanged` or `clearLocalState`, or its
storage calls `ProfileScopedKey.of(` or builds a key such as `"library_$profileId"`) goes into all three lists: `ProfileRepository.selectProfile`
(reload), `LocalAccountDataCleaner.wipe` (sign-out) and the profile clean-up
`ProfileLocalDataCleaner` / `PlatformProfileDataCleaner` (a storage `removeProfile(profileId)`
that removes every key it keeps for that index). Profile delete runs the clean-up for the deleted
index and profile create for the index it is about to take, because a new profile takes the lowest
free index: with a store missing there, a new profile reusing the index loaded the deleted
profile's stored sign-ins and keys (NUVIO-BUG-155). Removers list their keys;
only hashed key names are read from the store's file (`desktopStoreSavedKeys`, which calls
`DesktopStorage.flush()` first so queued saves are on disk). Data in memory counts too: deleting the
active profile switches to a remaining one before the clean-up, and a repository that remembers
which profile it loaded forgets it (`forgetProfile`), or the old data is saved again (NUVIO-BUG-177).
The profile that takes over was not chosen: while `ProfileState.activeProfileNeedsPin` is true, no
control may open it without its PIN, Back and Esc included (NUVIO-BUG-199, `ProfileAddFlowTest`).
A sign-out clears stores loaded again meanwhile: a repository that a screen can load at any moment
holds its load lock across the storage wipe (`DownloadsRepository.runAccountStorageWipe`,
NUVIO-BUG-184), and `DesktopStorage.wipe` keeps its stores registered, because storage objects hold
theirs for the life of the app and a second sign-out missed the forgotten ones
(`ProfileProviderKeysLifetimeTest`). A request that ends after a switch or delete never saves the
current state under the id it started with (`TraktAuthRepository.persist`, NUVIO-BUG-180).
`ProfileScopedStoresGuardTest` scans the sources and fails when a store is missing from a list;
a store left out on purpose goes in its commented exceptions. `ProfileDeleteLocalDataTest`
deletes and re-creates a profile with fixture values.
A test that stores a fixture sign-in or key calls `BlockedNetwork.install()` (desktopTest `testing/`)
in `@BeforeTest`: a build with real Trakt keys sends the fixture token, and Trakt's late rejection
cleared the sign-in of the next test. It passed on machines without keys.
A `commonTest` class whose code reads app strings extends `AppStringsTest` (commonTest `testing/`):
plain JUnit on Android has no resources and fails with "Method getSystem ... not mocked", while the
same test passes on desktop (NUVIO-BUG-195). `:composeApp:testAndroidHostTest` shows it.

For multi-step settings, use a single state for mutually exclusive panels such as
discovery versus Add/Edit. Clear incompatible results and transient errors when
switching modes. Guard late callbacks against cancellation, a changed selection,
and disposal. Let the owning UI layer manage its state updates.

Expose setup once in Settings and the frequent action in context when that matches
the feature. Avoid transient captions that briefly shift layout before data is
ready; reserve space only when it is needed by the intended design.

For Details trailer playback, follow [the trailer contract](../../../docs/trailer-playback.md).
Resolve and cache trailer sources for the actual renderer: AVPlayer previews and
mpv playback have different requirements. A macOS window view is not a bounded
component host. Verify native bounds and changing decoded/rendered pixels, plus
all shared hero/card consumers; timestamps alone do not prove correct playback.
Retry and presentation changes must not reopen or auto-expand a dismissed overlay.

For the selectable macOS trailer players, read [the player-selection contract](../../../docs/trailer-player-comparison.md).
YouTube is the default in Settings → Detail Page → Trailer Player; Native remains
available. Snapshot the effective choice per opened request; retry and
presentation changes keep it. Hero/card preview settings stay independent.
The YouTube player keeps its WebView session across presentation changes and
uses the actual bundle identity as its HTTPS base URL. Keep YouTube controls
inside the bounded media view and Nuvio's expand/close header outside it. Hero/card
previews retain their Compose frame renderer; a child WebView cannot honor their
Compose fades or text layering. Verify both native bounds and visible video.
Read its **Expected embedded-player interactions** before implementation. Treat
browser/new-window links, recommendations, keyboard focus and
Escape, and double-click expansion as baseline behavior. Advancing video alone
is not completion; verify actions and destinations, and state API limitations.

For automatic source selection and episode changes, read
[the selection contract](../../automatic-source-selection.md). Binge settings
can intentionally outrank regex, but remembered sources and HTTP debrid links
must still pass common eligibility and source filters. Both episode-click surfaces
share Next Episode orchestration, with cancellation guards for late results.

## Verify the changed experience

**Every Gradle command goes through `scripts/gradle-locked.sh`** (for example
`scripts/gradle-locked.sh :composeApp:desktopTest --tests '...'`). It holds one of two
machine-wide slots (`/tmp/nuvio-gradle.lock` and `.2`, `NUVIO_LOCK_SLOTS` changes the count),
so at most two sessions compile at once (five at once ran the shared Kotlin daemon out of
memory), and adds `--max-workers=4`. Commands that compile nothing (`--version`, `tasks`,
`help`, `properties`, `dependencies` and similar) skip the lock. Never wrap `:composeApp:run`
in `lockf` yourself: the lock then stays held while the window is open (on 2026-12-03 a Go3
review window held it 75 minutes and another session's tests waited 48 of them). The wrapper
compiles under the lock and launches `run` without it. While waiting it prints the holders every
2 minutes and exits 75 when every slot is held by a `run` or for over 45 minutes (a full
`desktopTest` run takes up to 36): report those holders to the user instead of retrying.
Never stop other sessions' Gradle daemons.

**A one-line edit should compile in seconds, not minutes.** If an edit build of
`:composeApp:compileKotlinDesktop` takes as long as a clean build, Kotlin fell back to a full
rebuild: run `scripts/check-incremental-build.sh` and read "Incremental Kotlin builds" in
`.agents/build-performance.md` (KT-62686 and the `gradle.properties` switch that fixed it).

**New worktrees have no `local.properties`.** It is gitignored, so a fresh
`.claude/worktrees/<name>` checkout fails every Gradle build at
`:composeApp:generateRuntimeConfigs` ("property 'localPropertiesFile' specifies file
… local.properties which doesn't exist"). Copy it from the main checkout or a sibling
worktree before the first build — `cp ../<other-worktree>/local.properties .` (or
`cp ../../../local.properties .` from the repository root) — and confirm
`git check-ignore -q local.properties`. Never commit it or print its contents; it holds
API endpoints and keys. A `grep`-filtered compile that prints nothing may have failed at
this task, so check for `BUILD SUCCESSFUL`.

`NUVIO_IOS_DISTRIBUTION=full` also needs the locally built Nuvio Engine Apple
XCFramework, which worktrees lack ("Build the local Nuvio Engine Apple XCFramework
before compiling iOS Full"). When it is missing, compile the default distribution
(`./gradlew :composeApp:compileKotlinIosSimulatorArm64`) and report the full variant as
unverified.

When another agent's MainKt is running, background computer use (`app_*`) resolves
`net.java.openjdk.java` to whichever process it finds first, which may be the other
agent's window, so do not click there. Front your own window by its pid first, as the
`nuvio-review-launch` skill (`.claude/skills/nuvio-review-launch/SKILL.md`) describes. Never run
`screencapture`: it raises a macOS privacy prompt.

Android compiles with `./gradlew :composeApp:compileAndroidMain` (the KMP Android-library target);
there is no `compileDebugKotlinAndroid`. Report a pre-existing Android failure separately from your change.
Desktop-only Compose APIs broke it once unnoticed (NUVIO-BUG-58, Dec 2026): `PointerButton` /
`PointerEvent.button`, `Modifier.onPointerEvent` and `PopupProperties(usePlatformInsets=…)` exist on
desktop and iOS but not Android. In commonMain use the `core/ui` helpers `isMouseBackButton`,
`isMouseForwardButton`, `onPlatformPointerEvent` and `focusableFullWindowPopupProperties()` (expect/actual,
desktop behaviour pinned by `PlatformPointerEventsDesktopTest`), or add another small expect/actual like
`SecondaryClick.kt`. Run `compileAndroidMain` after touching pointer, hover or popup code in commonMain.

Run the smallest meaningful behavioral checks plus compilation appropriate to the
changed source sets. For visual changes, compare the actual UI with the chosen
reference: corners, padding, alignment, typography, icons, focus, selected rows,
clipping/scrolling, and loading/empty/error states. Exercise mode switching and
dismissal if changed. Do not claim visual verification from source inspection.

Launch and relaunch the review app with the `nuvio-review-launch` skill
(`.claude/skills/nuvio-review-launch/SKILL.md`): it stops only your own previous app, launches
detached through `scripts/gradle-locked.sh`, and confirms the process and log.
Label every review launch with the task: `-Pnuvio.desktop.devName="<short task name>"` (or
`NUVIO_DEV_NAME`). The Dock, Cmd-Tab and menu bar then show "Nuvio · <task>"
instead of "MainKt", and the window title matches, so concurrent agents' review
windows are distinguishable. Never `pkill -f MainKt`: it stops every agent's instance.

Open the screen under review at launch with `-Pnuvio.desktop.start=<screen>` (or
`NUVIO_DEV_START`): `home/<for-you|movies|shows|my-lists>`, `search/<text>`,
`settings/<page>` (a page name or its end, `subtitles`), `details/<movie|series>/<id>`,
a tab name, or any `nuvio://` link. It runs through the command palette's own targets once
Home is ready, and an unknown name shows a toast that lists the forms (`DevStartScreen.kt`).

Use `./gradlew :composeApp:desktopTest --tests '<affected test class>'` for focused
JVM tests. Without the init script, Compose UI test classes that wrap content in
`AppEnvironment` share one JVM, and the second one fails in `SingletonImageLoader.setSafe`
("singleton image loader has already been created"), which is not a real failure. With
`-I scripts/desktop-ui-tests.init.gradle` every class gets its own JVM, so many classes, or the
whole suite, run in one command. See the repository's build scripts and `composeApp/build.gradle.kts`
for the current JDK and packaging requirements. After implementation, launch the
actual MainKt application with `./gradlew :composeApp:run` and leave its development
window open for user review before handoff. Tests, screenshots and probe windows
do not substitute for this launch. Skip only on explicit user opt-out or a concrete
blocker reported in the handoff.

**Common-only API check on Linux.** `scripts/gradle-locked.sh :composeApp:compileCommonMainKotlinMetadata`
runs on Linux and catches commonMain calls that only the JVM/native typealiases accept, such as
`CancellationException()` (common needs a message: `CancellationException("Stale …")`,
NUVIO-BUG-62). The iOS metadata and native tasks are SKIPPED on Linux, so iOS still needs the Mac.

**Screenshot tests (Roborazzi) are Linux-only.** Tests in `com.nuvio.app.screenshot`
(`composeApp/src/desktopTest`) capture a composable with `captureRoboImage` and compare it, pixel
for pixel, with a reference PNG in `composeApp/src/desktopTest/screenshots`. macOS font
anti-aliasing differs, so references are recorded and verified on the Linux server only:
`recordRoborazziDesktop` / `verifyRoborazziDesktop` skip with a message on any other host, and a
plain `desktopTest` (Mac developers, macOS CI) leaves the package out. Verify with
`scripts/tests/roborazzi-linux.sh` (Xvfb; `summary.txt` and compare images in
`~/nuvio-roborazzi/latest`); the server runs it nightly (`scripts/server/README.md`).
- New screenshot: copy `HomeStateCardScreenshotTest` (fixed window size, dark background,
  `ScreenshotHost.assumeReferencesMatchThisHost()` first, no network or clock-dependent content),
  record with `scripts/tests/roborazzi-linux.sh --record` on the server, open the PNG to check
  it, and commit it with the test.
- Re-record (same command) when a deliberate change alters a captured screen: the component,
  its strings (English), shared theme tokens or fonts, or the Compose/Skiko version. Commit the new
  PNG in the same change and say why in the commit. Never re-record to silence a failure you have
  not looked at: read `diffs/*_compare.png` (Reference, Diff, New) first.
- `-Pnuvio.screenshots.host=macos` simulates another host to check the skip.

Finish Gradle tests and other builds for the same checkout before launching the
review window. A task that rewrites a JAR on the running app's classpath can
invalidate Java's cached ZIP entry offsets. If Compose resources fail with
`ZipFile invalid LOC header` after a rebuild, verify the generated JAR with
`unzip -tq`, restart MainKt, and reopen the screen that triggered the read.

Do not build a standalone app or DMG unless explicitly requested. Development controls have
shown behavior differing from packaged builds; report that validation limitation. Do not silently replace the user's installed
app or trigger TV/network activity as part of an unrelated UI check.

### QA the desktop player with computer use

1. Run one instance of your own app with the `nuvio-review-launch` skill (it stops your
   earlier launch first). Stale windows from earlier launches catch clicks and keys.
2. Grant computer use for `net.java.openjdk.java` ("MainKt") and request full-screen
   control: background `app_*` clicks/typing do not reach this Compose window.
   Screenshot to confirm MainKt is in front.
3. Open a title via Cmd+F, type "night of the living dead" (public-domain 1968
   film), wait ~7 s, screenshot, then click the black-and-white 1968 poster. Result
   order changes between searches, so never reuse an earlier position, and check
   the Details title before Play. Avoid Continue Watching (changes the user's
   progress) and Home hero cards (they start trailers).
4. On Details click Play/Resume; wait 10–15 s for frames (source is auto-picked).
5. Move the mouse over the video before each screenshot; controls auto-hide.
6. Seek checks: hover the bar and zoom to read the preview time; click, move the
   mouse, and confirm the time label matches the preview.
7. Close with the top-right ✕ (Esc is app-wide Back), release full-screen control,
   and tell the user which title played and where it was left: playback saves
   watch progress and may sync to Trakt.

Shared native helpers (`native/shared/quality_bridge.h`, `seek_thumbnailer.h`) are
included by all three bridges after their `Q_*` mpv aliases; Windows reaches mpv
through `mpvApi()` symbols, so use only functions it loads (or add them there).
Only the macOS bridge compiles on a Mac: state Windows/Linux as unverified.

Player keyboard ownership: on macOS a key press reaches both the AWT
`KeyEventDispatcher` (`PlatformKeyboardNavigation.desktop.kt`) and the native
player's controls webview, which maps arrows/Space/J/K/L itself. While
`PlayerEngineController.handlesKeyboardShortcuts` is true the dispatcher only
swallows those keys; gamepad input still uses `PlayerControllerBridge.dispatch`.
Handling both doubled every arrow skip (20 s). Relative seeks likewise call the
engine's `seekBy` only when `seekFromNativeControls` returns false. Check
`PlayerControllerSeekTest`, then press → in a real player: the log must show one
`seekTo` 10 s ahead per `keyboardSeekForward`.
In-page players (the Details board's expanded trailer) claim Space/K, ←/→ and M
with `MediaKeysHandler`; the AWT dispatcher offers them to
`AppKeyboardShortcuts.handleMediaKey` before arrows move focus. A Compose
window `onPreviewKeyEvent` hook runs too late: the dispatcher already used the
arrows for focus. Check `DetailBoardExpandedTrailerUiTest`, then press → on an
expanded Trailers clip: the time jumps 10 s and focus stays put.
The dispatcher only offers keys listed in `trailerPlaybackKeys`
(`PlatformKeyboardNavigation.desktop.kt`): a new letter shortcut (Trailer reels'
J) does nothing in the app until it is added there, although a Compose UI test
that calls `handleMediaKey` passes. Add the key to the map with the handler.

When merging native player API changes, reconcile the Kotlin bridge, JNI exports,
`NativePlayerCreate` callbacks, and embedded/staging adapters together. The RTX HDR
argument added upstream shifted the macOS `create` event-sink parameter while the
fork retained its embedded helper. Preserve the exact JNI argument order and
pending-source event guards; compile desktop tests and the native bridge, then
launch MainKt after the final build. `NativePlayerControllerTeardownTest` is the
lifecycle regression reference.

Every JNI entry point in `macos/player_bridge.mm` starts with `JniAutoreleasePool pool;`. A JVM
thread never drains an Objective-C autorelease pool, so whatever a bridge call autoreleases on it
(`NSJSONSerialization`, Foundation collections) stays until the thread ends. The second subtitle's
half-second pass read the track list through `subtitleTracksJson`, and a player left paused
overnight reached 13 GB of native heap that no Java heap flag bounds (NUVIO-BUG-124, 13 Dec 2026).
Two rules: a new entry point gets the pool as its first statement (`PlayerBridgeAutoreleasePoolTest`
fails without it), and code that polls for as long as the player is open reads mpv through
`qualityGet` / `readQualityTracks` (plain C strings), not the bridge's Objective-C listings. When a
Nuvio process is large, `footprint <pid>` tells native malloc from the Java heap and
`heap <pid> -sortBySize` names the leaked classes. `NativeBridgeAutoreleaseLiveTest`
(`NUVIO_QUALITY_NATIVE_TEST=1`) counts them in the real bridge.

A player handle is an id in each native bridge's live-player registry, never the player's address,
on all three platforms. Kotlin calls the bridge with a handle it captured earlier (`snapshot()` makes
a dozen calls with one) while another thread disposes it: a buffered quality promotion disposes the
old handle on `nuvio-player-dispose` mid-snapshot. Casting the handle back to `MpvWebPlayer`
retained a freed object and the app died in `objc_retain` (NUVIO-BUG-125, 13 Dec 2026). Linux cast
it to `Player` and `mpv_terminate_destroy` freed the core under a reader: the JVM aborted in mpv's
`misc/dispatch.c` (`queue_dtor: Assertion '!queue->lock_requests'`). Windows dereferenced a heap
`shared_ptr` holder that `dispose` deleted, and its PiP window kept that address as a window property
(NUVIO-BUG-128). The macOS pools above only made the crash show, by freeing the player at once.
Rules for every bridge: `create` returns `registerPlayer(player)`; an entry point (or window
callback) that takes a player handle declares `PlayerCall call(handle)` and returns its empty value
when `call.player` is null, never a cast of the handle; `dispose` calls `unregisterPlayer(handle)`,
which waits for calls already in the player before mpv is destroyed, so it runs on Kotlin's teardown
thread, never on a thread a call in flight may wait for (the macOS main thread, the Windows player UI
thread). `qualityActiveMpv` returns a `QualityMpv` that holds the call for as long as
`quality_bridge.h` uses the raw `mpv_handle`. Linux and Windows share one registry,
`native/shared/player_registry.h` (so the Windows bridge, built only on Windows, runs the code the
Linux live test exercises); macOS keeps its own for Objective-C players. Kotlin-side handle checks (`handle == current`) cannot
close this race. `NativeBridgeDisposeRaceLiveTest` (`NUVIO_QUALITY_NATIVE_TEST=1`; macOS and Linux,
headless Linux under Xvfb with `DISPLAY` set) hammers a handle while the controller disposes it, and
its source checks fail on an entry point in any of the three bridges that reaches the player without
`PlayerCall`. The Windows bridge is checked only by source on Linux and macOS hosts. On the
GPU-less Linux server mpv plays the fixtures as audio only (decoder priority 0 turns off software
fallback), so a native live test that needs a video size also needs `NUVIO_MPV_HWDEC=no`.

Native mpv initialization must set `LC_NUMERIC` to `C` immediately before
`mpv_create`, following the Linux and macOS bridges. A regional numeric locale
in a Gradle debug run can make creation fail before the stream opens. When
changing initialization, check a comma-decimal locale (such as `lt_LT.UTF-8`)
and confirm a player handle is created without the non-C locale warning.

mpv can accept an audio filter graph before audio output exists without
initializing its FFmpeg filters. For live audio filter toggles, follow
`NativePlayerController`'s Night Mode implementation and wait for audio output
before applying a saved choice. Check the command result and the labeled filter
in `af`. Verify rejection with an invalid filter during active playback.

AutoSync parses what a stream host sends (MP4 `moov` boxes, subtitle files): treat it as hostile.
A count read from the file never sizes an array before it is checked against the bytes left in its
box (`Reader.readEntryCount`, `SampleSizes.storedSampleCount` in `Mp4SubtitleSampleTables`): an
edit-list count of Int.MAX_VALUE in a 200-byte box threw `OutOfMemoryError`, which `parse`'s
`catch (Exception)` does not stop. Find tags in a whole file with an index loop, not a lazy pattern
such as `<p…>(.*?)</p>`: every paragraph without a close rescanned the rest of the file (38 s for
40,000), and the cancel check ran once per 64 matches. Check for a cancel per item (NUVIO-BUG-158).
Regressions: `Mp4SubtitleSampleTablesBoundsTest`, `AutoSyncTtmlCueScanTest`; Media3 equivalence
for well-formed files stays in the androidHostTest `Mp4SubtitleSampleTablesTest`.

For desktop quality reloads, read the implementation contract in
[the playback capability report](../../../docs/playback-quality-capabilities.md).
It records cached source ownership, fast deduplication, standard quality labels,
and best-effort playback-state restoration. Quality must reuse known sources
without fetching/probing on menu open; the cloud Sources picker keeps all entries.
Language and release-duration differences are user-recoverable through Sources,
not compatibility gates for quick quality selection.

For skip-intro lookup failures, inspect the generated `IntroDbConfig.URL` before
changing popup or auto-skip behavior. An empty generated URL gates off repository
fetches entirely. Configure `INTRODB_API_URL=https://api.introdb.app` in the ignored
`local.properties` for local runs; release builds receive their properties from CI.
Verify runtime config generation produces the configured endpoint, then check the
episode lookup. Do not commit local properties or other configuration secrets.

For navigation regressions, exercise the real `MainAppContent` screens and click
handlers, not only the history model or colored placeholder panes. Assert the
shown destination as well as selection. `MainAppTabNavigationTest` covers Home →
Search → Library → Settings → Library → Search → Home with both desktop layouts,
and returning to an initially selected Search tab. Keep repeated visits and tab
reselection in the regression sequence.

Full-app desktop UI tests require isolated profile storage. Run them with the
existing init script, which gives the test JVM a separate app-data home and an in-memory Java preferences store for auth:

```sh
scripts/gradle-locked.sh -I scripts/desktop-ui-tests.init.gradle :composeApp:desktopTest --tests 'com.nuvio.app.MainAppTabNavigationTest'
```

Drop `--tests` to run the whole desktop suite: classes run in parallel JVMs (3 by default,
`-Pnuvio.uiTests.forks=N`).

CI (`.github/workflows/desktop-checks.yml`) runs the same command as two parallel jobs, unit
tests on every push to the working branches and full-app UI tests only on a push to `develop` or a
manual `gh workflow run desktop-checks.yml --ref <branch>` (macOS usage), split by
`scripts/ci-test-split.init.gradle` (`-Pnuvio.ci.tests=unit|ui`; a file that drives real Compose
windows or scenes is a UI test). Locally, don't add the split script: one command runs both halves.
A new UI test needs no CI change. A class that hangs fails after the 10-minute class watchdog,
and each job has a `timeout-minutes`.

Each test class runs in its own JVM, and `PerForkHomeAgent` gives that JVM its own home under
`composeApp/build/tmp/desktopTest/isolated-homes/fork-<pid>`. The homes are wiped when a run
starts, so a class that changes a stored setting can't change another class's layout (that
leak made `PersonCreditsNavigationTest` fail after `ConfiguredCollectionNavigationTest` and
`HistoryNavigationTest`). A new test needs no setup for this.

The test JVMs run with `-Dapple.awt.UIElement=true`, so they stay background apps: without it each
JVM that loads AWT shows up as a "Gradle Worker Main" Dock app and takes keyboard focus from the
user (2026-12-03, worse with one JVM per class). Keep it. Check: during a run,
`lsappinfo list | grep -A8 GradleWorkerMain` shows `type="UIElement"`. Tests that open a real
window (`*LiveTest`) stay opt-in behind their environment variable. A class running longer than
10 minutes prints its thread stacks and fails (`-Pnuvio.uiTests.classTimeoutMin=N`, 0 = off).
`scripts/gradle-locked.sh` adds the init script to every `desktopTest` run, and `desktopTest`
itself fails after 40 minutes (`-Pnuvio.tests.timeoutMin=N`). A plain run put every class in one
JVM: a Streams/Player class left plugin search paused (`PluginRuntime.setSearchPaused`, process
wide), `PluginRuntimeDesktopTest` waited for ever and held the build lock 45 min (2026-12-04).
A test that depends on process-wide state resets it in `@BeforeTest`, and a test that waits on a
suspend call with no timeout of its own (a pause gate, a `first { }` on a flow) wraps its body in
`withTimeout`, so a leftover fails in seconds instead of hanging (NUVIO-BUG-45,
`PluginRuntimeDesktopTest` checks the pause/resume path).
A test that blocks a shared thread on a latch (the Swing EDT, a fake native create/dispose, a
teardown thread) opens it in `@AfterTest`, not at the end of its body: see `gate()` in
`NativePlayerControllerTeardownTest`. One failure there left those threads blocked for the rest of
the class, which then hung until the watchdog halted it and lost half its results (2026-12-06).
A short timed wait (`await(2, SECONDS)`) must not include a test JVM's first Compose string read:
it took about 2.2 s on the Mac (2026-12-07), so a timeout callback that resolves a localized
message missed the wait on macOS only. Warm the strings in `@BeforeTest`
(`NativePlayerControllerTeardownTest.warmStringResources`), and resolve such messages off the EDT.
The class watchdog interrupts "Test worker" and its coroutine-debug names ("Test worker
@coroutine#1"), so a parked `runBlocking`/`runTest` fails with its stacks instead of halting the
JVM (`ForkWatchdogInterruptTest`). A halted JVM's class shows as "skipped" in the XML, and the
rest of its results are lost.

On the Linux build server (Xvfb, no desktop session) `xdg-desktop-portal` never starts, and every
Compose `getString` blocks in Skiko's native system-theme query, which goes over D-Bus to the
portal. Tests then time out or hang until the watchdog stops their JVM (2026-12-06: 10 unit tests
failed and 5 classes were halted, all passed again without D-Bus, and the UI job slowed to about
11 classes in 30 minutes). `desktop-ui-tests.init.gradle` therefore gives test JVMs no D-Bus on
Linux when neither `XDG_CURRENT_DESKTOP` nor `WAYLAND_DISPLAY` is set; a Linux desktop session keeps
its bus, macOS and CI are not affected. Override with `-Pnuvio.tests.dbus=on|off`.
A test of a macOS-only control skips elsewhere with `assumeTrue` on the same flag the app checks:
the YouTube/Native trailer chips exist only when `YouTubeEmbed.supported` (macOS), and
`TrailerPlayerSettingsUiTest` failed on the server looking for "YouTube" (NUVIO-BUG-56).
A test's mouse wheel step depends on the OS: `performMouseInput { scroll(n) }` moves 10 dp per
unit on macOS but `viewportHeight^(2/3)` px per unit on Linux (Compose's `LinuxGnomeConfig`, about
77 px in a 672 px grid). Five units stay near the top on the Mac and reach the end of a short
lazy list on Linux, where items scrolled off are disposed and their nodes are gone. Assert a
wheel scroll on the scroller's `SemanticsProperties.VerticalScrollAxisRange`, or on a node that
stays in view, not on the top of a lazy item that may scroll off
(`DesktopSettingsOverviewTest.editRemovesMovesAndResets` failed only on Linux, NUVIO-BUG-121).
A `desktopTest` run stopped by its task timeout (`-Pnuvio.tests.timeoutMin`, 40 min) writes no
report of its own: `desktopTestPartialReport` then rebuilds the HTML in
`build/reports/tests/desktopTest-partial` from the binary results.

Pitfalls that broke the suite (fixed 2026-12-04, `claude/fix-failing-ui-tests`):
- The app's own update check is off under the isolation flag (`AppUpdaterPlatform.isSupported`
  on desktop), and since NUVIO-BUG-150 (14 Dec 2026) off in every fork build:
  `forkPublishesSignedReleases` in `AppUpdaterPlatform.desktop.kt` drives `isSupported` and
  `AppFeaturePolicy.inAppUpdaterEnabled`, so Settings, ⌘K and the banner offer no check.
  Turn it on only with the fork's own signed releases in `releaseSource` and a checksum or
  signature check before install. `DesktopUpdaterOffTest` guards it. Before, a found GitHub release put an "Update available" banner over the window
  and moved every page down 68 dp, so layout asserts depended on the network
  (`Go3IntegrationTest`'s backdrop height).
- `runDesktopComposeUiTest(testTimeout = …)` doesn't lift the 60 s limit: its outer `runTest`
  uses kotlinx-coroutines-test's default, read once per JVM from
  `kotlinx.coroutines.test.default_timeout`. `desktop-ui-tests.init.gradle` sets it for every test
  JVM to 6 minutes (`-Pnuvio.uiTests.testTimeoutMin=N`), under the 10-minute class watchdog. Don't
  set it per class (a companion `init` lowers it again). Full-app flows draw every frame in
  software and took 40-320 s on the Linux server and a busy Mac, while Compose's own cold start is
  about 1 s (first test 1.3 s, later 30 ms): 13 classes failed at 1 minute (NUVIO-BUG-56,
  2026-12-07). Check: `RunTestTimeoutTest`.
- Write new desktop UI tests with `androidx.compose.ui.test.v2.runDesktopComposeUiTest`, not the
  deprecated v1 `androidx.compose.ui.test.runDesktopComposeUiTest`. v1 runs composition and
  effects on an `UnconfinedTestDispatcher`, so a `LaunchedEffect` starts or resumes inline,
  inside kotlinx's unconfined event loop. If that effect remeasures synchronously
  (`scrollToItem`, `forceRemeasure`) and the remeasure composes a `stringResource`,
  `pluralStringResource` or image that this JVM has not loaded yet, the load (Compose resources
  start it on `Dispatchers.Unconfined`) is queued behind the busy loop. `runResourceBlocking` then
  parks the EDT for ever (NUVIO-BUG-53: `DetailBoardPinnedTabsUiTest` hung 12 min after Your stats
  got a localized status line, 2026-12-06). v2 uses a `StandardTestDispatcher`, which dispatches
  like the app's Swing `MainUIDispatcher`, so the app never hits it. A hang parked in
  `ResourceAwaiter.await` under `LaunchedEffectImpl.onRemembered` or a `withFrameNanos` resume
  is this. Move the class to v2 rather than reordering app code. Reference:
  `DetailBoardPinnedTabsUiTest`.
- `performMouseInput { scroll(n) }` moves 10 dp per unit on macOS and 32 dp on Linux. A fixed number of
  wheel steps reached the row on Linux and stopped short on a Mac (2026-12-23). Scroll until the row is
  where you need it, then assert that it got there. Reference: `HomeBackPositionUiTest`.
- A `Flow.debounce` inside a `LaunchedEffect` waits in real time, not on `mainClock`: stepping
  the clock past it passed on a slow Mac and failed every time on a fast one (NUVIO-BUG-49,
  2026-12-04). Loop with a real-time deadline: `Thread.sleep(100)`, a 250 ms clock step and
  `waitForIdle()` until the expected state shows, then step on for the animation that follows.
  Reference: `ShellBackdropUiTest`'s cinematic test.
- Reach a Settings page through the rail, `settings_rail_<DesktopSettingsDestination>`. The rail
  and pages are lazy lists: scroll to a row that may be below the fold first
  (`performScrollToNode` on the rail's scrollable node or on `settings_page_list`), as
  `Go3IntegrationTest` does. Old category names (Media, Playback, Layout) no longer exist.
- Redesigned Details shows the overview twice (board and Details tab): match it with
  `onAllNodesWithText(…).onFirst()`.
- A date-driven test must not depend on today's month: test the edge with a fixed date
  (`AgendaToolbarUiTest.titleKeepsItsWidthAcrossAYearChange`).

These integration tests skip without the isolation flag supplied by that script;
a skipped run does not verify the navigation regression. Do not use a real user
profile as a full-app test fixture.

If packaging was explicitly requested, remove task-created temporary QA `.app`
bundles, intermediate copies and superseded review builds before handoff. Keep
the requested review app, verification results and small reusable test fixtures.
Check temporary apps are no longer running; never clean the installed application
or unrelated builds.

At handoff, report the behavior changed, tests run, and any visual or hardware
checks that remain unverified. Follow `AGENTS.md`'s automatic documentation
maintenance rule: capture newly confirmed reusable failures in the appropriate
reference as part of the fix, and mention the documentation update in the handoff.
