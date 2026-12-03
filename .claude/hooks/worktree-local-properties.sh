#!/usr/bin/env bash
# SessionStart, and PostToolUse(Bash) after `git worktree add`: copy the main checkout's
# gitignored local.properties into worktrees under .claude/worktrees that lack it, so
# Gradle works there. The file is copied as is, never printed (it can hold API keys).
input=$(cat)
if [ "$(printf '%s' "$input" | jq -r '.hook_event_name // empty')" = "PostToolUse" ]; then
    case "$(printf '%s' "$input" | jq -r '.tool_input.command // empty')" in
        *"git worktree add"*|*"worktree add"*) ;;
        *) exit 0 ;;
    esac
fi
cd "${CLAUDE_PROJECT_DIR:-.}" 2>/dev/null || exit 0
main=$(git worktree list --porcelain 2>/dev/null | sed -n '1s/^worktree //p')
[ -n "$main" ] && [ -f "$main/local.properties" ] || exit 0
copied=""
while IFS= read -r wt; do
    case "$wt" in "$main"/.claude/worktrees/*) ;; *) continue ;; esac
    [ -d "$wt" ] && [ ! -e "$wt/local.properties" ] || continue
    cp -p "$main/local.properties" "$wt/local.properties" && copied="$copied ${wt##*/}"
done < <(git worktree list --porcelain | sed -n 's/^worktree //p')
[ -n "$copied" ] && echo "Copied local.properties into worktree(s):$copied"
exit 0
