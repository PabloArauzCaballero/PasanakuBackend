#!/usr/bin/env bash
# Corre t05 en modo profile con el APK sin el arreglo y con él: lo que importa es si el ingreso llega a la billetera.
#   correr.sh <carpeta-de-datos (preparar.py)> <carpeta-de-apk>
set -uo pipefail
datos="$1"; apks="$2"; raiz="$PWD"; evid="$raiz/evidencia-perfil"; serie=emulator-5554; app=bo.aportaya.aportaya_movil
mkdir -p "$evid/capturas"
adb -s $serie wait-for-device
adb -s $serie reverse tcp:5099 tcp:5099
adb -s $serie shell settings put global hide_error_dialogs 1
python3 -I scripts/puente_telefono.py android $serie "$evid/capturas" 127.0.0.1 < "$datos/cuenta" &
trap 'kill $! 2>/dev/null' EXIT
for v in sin-arreglo con-arreglo; do
  adb -s $serie uninstall $app >/dev/null 2>&1 || true
  echo listo > "$evid/capturas/.manos"
  (cd apps/movil && timeout 480 flutter drive --profile --no-pub --no-start-paused -d $serie --driver=test_driver/telefono.dart \
    --use-application-binary="$apks/$v.apk" 2>&1) | tee "$evid/$v.log"
  echo "== $v"; grep -E 'FILA\||PASO\|' "$evid/$v.log" | sed -E 's/^I\/flutter[^:]*: //' | head -12
done
