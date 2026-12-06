#!/usr/bin/env bash
# Run ./gradlew under the machine-wide Nuvio build lock, so parallel agent sessions
# don't all compile at once (five at once ran the shared Kotlin daemon out of memory).
#
#   scripts/gradle-locked.sh :composeApp:desktopTest --tests '...'
#   scripts/gradle-locked.sh :composeApp:run -Pnuvio.desktop.devName="<task>"
#
# - The lock has NUVIO_LOCK_SLOTS slots (default 2): two builds may run at once, a third
#   waits. Slot 1 is /tmp/nuvio-gradle.lock, slot N is /tmp/nuvio-gradle.lock.N. Set
#   NUVIO_LOCK_SLOTS=1 to go back to one build at a time.
# - Cheap commands that compile nothing (--version, --help, --status, help, tasks,
#   projects, properties, dependencies, dependencyInsight, buildEnvironment, or no task)
#   run without the lock.
# - A `run` task is never held under the lock: the app is compiled under the lock,
#   then launched without it. A review window left open must not block every build
#   (on 2026-12-03 one held the lock for 75 minutes).
# - While waiting it prints who holds each slot every 2 minutes, and gives up (exit 75)
#   when every holder is a `run` task or has held its slot longer than
#   NUVIO_LOCK_MAX_HOLD_MIN (default 45), so the caller can report the holders instead
#   of waiting silently.
# - Each holder's pid, task and checkout are written next to its slot file.
# - Works on macOS (lockf) and Linux (flock from util-linux), e.g. the Ubuntu build server.
# - Adds --max-workers=4 unless the caller passes its own.
# - Adds -I scripts/desktop-ui-tests.init.gradle to a desktopTest run that lacks it: one JVM per
#   test class, an isolated home, and a class that hangs past 10 minutes fails with its stacks.
#   A plain desktopTest ran every class in one JVM, a class left plugin search paused, and the next
#   waited forever, holding the lock for 45 minutes (2026-12-04).
set -u

LOCK=${NUVIO_GRADLE_LOCK:-/tmp/nuvio-gradle.lock}
SLOTS=${NUVIO_LOCK_SLOTS:-2}
POLL=${NUVIO_LOCK_POLL_SEC:-5}
REPORT_EVERY=${NUVIO_LOCK_REPORT_SEC:-120}
MAX_HOLD_MIN=${NUVIO_LOCK_MAX_HOLD_MIN:-45}
GRADLEW=${NUVIO_GRADLEW:-./gradlew}
ROOT=$(cd "$(dirname "$0")/.." && pwd)
cd "$ROOT" || exit 1

[ $# -gt 0 ] || { echo "usage: $0 <gradle tasks and options>" >&2; exit 64; }
case "$SLOTS" in ''|*[!0-9]*|0) echo "gradle-locked: NUVIO_LOCK_SLOTS must be 1 or more" >&2; exit 64 ;; esac

# Slot files: slot 1 keeps the old single-lock path, so older copies of this script
# in other worktrees still share slot 1 with this one.
slot_file() { if [ "$1" -eq 1 ]; then echo "$LOCK"; else echo "$LOCK.$1"; fi; }

# try_lock FILE CMD...: runs CMD while holding FILE, or exits 75 at once if it is taken.
# macOS has lockf (exits 75 on a taken lock), Linux has flock (-E sets that exit code).
if command -v lockf >/dev/null 2>&1; then
    try_lock() { local f=$1; shift; lockf -s -t 0 "$f" "$@"; }
elif command -v flock >/dev/null 2>&1; then
    try_lock() { local f=$1; shift; flock -n -E 75 "$f" "$@"; }
else
    echo "gradle-locked: needs lockf (macOS) or flock (Linux util-linux)" >&2; exit 69
fi

# True when the arguments only ask Gradle for information: no compile, no tests.
is_cheap() {
    local a skip=""
    for a in "$@"; do
        if [ -n "$skip" ]; then skip=""; continue; fi
        case "$a" in
            --configuration|--dependency|--task) skip=1 ;;   # their value follows
            -I|--init-script|-p|--project-dir|-c|--settings-file|--include-build|-x|--exclude-task) return 1 ;;
            -*) ;;
            help|tasks|projects|properties|dependencies|dependencyInsight|buildEnvironment) ;;
            :*help|:*tasks|:*projects|:*properties|:*dependencies|:*dependencyInsight|:*buildEnvironment) ;;
            *) return 1 ;;
        esac
    done
    return 0
}

if is_cheap "$@"; then
    exec "$GRADLEW" "$@"
fi

args=("$@")
case " ${args[*]} " in *" --max-workers"*) ;; *) args+=(--max-workers=4) ;; esac
case " ${args[*]} " in
    *"desktop-ui-tests.init.gradle"*) ;;
    *"desktopTest"*) args=(-I scripts/desktop-ui-tests.init.gradle "${args[@]}") ;;
esac

# Seconds since a process started, from ps etime ([[dd-]hh:]mm:ss).
elapsed_sec() {
    ps -o etime= -p "$1" 2>/dev/null | awk '{
        n = split($1, d, "-"); days = (n == 2) ? d[1] : 0; t = (n == 2) ? d[2] : d[1]
        m = split(t, p, ":"); s = 0; for (i = 1; i <= m; i++) s = s * 60 + p[i]
        print days * 86400 + s }'
}

# Prints each slot's holder; returns 1 when waiting is pointless: every slot is held
# by a `run` or by a build past the max hold time.
# The holder of a slot is the lockf/flock whose command is running (it has a child), and
# that child's age is how long the slot is held.
report_holders() {
    local n file pid child cmd secs held hopeless=0 busy=0
    for n in $(seq 1 "$SLOTS"); do
        file=$(slot_file "$n")
        held=""
        for pid in $(lsof -t "$file" 2>/dev/null | sort -u); do
            [ "$pid" = "$$" ] && continue
            child=$(pgrep -P "$pid" | head -1)
            [ -n "$child" ] || continue
            held=1
            cmd=$(ps -o command= -p "$pid" 2>/dev/null | cut -c1-200)
            secs=$(elapsed_sec "$child"); secs=${secs:-0}
            echo "gradle-locked: slot $n held by pid $pid for $((secs / 60)) min: $cmd" >&2
            [ -f "$file.holder" ] && sed 's/^/gradle-locked:   /' "$file.holder" >&2
            case "$cmd" in
                *":run "*|*":run")
                    echo "gradle-locked:   a running app keeps this slot while its window is open. Ask its owner to close it." >&2
                    hopeless=$((hopeless + 1)) ;;
                *)
                    if [ "$secs" -gt $((MAX_HOLD_MIN * 60)) ]; then
                        echo "gradle-locked:   held longer than $MAX_HOLD_MIN min, it may be hung." >&2
                        hopeless=$((hopeless + 1))
                    fi ;;
            esac
            break
        done
        [ -n "$held" ] && busy=$((busy + 1))
    done
    [ "$busy" -gt 0 ] || echo "gradle-locked: all $SLOTS slots busy, holders not visible" >&2
    if [ "$hopeless" -ge "$SLOTS" ]; then
        echo "gradle-locked: no slot will free up soon. Report the holders instead of waiting." >&2
        return 1
    fi
    return 0
}

# Runs ./gradlew with the given arguments while holding one free slot.
locked() {
    local n file status waited=0
    while true; do
        for n in $(seq 1 "$SLOTS"); do
            file=$(slot_file "$n")
            try_lock "$file" /bin/bash -c '
                holder=$1; gradlew=$2; shift 2
                printf "pid %s since %s\ncheckout %s\ntask %s\n" "$$" "$(date "+%H:%M:%S")" "$PWD" "$*" > "$holder"
                "$gradlew" "$@"; status=$?
                rm -f "$holder"
                exit $status' _ "$file.holder" "$GRADLEW" "$@"
            status=$?
            [ $status -eq 75 ] || return $status  # 75: this slot is taken
        done
        sleep "$POLL"
        waited=$((waited + POLL))
        if [ "$waited" -ge "$REPORT_EVERY" ]; then
            waited=0
            report_holders || return 75
        fi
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
exec "$GRADLEW" "${args[@]}"
