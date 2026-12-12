# More like this at the end (movies and a show's latest episode)

Settings → Playback → Player interface → **More Like This at the End** (desktop Settings:
"More like this at the end", sentence case like that page; formerly Movie
Recommendations; the string keys and the saved `movie_recommendations_enabled` preference are unchanged)
is on by default for each profile. It covers movies and the latest available episode of a show.

**Shows (12 Dec 2026, user decision):** the shelf appears only when the playing episode has no
next aired episode: `PlayerNextEpisodeRules.resolveNextEpisode` returns null (series finale) or
the next one fails `hasEpisodeAired` (caught up on a running show). Whenever an aired next
episode exists (including a Shuffle pick, `nextEpisodeInfo.hasAired`), Up next owns the ending
and there is no shelf. With an unaired next episode the "Airs …" Up next card yields to the
shelf and returns when the shelf is folded down. The rule is `MovieRecommendationRules.isLastAiredEpisode`,
read through `PlayerScreenRuntime.endRecommendationType` ("movie", "series" or null). Suggestions
are the show's own More like this from the same `UnwatchedRecommendations` pool with series as
the candidate type; shows whose every episode is watched (`fullyWatchedSeriesKeys`) are dropped.
Opening one goes to its Details, as for movies.

The native desktop player slides a **More Like This** strip with a smoked glass background over
the bottom of the full-size video and raises the existing playback controls
above it. The strip holds up to 20 titles in one row of portrait posters
in provider order. With Trakt connected, playback reads the available pages
of related movies in Trakt's order before selecting up to 20 unwatched titles.
The lookup keeps earlier pages if a later page fails and stops at the reported
last page or when a page is empty or repeats. If fewer than 20 qualify,
playback appends pages from TMDB's recommendations for that specific movie.
The same watched filter applies to both sources, including TMDB IDs from
Trakt's watched history. Disconnected profiles use the
existing metadata recommendations. The player excludes the current movie and
deduplicates using available provider IDs. A short list is shown as returned
after filtering.
Poster titles are available to assistive technology and on hover.
Scroll with the trackpad, mouse wheel, chevrons, or arrow keys.
Selecting a poster saves progress, releases playback, and opens Details.

The strip stays open while browsing. On desktop it never closes: it **folds down** to its header
strip ("More like this" and a ˅/˄ chevron, 12 Dec 2026, user decision), so the user can always
get it back:

- It folds by itself when a post-credits scene starts (a marked post-credits segment, or a tail of
  more than 5 s after the last outro, the cases where Skip reads "Skip to post credits":
  `PlayerNextEpisodeRules.postCreditsSceneStartMs`, `MovieRecommendationRules.isInPostCreditsScene`),
  so the scene plays clear.
- The chevron, Escape and a click on the video fold it, the chevron or a click on the folded strip
  opens it. The user's choice holds until the next change.
- It opens fully again when the file ends. Seeking back before the trigger or a new playback
  session starts it open.
- Folded, the strip lifts the timeline and Skip by its own height and fades with the controls
  while they are hidden, and the "Airs …" Up next card comes back above it.
  The title block stays hidden under it, so Skip moves left without the lift that clears that
  block (`syncSkipPromptPlacement` skips a hidden block, which measures at the top of the page and
  sent Skip to the top-left corner).

Kotlin owns the state (`movieRecommendationsCollapsed`, session-qualified, `syncMovieRecommendationCollapse`
reacts only to entering the post-credits scene and to the end of the file), the page sends
`collapseMovieRecommendations:<session>` with 1 or 0 and shows its choice at once until the state
agrees. Playback keeps running throughout. Reduced motion disables the slide. The Compose shelf on
other platforms still closes with Close (`dismissMovieRecommendations`).

Empty/watched-only results, disabled settings, an episode with an aired next episode, and missing
navigation do not show a card. Controls are rendered by the existing native HTML
overlay, not a second Compose control surface. Session-qualified recommendation
actions reject stale events after a playback change.

## Timing source

Settings → Playback → Player interface → **Recommendation Timing** offers **IntroDB API**
(default) or **Final 4 minutes**. API mode reuses the existing IntroDB movie
response models and IMDb/TMDB/anime ID resolver. It reads end credits from
`https://api.introdb.app/segments?imdb_id=…&is_movie=true`, then tries
`https://api.theintrodb.org/v4/media?imdb_id=…&duration_ms=…` if the primary fails,
times out, or has no valid credits for the playing duration. No read API key is
required. The backup adapter handles millisecond arrays and open-ended credits.

For an episode, IntroDB timing makes no extra request: it reuses the episode's outro skip
segment the player already has (`MovieRecommendationRules.episodeCreditsStartMs`, the earliest
`outro`/`ed`/`mixed-ed` start), and falls back to the final four minutes without one.

The strip appears five seconds after the first valid credits timestamp. The last-30-seconds and playback-ended milestones preserve dismissal for
the current ending. With no usable data, API mode falls back to the original four
minutes. Explicit four-minute mode does not request credit timestamps. Lookup is
independent of Skip Intro and auto-skip settings, bounded by timeouts, cached per
movie/duration, and cancelled when playback or timing mode changes. A pending
lookup does not flash the four-minute card before authoritative timing arrives.
The timing choice is profile-scoped and included in settings sync/transfer.

The pool comes from `UnwatchedRecommendations.load` (`features/details/UnwatchedRecommendations.kt`),
which Details' More like this "Unwatched only" also uses, for series as well as films. Change the
paging-and-fill there, not in either caller.

The shared primary decoder accepts a request function, allowing recommendations
(and the backup) to reuse `createApiHttpClient` with cancellable five-second
requests and bounded response bodies. Do not substitute the desktop addon HTTP
helper here: its blocking reads can outlive a coroutine timeout and delay backup
lookup. `MovieCreditsHttpTest` checks prompt cancellation against a local server.
The shared decoder uses a nullable request callback and makes the default HTTP
call directly inside its suspend body. Default suspend lambdas and references
calling the platform `expect` function triggered Kotlin's `AddContinuationLowering`
assertion during desktop compilation. Keep the default callback null; compiling
the desktop target is the regression check.

Provider formats: [IntroDB API](https://introdb.app/docs/api),
[TheIntroDB](https://theintrodb.github.io/theintrodb-npm/getting-started.html).

## Verification

Run focused Kotlin tests with the isolated desktop test init script:

```sh
./gradlew -I scripts/desktop-ui-tests.init.gradle :composeApp:desktopTest \
  --tests 'com.nuvio.app.features.player.MovieRecommendationRulesTest' \
  --tests 'com.nuvio.app.features.player.MovieRecommendationSettingsTest' \
  --tests 'com.nuvio.app.features.player.MovieRecommendationTimingUiTest' \
  --tests 'com.nuvio.app.features.player.MovieCreditsHttpTest' \
  --tests 'com.nuvio.app.features.player.skip.MovieEndCreditsLookupTest' \
  --tests 'com.nuvio.app.features.player.desktop.NativePlayerControlsJsonTest'
```

The browser regression fixture is `scripts/test-movie-recommendation-controls.cjs`;
run it with Node and Playwright available through `NODE_PATH`. It checks actual
HTML buttons, all 20 posters, scrolling, focus, timeline placement, folding,
PiP suppression, and resizing.

`MovieRecommendationsLiveTest` additionally exercises the native macOS player
when `NUVIO_PLAYER_LIVE_TEST=1`. Supply a local short movie at
`composeApp/build/qa/movie-recommendations.mp4` (the test JVM runs in composeApp).
It requires a GUI session and screen/input automation permission. It saves a
native screenshot under the same QA directory and verifies the recommendation
callback runs after player release. Never run native fixtures against a real profile.
