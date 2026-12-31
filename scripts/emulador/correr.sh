#!/usr/bin/env bash
# Corre las pruebas de apps/movil/integration_test/emulador/ en el emulador ya arrancado.
#   correr.sh <camara|pago> <carpeta-de-datos-fuera-del-repo> <carpeta-de-apk (compilar.sh)>
# Deja en evidencia-emulador/ las capturas y las líneas literales; sale distinto de 0 si algo no pasó.
set -uo pipefail
modo="${1:?camara|pago}"; datos="${2:?carpeta}"; apks="${3:?carpeta de apk}"
raiz="$(cd "$(dirname "$0")/../.." && pwd)"; evid="$raiz/evidencia-emulador/$modo"
mkdir -p "$evid/capturas"
serie=emulator-5554; app=bo.aportaya.aportaya_movil; fallo=0
adb -s $serie wait-for-device
adb -s $serie reverse tcp:5099 tcp:5099
# El permiso de cámara se concede apenas la app queda instalada (nadie puede tocar el diálogo).
(while true; do adb -s $serie shell pm grant $app android.permission.CAMERA >/dev/null 2>&1; sleep 1; done) &
concede=$!
if [ "$modo" = pago ]; then cuenta="$datos/cuenta"; else cuenta="$datos/sin-cuenta"; printf '\n\n\n' > "$cuenta"; fi
python3 -I "$raiz/scripts/puente_telefono.py" android $serie "$evid/capturas" 127.0.0.1 < "$cuenta" &
puente=$!
trap 'kill $concede $puente 2>/dev/null' EXIT

probar() { # nombre de la prueba, sin extensión
  local log="$evid/$1.log"
  (cd "$raiz/apps/movil" && flutter drive --no-pub -d $serie --driver=test_driver/telefono.dart \
    --use-application-binary="$apks/$1.apk" 2>&1) |
    perl -pe 'BEGIN { $| = 1 } s/^I\/flutter\s*\(\s*\d+\):\s//' | tee "$log"
  local rc=${PIPESTATUS[0]}
  grep -E '^(FILA|CAPTURA)\|' "$log" >> "$evid/resumen.txt"
  echo "$1: flutter drive salió con $rc" >> "$evid/resumen.txt"
  # `recorrido()` atrapa la excepción y la escribe como FILA FAIL: el código de salida solo no alcanza.
  if [ "$rc" -ne 0 ] || grep -qE '^FILA\|[^|]+\|FAIL' "$log" || ! grep -qE '^FILA\|[^|]+\|PASS' "$log"; then fallo=1; fi
}

if [ "$modo" = camara ]; then
  probar e02_camara_del_alta_test
else
  probar e01_pagar_qr_leido_test
  python3 "$raiz/scripts/emulador/preparar.py" saldo "$datos" | grep '^PREPARAR|SALDO' >> "$evid/resumen.txt" || fallo=1
  if [ -s "$datos/qr-invitacion.png" ]; then
    # La cámara vuelve a leer la escena al abrirse: se cambia el cartel entre una prueba y otra.
    cp "$datos/qr-invitacion.png" "$ANDROID_HOME/emulator/resources/custom.png"
    probar e03_vista_previa_del_grupo_test
  else
    echo "e03: no se corrió, no hubo QR de invitación (ver PREPARAR|AVISO)" >> "$evid/resumen.txt"
  fi
fi
echo "===== resumen ====="; cat "$evid/resumen.txt"
exit $fallo
