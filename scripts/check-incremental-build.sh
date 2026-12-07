#!/usr/bin/env bash
# Checks that a one-line commonMain edit compiles incrementally on desktop.
#
#   scripts/check-incremental-build.sh [extra Gradle args]
#
# Builds once, appends a unique comment to one commonMain file, builds again with a Kotlin
# build report, restores the file, and fails if Kotlin chose a full rebuild (any
# REBUILD_REASON) or the edit build took longer than NUVIO_INCR_MAX_SEC (default 60).
# Background: until 2026-12-07 every commonMain edit recompiled the whole composeApp
# (~210 s) because of KT-62686. See "Incremental Kotlin builds" in .agents/build-performance.md.
set -u
ROOT=$(cd "$(dirname "$0")/.." && pwd)
cd "$ROOT" || exit 1
FILE=composeApp/src/commonMain/kotlin/com/nuvio/app/features/servers/ServerMatcher.kt
TASKS=(:composeApp:compileKotlinDesktop --offline --no-build-cache "$@")
MAX_SEC=${NUVIO_INCR_MAX_SEC:-60}
REPORT_DIR=$(mktemp -d "${TMPDIR:-/tmp}/nuvio-incr.XXXXXX")
BACKUP="$REPORT_DIR/$(basename "$FILE")"

git diff --quiet -- "$FILE" || { echo "check-incremental-build: $FILE has local changes, commit or revert them first" >&2; exit 64; }
cp "$FILE" "$BACKUP"
trap 'cp "$BACKUP" "$FILE"' EXIT

echo "== warm-up build"
scripts/gradle-locked.sh "${TASKS[@]}" -q || { echo "check-incremental-build: warm-up build failed" >&2; exit 1; }

echo "// incremental check $(date +%s) $RANDOM" >> "$FILE"
echo "== edit build"
start=$(date +%s)
scripts/gradle-locked.sh "${TASKS[@]}" -q \
    -Pkotlin.build.report.output=file \
    -Pkotlin.build.report.file.output_dir="$REPORT_DIR/report" || { echo "check-incremental-build: edit build failed" >&2; exit 1; }
seconds=$(( $(date +%s) - start ))

reason=$(grep -h "REBUILD_REASON" "$REPORT_DIR"/report/*.txt 2>/dev/null | head -1 | sed "s/^ *//")
echo "edit build: ${seconds}s${reason:+ ($reason)}"
if [ -n "$reason" ]; then
    echo "check-incremental-build: FAIL, Kotlin rebuilt the whole module: $reason" >&2
    exit 1
fi
if [ "$seconds" -gt "$MAX_SEC" ]; then
    echo "check-incremental-build: FAIL, edit build took ${seconds}s (limit ${MAX_SEC}s)" >&2
    exit 1
fi
echo "check-incremental-build: OK"
