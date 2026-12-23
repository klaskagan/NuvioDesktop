#!/usr/bin/env bash
# Synthetic media only; these fixtures contain no user titles, settings or credentials.
set -euo pipefail
# QUALITY_FIXTURE_SECONDS (default 20) sets the length. Under 121 s the player treats a file as a
# debrid status clip (isShortPlaceholderDuration): no automatic audio or subtitle setup.
cd "$(dirname "${BASH_SOURCE[0]}")/.."
command -v ffmpeg >/dev/null
out=composeApp/build/qa/quality
mkdir -p "$out"
ffmpeg -hide_banner -loglevel error -y \
  -f lavfi -i testsrc2=size=1280x720:rate=24 \
  -f lavfi -i sine=frequency=440:sample_rate=48000 \
  -t "${QUALITY_FIXTURE_SECONDS:-20}" -c:v libx264 -preset ultrafast -pix_fmt yuv420p -c:a aac \
  -metadata:s:a:0 language=eng -metadata:s:a:0 title=Main -movflags +faststart "$out/720p.mp4"
ffmpeg -hide_banner -loglevel error -y -i "$out/720p.mp4" \
  -vf scale=640:360 -c:v libx264 -preset ultrafast -c:a copy -movflags +faststart "$out/360p.mp4"
for height in 720 360; do
  ffmpeg -hide_banner -loglevel error -y -i "$out/${height}p.mp4" \
    -map 0 -c copy -metadata:s:a:0 title=Main "$out/${height}p.mkv"
done
# Emoji in the audio, subtitle and chapter names (NUVIO-BUG-159), with many subtitle tracks (NUVIO-BUG-165).
chapters="$(mktemp)"
subtitles="$(mktemp)"
trap 'rm -f "$chapters" "$subtitles"' EXIT
printf ';FFMETADATA1\n[CHAPTER]\nTIMEBASE=1/1000\nSTART=0\nEND=5000\ntitle=🎬 Start\n' > "$chapters"
printf '1\n00:00:00,000 --> 00:00:19,000\nHello\n' > "$subtitles"
subtitle_args=(-map 0:v -map 0:a -map 0:a)
for index in $(seq 0 29); do
  subtitle_args+=(-map 2 "-metadata:s:s:$index" "title=🇱🇹 Subtitle $((index + 1))" "-metadata:s:s:$index" language=lit)
done
ffmpeg -hide_banner -loglevel error -y -i "$out/720p.mkv" -i "$chapters" -f srt -i "$subtitles" -map_chapters 1 \
  "${subtitle_args[@]}" -c copy -c:s srt \
  -metadata:s:a:0 title='🇬🇧 English' -metadata:s:a:1 title='🇱🇹 Lietuvių' -metadata:s:a:1 language=lit "$out/emoji-tracks.mkv"
