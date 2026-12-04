#!/usr/bin/env bash
# Prueba de la guardia de arranque de aportaya/kong (H3.S2.M6, ronda 8): fuera de `local`/`test` (y SIN
# APORTAYA_ENTORNO, que cuenta como produccion) el contenedor no arranca si su config alcanza /qr/simulador.
# La guardia vive en inyectar.lua y no depende de como se construyo la imagen; por eso se prueba montando
# configs distintas sobre /opt/aportaya/kong.yml de la imagen que se recibe.
#
#   despliegue/kong/probar_guardia.sh <imagen>      (lo corre construir_produccion.sh -> CI, paso 6k)
#
# Tres niveles (regla 65):
#   correcto: kong.desplegado.yml + produccion -> arranca y sirve (version 200, /qr/simulador 404 del borde)
#   limite:   kong.test.yml SIN la variable -> no arranca · kong.test.yml + test -> arranca · + local -> pasa
#   invalido: kong.test.yml y kong.yml con produccion/staging/vacia, y variantes que esquivan el texto
#             (regex ofuscada, terminadora de menor prioridad, sin terminadora, prefijo plano, con methods,
#             service con path) -> exit 4 y Kong no responde.
# Sale 0 solo si TODOS los casos dan lo esperado. Sin red externa, sin claves (JWKS_URI ausente: exit 3 = arranca).
set -Euo pipefail

IMAGEN="${1:?uso: probar_guardia.sh <imagen>}"
DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
TMP="$(mktemp -d)"
NOMBRE="guardia-kong-$$"
trap 'docker rm -f "$NOMBRE" >/dev/null 2>&1; rm -rf "$TMP"' EXIT
chmod 755 "$TMP"
fallas=0
CORS=https://app.example.test

# --- variantes sinteticas de kong.desplegado.yml: las 5 primeras esquivan el chequeo de TEXTO (no dicen
#     `simul`) y tiene que atraparlas el de ROUTER; las 3 ultimas caen por el texto --------------------
python3 - "$DIR/kong.desplegado.yml" "$TMP" <<'PY'
import sys, yaml
base, out = sys.argv[1], sys.argv[2]
def cargar(): return yaml.safe_load(open(base))
def term(c): return next(r for r in c["routes"] if r["name"] == "gateway--simulador-fuera-de-produccion")
def aportes(c): return next(s for s in c["services"] if s["name"] == "aportes")
def ruta(nombre, caminos, **extra):
    r = {"name": nombre, "paths": caminos, "strip_path": False, "regex_priority": 150}; r.update(extra); return r
v = {}
c = cargar(); aportes(c)["routes"].append(ruta("aportes--pasarela-ofuscada", ["~/api/v1(?<camino>/qr/s.mulador/.*)$"], regex_priority=500)); v["regex-ofuscada-prioridad-mayor"] = c
c = cargar(); term(c)["regex_priority"] = 50; v["terminadora-por-debajo-de-qr"] = c
c = cargar(); c["routes"] = [r for r in c["routes"] if r["name"] != "gateway--simulador-fuera-de-produccion"]; v["sin-terminadora"] = c
c = cargar(); aportes(c)["routes"].append({"name": "aportes--prefijo", "paths": ["/api/v1/qr/s"], "strip_path": False}); v["prefijo-plano"] = c
c = cargar(); aportes(c)["routes"].append(ruta("aportes--con-metodo", ["~/api/v1(?<camino>/qr/s[i]mulador/.*)$"], methods=["POST"], regex_priority=0)); v["con-methods"] = c
c = cargar(); t = term(c); t["plugins"] = [p for p in t["plugins"] if p["name"] != "request-termination"]; v["terminadora-sin-termination"] = c
c = cargar(); t = term(c); [p.setdefault("config", {}).update({"trigger": "x-cortar"}) for p in t["plugins"] if p["name"] == "request-termination"]; v["terminadora-con-trigger"] = c
c = cargar(); aportes(c)["path"] = "/qr/simulador"; v["service-con-path"] = c
for k, c in v.items():
    yaml.safe_dump(c, open(f"{out}/{k}.yml", "w"), sort_keys=False)
PY

# inyectar <config> <entorno|AUSENTE|VACIO> -> exit de la guardia (sin arrancar Kong)
inyectar() {
  local env=(-e APORTAYA_CORS_ORIGENES="$CORS")
  case "$2" in AUSENTE) ;; VACIO) env+=(-e APORTAYA_ENTORNO=) ;; *) env+=(-e "APORTAYA_ENTORNO=$2") ;; esac
  docker run --rm "${env[@]}" -v "$1:/opt/aportaya/kong.yml:ro" --entrypoint resty "$IMAGEN" \
    --errlog-level error /opt/aportaya/inyectar.lua /opt/aportaya/kong.yml /tmp/k.json 0 >/dev/null 2>"$TMP/err"
}

caso() { # caso <descripcion> <config> <entorno> <arranca|no>
  local e=0; inyectar "$2" "$3" || e=$?
  local ok=0
  if [ "$4" = arranca ]; then { [ "$e" -eq 0 ] || [ "$e" -eq 3 ]; } && ok=1
  else [ "$e" -eq 4 ] && grep -q "NO SE ARRANCA" "$TMP/err" && ok=1; fi
  if [ "$ok" -eq 1 ]; then echo "PASS  $1 (entorno=$3, exit $e)"
  else echo "FALLA $1 (entorno=$3, exit $e, esperado: $4): $(tail -1 "$TMP/err")"; fallas=$((fallas + 1)); fi
}

# contenedor <descripcion> <config> <entorno> <arranca|no>: arranque COMPLETO de la imagen (ENTRYPOINT real)
contenedor() {
  local env=(-e APORTAYA_CORS_ORIGENES="$CORS" -e KONG_JWKS_ESPERA=0 -e KONG_PROXY_LISTEN=0.0.0.0:8000)
  case "$3" in AUSENTE) ;; *) env+=(-e "APORTAYA_ENTORNO=$3") ;; esac
  docker rm -f "$NOMBRE" >/dev/null 2>&1
  docker run -d --name "$NOMBRE" -p 127.0.0.1::8000 "${env[@]}" -v "$2:/opt/aportaya/kong.yml:ro" "$IMAGEN" >/dev/null
  local estado="" i url=""
  for i in $(seq 1 60); do # espera por condicion: o termina, o el proxy responde
    estado="$(docker inspect -f '{{.State.Status}}' "$NOMBRE")"
    [ "$estado" = exited ] && break
    url="http://$(docker port "$NOMBRE" 8000/tcp | head -1)"
    curl -s -o /dev/null --max-time 2 "$url/api/v1/version" && break
    sleep 1
  done
  local ok=0 detalle
  if [ "$4" = arranca ]; then
    local v s
    v="$(curl -s -o /dev/null --max-time 5 -w '%{http_code}' "$url/api/v1/version")"
    s="$(curl -s -o /dev/null --max-time 5 -w '%{http_code}' -X POST "$url/api/v1/qr/simulador/pagos/U")"
    detalle="estado=$estado version=$v simulador=$s"
    [ "$estado" = running ] && [ "$v" = 200 ] && ok=1
    # con la config de produccion el borde corta /qr/simulador (404); con la de test lo protege el jwt (401)
    case "$2" in *desplegado*) [ "$s" = 404 ] || ok=0 ;; *) [ "$s" = 401 ] || ok=0 ;; esac
  else
    local codigo
    codigo="$(docker inspect -f '{{.State.ExitCode}}' "$NOMBRE")"
    detalle="estado=$estado exit=$codigo"
    [ "$estado" = exited ] && [ "$codigo" -ne 0 ] && docker logs "$NOMBRE" 2>&1 | grep -q "NO SE ARRANCA" && ok=1
  fi
  if [ "$ok" -eq 1 ]; then echo "PASS  contenedor $1 (entorno=$3, $detalle)"
  else echo "FALLA contenedor $1 (entorno=$3, $detalle, esperado: $4)"; docker logs "$NOMBRE" 2>&1 | tail -3; fallas=$((fallas + 1)); fi
  docker rm -f "$NOMBRE" >/dev/null 2>&1
}

D="$DIR/kong.desplegado.yml"; T="$DIR/kong.test.yml"; L="$DIR/kong.yml"
echo "== correcto"
caso "produccion sin simulador" "$D" produccion arranca
caso "produccion sin simulador, sin la variable" "$D" AUSENTE arranca
contenedor "produccion sin simulador" "$D" produccion arranca
echo "== limite"
caso "config de TEST sin la variable" "$T" AUSENTE no
caso "config de TEST con la variable vacia" "$T" VACIO no
caso "config de TEST en test" "$T" test arranca
caso "config de TEST en local" "$T" local arranca
caso "config local en local" "$L" local arranca
contenedor "config de TEST sin la variable" "$T" AUSENTE no
contenedor "config de TEST en test" "$T" test arranca
echo "== invalido"
for ent in produccion staging Local TEST; do caso "config de TEST" "$T" "$ent" no; done
caso "config local" "$L" produccion no
for v in "$TMP"/*.yml; do caso "variante $(basename "$v" .yml)" "$v" produccion no; done
contenedor "config de TEST en produccion" "$T" produccion no

if [ "$fallas" -ne 0 ]; then echo "GUARDIA: $fallas caso(s) en FALLA" >&2; exit 1; fi
echo "GUARDIA OK: $IMAGEN no arranca con la pasarela simulada fuera de local/test"
