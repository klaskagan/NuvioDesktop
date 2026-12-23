# Go3 desktop integration and development checks (macOS)

The built-in Go3 catalogue and playback flow is implemented in Nuvio Desktop.
The obsolete opt-in smoke window and its auto-play launch script were removed;
normal Search and Watch flows are the app entry points. The hosted-addon proposal
was dropped by user choice. No cloud service or addon is used.

Playback opens the official Go3 player in a separate Castlabs Electron window
because the native player cannot handle Go3 Widevine. The runtime is a local
prerequisite and is not committed or packaged. Production signing and
redistribution have not been validated. The helper delegates manifests, license
exchange, and playback to Go3; it does not copy Chrome data, capture license
bodies, extract keys, bypass DRM, or disable output protection.

The user-approved Go3 browser session persists only in the private local
`~/Library/Application Support/Nuvio/Go3` directory (or an explicit
`NUVIO_GO3_SESSION_DIR`). It is not part of Nuvio account synchronization.
Sanitized evidence is written to a private temporary directory; no account tokens,
cookies, signed playback URLs or license bodies are included in the repository.

Metadata and helper checks:

```sh
node --test scripts/go3-live-probe/*.test.cjs
./gradlew -I scripts/desktop-ui-tests.init.gradle :composeApp:desktopTest --tests 'com.nuvio.app.Go3IntegrationTest' --offline
```

Confirmed public discovery on 2026-10-29: the official live-sports section returned
`Go3 · ATP 500 Vienna. Singles R2 Spa. 29 · 14:30 TIESIOGIAI`, channel `10267383`.
The initial broad sports/tennis-page collector missed the lazy-loaded shelf.
The regression rule is to read the official live-sports section and wait for
programme labels, not count footer links as catalogue readiness.

## Verified live outcome — 2026-10-29

**Automatic discovery: passed. Live playback: passed in the Nuvio-managed
separate player window.** The user confirmed the Vienna entry played before
closing the window. Nuvio discovered 48 entries and automatically selected channel
10267383; the supplied URL was not inserted into the results.

After Vienna was selected again during manual channel testing, sanitized
diagnostics recorded DASH HTTP 200 and two Widevine HTTP 200 completions.
Eight video samples over 35 seconds advanced from 1901 to 1936 seconds;
resolution adapted from 1024×576 to 1920×1080, with MediaKeys attached,
readyState 4, paused false and media error 0. These samples precede the next
channel selection, so they belong to Vienna rather than the other tested channels.
No protected frames were captured.

The dedicated session directory is private (0700) and persists locally with user
permission. Reuse after a fresh application launch, session expiry, live seeking,
pause/resume and license renewal were not verified in this live test. A long
idle window lifetime does not count as continuous playback. Go3 can request
sign-in again or enforce its device/subscription limits.

This proves the requested minimal discovery-to-live-playback path on this Mac.
Embedding in the main Compose window, native mpv support, production runtime
distribution, addon-only delivery and Android TV remain outside this result.

## Built-in integration (supersedes the hosted-addon proposal)

The user chose built-in Go3 catalogues rather than a hosted addon. Nothing has
been published to GitHub or Cloudflare. The separate `../go3-feasibility/inactive-addon-prototype` skeleton is
inactive and is not used by the desktop application.

Normal macOS MainKt startup registers ten built-in sources under Search → Discover
→ Sport. These match NuvioTV's Go3 Live Events, Premier League, Champions League,
Europa League, Conference League, La Liga, Bundesliga, Ligue 1, Serie A and FA Cup.
No addon or account configuration is needed for listings. Cards use landscape
artwork and availability labels. The detail screen refreshes the exact programme
before enabling Watch for a live event or an available replay.

Settings → Content & Discovery → Go3 opens official sign-in and offers a confirmed
local session reset. UI status describes local actions, not a verified account
entitlement. Go3 itself checks entitlement and expiration during playback.

Configuration for development:

- `NUVIO_GO3_ELECTRON`: absolute Castlabs Electron executable path.
- `NUVIO_GO3_HELPER`: absolute path to this repository's `scripts/go3-live-probe`.
- `NUVIO_GO3_SESSION_DIR`: private persistent browser-data folder. The explicitly
  approved investigation profile is reused when present; otherwise desktop uses
  `~/Library/Application Support/Nuvio/Go3`. No Chrome profile is copied.

The desktop app reads the same credential-free public metadata endpoints as
NuvioTV. The live section is 7998051, and competition listings use the bounded,
paginated programme catalog endpoint. Both admit programme identities only.
Listings cache for two minutes and preserve available artwork and stale cards
after a failed refresh. A replay requires a recording ID and an active catch-up
window. Keep the channel and programme IDs from the API route. At browser
dispatch, remove only the leading `/lt` locale segment. Go3's site renders its
404 view for the localized canonical URLs even when navigation succeeds.
`events.test.cjs` checks that normalization preserves the programme and URL
restrictions. Verify the rendered match page in Electron when changing routing.
Go3 still decides playback entitlement in the existing DRM runtime.

`Go3PublicCatalogTest` checks the source IDs, metadata boundary, pagination,
artwork and replay eligibility without using an account. Browser catalogue scripts
remain available for the historical helper probes.

Development checks:

```
node --test scripts/go3-live-probe/events.test.cjs
NUVIO_GO3_ELECTRON=/absolute/path/to/Electron \
NUVIO_GO3_SESSION_DIR=/private/profile \
node scripts/go3-live-probe/service-check.cjs
./gradlew -I scripts/desktop-ui-tests.init.gradle :composeApp:desktopTest --tests 'com.nuvio.app.Go3IntegrationTest' --offline
```

Node 22+ is required for the test runner/runtime installer. Runtime deployment is
still a local development prerequisite; this change does not bundle Castlabs or
establish production signing/distribution. Screen sharing may black out protected
video. Keep capture protection intact.

The verified vendor runtime was cloned to the durable, ignored local directory
`../go3-feasibility/runtime/Electron.app`; its executable was compared byte-for-byte
with the tested vendor executable. Normal development startup uses that location
by default, so the working integration does not depend on `/private/tmp` surviving.
It remains a local prerequisite, not a redistributed Nuvio package.

Interactive protected-playback check (opt-in, isolated Nuvio state): set
`NUVIO_GO3_MANUAL_CHECK=1`, the three runtime/helper/session environment variables,
and run the same isolated test command with
`--tests 'com.nuvio.app.Go3LocalAcceptanceTest'`. It uses real public metadata,
captures the catalogue before playback, opens the first live programme through
its actual detail-screen action, and holds the player for a 15-minute check.
Picture/audio must be confirmed directly by the user; the test does not capture
protected frames or treat dispatch alone as visual playback success.


## Current integration verification result

The user confirmed picture/audio with **no repeated sign-in after a fresh process
launch**, then confirmed pause/resume and seeking worked. Official Go3 playback
returned DASH 200 and two Widevine 200 completions, attached MediaKeys, adapted
to 1920×1080 and reported media error 0. The user explicitly stopped the long
playback test and requested no further video testing; do not report a completed
15-minute test or verified renewal. The development player was stopped accordingly.

The real development UI displayed Sport → Go3 Live Events with landscape artwork,
required programme titles and LIVE badges. A Go3 placeholder is used for missing
artwork. The public catalogue screenshot is at
`composeApp/build/reports/go3/discover.png`; it was captured before player launch.
No protected frame was captured. Session/reset Settings tests use a mock callback
and isolated Nuvio storage; they do not sign out the real Go3 profile.

Detailed sanitized result: `../go3-feasibility/implementation-result.json`. Normal
development launch from NuvioDesktop is `./gradlew :composeApp:run --offline`.
This launches the regular development application; the installed app was not
replaced. Existing Nuvio account/addon state was not changed by validation.

Final non-video validation passed: 3 isolated integration tests, 0 failures and
0 skips, including Go3 Settings navigation, sign-in dispatch and cancellation
of session reset. Node metadata and routing checks passed; desktop compilation
and `git diff --check` passed. Task playback processes were verified stopped.


### MainKt review launch

The normal `./gradlew :composeApp:run` application was launched and left running
for user review. Gradle sets `user.dir` to `composeApp`; the helper resolver now
supports both that directory and the repository root. Both resolve to the same
canonical helper and durable runtime. Tests with explicit helper environment
variables did not expose the original working-directory issue. Preserve this
check when changing the launcher. Repository guidance now requires launching and
leaving MainKt open after visible changes, rather than handing off after tests.


## Review fixes

- Details now have an explicit stationary Back control, clipped/bounded artwork
  and scrollable content. The playback-window explanation was removed.
- Availability filters derive from the loaded catalogue; an absent Live category
  is omitted. Filters use cached snapshots synchronously without another browser
  request, including after cache expiry. Empty Go3 results no longer inherit
  pending-addon loading skeletons. The default label is All events.
- Metadata no longer waits a fixed six seconds or waits on CDM startup. The hidden
  metadata viewport covers more cards, and the collector advances the observed
  Go3 carousel next controls, preserving artwork already collected. Ordinary
  scrollIntoView alone did not materialize all posters because the carousel uses
  transforms/is-visible state. Measured collection: live 8/8 posters in 2.1 s;
  Premier League 20/20 posters in 3.4 s (startup/navigation can add latency).
- Player windows maximize before loading the selected watch page. Playback uses
  Electron's supported no-user-gesture-required autoplay policy. A narrowly
  scoped handler acknowledges only the known Lithuanian false autoplay notice
  via its normal OK button after a DRM video has started. Genuine playback,
  account and entitlement errors are not hidden. No output protection changes.
- Four focused isolated desktop tests passed, including bounded artwork, visible
  back navigation, removed explanation, immediate cached filters and omission of
  absent Live options. Five Node metadata/notice tests passed.

Autoplay policy reference: https://www.electronjs.org/docs/latest/api/structures/web-preferences
Player warning handling still needs normal user review against the live Go3 UI;
no new prolonged playback test was performed.


## Latest UI/reference correction

This supersedes the earlier capped-poster layout: Go3 details now reuse the actual
`DesktopDetailBackdrop`, `DetailActionButtons`, circular `NuvioBackButton` and
fullscreen action from desktop details. The artwork fills the viewport with the
same shared gradients. Native header ownership is scoped for the back control,
not replaced with a generic text arrow. AGENTS, UI consistency and the project
skill now require actual shared-component reuse and name the reference.

The catalogue status row and persistent refresh button were removed. Go3 data is
revalidated on returning to an active Go3 catalogue and every two minutes while
that catalogue remains active. Existing cards stay visible during revalidation;
standard error recovery remains available. Filters remain immediate/local.

The helper uses macOS accessory activation and is named Go3; its Dock entry stays
hidden even while its player is available. This avoids the need for a replacement
Dock icon. The vendor runtime bundle/signature is untouched. Player windows are
constructed hidden at the target display's work-area bounds and are shown after
loading. There is no visible maximize call/animation. Runtime verification reported
Dock visible=false, name=Go3, player hidden=true, player display-sized=true.

An explicit Watch request enables a bounded helper that clicks Go3's own visible
Watch control. The actual signed-in button/label were inspected; a no-click dry
run selected exactly one control. Login inputs, purchase/plan controls, disabled
and ambiguous actions are excluded. The helper does not copy credentials, remove
DRM or click subscription purchases. Actual streaming was not retested.

Four isolated UI tests passed (viewport backdrop, 48 dp Back, navigation, cached
filters and Settings). Seven Node tests passed for metadata and protected helper
guards. Catalogue check retained 20/20 EPL posters.

macOS helper policy reference: https://www.electronjs.org/docs/latest/api/app#appsetactivationpolicypolicy-macos

Latest Discover refinements: catalogue dropdown options whose catalogue/provider
name contains Go3 (case-insensitive) are stably pinned first, including future
catalogues. Go3 loading skeletons use 16:9. Watch snapshots Nuvio's fullscreen
state and sends it to the helper, which applies the same fullscreen state before
presenting playback. Four focused isolated UI tests and compilation passed.


## Packaged macOS launcher

Release builds carry the source-only Go3 helper in the Compose application
resources (`go3/`). The launcher resolves that directory through
`compose.application.resources.dir` before considering development checkout paths.
A Finder launch must work with an unrelated working directory; MainKt alone is
not a regression check for this path. MainKt also stages the helper in its build
resources, so the checkout runtime fallback uses the Gradle working directory
to find the source checkout independently. This lets an isolated MainKt profile
launch Go3 even when its temporary home has no vendor runtime.
A review launch from a worktree (`.claude/worktrees/<task>`) sits deeper than the
checkout, so the runtime and the approved `go3-feasibility/local-session` are also
looked for in every folder above the working directory. Before that, a worktree
launch found no runtime, Go3 stayed off and the My lists Go3 row never appeared
(2 Dec 2026). `Go3RuntimePathsTest` covers all four layouts.

The existing vendor browser remains a local prerequisite at
`~/Library/Application Support/Nuvio/Go3Runtime/Electron.app`; it is not included
in the distributed bundle. Explicit runtime/helper environment overrides remain
available. Packaged sessions persist in
`~/Library/Application Support/Nuvio/Go3`, independently of the app version and
working directory. Reset clears only that session; sign-in presents the official
window before navigation completes. Neither reset nor sign-in installs a runtime.

The release-only failure was caused by resolving both helper and runtime from
the development checkout. Packaging now includes only the allowlisted helper
source files, never profiles, credentials, browser binaries or diagnostic data.

Verification for the packaged-launch fix: two launcher path regression tests and
all eight Node helper tests passed. `createDistributable` succeeded; its app
resources contain the seven allowlisted helper files. A source-mode Java probe
loaded the actual packaged classes with the packaged resources property from
`/private/tmp`, dispatched sign-in successfully and observed sanitized helper
startup/Widevine-ready evidence. This verifies packaged launcher startup, not a
completed account login or protected playback. MainKt was also launched for review.

The user confirmed Go3 works after installing the corrected release app. The
installed bundle was verified against the build; the prior app was retained as
a local rollback backup. Browser profiles and runtime remain outside Git.

## Films and series in the Sources sheet (2026-12-02)

Go3 films and series appear as a "Go3" group in the Sources sheet and in the
player's source list, beside the media servers (`Go3Streams`, appended by
`ServerStreams.sources`). Picking the row opens the title in the Go3 window
through the existing `openExternalStreamUrl` path. Autoplay never starts it,
because external sources are not auto-playable.

- **Catalogue:** `Go3VodCatalog` reads the public `products/vods` list
  (`type[]=VOD&type[]=SERIAL`, 500 per page, about 5,000 titles), cached for 12
  hours. Seasons and episodes come from `products/vods/serials/{id}/seasons` and
  `.../seasons/{sid}/episodes`. Film details (`products/vods/{id}`) add audio,
  subtitles and HD/4K. No account data is sent with any of these calls.
- **Matching:** `Go3TitleMatcher` compares Nuvio's name with Go3's original and
  local titles (case, accents, punctuation, "&", a leading "The" and a trailing
  "(2024)" ignored). A film's year must agree within one year, because remakes
  share names. A series gets two years, or none when it is the only match.
  Runtime breaks a tie. Go3 gives no IMDb or TMDB IDs.
- **Plan:** the helper's `entitlements` command opens go3.lt in a hidden, muted
  window of the signed-in session and reads `subscribers/products/available/till`
  through the debugger. That list holds the IDs of every product the account can
  play: bundles, films, series, seasons and episodes. Only the numeric IDs reach
  Nuvio, over stdout (never the evidence log). They are cached in memory for six
  hours and forgotten on sign-in or sign-out. A title or episode whose ID is not
  in the list is not offered. Titles Go3 marks `payable: false` are free.
  When the list can't be read (signed out), the row is offered with a note to
  sign in.
- **Watch links:** `/watch/<slug>,vod-<id>` for a film and
  `/watch/<slug>,episode-<id>` for an episode. Both `Go3Playback.isWatchUrl` and
  the helper's `officialPage` accept them.
- **Availability:** the group is installed only on macOS when the Go3 runtime
  is found. From a worktree the runtime and approved session are not found by
  their relative paths: set `NUVIO_GO3_ELECTRON` and `NUVIO_GO3_SESSION_DIR`.

Spike evidence (2026-12-02, the user's signed-in session): 127,561 owned IDs,
read in about 5 seconds. A Filmai film and series, a season and an episode were
in the list. HBO Max titles and the HBO Max bundle were not, and their pages
showed no Watch button.

Checks:

```sh
node --test scripts/go3-live-probe/events.test.cjs
./gradlew -I scripts/desktop-ui-tests.init.gradle :composeApp:desktopTest --tests 'com.nuvio.app.features.go3.*' --tests 'com.nuvio.app.Go3IntegrationTest'
```

### Lineups and playback checks (2026-12-02)

- The Lineups button is injected only on sport pages (a live channel or programme,
  `showsLineups` in `events.cjs`), never on `vod-` films or `episode-` pages.
- Each video sample in the evidence log names the page element over the video's
  centre (`covering`, tag and class names only). Go3's normal controls layer is
  `div.c-player__overlay`. Use it when a title plays but the window shows black.
- Go3 allows one browser session per account at a time in practice: signing in
  anywhere else (a second test browser) signs the Go3 window out, and its
  requests then fail with 403. Never run two Go3 sessions during a check.

- While the Go3 window is on screen the helper is a regular macOS app with a Dock
  icon (`dock-icon.png`, the Nuvio icon with a Go3 badge) and is in the Cmd-Tab
  switcher. When the window closes or hides it goes back to a background
  accessory. Hidden catalogue and sign-in check windows never show it.

- Back in Go3's player, in a window Nuvio opened with Watch, returns to Nuvio: the
  helper stops the video, hides the window and gives focus back (`leavesPlayer` in
  `events.cjs`). Sign-in and account pages and windows opened by Sign in are excluded.

- Films and series text (titles, genres) follows Nuvio's language: `Go3Language` maps
  Russian → RU, Lithuanian (via Device language on a Lithuanian Mac) → LT, everything
  else → EN, and the title list reloads when it changes. Go3 Lithuania only: Latvia
  (go3.lv, OM_LV) and Estonia (go3.ee, OM_EE) are an Idea row in Nuvio Work. The sport
  catalogue stays Lithuanian, since Lineups and match parsing read its Lithuanian titles.

### FairPlay in WebKit: tested, not usable (2026-12-02)

The signed-in playlist offers WIDEVINE, PLAYREADY and FAIRPLAY (an HLS source
with a certificate on static3.go3.tv). A WKWebView in an ordinary macOS app is
granted `com.apple.fps` by WebKit. But Go3's web player, run in that WKWebView
with a Safari user agent, only probes Widevine-style configurations (`cenc`,
`HW_SECURE_ALL`/`SW_SECURE_CRYPTO`). When the FairPlay HLS stream raises
`webkitneedkey`, it never creates a key session, fetches the certificate or
requests a licence, and the video fails with decode error 3 (shown as
`player.errors.audioRendererError`). Go3's player recognises real Safari only.
Making it work would need spoofing Safari to Go3's player or our own FairPlay
client against Go3's licence server: both are unofficial use of Go3's service,
so the Castlabs window stays the playback route. Nuvio's own player (mpv) can't
play Go3 at all: Widevine is available only to licensed browsers, and anything
else would mean circumventing DRM.

## Helper lifecycle lessons (2 Dec)

- The helper runs from `~/Library/Application Support/Nuvio/Go3Runtime/Go3.app`, an APFS clone of
  the runtime with only the Info.plist name set to Go3 (`Go3RuntimePaths.namedRuntime`), so the menu
  bar and Dock say Go3. `app.setName` alone does not change them. The bundle is unsigned and the
  VMP signature lives in the framework, so the clone keeps Widevine working.
- Only Go3's own "signed out" reply (`error: "signin"` → `Go3SignedOut`) may clear the remembered
  sign-in. A plan check that merely fails (helper starting, busy, a stale helper holding the
  session) leaves it as it is, or one failure hides the Go3 row from every later launch.
  Regression: `Go3BrowseTest.onlyGo3SayingNoOneIsSignedInSignsNuvioOut`.
- The helper quits quietly when Nuvio's end of the pipe closes (`process.stdout` error handler);
  without it a status line after Nuvio quit showed an "EPIPE" JavaScript error dialog.
- Back to Nuvio closes the player window (`destroy`), it doesn't hide it: a hide right after
  leaving full screen is ignored by macOS and left a blank window. The helper then reports
  `returned` and Nuvio asks to come to the front.
- Go3 moves away from some watch links on its own right after loading; navigation in the first
  5 s after a watch is a redirect, not Back. A series has no watch link of its own
  (`watch/…,vod-<series id>` is Go3's error page): an unmatched series opens its first episode
  (`Go3VodCatalog.firstEpisodeUrl`).
- A signed-in Go3 counts as a playback source in `ServerStreams.canServe`, so Play opens Sources
  instead of "Playback isn't available" when no stream addon is installed.

## Sport badges (2 Dec)

The Sport tab leads with two round badge rows, both Go3's own: Competitions is the
"Related competitions" row of `products/sections/v2/category_detail_sport?categoryId=4699682`
(football, the list Go3's site shows), and Sports categories is the `ONE_LINE_ROUND` row of
`products/sections/sports`. Use these category ids, not the older ones in `Go3CatalogSource`
(LaLiga 8272112, Serie A 7495922, Bundesliga 7934060, Ligue 1 7498236): those are mostly
re-broadcasts and their badges (`/images/epg_…`) answer HTTP 500. A badge shows only when
`products/lives/programmes/catalog?categoryId[]=` lists programmes, and opens a page grouped
as on Go3's site: Live now, Upcoming (soonest first), Catch-up (newest first). Past programmes
without a recording are left out. Both rows are always service-style landscape cards
(`Go3BadgeRow`), whatever the row style; their ⋯ offers Reorder and Hide only. Go3's
competition badges are shaded circles baked into the image, so the card is filled with the
colour sampled inside the badge's edge and the edge fades out (radial DstIn mask). Sports use
Nuvio's own cards (`sportArt`: an icon on a colour gradient per Go3 sport id), not Go3's black icons.
Regression check: `Go3BrowseTest.sportShowsBadgesWithProgrammesAndABadgeListsLiveThenSoonestUpcomingThenReplays`.

## Event page (3 Dec)

`Go3EventScreen` is Details' board: `DetailBoard` with only the featured tile (`DetailFeatureTile`),
under the merged top bar like `PersonBoard`. The title block is a `BoardKicker`
("Go3 · competition · Live now / Upcoming / Catch-up"), the match, the schedule and `BoardPlayButton`
(its `disabledLabel` keeps "Upcoming on Go3" and "Checking Go3…" instead of "Unavailable").
`go3SplitTitle` splits "Basketball: NCAA. Duke - Florida" into the kicker's competition and the match.
The refresh keeps the listed (Nuvio-language) title, as Go3's programme call may answer in Lithuanian.
`Go3IntegrationTest` asserts the board; its later Settings steps still look for the old "Media" page.
Motion: the page is opaque and moves like Person and a service page, its `ShellBackdrop` on
`navTransitionLayer(Background, Above)` and the board on `(Content, Above)`. A see-through page let the
grid show under the board while navigation ran. The Watch pill is one `BoardPlayButton` with
`animateContentSize`, not a crossfade of two pills. A badge page's loading skeleton is landscape
like its cards, and `go3Status(skeleton = false)` stops a second, portrait skeleton under it.
