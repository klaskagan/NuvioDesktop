#!/usr/bin/env bash
# Run ./gradlew under the machine-wide Nuvio build lock, so parallel agent sessions
# don't compile at once (five at once ran the shared Kotlin daemon out of memory).
#
#   scripts/gradle-locked.sh :composeApp:desktopTest --tests '...'
#   scripts/gradle-locked.sh :composeApp:run -Pnuvio.desktop.devName="<task>"
#
# - A `run` task is never held under the lock: the app is compiled under the lock,
#   then launched without it. A review window left open must not block every build
#   (on 2026-12-03 one held the lock for 75 minutes).
# - While waiting it prints who holds the lock every 2 minutes, and gives up (exit 75)
#   when the holder is a `run` task or has held it longer than NUVIO_LOCK_MAX_HOLD_MIN
#   (default 30), so the caller can report the holder instead of waiting silently.
# - The holder's pid, task and checkout are written next to the lock file.
# - Adds --max-workers=4 unless the caller passes its own.
set -u

LOCK=${NUVIO_GRADLE_LOCK:-/tmp/nuvio-gradle.lock}
HOLDER="$LOCK.holder"
REPORT_EVERY=${NUVIO_LOCK_REPORT_SEC:-120}
MAX_HOLD_MIN=${NUVIO_LOCK_MAX_HOLD_MIN:-30}
ROOT=$(cd "$(dirname "$0")/.." && pwd)
cd "$ROOT" || exit 1

[ $# -gt 0 ] || { echo "usage: $0 <gradle tasks and options>" >&2; exit 64; }

args=("$@")
case " ${args[*]} " in *" --max-workers"*) ;; *) args+=(--max-workers=4) ;; esac

# Seconds since a process started, from ps etime ([[dd-]hh:]mm:ss).
elapsed_sec() {
    ps -o etime= -p "$1" 2>/dev/null | awk '{
        n = split($1, d, "-"); days = (n == 2) ? d[1] : 0; t = (n == 2) ? d[2] : d[1]
        m = split(t, p, ":"); s = 0; for (i = 1; i <= m; i++) s = s * 60 + p[i]
        print days * 86400 + s }'
}

# Prints the lock holder; returns 1 when waiting on it is pointless.
# Every waiter has the lock file open too: the holder is the lockf whose command
# is running (it has a child), and that child's age is how long the lock is held.
report_holder() {
    local pid child cmd secs found=""
    for pid in $(lsof -t "$LOCK" 2>/dev/null | sort -u); do
        [ "$pid" = "$$" ] && continue
        child=$(pgrep -P "$pid" | head -1)
        [ -n "$child" ] || continue
        found=1
        cmd=$(ps -o command= -p "$pid" 2>/dev/null | cut -c1-200)
        secs=$(elapsed_sec "$child"); secs=${secs:-0}
        echo "gradle-locked: lock held by pid $pid for $((secs / 60)) min: $cmd" >&2
        [ -f "$HOLDER" ] && sed 's/^/gradle-locked:   /' "$HOLDER" >&2
        case "$cmd" in
            *":run "*|*":run") echo "gradle-locked: the holder is a running app that keeps the lock while its window is open. Ask its owner to close it." >&2; return 1 ;;
        esac
        if [ "$secs" -gt $((MAX_HOLD_MIN * 60)) ]; then
            echo "gradle-locked: held longer than $MAX_HOLD_MIN min, it may be hung. Report it instead of waiting." >&2
            return 1
        fi
    done
    [ -n "$found" ] || echo "gradle-locked: lock busy, holder not visible" >&2
    return 0
}

# Runs ./gradlew with the given arguments while holding the lock.
locked() {
    while true; do
        lockf -s -t "$REPORT_EVERY" "$LOCK" /bin/bash -c '
            holder=$1; shift
            printf "pid %s since %s\ncheckout %s\ntask %s\n" "$$" "$(date "+%H:%M:%S")" "$PWD" "$*" > "$holder"
            ./gradlew "$@"; status=$?
            rm -f "$holder"
            exit $status' _ "$HOLDER" "$@"
        local status=$?
        [ $status -eq 75 ] || return $status  # 75: lockf timed out waiting
        report_holder || return 75
    done
}

run_task=""
for a in "${args[@]}"; do
    case "$a" in *:run|run) run_task="$a" ;; esac
done

if [ -z "$run_task" ]; then
    locked "${args[@]}"
    exit $?
fi

# Compile under the lock, then launch without it.
compile=()
for a in "${args[@]}"; do
    case "$a" in
        *:run|run) compile+=("${a%run}compileKotlinDesktop") ;;
        *) compile+=("$a") ;;
    esac
done
locked "${compile[@]}" || exit $?
exec ./gradlew "${args[@]}"
