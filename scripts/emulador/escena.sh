#!/usr/bin/env bash
# Pone una imagen propia frente a la cámara trasera «virtualscene» del emulador. Corre ANTES de arrancarlo.
#   escena.sh <imagen.png>
set -euo pipefail
recursos="$ANDROID_HOME/emulator/resources"
cp "$1" "$recursos/custom.png"
if ! grep -q '^poster custom' "$recursos/Toren1BD.posters"; then
  printf 'poster custom\nsize 1.4 1.4\nposition 0 0 -1.8\nrotation 0 0 0\ndefault custom.png\n\n' |
    cat - "$recursos/Toren1BD.posters" > "$recursos/Toren1BD.posters.nuevo"
  mv "$recursos/Toren1BD.posters.nuevo" "$recursos/Toren1BD.posters"
fi
