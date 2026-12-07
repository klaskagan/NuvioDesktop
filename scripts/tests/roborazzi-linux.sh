#!/usr/bin/env bash
# Verify the desktop screenshot references (Roborazzi, NUVIO-WORK-23) on Linux under Xvfb.
#
#   scripts/tests/roborazzi-linux.sh [--record] [--out DIR] [--repo DIR]
#
# References in composeApp/src/desktopTest/screenshots are Linux-only (macOS font anti-aliasing
# differs), so this runs on the Linux server, by hand or from scripts/server/nuvio-roborazzi-nightly.*.
# It writes DIR/summary.txt (PASS/FAIL, one line per test) and copies the compare/diff images of
# failing screenshots to DIR/diffs. Default DIR: ~/nuvio-roborazzi/<timestamp>, with
# ~/nuvio-roborazzi/latest pointing at the newest run. Exit code: 0 pass, 1 fail, 2 setup error.
# --record rewrites the references instead (review and commit the PNGs yourself).
set -uo pipefail

mode=verify
repo="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
out=""
while [[ $# -gt 0 ]]; do
    case "$1" in
        --record) mode=record ;;
        --out) out="$2"; shift ;;
        --repo) repo="$2"; shift ;;
        -h|--help) sed -n '2,12p' "$0"; exit 0 ;;
        *) echo "Unknown argument: $1" >&2; exit 2 ;;
    esac
    shift
done

if [[ "$(uname -s)" != Linux ]]; then
    echo "Screenshot references are Linux-only; run this on the Linux server." >&2
    exit 2
fi
command -v xvfb-run >/dev/null || { echo "xvfb-run is missing (apt install xvfb)." >&2; exit 2; }

root="$HOME/nuvio-roborazzi"
if [[ -z "$out" ]]; then
    out="$root/$(date +%Y-%m-%d_%H%M%S)"
fi
mkdir -p "$out/diffs"
cd "$repo" || exit 2

task=":composeApp:${mode}RoborazziDesktop"
log="$out/gradle.log"
started=$(date -Iseconds)
commit=$(git rev-parse --short HEAD 2>/dev/null || echo unknown)
branch=$(git branch --show-current 2>/dev/null || echo unknown)

# Output streams to the terminal and the log.
xvfb-run -a -s "-screen 0 1920x1080x24" \
    scripts/gradle-locked.sh -I scripts/desktop-ui-tests.init.gradle "$task" --console=plain 2>&1 | tee "$log"
status=${PIPESTATUS[0]}

results="composeApp/build/test-results/${mode}RoborazziDesktop"
outputs="composeApp/build/outputs/roborazzi"

# One line per test case from the JUnit XML.
cases=$(python3 - "$results" <<'EOF'
import glob, sys, xml.etree.ElementTree as ET
for path in sorted(glob.glob(sys.argv[1] + "/*.xml")):
    for case in ET.parse(path).getroot().iter("testcase"):
        name = f"{case.get('classname', '').rsplit('.', 1)[-1]}.{case.get('name')}"
        if case.find("failure") is not None or case.find("error") is not None:
            node = case.find("failure") if case.find("failure") is not None else case.find("error")
            msg = (node.get("message") or "").splitlines()[0][:200] if node.get("message") else ""
            print(f"FAIL {name}  {msg}")
        elif case.find("skipped") is not None:
            print(f"SKIP {name}")
        else:
            print(f"PASS {name}")
EOF
)

if [[ -d "$outputs" ]]; then
    find "$outputs" -name '*_compare.png' -newermt "$started" -exec cp {} "$out/diffs/" \; 2>/dev/null
    find "$outputs" -name '*_actual.png' -newermt "$started" -exec cp {} "$out/diffs/" \; 2>/dev/null
fi
diffs=$(find "$out/diffs" -type f | wc -l)

if [[ $status -eq 0 ]]; then verdict=PASS; else verdict=FAIL; fi
if [[ $status -eq 0 && -z "$cases" ]]; then verdict="FAIL (no screenshot tests ran)"; status=1; fi
{
    echo "$verdict  Roborazzi $mode  $(date '+%Y-%m-%d %H:%M')  $branch@$commit"
    [[ -n "$cases" ]] && echo "$cases"
    [[ $diffs -gt 0 ]] && echo "Diff images: $out/diffs ($diffs)"
    [[ $status -ne 0 ]] && echo "Gradle log: $log"
} > "$out/summary.txt"
cat "$out/summary.txt"

if [[ "$out" == "$root/"* ]]; then
    ln -sfn "$out" "$root/latest"
    # Keep a month of nightly runs.
    find "$root" -mindepth 1 -maxdepth 1 -type d -name '20*' -mtime +30 -exec rm -rf {} + 2>/dev/null
fi
[[ $status -eq 0 ]] && exit 0 || exit 1
