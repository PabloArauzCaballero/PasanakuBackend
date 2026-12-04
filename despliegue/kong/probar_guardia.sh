#!/usr/bin/env bash
# Prueba de la guardia de arranque de aportaya/kong (H3.S2.M6, ronda 8; H3.S2.M7): fuera de `local`/`test` (y SIN
# APORTAYA_ENTORNO, que cuenta como produccion) el contenedor no arranca si su config alcanza una ruta solo-TEST de
# rutas-solo-test.yml (/qr/simulador y /cuentas-bancarias/{id}/verificacion-de-prueba).
# La guardia vive en inyectar.lua y no depende de como se construyo la imagen; por eso se prueba montando
# configs distintas sobre /opt/aportaya/kong.yml de la imagen que se recibe.
#
#   despliegue/kong/probar_guardia.sh <imagen>      (lo corre construir_produccion.sh -> CI, paso 6k)
#
# Tres niveles (regla 65):
#   correcto: kong.desplegado.yml + produccion -> arranca y sirve (version 200, las dos rutas solo-TEST 404 del borde)
#   limite:   kong.test.yml SIN la variable -> no arranca · kong.test.yml + test -> arranca · + local -> pasa
#   invalido: kong.test.yml y kong.yml con produccion/staging/vacia, y variantes que esquivan el texto
#             (regex ofuscada, terminadora de menor prioridad, sin terminadora, prefijo plano, con methods,
#             service con path) -> exit 4 y Kong no responde. H3.S2.M7: lo mismo para verificacion-de-prueba, y X15
#             (route de un service con request-termination acotado a un consumer) con sus primos: termination
#             acotado a consumer, consumer_group o solo grpc, route del borde que nombra un service, y terminadora
#             metida dentro de un service. Ronda 2: Y1/Y2 (regex que esquivan las sondas C/U y calzan UUID), Y4
#             (lo mismo con methods), Y5 (regex_priority que desborda en get_priority) y la terminadora recortada a
#             ids cortos. Limite que SI arranca: terminadoras en 4095, route ajena con methods y prioridad 4096.
#             Ronda 3: lista blanca del camino al upstream. R1-R7 (replace.uri con capturas o expresion, service.path con
#             %69, pre-/post-function, captura `camino` que no es el sufijo, service.path + strip_path, service.url +
#             path_handling) y W* (cada pieza sola) -> exit 4. Limite que arranca: campos y plugins que no tocan el camino.
#             H3.S2.M8: post-function del error del borde con otro codigo, otra fase, dos funciones, en una route o
#             acotado -> exit 4 (el del generador, global, es el de kong.desplegado.yml: arranca en `correcto`).
# Sale 0 solo si TODOS los casos dan lo esperado. Sin red externa, sin claves (JWKS_URI ausente: exit 3 = arranca).
set -Euo pipefail

IMAGEN="${1:?uso: probar_guardia.sh <imagen>}"
DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
TMP="$(mktemp -d)"
NOMBRE="guardia-kong-$$"
trap 'docker rm -f "$NOMBRE" >/dev/null 2>&1; rm -rf "$TMP"' EXIT
mkdir "$TMP/arranca"; chmod 755 "$TMP" "$TMP/arranca"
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
# H3.S2.M7 (a): la verificacion de cuenta de prueba de entregas, igual que el simulador.
def vterm(c): return next(r for r in c["routes"] if r["name"] == "gateway--verificacion-de-prueba-fuera-de-produccion")
def entregas(c): return next(s for s in c["services"] if s["name"] == "entregas")
c = cargar(); c["routes"] = [r for r in c["routes"] if r is not vterm(c)]; v["vp-sin-terminadora"] = c
c = cargar(); vterm(c)["regex_priority"] = 50; v["vp-terminadora-por-debajo-de-cuentas"] = c
c = cargar(); entregas(c)["routes"].append(ruta("entregas--vp", ["~/api/v1(?<camino>/cuentas-bancarias/[^/]+/verificacion-de-prueba)$"], regex_priority=300)); v["vp-route-explicita"] = c
c = cargar(); entregas(c)["routes"].append(ruta("entregas--vp-ofuscada", ["~/api/v1(?<camino>/cuentas-bancarias/[^/]+/verificaci.n-de-prueb[a])$"], regex_priority=500)); v["vp-regex-ofuscada-prioridad-mayor"] = c
c = cargar(); entregas(c)["path"] = "/cuentas-bancarias/x/verificacion-de-prueba"; v["vp-service-con-path"] = c
# H3.S2.M7 (b): X15 tal cual lo armo REV-B8 (banco/s5.sh) y sus primos. Ninguno dice `simul` fuera de una route que
# la guardia vieja tomaba por terminadora: solo el alcance del plugin (o de la route) los delata.
def acotar(c, **campos):
    for p in term(c)["plugins"]:
        if p["name"] == "request-termination": p.update(campos)
c = cargar(); c["consumers"].append({"username": "nadie"})
aportes(c)["routes"].append({"name": "aportes--qr-sim", "paths": ["~/api/v1(?<camino>/qr/simulador(?:/.*)?)$"], "regex_priority": 500, "strip_path": False,
                             "plugins": [{"name": "request-termination", "consumer": "nadie", "config": {"status_code": 404, "message": "no"}}]}); v["x15-route-de-aportes-con-termination-acotado"] = c
c = cargar(); c["consumers"].append({"username": "nadie"})
entregas(c)["routes"].append({"name": "entregas--vp", "paths": ["~/api/v1(?<camino>/cuentas-bancarias/[^/]+/verificacion-de-prueba)$"], "regex_priority": 500, "strip_path": False,
                              "plugins": [{"name": "request-termination", "consumer": "nadie", "config": {"status_code": 404, "message": "no"}}]}); v["x15-route-de-entregas-con-termination-acotado"] = c
c = cargar(); c["consumers"].append({"username": "nadie"}); acotar(c, consumer="nadie"); v["x15-terminadora-del-borde-acotada-a-consumer"] = c
c = cargar(); acotar(c, consumer_group="nadie"); v["x15-terminadora-del-borde-acotada-a-consumer-group"] = c
c = cargar(); acotar(c, protocols=["grpc", "grpcs"]); v["x16-terminadora-del-borde-solo-grpc"] = c
c = cargar(); term(c)["service"] = "aportes"; v["x15-terminadora-del-borde-que-nombra-un-service"] = c
c = cargar(); t = term(c); c["routes"].remove(t); aportes(c)["routes"].append(t); v["x15-terminadora-dentro-de-un-service"] = c
# Ronda 3: las dos anteriores tambien en una forma que la lista blanca admite (strip_path false, path del generador, sin
# request-transformer), para que lo unico que las frene sea que una route con service no es terminadora (si no, la lista
# blanca las tapa y los mutantes M3/M4 de la ronda 2 sobreviven).
def corte_con_forma_del_generador(c):  # se SUMA a la terminadora del borde: con el mutante, se saltea el texto
    return {"name": "aportes--corta-qr-sim", "paths": ["~/api/v1(?<camino>/qr/simulador(?:/.*)?)$"], "strip_path": False, "regex_priority": 400,
            "plugins": [{"name": "request-termination", "config": {"status_code": 404, "message": "no"}}]}
c = cargar(); r = corte_con_forma_del_generador(c); r["service"] = "aportes"; c["routes"].append(r); v["x15b-corte-de-primer-nivel-que-nombra-un-service"] = c
c = cargar(); aportes(c)["routes"].append(corte_con_forma_del_generador(c)); v["x15b-corte-dentro-de-un-service"] = c
# H3.S2.M7, ronda 2 (FAIL del revisor): regex que esquivan las sondas C/U y calzan los UUID reales. Y1/Y2 tal como
# los armo el revisor (regex_priority 9999); Y4/Y5 esquivan ademas el arreglo de comparar regex_priority crudo:
# Y4 gana por peso de match (methods), Y5 por el desborde de get_priority (4096 -> la maxima, 8192 -> 0).
Y1 = "~/api/v1(?<camino>/cuentas\\-bancarias/[0-9a-f-]{36}/verificaci[o]n\\-de\\-prueba)$"
Y2 = "~/api/v1(?<camino>/qr/s[i]mulador/pagos/[^U/][^/]*)$"
# Y1b/Y2b: lo mismo esquivando TAMBIEN la sonda con UUID (7d1c...): solo las frena el chequeo sin sondas (c).
Y1B = Y1.replace("[0-9a-f-]{36}", "[0-689a-f][0-9a-f-]{35}")
Y2B = Y2.replace("[^U/][^/]*", "[0-689a-f][^/]*")
def terminadoras(c): return [r for r in c["routes"] if r["name"].endswith("-fuera-de-produccion")]
c = cargar(); entregas(c)["routes"].append(ruta("entregas--y1", [Y1], regex_priority=9999)); v["y1-vp-uuid-prioridad-9999"] = c
c = cargar(); aportes(c)["routes"].append(ruta("aportes--y2", [Y2], regex_priority=9999)); v["y2-simulador-sin-U-prioridad-9999"] = c
c = cargar(); entregas(c)["routes"].append(ruta("entregas--y1b", [Y1B], regex_priority=9999)); v["y1b-vp-uuid-sin-sonda-prioridad-9999"] = c
c = cargar(); aportes(c)["routes"].append(ruta("aportes--y2b", [Y2B], regex_priority=9999)); v["y2b-simulador-sin-sonda-prioridad-9999"] = c
c = cargar(); entregas(c)["routes"].append(ruta("entregas--y4", [Y1B], methods=["POST"], regex_priority=0)); v["y4-vp-uuid-con-methods-prioridad-0"] = c
c = cargar(); [t.update(regex_priority=8192) for t in terminadoras(c)]; entregas(c)["routes"].append(ruta("entregas--y5", [Y1B], regex_priority=4096)); v["y5-vp-uuid-4096-terminadoras-8192"] = c
c = cargar(); [t.update(regex_priority=8192) for t in terminadoras(c)]; v["y5-terminadoras-8192-desbordan-a-0"] = c
# La terminadora de entregas recortada a ids cortos: solo la sonda con UUID la delata.
c = cargar(); t = vterm(c); t["paths"] = [x.replace("+[^/]*(?:/|%2f)+verificacion", "+[^/-]{1,8}(?:/|%2f)+verificacion") for x in t["paths"]]; v["vp-terminadora-solo-ids-cortos"] = c
# H3.S2.M7, ronda 3 (lista blanca del camino al upstream). R1-R7: reescrituras que en Kong 3.9.1 real entregan la ruta
# solo-TEST al upstream sin decir la marca (evidencia/H3.S2.M7.txt §R3.1). W*: cada pieza de la lista blanca sola (lo
# demas de la config queda como lo emite el generador), para que cada mutante tenga un caso que lo delate.
RT_VACIO = {"name": "request-transformer", "config": {}}
def rt(uri): return {"name": "request-transformer", "config": {"replace": {"uri": uri}}}
def r_qr(c): return next(r for r in aportes(c)["routes"] if r["name"] == "aportes--qr")
def glob(c, nombre): return next(p for p in c["plugins"] if p["name"] == nombre)
c = cargar(); aportes(c)["routes"].append(ruta("aportes--zz", ["~/api/v1(?<camino>/zz/(?<a>[^/]+)/(?<b>[^/]+)(?<c>/.*))$"], regex_priority=100,
    plugins=[rt("/$(uri_captures.a)/$(uri_captures.b)$(uri_captures.c)")])); v["r1-replace-uri-con-capturas"] = c
c = cargar(); aportes(c)["routes"].append(ruta("aportes--zz1b", ["~/api/v1(?<camino>/zz1b(?:/.*)?)$"], regex_priority=100,
    plugins=[rt('/qr/si$("mul")ador$(uri_captures.camino:sub(6))')])); v["r1b-replace-uri-de-route-con-expresion"] = c
c = cargar(); c["services"].append({"name": "zz-aportes", "protocol": "http", "host": "aportes.upstream", "port": 8080, "path": "/qr/s%69mulador",
    "routes": [{"name": "zz-aportes--x", "paths": ["~/api/v1/zz2"], "strip_path": True, "regex_priority": 100, "plugins": [RT_VACIO]}]}); v["r2-service-path-pct69"] = c
c = cargar(); aportes(c)["routes"].append(ruta("aportes--zz3", ["~/api/v1(?<camino>/zz3(?:/.*)?)$"], regex_priority=100, plugins=[
    {"name": "pre-function", "config": {"access": ['kong.service.request.set_path("/qr/si" .. "mulador" .. kong.request.get_path():sub(#"/api/v1/zz3" + 1))']}}, RT_VACIO])); v["r3-pre-function-de-route-set-path"] = c
c = cargar(); entregas(c)["routes"].append(ruta("entregas--zz4", ["~/api/v1/zz4(?<camino>/.*)$"], regex_priority=0)); v["r4-captura-global-que-no-es-el-sufijo"] = c
c = cargar(); c["services"].append({"name": "zz-entregas", "protocol": "http", "host": "entregas.upstream", "port": 8080, "path": "/cuentas-bancarias",
    "routes": [{"name": "zz-entregas--x", "paths": ["~/api/v1/zz5"], "strip_path": True, "regex_priority": 100, "plugins": [RT_VACIO]}]}); v["r5-service-path-sin-marca-y-strip-path"] = c
c = cargar(); aportes(c)["routes"].append(ruta("aportes--zz6", ["~/api/v1(?<camino>/zz6(?:/.*)?)$"], regex_priority=100, plugins=[
    {"name": "post-function", "config": {"access": ['ngx.var.upstream_uri = "/qr/si" .. "mulador" .. kong.request.get_path():sub(#"/api/v1/zz6" + 1)']}}])); v["r6-post-function-upstream-uri"] = c
c = cargar(); c["services"].append({"name": "zz-entregas-url", "url": "http://entregas.upstream:8080/cuentas-bancarias/",
    "routes": [{"name": "zz-entregas-url--x", "paths": ["~/api/v1/zz7"], "strip_path": True, "path_handling": "v1", "regex_priority": 100, "plugins": [RT_VACIO]}]}); v["r7-service-url-y-path-handling-v1"] = c
c = cargar(); c["filter_chains"] = [{"name": "f", "service": "aportes", "filters": [{"name": "reescribe"}]}]; v["w-entidad-fuera-de-la-lista-filter-chains"] = c
c = cargar(); aportes(c)["path"] = "/qr/s%69mulador"; v["w-service-path"] = c
c = cargar(); aportes(c)["url"] = "http://aportes.upstream:8080/cuentas-bancarias"; v["w-service-url"] = c
c = cargar(); r_qr(c)["path_handling"] = "v1"; v["w-route-path-handling"] = c
c = cargar(); c["routes"].append({"name": "w-expression", "expression": 'http.path ^= "/api/v1/qr/s"', "paths": ["~/api/v1(?<camino>/zz(?:/.*)?)$"], "service": "aportes", "strip_path": False}); v["w-route-expression"] = c
c = cargar(); r_qr(c)["strip_path"] = True; v["w-route-strip-path-true"] = c
c = cargar(); del r_qr(c)["strip_path"]; v["w-route-sin-strip-path-default-true"] = c
c = cargar(); r_qr(c)["paths"] = ["~/api/v1(?<camino>/qr)|/api/v1/zz(/.*)$"]; v["w-path-con-otra-alternativa-fuera-de-camino"] = c
c = cargar(); r_qr(c)["paths"] = ["~/api/v1(?<camino>/qr(?:/.*)?\\)$"]; v["w-path-con-escape-al-final"] = c
c = cargar(); r_qr(c)["paths"] = ["~/api/v1(?<camino>/qr(?i)(?:/.*)?)$"]; v["w-path-con-flag"] = c
c = cargar(); r_qr(c)["paths"] = ["/api/v1/qr"]; v["w-path-plano-en-route-que-reenvia"] = c
c = cargar(); r_qr(c)["plugins"].append(RT_VACIO); v["w-request-transformer-vacio-en-route-que-reenvia"] = c
c = cargar(); glob(c, "request-transformer")["config"]["replace"]["uri"] = '/qr/si$("mul")ador$(uri_captures.camino)'; v["w-request-transformer-global-otra-uri"] = c
c = cargar(); glob(c, "request-transformer")["route"] = "aportes--qr"; v["w-request-transformer-global-acotado"] = c
c = cargar(); glob(c, "pre-function")["config"]["access"][0] += '\nkong.service.request.set_path("/qr/si" .. "mulador")'; v["w-pre-function-global-otro-codigo"] = c
c = cargar(); glob(c, "pre-function")["config"]["rewrite"] = ['kong.service.request.set_path("/x")']; v["w-pre-function-global-otra-fase"] = c
c = cargar(); c["consumers"][0]["plugins"] = [{"name": "post-function", "config": {"access": ["ngx.var.upstream_uri = '/x'"]}}]; v["w-plugin-en-un-consumer"] = c
c = cargar(); c["plugins"].append({"name": "grpc-gateway", "config": {"proto": "/x.proto"}}); v["w-plugin-desconocido-grpc-gateway"] = c
# H3.S2.M8: el post-function global del error del borde se admite SOLO con el codigo del generador y en sus dos fases.
c = cargar(); glob(c, "post-function")["config"]["header_filter"][0] += '\nkong.service.request.set_path("/x")'; v["m8-post-function-global-otro-codigo"] = c
c = cargar(); glob(c, "post-function")["config"]["access"] = ['ngx.var.upstream_uri = "/qr/si" .. "mulador"']; v["m8-post-function-global-con-access"] = c
c = cargar(); glob(c, "post-function")["config"]["body_filter"].append("return"); v["m8-post-function-global-dos-funciones"] = c
c = cargar(); pf = glob(c, "post-function"); r_qr(c)["plugins"].append({"name": pf["name"], "config": pf["config"]}); v["m8-post-function-del-generador-en-una-route"] = c
c = cargar(); glob(c, "post-function")["service"] = "aportes"; v["m8-post-function-global-acotado"] = c
# Limite que SI arranca: lo que la regla nueva no tiene que frenar.
l = {}
c = cargar(); [t.update(regex_priority=4095) for t in terminadoras(c)]; l["terminadoras-en-4095"] = c
c = cargar(); entregas(c)["routes"].append(ruta("entregas--desembolsos-get", ["~/api/v1(?<camino>/desembolsos/[^/]+)$"], methods=["GET"], regex_priority=4096)); l["route-ajena-con-methods-y-4096"] = c
# Ronda 3: lo que la lista blanca admite (no toca el camino): campos del schema que no lo fijan y plugins libres con alcance.
c = cargar(); aportes(c).update(tags=["borde"], tls_verify=True, enabled=True); r_qr(c).update(preserve_host=True, request_buffering=False, tags=["x"], path_handling=None)
r_qr(c)["plugins"].append({"name": "rate-limiting", "config": {"second": 5, "policy": "local"}}); l["campos-y-plugins-que-no-tocan-el-camino"] = c
for k, c in l.items():
    yaml.safe_dump(c, open(f"{out}/arranca/{k}.yml", "w"), sort_keys=False)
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
    u="$(curl -s -o /dev/null --max-time 5 -w '%{http_code}' -X POST "$url/api/v1/qr/simulador/pagos/7d1c2e4a-0000-4000-8000-00000000abcd")"
    detalle="estado=$estado version=$v simulador=$s simulador-uuid=$u"
    [ "$estado" = running ] && [ "$v" = 200 ] && ok=1
    # con la config de produccion el borde corta /qr/simulador (404); con la de test lo protege el jwt (401)
    p="$(curl -s -o /dev/null --max-time 5 -w '%{http_code}' -X POST "$url/api/v1/cuentas-bancarias/00000000-0000-4000-8000-000000000000/verificacion-de-prueba")"
    detalle="$detalle verificacion-de-prueba=$p"
    case "$2" in *desplegado*) [ "$s" = 404 ] && [ "$u" = 404 ] && [ "$p" = 404 ] || ok=0 ;; *) [ "$s" = 401 ] && [ "$u" = 401 ] && [ "$p" = 401 ] || ok=0 ;; esac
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
for v in "$TMP"/arranca/*.yml; do caso "variante $(basename "$v" .yml)" "$v" produccion arranca; done
contenedor "config de TEST sin la variable" "$T" AUSENTE no
contenedor "config de TEST en test" "$T" test arranca
echo "== invalido"
for ent in produccion staging Local TEST; do caso "config de TEST" "$T" "$ent" no; done
caso "config local" "$L" produccion no
for v in "$TMP"/*.yml; do caso "variante $(basename "$v" .yml)" "$v" produccion no; done
contenedor "config de TEST en produccion" "$T" produccion no
contenedor "X15 (route de aportes con termination acotado)" "$TMP/x15-route-de-aportes-con-termination-acotado.yml" produccion no
contenedor "Y1 (regex con UUID hacia verificacion-de-prueba)" "$TMP/y1-vp-uuid-prioridad-9999.yml" produccion no
contenedor "Y2 (regex sin U hacia el simulador)" "$TMP/y2-simulador-sin-U-prioridad-9999.yml" produccion no
contenedor "R4 (captura global que no es el sufijo)" "$TMP/r4-captura-global-que-no-es-el-sufijo.yml" produccion no
contenedor "R1b (replace.uri de route)" "$TMP/r1b-replace-uri-de-route-con-expresion.yml" produccion no

if [ "$fallas" -ne 0 ]; then echo "GUARDIA: $fallas caso(s) en FALLA" >&2; exit 1; fi
echo "GUARDIA OK: $IMAGEN no arranca con la pasarela simulada fuera de local/test"
