#!/usr/bin/env bash
# kong.sh <config> : arranque COMPLETO (ENTRYPOINT real) en red host, puerto 8000, produccion
docker rm -f revb10-kong >/dev/null 2>&1
docker run -d --name revb10-kong --network host -e APORTAYA_ENTORNO=produccion -e APORTAYA_CORS_ORIGENES=https://app.example.test -e KONG_JWKS_ESPERA=0 -e KONG_ADMIN_LISTEN=127.0.0.1:18001 -e KONG_PROXY_LISTEN=127.0.0.1:18000 -e KONG_STATUS_LISTEN=off -e KONG_ALLOW_DEBUG_HEADER=on ${EXTRA_ENV} -v "$1:/opt/aportaya/kong.yml:ro" aportaya/kong:revb10 >/dev/null
for i in $(seq 1 60); do
  st=$(docker inspect -f '{{.State.Status}}' revb10-kong 2>/dev/null)
  [ "$st" != running ] && { echo "kong estado=$st exit=$(docker inspect -f '{{.State.ExitCode}}' revb10-kong)"; docker logs revb10-kong 2>&1 | grep -v "^$" | tail -2 | cut -c1-250; exit 1; }
  curl -s -o /dev/null -w '%{http_code}' 127.0.0.1:18000/api/v1/version | grep -q 200 && { echo "kong running"; exit 0; }
  sleep 0.5
done
echo "kong no respondio"; docker logs revb10-kong 2>&1 | tail -3; exit 1
