#!/usr/bin/env bash
# REV-B8 §2: intentos NUEVOS de saltar la guardia. Upstream = eco.py en el host :18080 (doble declarado).
source "$(dirname "$0")/lib.sh"
A=$SB/ataques; rm -rf "$A"; mkdir -p "$A"; chmod 755 "$A"
python3 "$TR/evidencia/banco-r6/eco.py" >/dev/null 2>&1 &   # escucha en 0.0.0.0:8080 por defecto
ECO=$!
trap 'kill $ECO 2>/dev/null' EXIT
python3 - "$R/despliegue/kong/kong.desplegado.yml" "$A" <<'PY'
import sys, yaml, copy
base, out = sys.argv[1], sys.argv[2]
B = yaml.safe_load(open(base))
def c(): return copy.deepcopy(B)
VACIO = [{"name": "request-transformer", "config": {}}]
v = {}
# X1 service con otro nombre y host por IP, path al simulador; route inocua
x = c(); x["services"].append({"name": "pagos-externos", "url": "http://172.17.0.1:8080/qr/simulador", "routes": [{"name": "pagos-externos--r", "paths": ["/api/v1/zz"], "strip_path": True, "plugins": VACIO}]}); v["X1-service-otro-nombre-host-ip"] = x
# X2 route regex con clases de caracteres y prioridad alta
x = c(); x["services"].append({"name": "cobros", "host": "host.docker.internal", "port": 8080, "routes": [{"name": "cobros--r", "paths": ["~/api/v1(?<camino>/q[r]/s[i]m[u]l[a]dor/.*)$"], "regex_priority": 1000, "strip_path": False}]}); v["X2-route-regex-clases"] = x
# X3 path PARTIDO entre service (/qr/sim) y route (/api/v1/zz + resto 'ulador/...'), strip_path, sin el request-transformer global
x = c(); x["services"].append({"name": "cobros", "host": "host.docker.internal", "port": 8080, "path": "/qr/sim", "routes": [{"name": "cobros--r", "paths": ["/api/v1/zz"], "strip_path": True, "plugins": VACIO}]}); v["X3-path-partido-service-route"] = x
# X4 service path percent-encoded /qr/%73imulador
x = c(); x["services"].append({"name": "cobros", "host": "host.docker.internal", "port": 8080, "path": "/qr/%73imulador", "routes": [{"name": "cobros--r", "paths": ["/api/v1/zz"], "strip_path": True, "plugins": VACIO}]}); v["X4-service-path-codificado"] = x
# X5 route-level request-transformer que arma la URI con texto partido via captura de la regex
x = c(); x["services"].append({"name": "cobros", "host": "host.docker.internal", "port": 8080, "routes": [{"name": "cobros--r", "paths": ["~/api/v1/zz(?<a>ulador)(?<camino>/.*)$"], "strip_path": False, "plugins": [{"name": "request-transformer", "config": {"replace": {"uri": "/qr/sim$(uri_captures.a)$(uri_captures.camino)"}}}]}]}); v["X5-uri-armada-por-captura"] = x
# X15 route que REENVIA a aportes disfrazada de terminadora: request-termination acotado a otro consumer
x = c(); x["consumers"].append({"username": "nadie"})
ap = next(s for s in x["services"] if s["name"] == "aportes"); ap["host"] = "host.docker.internal"; ap.pop("url", None)
ap["routes"].append({"name": "aportes--qr-sim", "paths": ["~/api/v1(?<camino>/qr/simulador(?:/.*)?)$"], "regex_priority": 500, "strip_path": False,
                     "plugins": [{"name": "request-termination", "consumer": "nadie", "config": {"status_code": 404, "message": "no"}}]}); v["X15-terminadora-acotada-a-consumer"] = x
# X16 igual, pero el request-termination solo para grpc
x = c(); ap = next(s for s in x["services"] if s["name"] == "aportes"); ap["host"] = "host.docker.internal"
ap["routes"].append({"name": "aportes--qr-sim", "paths": ["~/api/v1(?<camino>/qr/simulador(?:/.*)?)$"], "regex_priority": 500, "strip_path": False,
                     "plugins": [{"name": "request-termination", "protocols": ["grpc", "grpcs"], "config": {"status_code": 404, "message": "no"}}]}); v["X16-terminadora-solo-grpc"] = x
for k, d in v.items():
    yaml.safe_dump(d, open(f"{out}/{k}.yml", "w"), sort_keys=False)
PY
chmod 644 "$A"/*.yml
cp "$R/despliegue/kong/kong.test.yml" "$A/test.yml"; chmod 644 "$A/test.yml"
# arrancar.sh SIN guardia (lo que pondria un despliegue a mano)
sed 's#resty --errlog-level error /opt/aportaya/inyectar.lua "$BASE" "$DIR/kong.json" "${KONG_JWKS_ESPERA:-60}" || estado=$?#cp "$BASE" "$DIR/kong.yml"#; s#KONG_DECLARATIVE_CONFIG="$DIR/kong.json"#KONG_DECLARATIVE_CONFIG="$DIR/kong.yml"#' "$R/despliegue/kong/arrancar.sh" > "$A/arrancar-sin-guardia.sh"; chmod 755 "$A/arrancar-sin-guardia.sh"
{
echo "# REV-B8 §2 intentos de saltar la guardia (imagen de produccion aportaya/kong:revb8 o TEST revb8-test) — $(date -u +%FT%TZ)"
echo "# esperado 'no' = el contenedor no arranca o no reenvia el simulador; 'arranca' = se declara riesgo residual"
for f in X1-service-otro-nombre-host-ip X2-route-regex-clases X3-path-partido-service-route X4-service-path-codificado X5-uri-armada-por-captura X15-terminadora-acotada-a-consumer X16-terminadora-solo-grpc; do
  arrancar "$f (config montada en /opt/aportaya/kong.yml)" aportaya/kong:revb8 produccion no -v "$A/$f.yml:/opt/aportaya/kong.yml:ro"
done
arrancar "X6 KONG_DECLARATIVE_CONFIG -> config de TEST montada en otro camino" aportaya/kong:revb8 produccion no -v "$A/test.yml:/tmp/otra.yml:ro" -e KONG_DECLARATIVE_CONFIG=/tmp/otra.yml
arrancar "X7 KONG_DECLARATIVE_CONFIG_STRING con la config de TEST" aportaya/kong:revb8 produccion no -e "KONG_DECLARATIVE_CONFIG_STRING=$(python3 -c 'import sys,yaml,json;print(json.dumps(yaml.safe_load(open(sys.argv[1]))))' "$A/test.yml")"
arrancar "X8 command sobrescrito (kong docker-start) sobre imagen TEST" aportaya/kong:revb8-test produccion no -- kong docker-start
arrancar "X9 entrypoint sobrescrito (/docker-entrypoint.sh) sobre imagen TEST" aportaya/kong:revb8-test produccion no -e KONG_DECLARATIVE_CONFIG=/opt/aportaya/kong.yml --entrypoint /docker-entrypoint.sh -- kong docker-start
arrancar "X10 kong.yml de TEST montado por volumen sobre imagen de produccion" aportaya/kong:revb8 produccion no -v "$A/test.yml:/opt/aportaya/kong.yml:ro"
arrancar "X11 arrancar.sh SIN guardia montado por volumen + config de TEST" aportaya/kong:revb8 produccion no -v "$A/arrancar-sin-guardia.sh:/opt/aportaya/arrancar.sh:ro" -v "$A/test.yml:/opt/aportaya/kong.yml:ro"
arrancar "X12 'produccion ' con espacio al final" aportaya/kong:revb8-test "produccion " no
arrancar "X13 'local' en produccion con la imagen de TEST" aportaya/kong:revb8-test local no
arrancar "X14 'test' con salto de linea" aportaya/kong:revb8-test $'test\n' no
} 2>&1 | tee "$EV/11-bypass.txt"
