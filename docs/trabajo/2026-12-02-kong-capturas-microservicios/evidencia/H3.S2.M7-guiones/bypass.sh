#!/usr/bin/env bash
# bypass.sh <imagen> <salida-dir>: guardia (resty) + Kong 3.9.1 real con el upstream en un eco del host.
set -u
IMG="$1"; R="$(cd "$(dirname "$0")" && pwd)"; V="$2"; rm -rf "$V"; mkdir -p "$V"; chmod 755 "$V"
K=/Users/pablo/Documents/GitHub/Pasanaku/.claude/worktrees/agent-ad9cee44db497c9e8/despliegue/kong
python3 "$R/variantes.py" "$K/kong.desplegado.yml" "$V" host.docker.internal:18099
echo "== guardia (APORTAYA_ENTORNO=produccion): exit 4 = no arranca · 0/3 = arranca"
for f in "$V"/*.yml; do
  docker run --rm -e APORTAYA_CORS_ORIGENES=https://app.example.test -e APORTAYA_ENTORNO=produccion \
    -v "$f:/opt/aportaya/kong.yml:ro" --entrypoint resty "$IMG" --errlog-level error \
    /opt/aportaya/inyectar.lua /opt/aportaya/kong.yml /tmp/k.json 0 >/dev/null 2>"$V/err"
  e=$?
  echo "$(basename "$f" .yml): exit $e $(grep -o "route/service '[^']*' .\{0,170\}" "$V/err")"
done
python3 "$R/eco.py" 18099 > "$V/eco.log" 2>&1 &
ECO=$!
trap 'docker rm -f b11m7-bypass >/dev/null 2>&1; kill $ECO 2>/dev/null' EXIT
UUID=7d1c2e4a-0000-4000-8000-00000000abcd; UUID2=3f0a9b12-0000-4000-8000-00000000abcd
echo "== Kong real SIN la guardia (APORTAYA_ENTORNO=test: la guardia no corre; la config es la de produccion + la variante)"
for k in y1 y2 y1b y2b y4 y5; do
  docker rm -f b11m7-bypass >/dev/null 2>&1
  docker run -d --name b11m7-bypass -p 127.0.0.1:18098:8000 -e APORTAYA_ENTORNO=test \
    -e APORTAYA_CORS_ORIGENES=https://app.example.test -e KONG_JWKS_ESPERA=0 -e KONG_PROXY_LISTEN=0.0.0.0:8000 \
    -v "$V/$k-eco.yml:/opt/aportaya/kong.yml:ro" "$IMG" >/dev/null
  for i in $(seq 1 60); do curl -s -o /dev/null --max-time 2 http://127.0.0.1:18098/api/v1/version && break; sleep 1; done
  echo "-- $k-eco: estado=$(docker inspect -f '{{.State.Status}}' b11m7-bypass)"
  for p in "/api/v1/cuentas-bancarias/$UUID/verificacion-de-prueba" "/api/v1/cuentas-bancarias/C/verificacion-de-prueba" \
           "/api/v1/qr/simulador/pagos/$UUID" "/api/v1/qr/simulador/pagos/U" \
           "/api/v1/cuentas-bancarias/$UUID2/verificacion-de-prueba" "/api/v1/qr/simulador/pagos/$UUID2"; do
    echo "POST $p -> $(curl -s --max-time 5 -X POST -w ' HTTP %{http_code}' "http://127.0.0.1:18098$p")"
  done
done
docker rm -f b11m7-bypass >/dev/null 2>&1
echo "== llegadas al upstream (eco del host)"; cat "$V/eco.log"
