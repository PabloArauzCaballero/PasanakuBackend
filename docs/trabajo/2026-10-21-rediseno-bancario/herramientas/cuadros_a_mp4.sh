#!/usr/bin/env bash
# Une los cuadros de evidencia/movimiento/cuadros/<pieza>-<tema>-<modo>/NNN.png en un MP4 (30 cuadros/s)
# y una hoja de contactos (8 cuadros repartidos) para revisarlos sin reproducir.
# Uso: bash cuadros_a_mp4.sh   (desde cualquier carpeta)
set -euo pipefail
base="$(cd "$(dirname "$0")/../evidencia/movimiento" && pwd)"
mkdir -p "$base/mp4" "$base/hojas"
for d in "$base"/cuadros/*/; do
  n="$(basename "$d")"
  ffmpeg -v error -y -framerate 30 -i "$d/%03d.png" -c:v libx264 -pix_fmt yuv420p -crf 26 -vf "pad=ceil(iw/2)*2:ceil(ih/2)*2" "$base/mp4/$n.mp4"
  total=$(ls "$d" | wc -l)
  ffmpeg -v error -y -framerate 30 -i "$d/%03d.png" -vf "select='not(mod(n,max(1,floor($total/8))))',scale=180:-1,tile=8x1" -frames:v 1 "$base/hojas/$n.png"
done
ls "$base/mp4" | wc -l
