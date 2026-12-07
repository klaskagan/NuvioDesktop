#!/bin/zsh
# Measures what is audible right after a seek (NUVIO-BUG-52): is the first sound at the new position
# cut off, and does it come in with the picture. Plays a video that hums at 300 Hz, except from
# 10.0 s, where a tone rises by 200 Hz every 0.1 s (600 Hz at 10.0 s, 4600 Hz at 12.0 s). The real
# player (HeldStartLiveTest.localFileSeekMidPlayback) starts at 0:00 and seeks to 10.0 s once it
# passes 3 s, and the Mac's microphone records the speakers. Needs ffmpeg, python3, a quiet room
# and the sound on.
#   scripts/tests/seek-sound.sh [runs, default 3]
# Good: "first sound is step 0" (step 2 means the first 0.2 s at the new position were lost), and
# "first sound heard" within about 80 ms of "picture moving".
set -e
cd "$(dirname "$0")/../.."
work=$(mktemp -d)
ffmpeg -hide_banner -loglevel error -y -f lavfi -i "testsrc2=size=1280x720:rate=25:duration=20" \
  -f lavfi -i "aevalsrc='0.6*sin(2*PI*(if(between(t\,10\,12.0999)\,600+200*floor((t-10)*10)\,300))*t)':s=48000:d=20" \
  -c:v libx264 -pix_fmt yuv420p -preset veryfast -c:a aac -b:a 192k -movflags +faststart "$work/tone.mp4"
for run in $(seq 1 ${1:-3}); do
  (ffmpeg -hide_banner -loglevel error -f avfoundation -i ":default" -ac 1 -ar 16000 -t 600 -y "$work/mic.wav" &)
  NUVIO_HELD_START_MEDIA="$work/tone.mp4" NUVIO_PLAYER_LIVE_TEST=1 \
    scripts/gradle-locked.sh :composeApp:desktopTest --tests "com.nuvio.app.features.player.HeldStartLiveTest.localFileSeekMidPlayback" --rerun >/dev/null 2>&1 || true
  pkill -INT -f "$work/mic.wav" || true
  sleep 1
  xml=$(ls composeApp/build/test-results/desktopTest/*HeldStartLiveTest*.xml)
  grep -h -o '\[HeldStartLive\] file-seek seek to[^&]*' $xml | head -1
  moving=$(grep -h -o 'position moving at [0-9-]* ms after it' $xml | grep -o '[0-9-]* ms' | grep -o '[0-9-]*' | head -1)
  reached=$(grep -h -o 'position 11.0 s reached [0-9]* ms after the seek' $xml | grep -o '[0-9]* ms' | grep -o '[0-9]*' | head -1)
  echo "run $run:"
  python3 - "$work/mic.wav" "${reached:-0}" "${moving:-0}" <<'PY'
import math, struct, sys, wave
w = wave.open(sys.argv[1]); sr = w.getframerate(); n = w.getnframes()
x = struct.unpack('<%dh' % n, w.readframes(n))
freqs = [300] + [600 + 200 * k for k in range(21)]
win = int(sr * 0.02)
def power(seg, f):
    c = 2 * math.cos(2 * math.pi * f / sr); s1 = s2 = 0.0
    for v in seg:
        s1, s2 = v + c * s1 - s2, s1
    return s1 * s1 + s2 * s2 - c * s1 * s2
rows = []  # (seconds, loudest tone (-1 = the 300 Hz hum, else the step), share of the energy, level)
for i in range(0, n - win, win):
    seg = x[i:i + win]
    total = sum(v * v for v in seg) * win / 2 + 1
    p = [power(seg, f) for f in freqs]
    k = max(range(len(freqs)), key=lambda j: p[j])
    rows.append((i / sr, k - 1, p[k] / total, math.sqrt(total * 2 / win / win)))
hum = next((i for i, r in enumerate(rows) if r[1] == -1 and r[2] > 0.5 and r[3] > 150), None)
if hum is None: sys.exit("  No hum in the recording: is the sound on and the microphone allowed?")
first = next((i for i in range(hum, len(rows)) if rows[i][1] >= 0 and rows[i][2] > 0.5 and rows[i][3] > 150), None)
if first is None: sys.exit("  No stepped tone after the hum: the seek was not heard")
gap = rows[first][0] - max(r[0] for r in rows[hum:first] if r[1] == -1 and r[2] > 0.5)
print("  first sound is step %d (the tone of %.1f s), %d ms after the hum stopped" % (rows[first][1], 10 + rows[first][1] / 10, gap * 1000))
step10 = next((r[0] for r in rows[first:] if r[1] == 10 and r[2] > 0.5), None)
reached, moving = int(sys.argv[2]), int(sys.argv[3])
if step10 is None or not reached: sys.exit("  No 11.0 s step found, sync not measured")
onset = rows[first][0] - 0.01
heard = reached - (step10 - onset) * 1000
print("  first sound heard %d ms after the seek, picture moving %d ms after the seek (steady state)" % (heard, moving))
PY
done
rm -rf "$work"
