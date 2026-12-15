---
name: nuvio-review-launch
description: Routine for launching the NuvioDesktop app for the user's review after a visible desktop change (feature, fix, redesign step), before handing off, and for relaunching it when the user asks ("relaunch", "restart the app", "open it again"). Stops only this session's own review app, launches MainKt detached under the shared build lock with a task label and start screen, confirms the process and log, and leaves the window open. Not for packaging an .app or DMG.
---

# Launching Nuvio for review

AGENTS.md requires the real MainKt app, left open, after every desktop feature or visible fix.
Tests, screenshots and probe windows do not replace it. Skip it only when the user opts out
or a concrete build blocker stops it, and name the blocker in the handoff.

**macOS only: the main Mac.** Check `uname -s` first. Anything but `Darwin` (the Linux build
server `macbook-server` has no screen, osascript or computer-use) means no launch: finish and
commit the branch, then say in the handoff that it needs a review launch on the main Mac. That
is the concrete blocker. Don't try Xvfb or a probe window instead.

**No app change, no launch.** When no app code or resources changed (agent docs, skills,
`.claude/` hooks and settings, CI workflows, or `scripts/` and docs the app build does not use),
run no build and no review launch. Still work in the worktree, and say "no app change, no review
launch" in the handoff.

## 1. Before launching

- Work in this session's own app worktree (`.claude/worktrees/<name>`), never in the main
  checkout. Each feature is its own app worktree session.
- `ls local.properties` in the worktree. The SessionStart hook copies it in. If it is missing,
  copy it from the main checkout, never print or commit it.
- Finish every build and test for this checkout first. A Gradle task that rewrites the jar under
  a running app breaks it (`ZipFile invalid LOC header`, `NoClassDefFoundError`).
- Pick the names:
  - `<task>`: a short label, for example `Review launch skill`. The Dock and window show "Nuvio · <task>".
  - `<slug>`: the same in lower case with dashes, for the log file.
  - `<screen>`: the changed screen. `settings/<page>` (a page name or its end, `subtitles`),
    `home/<for-you|movies|shows|my-lists>`, `search/<text>`, `details/<movie|series>/<id>`
    (`details/movie/tt0111161`), `service/<slug>` (a streaming service page, `service/netflix`),
    a tab name (`favorites`, `library`, `calendar`, `downloads`)
    or any `nuvio://` link. `DevStartScreen.kt` (`features/palette`) has the full list. Leave it
    out only when the change is on Home's For you tab.
  - Whenever the review involves playing video (player, Continue Watching, watched state, Up next,
    scrobbling), add `-Pnuvio.desktop.profile=Test`. Review apps share the real profile storage,
    and playback scrobbles to every tracker connected on the active profile. The Test profile has
    only MDBList connected, so the everyday profile's Trakt, WeTrakr and Nuvio Continue Watching stay
    untouched. The run does not save Test as the last profile. If the log shows
    `DevStartProfile: No profile "Test"` or a PIN warning, the app fell back to the normal profile:
    stop it before playing anything and tell the user.
  - For a translation check add `-Pnuvio.desktop.language=ru` (or `lt`): the run shows that
    language without saving it, so the user's own language setting stays as it is.
  - To keep the review away from the user's data, add `-Pnuvio.desktop.dataDir=<scratchpad>/nuvio-data`
    (`~` and paths relative to the repository work). The app then starts with an empty data folder
    there (a new or empty folder, or one used this way before). Without it the review app shares the
    installed app's data folder. A store save writes only the keys that copy changed, so both copies
    keep each other's saves once the installed app is a build with that change (NUVIO-BUG-136).

## 2. Stop only your own previous app

Every Nuvio dev app is the same `com.nuvio.app.MainKt` java process. Yours is the one whose
classpath is in this worktree:

```sh
pgrep -f "worktrees/<name>/.*com.nuvio.app.MainKt"
```

Kill only those pids (`kill <pid>`), then check they are gone. Never `pkill -f MainKt`, and never
touch a window with another session's devName or worktree path. Never stop Gradle daemons.

## 3. Launch detached

From the worktree root, in one Bash call:

```sh
nohup scripts/gradle-locked.sh :composeApp:run -Pnuvio.desktop.devName="<task>" -Pnuvio.desktop.start=<screen> > <scratchpad>/review-<slug>.log 2>&1 < /dev/null &
echo $! > <scratchpad>/review-<slug>.pid
disown
```

- `gradle-locked.sh` compiles under the shared lock (`:composeApp:compileKotlinDesktop`), then
  starts `:run` without it, so the open window never blocks other sessions' builds. Never wrap
  `:run` in `lockf` yourself. Raw `./gradlew` is refused by the project hook.
- `nohup … &` with `disown`, not the Bash tool's `run_in_background`: the app must survive the
  turn ending or being interrupted.
- Quote the devName when it has spaces. Quote the start screen too if it does (`search/the bear`).

## 4. Confirm it started

Wait without a foreground `sleep`: run this loop with `run_in_background` (or Monitor), and you
are woken when it ends.

```sh
L=<scratchpad>/review-<slug>.log
W=$(cat <scratchpad>/review-<slug>.pid)
for i in $(seq 180)
do
  pgrep -f "worktrees/<name>/.*com.nuvio.app.MainKt" && exit 0
  kill -0 "$W" 2>/dev/null || break
  sleep 5
done
tail -40 "$L"
exit 1
```

- Exit 0: the app is up. Read the pid with
  `ps -o pid=,command= -p <pid>` and check it shows `-Dnuvio.desktop.devName=<task>`.
- Exit 1: read the log. `BUILD FAILED` or `e: ` lines are compile errors to fix. `gradle-locked:`
  lines naming a lock holder (exit 75) mean another session's build or `run` holds the lock:
  report that holder to the user instead of retrying in a loop.
- Grep the log for `Exception` once the window is up. The start screen shows a toast when its
  spec names nothing.

## 5. Looking at it yourself

- Computer use only when the session allows it. Background `app_*` clicks do not reach MainKt,
  so it needs full-screen control.
- Every dev app is `net.java.openjdk.java`. Front yours by pid before any click:
  `osascript -e 'tell application "System Events" to set frontmost of (first process whose unix id is <pid>) to true'`.
  Never click another session's window.
- Release full-screen control before a build or relaunch, and ask before taking it again. If the
  user granted computer use for the session, keep it instead (each new request pops a dialog).
- Never send Esc through computer use, not even to close a popup: focus may have left Nuvio and
  the key reaches Claude, which ends the turn and kills the app. Close menus by clicking an empty
  spot in the window, and leave pages with the on-screen Back (←).
- Never run `screencapture`: it raises a macOS privacy prompt. Use computer-use screenshots.
- Never click anything that saves to the user's account (Play, Rate, ♥, Watch party, Remove,
  Mark watched) unless the check is about it.

## 6. Handoff

Report the window name "Nuvio · <task>", the start screen, the pid and the log path, and leave the
app open. Say what you checked in it and what you did not. The app is stopped at land time
(`nuvio-land`), or when the user asks. On "relaunch", run steps 2 to 4 again with the same names.
