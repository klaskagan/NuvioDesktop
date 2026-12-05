#!/bin/zsh
# Measures what is audible when playback starts (NUVIO-BUG-50): is the first sound cut off, and
# does it start with the picture. Plays a video whose tone rises by 200 Hz every 0.1 s (600 Hz at
# 0.0 s) and returns to 600 Hz at 5.0 s, through the real player (HeldStartLiveTest), and records
# the speakers with the Mac's microphone. Needs ffmpeg, python3, a quiet room and the sound on.
#   scripts/tests/held-start-sound.sh [test method, default localFileFromTheStart]
# Good: "first sound is step 0" (nothing cut off; step 2 means the first 0.2 s were lost), and the
# two "ms after the release" numbers within about 80 ms of each other.
set -e
cd "$(dirname "$0")/../.."
work=$(mktemp -d)
ffmpeg -hide_banner -loglevel error -y -f lavfi -i "testsrc2=size=1280x720:rate=25:duration=20" \
  -f lavfi -i "aevalsrc='0.6*sin(2*PI*(if(gte(t\,5)\,600\,600+200*min(floor(t*10)\,20)))*t)':s=48000:d=20" \
  -c:v libx264 -pix_fmt yuv420p -preset veryfast -c:a aac -b:a 192k -movflags +faststart "$work/tone.mp4"
(ffmpeg -hide_banner -loglevel error -f avfoundation -i ":default" -ac 1 -ar 16000 -t 600 -y "$work/mic.wav" &)
NUVIO_HELD_START_WATCH_SECONDS=6 NUVIO_HELD_START_MEDIA="$work/tone.mp4" NUVIO_PLAYER_LIVE_TEST=1 \
  scripts/gradle-locked.sh :composeApp:desktopTest --tests "com.nuvio.app.features.player.HeldStartLiveTest.${1:-localFileFromTheStart}" --rerun || true
pkill -INT -f "$work/mic.wav" || true
sleep 1
reached=$(grep -h -o 'position 5.0 s reached [0-9]* ms' composeApp/build/test-results/desktopTest/*HeldStartLiveTest*.xml | grep -o '[0-9]* ms' | grep -o '[0-9]*' | head -1)
python3 - "$work/mic.wav" "${reached:-0}" <<'PY'
import math, struct, sys, wave
w = wave.open(sys.argv[1]); sr = w.getframerate(); n = w.getnframes()
x = struct.unpack('<%dh' % n, w.readframes(n))
freqs = [600 + 200 * k for k in range(21)]
win = int(sr * 0.02)
def power(seg, f):
    c = 2 * math.cos(2 * math.pi * f / sr); s1 = s2 = 0.0
    for v in seg:
        s1, s2 = v + c * s1 - s2, s1
    return s1 * s1 + s2 * s2 - c * s1 * s2
rows = []  # (seconds, loudest step, share of the energy in it, level)
for i in range(0, n - win, win):
    seg = x[i:i + win]
    total = sum(v * v for v in seg) * win / 2 + 1
    p = [power(seg, f) for f in freqs]
    k = max(range(21), key=lambda j: p[j])
    rows.append((i / sr, k, p[k] / total, math.sqrt(total * 2 / win / win)))
first = next((i for i, r in enumerate(rows) if r[2] > 0.5 and r[3] > 150), None)
if first is None: sys.exit("No tone in the recording: is the sound on and the microphone allowed?")
print("first sound is step %d (the tone of %.1f s)" % (rows[first][1], rows[first][1] / 10))
step1 = next((r[0] for r in rows[first:] if r[1] == 10 and r[2] > 0.5), None)
marker = next((rows[i][0] for i in range(first + 150, len(rows)) if rows[i][1] == 0 and rows[i][2] > 0.5 and rows[i - 1][1] == 20), None)
reached = int(sys.argv[2])
if step1 is None or marker is None or not reached: sys.exit("No 5.0 s marker found, sync not measured")
# The recording's clock is not exact: scale it by the known 4.0 s between the tones of 1.0 s and 5.0 s.
onset = rows[first][0] - 0.01
heard_before_marker = (marker - onset) * 4.0 / (marker - step1) * 1000
print("first sound heard %d ms after the release, picture of 0.0 s shown %d ms after the release (steady state)" % (reached - heard_before_marker + rows[first][1] * 100, reached - 5000))
PY
rm -rf "$work"
