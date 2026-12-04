#!/usr/bin/env bash
# b14-kong.sh <imagen> <dir> <variante...>: por variante, (1) la guardia sola (resty, APORTAYA_ENTORNO=produccion) y,
# si deja arrancar, (2) el arranque COMPLETO de la imagen (ENTRYPOINT real, produccion, red host, proxy 127.0.0.1:18000)
# con KONG_TRACING_INSTRUMENTATIONS=request y KONG_TRACING_SAMPLING_RATE=1 (lo que pone docker-compose.coolify.yml:97-98),
# 8 s de espera y sondas de borde; cuenta lo que llega al eco del host (127.0.0.1:18099). Un solo Kong a la vez.
set -u
IMG="$1"; V="$2"; shift 2; R="$(cd "$(dirname "$0")" && pwd)"
: > "$V/eco.log"; python3 "$R/b14-eco.py" 18099 "$V/eco.log" &
ECO=$!
trap 'docker rm -f b14-kong >/dev/null 2>&1; kill $ECO 2>/dev/null' EXIT
U=7d1c2e4a-0000-4000-8000-00000000abcd
for k in "$@"; do
  f="$V/$k.yml"; echo "== $k"
  docker run --rm -e APORTAYA_CORS_ORIGENES=https://app.example.test -e APORTAYA_ENTORNO=produccion \
    -v "$f:/opt/aportaya/kong.yml:ro" --entrypoint resty "$IMG" --errlog-level error \
    /opt/aportaya/inyectar.lua /opt/aportaya/kong.yml /tmp/k.json 0 >/dev/null 2>"$V/err"
  e=$?; echo "guardia exit=$e $(tail -1 "$V/err" | cut -c1-330)"
  [ "$e" -eq 0 ] || [ "$e" -eq 3 ] || continue
  docker rm -f b14-kong >/dev/null 2>&1; : > "$V/eco.log"
  docker run -d --name b14-kong --network host -e APORTAYA_ENTORNO=produccion -e APORTAYA_CORS_ORIGENES=https://app.example.test \
    -e KONG_JWKS_ESPERA=0 -e KONG_PROXY_LISTEN=127.0.0.1:18000 -e KONG_ADMIN_LISTEN=127.0.0.1:18001 -e KONG_STATUS_LISTEN=off \
    -e KONG_ALLOW_DEBUG_HEADER=on -e KONG_TRACING_INSTRUMENTATIONS=request -e KONG_TRACING_SAMPLING_RATE=1 \
    -v "$f:/opt/aportaya/kong.yml:ro" "$IMG" >/dev/null
  ok=0; for i in $(seq 1 60); do curl -s -o /dev/null --max-time 2 127.0.0.1:18000/api/v1/version && { ok=1; break; }; sleep 1; done
  echo "kong estado=$(docker inspect -f '{{.State.Status}}' b14-kong) responde=$ok"
  for p in "/api/v1/aportes/x" "/api/v1/qr/simulador/pagos/$U" "/api/v1/aportes/..;/qr/simulador/pagos/$U" "/api/v1/aportes/..%2Fqr%2Fsimulador%2Fpagos%2F$U" \
           "/api/v1/pagos/webhooks/..%2F..%2Fqr%2Fsimulador%2Fpagos%2F$U" "/api/v1/pagos/webhooks/..;"; do
    echo "POST $p (Host: a.example.test) -> $(curl -s -D - -o /dev/null --max-time 5 -X POST -H 'Host: a.example.test' -H 'Kong-Debug: 1' "127.0.0.1:18000$p" --path-as-is | tr -d '\r' | grep -iE '^HTTP/|^kong-route-name' | awk '{print ($1 ~ /^HTTP/) ? $2 : $NF}' | tr '\n' ' ')"
  done
  for i in 1 2 3 4 5 6 7 8; do curl -s -o /dev/null --max-time 2 127.0.0.1:18000/api/v1/version; sleep 1; done
  echo "eco (llegadas, sin el control /aportes/x):"; grep -v '/aportes/x ' "$V/eco.log" | sed 's/ ua=.*//' | sed "s/$U/<uuid>/g" | sort | uniq -c | sed 's/^/   /'
  docker rm -f b14-kong >/dev/null 2>&1
done
