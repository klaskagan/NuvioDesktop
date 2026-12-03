@AGENTS.md

Claude Code does not discover `.agents/skills/` on its own. As `AGENTS.md` says, read
`.agents/skills/nuvio-project-patterns/SKILL.md` directly before implementing.

Label every review launch with the task, so it shows "Nuvio · <task>" instead of "MainKt":

```sh
./gradlew :composeApp:run -Pnuvio.desktop.devName="<short task name>"
```

Run Gradle through `scripts/gradle-locked.sh` (shared build lock; never lock `:run` yourself).
Run full-app desktop UI tests with `-I scripts/desktop-ui-tests.init.gradle`; the whole suite runs in parallel in one command.

Project hooks (`.claude/settings.json`, scripts in `.claude/hooks/`) enforce three of these rules:
raw `./gradlew` is refused (use `scripts/gradle-locked.sh`), added `composeResources` strings are
checked for `;` (English) and `%%` (all languages), and worktrees under `.claude/worktrees` get the
main checkout's `local.properties`. Fix the rule, not the hook, when a convention changes.
