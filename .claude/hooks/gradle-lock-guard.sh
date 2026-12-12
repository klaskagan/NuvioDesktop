#!/usr/bin/env bash
# PreToolUse(Bash): refuse Gradle runs that skip the shared build lock.
# Every Gradle command in this repo goes through scripts/gradle-locked.sh (see CLAUDE.md):
# it holds the machine-wide lock, never keeps it during `:run`, and reports a stuck holder.
# Escape hatch for a deliberate exception: put NUVIO_RAW_GRADLE=1 in the command.
cmd=$(jq -r '.tool_input.command // empty')
[ -n "$cmd" ] || exit 0
case "$cmd" in *NUVIO_RAW_GRADLE=1*) exit 0 ;; esac
case "$cmd" in *gradlew*) ;; *) exit 0 ;; esac

# Only what the shell runs counts. Text that merely mentions gradlew is dropped first:
# heredoc bodies (docs, commit messages), quoted strings and comments. Still checked:
# a heredoc fed to a shell (bash <<EOF), a string given to -c (bash -c '...'), and
# $(...) inside double quotes, which the shell runs too.
runnable=$(printf '%s' "$cmd" | perl "$(dirname "$0")/lib/runnable-command.pl")

# A gradlew that is run: a path ending in /gradlew (./gradlew, ../gradlew, /abs/gradlew)
# or "sh gradlew", followed by whitespace, a separator or the end of the command.
if printf '%s' "$runnable" | grep -Eq '(^|[^[:alnum:]_.-])([^[:space:];&|()]*/gradlew|(ba|z)?sh[[:space:]]+gradlew)([[:space:];&|)]|$)'; then
    reason="Run Gradle through scripts/gradle-locked.sh (for example: scripts/gradle-locked.sh :composeApp:desktopTest ...), not ./gradlew or lockf ./gradlew. It holds the shared machine-wide build lock, launches :run windows outside the lock and reports a stuck holder. Add NUVIO_RAW_GRADLE=1 to the command only for a deliberate exception."
    jq -n --arg r "$reason" '{hookSpecificOutput:{hookEventName:"PreToolUse",permissionDecision:"deny",permissionDecisionReason:$r}}'
fi
exit 0
