#!/usr/bin/env bash
# Banco de H3.S2.M8: Kong 3.9.1 REAL (imagen de produccion aportaya/kong:<v>, kong.desplegado.yml, APORTAYA_ENTORNO=produccion)
# delante de un upstream eco (eco.py) con alias `transparencia`. Ruta publica sin JWT: GET /api/v1/publico/grupos/<id>/bloques.
#   bash banco.sh <imagen>      -> sale 0 solo si todos los casos dan lo esperado
set -uo pipefail
IMAGEN="${1:?uso: banco.sh <imagen>}"
DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
RED=m8-red; ECO=m8-eco; KONG=m8-kong; URL=http://127.0.0.1:18080
fallas=0
limpiar() { docker rm -f "$ECO" "$KONG" >/dev/null 2>&1; docker network rm "$RED" >/dev/null 2>&1; }
trap limpiar EXIT
limpiar; docker network create "$RED" >/dev/null
docker run -d --name "$ECO" --network "$RED" --network-alias transparencia -v "$DIR/eco.py:/eco.py:ro" python:3.12-slim python3 -u /eco.py 8080 >/dev/null
docker run -d --name "$KONG" --network "$RED" -p 127.0.0.1:18080:8080 \
  -e APORTAYA_ENTORNO=produccion -e APORTAYA_CORS_ORIGENES=https://app.example.test -e KONG_JWKS_ESPERA=0 \
  -e KONG_PROXY_LISTEN=0.0.0.0:8080 -e KONG_ADMIN_LISTEN=127.0.0.1:8001 -e KONG_HEADERS=off \
  -e KONG_DNS_RESOLVER=127.0.0.11 -e KONG_DNS_VALID_TTL=5 -e KONG_DNS_NOT_FOUND_TTL=5 "$IMAGEN" >/dev/null

pedir() { # pedir <id> [cabeceras curl...] -> escribe estado, cuerpo, cabeceras y segundos en /tmp/m8-r.*
  local id="$1"; shift
  curl -s -o /tmp/m8-r.cuerpo -D /tmp/m8-r.cab -w '%{http_code} %{time_total}' --max-time 90 "$@" "$URL/api/v1/publico/grupos/$id/bloques" > /tmp/m8-r.estado
}
esperar_sano() { # por condicion: el healthcheck activo vuelve a poner el target (2 exitos cada 5 s)
  local i; for i in $(seq 1 60); do pedir sano; [ "$(cut -d' ' -f1 /tmp/m8-r.estado)" = 200 ] && return 0; sleep 1; done; return 1
}
mostrar() {
  echo "  -> HTTP $(cut -d' ' -f1 /tmp/m8-r.estado) en $(cut -d' ' -f2 /tmp/m8-r.estado) s"
  grep -i '^content-type\|^x-request-id' /tmp/m8-r.cab | tr -d '\r' | sed 's/^/     /'
  echo "     cuerpo: $(cat /tmp/m8-r.cuerpo)"
}
verificar() { # verificar <desc> <estado> <codigo|-> [trazaId esperado]
  local e ok=1; e="$(cut -d' ' -f1 /tmp/m8-r.estado)"
  [ "$e" = "$2" ] || ok=0
  if [ "$3" != "-" ]; then
    python3 - "$3" "${4:-}" /tmp/m8-r.cuerpo /tmp/m8-r.cab <<'PY' || ok=0
import json, re, sys
codigo, traza, cuerpo, cab = sys.argv[1], sys.argv[2], open(sys.argv[3], encoding="utf-8").read(), open(sys.argv[4]).read()
c = json.loads(cuerpo)
rid = re.search(r"(?im)^x-request-id: *(\S+)", cab).group(1)
assert set(c) == {"codigo", "mensaje", "trazaId"}, c
assert c["codigo"] == codigo, c
assert c["trazaId"] == rid, (c, rid)                       # el trazaId es el X-Request-Id de la respuesta
assert not traza or c["trazaId"] == traza, (c, traza)
assert re.search(r"(?im)^content-type: *application/json", cab), cab
assert not re.search(r"(?i)kong|upstream|peer|balancer|nginx|lua|stack|traceback", cuerpo), cuerpo
PY
  fi
  if [ "$ok" = 1 ]; then echo "PASS  $1"; else echo "FALLA $1"; fallas=$((fallas + 1)); fi
}

for i in $(seq 1 60); do curl -s -o /dev/null --max-time 2 "$URL/api/v1/version" && break; sleep 1; done
esperar_sano || { echo "FALLA el banco no arranco"; docker logs "$KONG" 2>&1 | tail -5; exit 1; }
CLIENTE=0b1c2d3e-0000-4000-8000-00000000beef

echo "== correcto: upstream sano"
pedir sano -H "X-Request-Id: $CLIENTE"; mostrar
verificar "sano -> 200 del eco" 200 -
grep -q '"eco":"llego"' /tmp/m8-r.cuerpo && echo "PASS  sano trae el cuerpo del eco" || { echo "FALLA sano sin cuerpo del eco"; fallas=$((fallas+1)); }

echo "== limite: el SERVICIO responde su propio 503 (no lo toca el borde)"
pedir propio503; mostrar
verificar "503 del servicio pasa intacto" 503 -
grep -q '"codigo":"AP-BD-06"' /tmp/m8-r.cuerpo && grep -q '"trazaId":"del-servicio"' /tmp/m8-r.cuerpo \
  && echo "PASS  503 del servicio conserva AP-BD-06" || { echo "FALLA 503 del servicio reescrito"; fallas=$((fallas+1)); }

echo "== limite: upstream colgado (read_timeout 15 s, retries 2)"
pedir colgado -H "X-Request-Id: $CLIENTE"; mostrar
verificar "colgado -> 504 AP-BOR-03 con el trazaId del cliente" 504 AP-BOR-03 "$CLIENTE"
pedir colgado -H "Accept: text/html"; mostrar
verificar "colgado con Accept text/html -> igual JSON del contrato" 504 AP-BOR-03
esperar_sano && echo "PASS  vuelve a 200 tras el 504 (healthcheck activo)" || { echo "FALLA no volvio"; fallas=$((fallas+1)); }

echo "== invalido: upstream responde HTTP invalido"
pedir basura; mostrar
verificar "basura -> 502 AP-BOR-01" 502 AP-BOR-01
esperar_sano && echo "PASS  vuelve a 200 tras el 502" || { echo "FALLA no volvio"; fallas=$((fallas+1)); }
pedir corta; mostrar
e="$(cut -d' ' -f1 /tmp/m8-r.estado)"
case "$e" in 502) verificar "corta la conexion -> 502 AP-BOR-01" 502 AP-BOR-01 ;; *) verificar "corta la conexion -> 503 AP-BOR-02 (pasivo saco el target)" 503 AP-BOR-02 ;; esac
esperar_sano && echo "PASS  vuelve a 200" || { echo "FALLA no volvio"; fallas=$((fallas+1)); }

echo "== invalido: upstream APAGADO (docker stop real) -> sin replicas sanas"
docker stop "$ECO" >/dev/null; echo "  docker stop $ECO: $(docker inspect -f '{{.State.Status}}' "$ECO")"
for i in $(seq 1 30); do # por condicion: hasta que el balanceador se quede sin peers
  pedir sano; e="$(cut -d' ' -f1 /tmp/m8-r.estado)"; echo "  intento $i: HTTP $e $(head -c 60 /tmp/m8-r.cuerpo)"
  [ "$e" = 503 ] && break; sleep 1
done
mostrar
verificar "apagado -> 503 AP-BOR-02" 503 AP-BOR-02
pedir sano -H "X-Request-Id: $CLIENTE"; mostrar
verificar "apagado, con X-Request-Id del cliente -> 503 AP-BOR-02 con ese trazaId" 503 AP-BOR-02 "$CLIENTE"
pedir sano -H "X-Request-Id: <script>alert(1)</script>"; mostrar
verificar "apagado, X-Request-Id invalido -> 503 con un UUID propio de Kong" 503 AP-BOR-02
echo "== log de error de Kong (ultimas lineas, para ver que el texto de Kong queda en el log y no en el cuerpo)"
docker logs "$KONG" 2>&1 | grep -i "peer\|upstream timed out\|invalid header\|prematurely" | tail -4 | cut -c1-220
[ "$fallas" -eq 0 ] && echo "BANCO OK" || { echo "BANCO: $fallas FALLA(s)"; exit 1; }
