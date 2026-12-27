#!/usr/bin/env bash
# Verificación en teléfono real, con UN comando (dec11 lote15).
#   scripts/verificar_en_telefono.sh <android|ios> <device-id> [archivo_de_prueba.dart ...]
# Corre en orden las pruebas de apps/movil/integration_test/telefono/ contra TEST, sin imprimir secretos ni datos
# personales, y escribe docs/trabajo/2026-12-11-verificacion-en-telefono/evidencia/<plan>__<fila>.txt con PASS/FAIL
# literal. NO marca ninguna fila como HECHO: ese cierre lo decide Pablo mirando la evidencia (regla 30).
# Variables: TEST_HOST (por defecto el de TEST), PUENTE_IP (iOS: IP de la Mac en la red del teléfono),
#            ESPERA_HUMANA (segundos por paso con manos, 300), CAPTURAS (carpeta FUERA del repo).
set -uo pipefail
plataforma="${1:?uso: $0 <android|ios> <device-id> [pruebas...]}"; dispositivo="${2:?device-id}"; shift 2
case "$plataforma" in android|ios) ;; *) echo "plataforma debe ser android o ios" >&2; exit 2;; esac
raiz="$(cd "$(dirname "$0")/.." && pwd)"; movil="$raiz/apps/movil"
fecha="2026-12-11"; host="${TEST_HOST:-161.97.85.216}"; espera="${ESPERA_HUMANA:-300}"
evid="$raiz/docs/trabajo/$fecha-verificacion-en-telefono/evidencia"
capturas="${CAPTURAS:-$HOME/aportaya-capturas-telefono/$fecha}"
tmp="$(mktemp -d)"; mkdir -p "$evid" "$capturas"
puente_pid=""
limpiar() { [ -n "$puente_pid" ] && kill "$puente_pid" 2>/dev/null; [ "$plataforma" = android ] && adb -s "$dispositivo" reverse --remove tcp:5099 >/dev/null 2>&1; rm -rf "$tmp"; }
trap limpiar EXIT

# Pruebas en orden: archivo|modo (debug/profile/release). La 01 corre dos veces: debug y release (H1.S8.M4).
pruebas=(
  "t01_arranque_testflight_test.dart|debug" "t01_arranque_testflight_test.dart|release"
  "t05_rendimiento_test.dart|profile"
  "t10_recarga_capturas_test.dart|debug" "t04_candado_test.dart|debug" "t13_pin_del_sistema_test.dart|debug"
  "t06_visor_qr_test.dart|debug" "t11_enlace_de_grupo_test.dart|debug" "t07_deep_link_test.dart|debug"
  "t12_compartir_test.dart|debug" "t08_face_id_test.dart|debug" "t09_galeria_test.dart|debug"
  "t02_alta_atlas_test.dart|debug" "t03_umbrales_pose_test.dart|debug"
)
if [ "$#" -gt 0 ]; then sel=(); for p in "${pruebas[@]}"; do for a in "$@"; do [ "${p%%|*}" = "$a" ] && sel+=("$p"); done; done; pruebas=("${sel[@]}"); fi
# Android no tiene Face ID y iOS no tiene canal de compartir ni App Links: esas pruebas se omiten con motivo.
omitir() { case "$plataforma:$1" in android:t08_*|ios:t12_*|ios:t13_*) return 0;; esac; return 1; }

# Credenciales sintéticas: ssh a TEST → stdin del puente. Nunca a disco, a argumentos ni a pantalla.
if [ "$plataforma" = android ]; then escucha=127.0.0.1; adb -s "$dispositivo" reverse tcp:5099 tcp:5099 >/dev/null || { echo "adb reverse falló: ¿dispositivo conectado y autorizado?" >&2; exit 3; }; url_puente="http://127.0.0.1:5099"
else escucha="${PUENTE_IP:?en iOS indicá PUENTE_IP=<IP de la Mac en la red del teléfono>}"; url_puente="http://$escucha:5099"; fi
ssh -o BatchMode=yes "root@$host" '. /opt/aportaya/cuentas-test.txt; printf "%s\n%s\n%s\n" "$CUENTA_A_TELEFONO" "$CUENTA_A_CLAVE" "$CUENTA_A_TOTP"' \
  | python3 -I "$raiz/scripts/puente_telefono.py" "$plataforma" "$dispositivo" "$capturas" "$escucha" &
puente_pid=$!; sleep 2
kill -0 "$puente_pid" 2>/dev/null || { echo "el puente no arrancó (¿ssh a TEST?). Nada se ejecutó." >&2; exit 4; }

api="https://api.aportaya.$host.sslip.io/api/v1"; hosts="api.aportaya.$host.sslip.io"
cd "$movil" || exit 5
for entrada in "${pruebas[@]}"; do
  archivo="${entrada%%|*}"; modo="${entrada##*|}"; id="${archivo%%_*}"
  if omitir "$archivo"; then echo "[$id] omitida en $plataforma"; printf 'OMITIDA|%s|%s\n' "$archivo" "$plataforma" >> "$tmp/omitidas.txt"; continue; fi
  echo "=== $archivo ($modo) — seguí las instrucciones en la pantalla del teléfono ==="
  salida="$tmp/$id-$modo.log"
  # `flutter test` solo corre en debug: profile y release van por `flutter drive` con un driver mínimo. Ahí las
  # líneas llegan con el prefijo del log («I/flutter (123): » en Android, «flutter: » en iOS) y se le quita.
  if [ "$modo" = debug ]; then orden=(flutter test "integration_test/telefono/$archivo")
  else orden=(flutter drive "--$modo" --driver=test_driver/telefono.dart --target="integration_test/telefono/$archivo"); fi
  # CAPTURAS_PERMITIDAS apaga FLAG_SECURE para que las capturas de Android no salgan negras; la app lo ignora en release.
  "${orden[@]}" -d "$dispositivo" --no-pub --dart-define=CAPTURAS_PERMITIDAS=true \
    --dart-define=API="$api" --dart-define=HOSTS_PERMITIDOS="$hosts" --dart-define=PAGOS_DE_PRUEBA=true \
    --dart-define=PUENTE="$url_puente" --dart-define=ESPERA_HUMANA="$espera" 2>&1 \
    | perl -pe 'BEGIN { $| = 1 } s/^(?:I\/flutter\s*\(\s*\d+\):\s|flutter: )//' \
    | tee "$salida" | grep --line-buffered -E '^(FILA|MANOS|CAPTURA)\|'
  echo "flutter ${orden[1]} salió con ${PIPESTATUS[0]} ($archivo, $modo)" >> "$tmp/salidas.txt"
  echo "$archivo|$modo|$salida" >> "$tmp/corridas.txt"
done

# Evidencia por fila: se arma SOLO desde las líneas FILA| literales; se enmascara cualquier cosa con forma de secreto.
python3 -I - "$tmp" "$evid" "$plataforma" "$dispositivo" "$fecha" <<'PY'
import collections, os, re, sys
tmp, evid, plataforma, dispositivo, fecha = sys.argv[1:6]
filas = collections.OrderedDict()
def mask(s):
    s = re.sub(r"(?i)(token|secret|codigo|clave|password|totp)=\S+", r"\1=***", s)
    return re.sub(r"\d{8,}", "***", s)
corridas = open(os.path.join(tmp, "corridas.txt")).read().splitlines() if os.path.exists(os.path.join(tmp, "corridas.txt")) else []
for c in corridas:
    archivo, modo, log = c.split("|")
    vistas = set()
    for l in open(log, errors="replace"):
        if l.startswith(("FILA|", "MANOS|", "CAPTURA|")):
            p = l.rstrip("\n").split("|")
            fila = p[1]; vistas.add(fila)
            filas.setdefault(fila, []).append((archivo, modo, mask(l.rstrip("\n"))))
    for f in list(filas):
        pass
    if not vistas:
        filas.setdefault("(sin-salida)/" + archivo, []).append((archivo, modo, "FILA|(sin-salida)|FAIL|la prueba no produjo ninguna línea FILA (¿no compiló o no arrancó?)"))
resumen = []
for fila, lineas in filas.items():
    estados = [l.split("|")[2] for _, _, l in lineas if l.startswith("FILA|") and l.split("|")[2] in ("PASS", "FAIL")]
    veredicto = "PASS" if estados and all(e == "PASS" for e in estados) else "FAIL"
    nombre = re.sub(r"[^A-Za-z0-9._-]+", "__", fila.replace("/", "__")) + ".txt"
    with open(os.path.join(evid, nombre), "w") as f:
        f.write(f"fila: {fila}\nfecha: {fecha}\nplataforma: {plataforma}\ndispositivo: …{dispositivo[-4:]}\n")
        f.write("nota: veredicto de la PRUEBA; el estado de la fila en su PLAN.md lo decide Pablo con esta evidencia.\n\n")
        for archivo, modo, l in lineas:
            f.write(f"[{archivo} {modo}] {l}\n")
        f.write(f"\nVEREDICTO: {veredicto}\n")
    resumen.append((fila, veredicto))
omitidas = os.path.join(tmp, "omitidas.txt")
with open(os.path.join(evid, "_RESUMEN.txt"), "w") as f:
    f.write(f"plataforma: {plataforma} · fecha: {fecha}\n")
    for fila, v in resumen:
        f.write(f"{v}  {fila}\n")
    if os.path.exists(omitidas):
        f.write("\nomitidas (no aplican a la plataforma):\n" + open(omitidas).read())
print(open(os.path.join(evid, "_RESUMEN.txt")).read())
PY
echo "Evidencia en: $evid  ·  Capturas (fuera del repo) en: $capturas"
# Sin resumen, o sin ninguna fila que haya pasado, no se probo nada: no es un verde.
if ! grep -q '^PASS ' "$evid/_RESUMEN.txt"; then echo "no se probo ninguna fila" >&2; exit 5; fi
! grep -q '^FAIL ' "$evid/_RESUMEN.txt"
