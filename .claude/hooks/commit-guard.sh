#!/usr/bin/env bash
# PreToolUse(Bash): checks a `git add` or `git commit` before it runs.
#  1. Secrets: refuses to stage or commit local.properties, .env files, signing keys and
#     keystores, iOS device signing and Go3 session files (AGENTS.md: never commit them).
#     The repo is public, so a pushed secret cannot be taken back.
#  2. Translations: a commit with changed string resources must pass
#     `scripts/i18n/check-locales.py --require-complete ru,lt`, the check CI runs.
# Escape hatch for a deliberate exception: put NUVIO_COMMIT_GUARD_OFF=1 in the command.
input=$(cat)
cmd=$(printf '%s' "$input" | jq -r '.tool_input.command // empty')
[ -n "$cmd" ] || exit 0
case "$cmd" in *NUVIO_COMMIT_GUARD_OFF=1*) exit 0 ;; *git*) ;; *) exit 0 ;; esac

here=$(cd "$(dirname "$0")" && pwd)
runnable=$(printf '%s' "$cmd" | perl "$here/lib/runnable-command.pl")
git_re='(^|[;&|(`[:space:]])git([[:space:]]+-[Cc][[:space:]]+[^[:space:];&|]+)*[[:space:]]+'
has_commit=false
has_add=false
printf '%s' "$runnable" | grep -Eq "${git_re}commit([[:space:];&|)]|$)" && has_commit=true
printf '%s' "$runnable" | grep -Eq "${git_re}add([[:space:];&|)]|$)" && has_add=true
$has_commit || $has_add || exit 0

# The repository the command works in: `git -C <dir>`, else a leading `cd <dir>`, else cwd.
dir=$(printf '%s' "$input" | jq -r '.cwd // empty')
[ -n "$dir" ] || dir=$PWD
target=$(printf '%s' "$runnable" | sed -nE 's/.*git[[:space:]]+-C[[:space:]]+([^[:space:];&|]+).*/\1/p' | head -1)
[ -n "$target" ] || target=$(printf '%s' "$runnable" | sed -nE 's/^[[:space:]]*cd[[:space:]]+([^[:space:];&|]+).*/\1/p' | head -1)
if [ -n "$target" ]; then
    target=${target/#\~/$HOME}
    case "$target" in /*) dir=$target ;; *) dir="$dir/$target" ;; esac
fi
root=$(git -C "$dir" rev-parse --show-toplevel 2>/dev/null) || exit 0

deny() {
    jq -n --arg r "$1" '{hookSpecificOutput:{hookEventName:"PreToolUse",permissionDecision:"deny",permissionDecisionReason:$r}}'
    exit 0
}

# A path that must never be committed. Public files that only look like keys stay allowed:
# the tracked root certificates in androidMain/res/raw, and *.example / *.sample templates.
is_secret() {
    case "$1" in
        *.example|*.sample|*/res/raw/*.pem) return 1 ;;
        local.properties|*/local.properties) return 0 ;;
        .env|*/.env|.env.*|*/.env.*) return 0 ;;
        *.jks|*.keystore|*.p12|*.p8|*.pem|*.key|*.mobileprovision) return 0 ;;
        keystore/*|*/keystore/*) return 0 ;;
        *DeviceSigning.local.json) return 0 ;;
        go3-feasibility/local-session/*) return 0 ;;
    esac
    return 1
}

# Files the command may stage or commit: what is staged now, and what its `git add` names.
candidates=$(git -C "$root" diff --cached --name-only 2>/dev/null)
if $has_add; then
    args=$(printf '%s' "$runnable" | grep -Eo "${git_re}add[[:space:]][^;&|)]*" | sed -E 's/.*[[:space:]]add[[:space:]]//')
    for a in $args; do
        case "$a" in
            -A|--all|.|-u|--update)
                candidates="$candidates
$(git -C "$root" ls-files --modified --others --exclude-standard 2>/dev/null)" ;;
            -*) ;;
            *) candidates="$candidates
$a" ;;
        esac
    done
fi
if $has_commit; then
    # `git commit -a` stages every modified tracked file.
    if printf '%s' "$runnable" | grep -Eq "${git_re}commit[[:space:]]([^;&|]*[[:space:]])?(-a|--all|-[a-zA-Z]*a[a-zA-Z]*)([[:space:]]|$)"; then
        candidates="$candidates
$(git -C "$root" ls-files --modified 2>/dev/null)"
    fi
fi
secrets=$(printf '%s\n' "$candidates" | sed '/^$/d' | sort -u | while read -r p; do is_secret "$p" && echo "$p"; done)
if [ -n "$secrets" ]; then
    deny "Refused: this would stage or commit files that must never enter the public repo (AGENTS.md: no local.properties, signing keys, device identities, pairing credentials):
$secrets
Unstage them (git restore --staged <file>) and leave them out of the commit. Add NUVIO_COMMIT_GUARD_OFF=1 to the command only if the user explicitly asked to commit this file."
fi

$has_commit || exit 0
checker="$root/scripts/i18n/check-locales.py"
[ -f "$checker" ] || exit 0
changed=$( { git -C "$root" diff --cached --name-only; git -C "$root" diff --name-only; } 2>/dev/null \
    | grep -E '/composeResources/values[^/]*/[^/]*\.xml$' | head -1)
[ -n "$changed" ] || exit 0
if ! out=$(cd "$root" && python3 -I "$checker" --require-complete ru,lt 2>&1); then
    deny "Refused: string resources changed and the locale check fails, so Desktop checks would fail too. Fix it first (Russian keys go in values-ru/strings_nuvio_*.xml, Lithuanian mirrors values-lt/, terms in docs/i18n/glossary-ru-lt.md), then commit again.
python3 scripts/i18n/check-locales.py --require-complete ru,lt:
$(printf '%s\n' "$out" | tail -25)"
fi
exit 0
