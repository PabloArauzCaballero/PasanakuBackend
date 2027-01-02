#!/usr/bin/env bash
# Corre las pruebas de apps/movil/integration_test/ compiladas por compilar.sh en el emulador ya arrancado.
#   correr.sh <camara|pago|grupo|tienda> <carpeta-de-datos-fuera-del-repo> <carpeta-de-apk (compilar.sh)>
# Deja en evidencia-emulador/ las capturas y las líneas literales; sale distinto de 0 si algo no pasó.
set -uo pipefail
modo="${1:?camara|pago|grupo|tienda}"; datos="${2:?carpeta}"; apks="${3:?carpeta de apk}"
raiz="$(cd "$(dirname "$0")/../.." && pwd)"; evid="$raiz/evidencia-emulador/$modo"
mkdir -p "$evid/capturas"
serie=emulator-5554; app=bo.aportaya.aportaya_movil; fallo=0
adb -s $serie wait-for-device
adb -s $serie reverse tcp:5099 tcp:5099
# El lanzador del emulador sin GPU se cuelga y su cartel «isn't responding» tapa las capturas.
adb -s $serie shell settings put global hide_error_dialogs 1
adb -s $serie shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null
# El permiso de cámara se concede apenas la app queda instalada (nadie puede tocar el diálogo).
(while true; do adb -s $serie shell pm grant $app android.permission.CAMERA >/dev/null 2>&1; sleep 1; done) &
concede=$!
if [ "$modo" != camara ]; then cuenta="$datos/cuenta"; else cuenta="$datos/sin-cuenta"; printf '\n\n\n' > "$cuenta"; fi
[ "$modo" = grupo ] && export PUENTE_DATO="$(cat "$datos/codigo-lleno")"
python3 -I "$raiz/scripts/puente_telefono.py" android $serie "$evid/capturas" 127.0.0.1 < "$cuenta" &
puente=$!
trap 'kill $concede $puente 2>/dev/null' EXIT

probar() { # nombre de la prueba, sin extensión
  local log="$evid/$1.log"
  # Cada prueba con la app recién instalada: si la anterior no llegó a desinstalarla, quedaba su sesión y la
  # siguiente arrancaba en la pantalla de bloqueo (corrida 53141622664).
  adb -s $serie uninstall $app >/dev/null 2>&1 || true
  # flutter drive a veces no sale aunque la prueba ya terminó (corrida 53081065207): el tope deja leer el resultado.
  # Sin pausar al arrancar: al reanudar un aislado pausado el conector se cae a veces («Sentinel kind: Collected
  # from resume()», corridas 53086882825 y 53136337299) y la prueba no llega a empezar.
  (cd "$raiz/apps/movil" && timeout 480 flutter drive --no-pub --no-start-paused -d $serie --driver=test_driver/telefono.dart \
    --use-application-binary="$apks/$1.apk" 2>&1) |
    perl -pe 'BEGIN { $| = 1 } s/^I\/flutter\s*\(\s*\d+\):\s//' | tee "$log"
  local rc=${PIPESTATUS[0]}
  grep -E '^(FILA|CAPTURA)\|' "$log" >> "$evid/resumen.txt"
  echo "$1: flutter drive salió con $rc" >> "$evid/resumen.txt"
  # `recorrido()` atrapa la excepción y la escribe como FILA FAIL: el código de salida solo no alcanza.
  if [ "$rc" -ne 0 ] || grep -qE '^FILA\|[^|]+\|FAIL' "$log" || ! grep -qE '^FILA\|[^|]+\|PASS' "$log"; then fallo=1; fi
}

case "$modo" in
  camara) probar e02_camara_del_alta_test ;;
  pago)
    probar e01_pagar_qr_leido_test
    python3 "$raiz/scripts/emulador/preparar.py" saldo "$datos" | grep '^PREPARAR|SALDO' >> "$evid/resumen.txt" || fallo=1
    # Un solo débito de Bs 10 sobre los Bs 600 de la semilla, aun con dos toques y el mismo QR dos veces.
    grep -q 'PREPARAR|SALDO|.*"disponible": {"monto": "590.00"' "$evid/resumen.txt" || { echo "saldo: no bajó exactamente Bs 10" >> "$evid/resumen.txt"; fallo=1; }
    # Las pruebas «en teléfono» piden una confirmación a mano: la contesta este guion y las capturas se miran aparte.
    echo listo > "$evid/capturas/.manos"; probar t01_arranque_testflight_test
    echo listo > "$evid/capturas/.manos"; probar t10_recarga_capturas_test
    python3 "$raiz/scripts/emulador/preparar.py" saldo "$datos" | grep '^PREPARAR|SALDO' |
      sed 's/|SALDO|/|SALDO-TRAS-RECARGA|/' >> "$evid/resumen.txt" || fallo=1
    # Una sola acreditación de los Bs 50 de t10 sobre los Bs 590.
    grep -q 'PREPARAR|SALDO-TRAS-RECARGA|.*"disponible": {"monto": "640.00"' "$evid/resumen.txt" || { echo "saldo: la recarga no sumó exactamente Bs 50" >> "$evid/resumen.txt"; fallo=1; }
    probar e06_cobros_por_reclamar_test
    # La recarga en revisión: al ver la captura del QR, la base desechable recibe el cobro sin acreditar.
    (until [ -s "$evid/capturas/emulador-recarga-en-revision-qr.png" ]; do sleep 2; done
     python3 -I "$raiz/scripts/emulador/en_revision.py" >> "$evid/resumen.txt") &
    cobra=$!
    probar e07_recarga_en_revision_test
    kill $cobra 2>/dev/null
    grep -q '^PREPARAR|EN-REVISION|50' "$evid/resumen.txt" || { echo "en revisión: no se sembró el cobro de Bs 50" >> "$evid/resumen.txt"; fallo=1; }
    ;;
  grupo) probar e03_grupo_leido_y_lleno_test ;;
  tienda)
    probar e04_tienda_test
    docker stop aportaya-publicidad >/dev/null || fallo=1
    probar e05_tienda_apagada_test
    docker start aportaya-publicidad >/dev/null
    ;;
esac
free -h
echo "===== resumen ====="; cat "$evid/resumen.txt"
exit $fallo
