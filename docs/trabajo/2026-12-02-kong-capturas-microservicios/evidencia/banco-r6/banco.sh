#!/usr/bin/env bash
# Banco REV-B6: Kong 3.9.1 REAL. :8002 = imagen de PRODUCCION construida SIN argumentos (docker build sin --build-arg),
# :8003 = produccion de REV-B5 (137e34591, "antes"), :8000 local, :8001 test. Redis real.
# DOBLES declarados (regla 65): identidad (JWKS sintetico) y upstreams (eco.py). CLAVES=<dir fuera del repo>.
set -Eeuo pipefail
RAIZ="$(git -C "$(dirname "$0")" rev-parse --show-toplevel)"; AQUI="$(cd "$(dirname "$0")" && pwd)"; CLAVES="${CLAVES:?}"; RED=r6
abajo() { docker rm -f r6-kong-local r6-kong-test r6-kong-prod r6-kong-antes r6-eco r6-aportes r6-aportes-2 r6-redis >/dev/null 2>&1 || true; docker network rm $RED >/dev/null 2>&1 || true; }
arriba() {
  abajo; mkdir -p "$CLAVES"
  [ -f "$CLAVES/clave.pem" ] || openssl genrsa -out "$CLAVES/clave.pem" 2048 2>/dev/null
  n=$(openssl rsa -in "$CLAVES/clave.pem" -noout -modulus | cut -d= -f2 | python3 -c "import sys,binascii; sys.stdout.buffer.write(binascii.unhexlify(sys.stdin.read().strip()))" | openssl base64 -e -A | tr '+/' '-_' | tr -d '=')
  printf '{"keys":[{"kty":"RSA","kid":"r6-sintetica","alg":"RS256","use":"sig","e":"AQAB","n":"%s"}]}' "$n" > "$CLAVES/jwks.json"
  docker network create $RED >/dev/null
  docker run -d --name r6-redis --network $RED --network-alias aportaya-redis redis:7-alpine >/dev/null
  hosts=$(cd "$RAIZ" && python3 -c "import sys; sys.path.insert(0,'scripts'); import generar_gateway as gg; from modelo import PREFIJOS; print(' '.join(gg.anfitrion(s) for s in sorted(PREFIJOS)))")
  alias=(); for h in $hosts; do case "$h" in aportes) continue;; grupos) [ "${GRUPOS_REAL:-0}" = 1 ] && continue;; esac; alias+=(--network-alias "$h"); done
  eco() { docker run -d --name "$1" --network $RED "${@:3}" -e NOMBRE="$2" -e JWKS=/claves/jwks.json -v "$AQUI/eco.py:/eco.py:ro" -v "$CLAVES/jwks.json:/claves/jwks.json:ro" python:3.12-alpine python3 /eco.py >/dev/null; }
  eco r6-eco eco "${alias[@]}"; eco r6-aportes aportes --network-alias aportes; eco r6-aportes-2 aportes-2 --network-alias aportes-2
  docker build -q -f "$RAIZ/despliegue/kong/Dockerfile" -t r6/kong:sinargs "$RAIZ/despliegue/kong"            # PRODUCCION: SIN --build-arg
  docker build -q -f "$RAIZ/despliegue/kong/Dockerfile" --build-arg CONFIG=kong.yml -t r6/kong:local "$RAIZ/despliegue/kong" >/dev/null
  docker build -q -f "$RAIZ/despliegue/kong/Dockerfile" --build-arg CONFIG=kong.test.yml -t r6/kong:test "$RAIZ/despliegue/kong" >/dev/null
  t=$(mktemp -d); git -C "$RAIZ" archive 137e34591 despliegue/kong | tar -x -C "$t"
  docker build -q -f "$t/despliegue/kong/Dockerfile" -t r6/kong:antes "$t/despliegue/kong" >/dev/null; rm -rf "$t"
  kong() { docker run -d --name "$1" --network $RED --init --read-only --tmpfs /tmp -p "$3:8080" -p "$(( $3 + 100 )):8001" \
      -e APORTAYA_ENTORNO="$4" -e APORTAYA_CORS_ORIGENES=https://web.ejemplo.test \
      -e JWKS_URI=http://identidad:8080/.well-known/jwks.json -e KONG_JWKS_ESPERA=30 -e KONG_JWKS_INTERVALO=15 \
      -e KONG_PREFIX=/tmp/kong -e KONG_PROXY_LISTEN=0.0.0.0:8080 -e KONG_ADMIN_LISTEN=0.0.0.0:8001 \
      -e KONG_STATUS_LISTEN=0.0.0.0:8100 -e KONG_HEADERS=off -e KONG_NGINX_HTTP_CLIENT_MAX_BODY_SIZE=12m \
      -e KONG_UPSTREAM_KEEPALIVE_IDLE_TIMEOUT=15 -e KONG_DNS_RESOLVER=127.0.0.11 -e KONG_DNS_VALID_TTL=5 \
      -e KONG_DNS_NOT_FOUND_TTL=5 -e KONG_PROXY_ACCESS_LOG=/dev/stdout -e KONG_PROXY_ERROR_LOG=/dev/stderr "$2" >/dev/null; }
  kong r6-kong-local r6/kong:local 8000 local; kong r6-kong-test r6/kong:test 8001 test
  kong r6-kong-prod r6/kong:sinargs 8002 produccion; kong r6-kong-antes r6/kong:antes 8003 produccion
  for p in 8000 8001 8002 8003; do for _ in $(seq 1 60); do [ "$(curl -s -o /dev/null -w '%{http_code}' http://127.0.0.1:$p/api/v1/version)" = 200 ] && break; sleep 1; done
    echo "kong :$p /api/v1/version -> $(curl -s -o /dev/null -w '%{http_code}' http://127.0.0.1:$p/api/v1/version)"; done
}
"${1:?arriba|abajo}"
