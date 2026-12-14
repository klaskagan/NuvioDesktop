@AGENTS.md

Claude Code does not discover `.agents/skills/` on its own. As `AGENTS.md` says, read
`.agents/skills/nuvio-project-patterns/SKILL.md` directly before implementing.

Launch the app for review (after a visible desktop change, or when asked to relaunch) with the
`nuvio-review-launch` skill (`.claude/skills/nuvio-review-launch/SKILL.md`). It stops only your own
previous app, launches detached through `scripts/gradle-locked.sh` and confirms the process.
Label every review launch with the task, so it shows "Nuvio · <task>" instead of "MainKt":
`-Pnuvio.desktop.devName="<short task name>"`.

Add `-Pnuvio.desktop.start=<screen>` to open the changed screen at launch instead of clicking to it:
`settings/subtitles`, `home/movies`, `search/<text>`, `details/movie/tt0111161`, `service/netflix`, `favorites`, `palette`, or a
`nuvio://` link (`DevStartScreen.kt` lists them all). It waits for Home, then runs like ⌘K.

Add `-Pnuvio.desktop.profile=Test` to any review that plays video: the Test profile scrobbles only
to MDBList, so the user's own Trakt and WeTrakr Continue Watching stay clean. It is not saved as the last profile.

Add `-Pnuvio.desktop.dataDir=<folder>` to give a review launch its own data folder (no profiles, sign-ins or
library from the installed app). Without it the review app shares the installed app's data; once both builds have NUVIO-BUG-136, each keeps the other's saves.

Run Gradle through `scripts/gradle-locked.sh` (shared build lock; never lock `:run` yourself).
Run full-app desktop UI tests with `-I scripts/desktop-ui-tests.init.gradle`; the whole suite runs in parallel in one command.
`scripts/gradle-locked.sh` adds that init script to any `desktopTest` run that lacks it, and the task fails after 40 min
(`-Pnuvio.tests.timeoutMin`), so a hung test can't hold the shared lock.

Project hooks (`.claude/settings.json`, scripts in `.claude/hooks/`) enforce four of these rules:
raw `./gradlew` is refused (use `scripts/gradle-locked.sh`), added `composeResources` strings are
checked for `;` (English) and `%%` (all languages), worktrees under `.claude/worktrees` get the
main checkout's `local.properties`, and `git add` / `git commit` are refused when they would stage
a secret (`local.properties`, `.env`, keys, keystores, device signing) or commit changed strings
that fail `check-locales.py --require-complete ru,lt`. Fix the rule, not the hook, when a
convention changes. The guards ignore quoted text, heredoc bodies and comments
(`.claude/hooks/lib/runnable-command.pl`). For any wrong call, add a case to
`.claude/hooks/tests/gradle-lock-guard.cases` or `run-commit-guard-tests.sh`, then run
`.claude/hooks/tests/run-gradle-lock-guard-tests.sh` and `run-commit-guard-tests.sh`.

Project agents (`.claude/agents/`): the spec review before handoff and the `nuvio-subagent-build`
reviews use the read-only `nuvio-spec-reviewer`. After adding or changing English strings, hand the
keys to `nuvio-translator` for Russian and Lithuanian, then check its diff before committing.

Library docs: the project's `context7` MCP server (`.mcp.json`) has current docs for Compose
Multiplatform, Kotlin, Ktor, Coil, kotlinx and supabase-kt. Look an API up there before relying on
memory, especially for Compose Multiplatform 1.13 and Kotlin 2.4 APIs.

Builds outside the review launch (install on this Mac, Windows test MSI, DMGs, version bump) follow
the `nuvio-release` skill, only when the user asks.
