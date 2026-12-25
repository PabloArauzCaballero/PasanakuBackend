#!/usr/bin/env bash
# kong.sh <config> [env extra...]: ENTRYPOINT real, red host, proxy 127.0.0.1:18000, produccion
c=$1; shift
docker rm -f revb11-kong >/dev/null 2>&1
docker run -d --name revb11-kong --network host -e APORTAYA_ENTORNO=${ENTORNO:-produccion} -e APORTAYA_CORS_ORIGENES=https://app.example.test -e KONG_JWKS_ESPERA=0 -e KONG_ADMIN_LISTEN=127.0.0.1:18001 -e KONG_PROXY_LISTEN=127.0.0.1:18000 -e KONG_STATUS_LISTEN=off -e KONG_ALLOW_DEBUG_HEADER=on "$@" -v "$c:/opt/aportaya/kong.yml:ro" aportaya/kong:revb11 >/dev/null
for i in $(seq 1 80); do
  st=$(docker inspect -f '{{.State.Status}}' revb11-kong 2>/dev/null)
  [ "$st" != running ] && { echo "kong estado=$st exit=$(docker inspect -f '{{.State.ExitCode}}' revb11-kong)"; docker logs revb11-kong 2>&1 | grep -v "^$" | tail -2 | cut -c1-250; exit 1; }
  code=$(curl -s -o /dev/null -w '%{http_code}' 127.0.0.1:18000/api/v1/version)
  [ "$code" != 000 ] && { echo "kong running (version=$code)"; exit 0; }
  sleep 0.5
done
echo "kong no respondio"; docker logs revb11-kong 2>&1 | tail -3; exit 1
