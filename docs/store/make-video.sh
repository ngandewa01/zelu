#!/usr/bin/env bash
# Builds docs/store/video/zelu-promo-1080x1920.mp4 from the store slides and end card (silent, 30 fps).
# Run compose-store.py first so the slides and end card exist.
set -euo pipefail
cd "$(dirname "$0")"
OUT=video/zelu-promo-1080x1920.mp4
T=$(mktemp -d)
SEC=4          # seconds per slide
FADE=0.6       # cross-fade length
FILES=(screenshots/1-home.png screenshots/2-spend.png screenshots/3-patterns.png screenshots/4-cards.png
       screenshots/5-dues.png screenshots/6-payees.png screenshots/7-privacy.png video/endcard.png)
N=${#FILES[@]}
for i in "${!FILES[@]}"; do
  ffmpeg -y -loglevel error -loop 1 -framerate 30 -i "${FILES[$i]}" \
    -vf "zoompan=z='min(zoom+0.0006,1.06)':d=1:x='iw/2-(iw/zoom/2)':y='ih/2-(ih/zoom/2)':s=1080x1920:fps=30,format=yuv420p" \
    -t "$SEC" -c:v libx264 -crf 18 -pix_fmt yuv420p "$T/c$i.mp4"
done
ARGS=(); for i in $(seq 0 $((N-1))); do ARGS+=(-i "$T/c$i.mp4"); done
FILTER=""; prev="0:v"; step=$(python3 -c "print($SEC-$FADE)")
for i in $(seq 1 $((N-1))); do
  off=$(python3 -c "print(round($i*($SEC-$FADE),2))")
  out="v$i"; [ "$i" -eq $((N-1)) ] && out="vout"
  FILTER+="[$prev][$i:v]xfade=transition=fade:duration=$FADE:offset=$off[$out];"
  prev="$out"
done
FILTER=${FILTER%;}
ffmpeg -y -loglevel error "${ARGS[@]}" -filter_complex "$FILTER" -map "[vout]" \
  -c:v libx264 -crf 20 -preset medium -pix_fmt yuv420p -movflags +faststart "$OUT"
rm -rf "$T"
echo "wrote $OUT"
