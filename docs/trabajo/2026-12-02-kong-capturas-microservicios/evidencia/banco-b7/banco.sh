#!/usr/bin/env bash
# Banco B7 (EJEC-B7, ronda 5 de H3): Kong REAL (kong:3.9.1 + despliegue/kong/Dockerfile) con los TRES
# artefactos, Redis 7 real y DOBLES declarados (regla 65) para identidad (JWKS de una clave sintetica) y
# los upstreams (eco.py). Con GRUPOS_REAL=1 el alias `grupos` NO lo atiende el eco: lo atiende el servicio
# grupos real (lo levanta grupos_real.sh en la misma red).
#
#   banco.sh arriba | abajo        (CLAVES=<dir fuera del repo> para la clave sintetica)
set -Eeuo pipefail
RAIZ="$(git -C "$(dirname "${BASH_SOURCE[0]}")" rev-parse --show-toplevel)"
AQUI="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
CLAVES="${CLAVES:?CLAVES=<directorio fuera del repo>}"
RED=b7

abajo() {
  docker rm -f b7-kong-local b7-kong-test b7-kong-prod b7-eco b7-aportes b7-aportes-2 b7-redis >/dev/null 2>&1 || true
  docker network rm "$RED" >/dev/null 2>&1 || true
}

arriba() {
  abajo
  mkdir -p "$CLAVES"
  [ -f "$CLAVES/clave.pem" ] || openssl genrsa -out "$CLAVES/clave.pem" 2048 2>/dev/null
  n=$(openssl rsa -in "$CLAVES/clave.pem" -noout -modulus | cut -d= -f2 | python3 -c "import sys,binascii; sys.stdout.buffer.write(binascii.unhexlify(sys.stdin.read().strip()))" | openssl base64 -e -A | tr '+/' '-_' | tr -d '=')
  printf '{"keys":[{"kty":"RSA","kid":"b7-sintetica","alg":"RS256","use":"sig","e":"AQAB","n":"%s"}]}' "$n" > "$CLAVES/jwks.json"

  docker network create "$RED" >/dev/null
  docker run -d --name b7-redis --network "$RED" --network-alias aportaya-redis redis:7-alpine >/dev/null 2>&1 \
    || docker run -d --name b7-redis --network "$RED" --network-alias aportaya-redis mirror.gcr.io/library/redis:7-alpine >/dev/null

  hosts=$(cd "$RAIZ" && python3 -c "import sys; sys.path.insert(0,'scripts'); import generar_gateway as gg; from modelo import PREFIJOS; print(' '.join(gg.anfitrion(s) for s in sorted(PREFIJOS)))")
  alias=()
  for h in $hosts; do
    case "$h" in aportes) continue ;; grupos) [ "${GRUPOS_REAL:-0}" = 1 ] && continue ;; esac
    alias+=(--network-alias "$h")
  done
  eco() { docker run -d --name "$1" --network "$RED" "${@:3}" -e NOMBRE="$2" -e JWKS=/claves/jwks.json \
            -v "$AQUI/eco.py:/eco.py:ro" -v "$CLAVES/jwks.json:/claves/jwks.json:ro" mirror.gcr.io/library/python:3.12-alpine python3 /eco.py >/dev/null; }
  eco b7-eco eco "${alias[@]}"
  eco b7-aportes aportes --network-alias aportes
  eco b7-aportes-2 aportes-2 --network-alias aportes-2

  docker build -q -f "$RAIZ/despliegue/kong/Dockerfile" --build-arg CONFIG=kong.yml -t b7/kong:local "$RAIZ/despliegue/kong" >/dev/null
  docker build -q -f "$RAIZ/despliegue/kong/Dockerfile" --build-arg CONFIG=kong.test.yml -t b7/kong:test "$RAIZ/despliegue/kong" >/dev/null
  "$RAIZ/despliegue/kong/construir_produccion.sh" b7 >/dev/null     # aportaya/kong:b7, verificado por dentro

  kong() {  # nombre imagen puerto entorno
    docker run -d --name "$1" --network "$RED" --init --read-only --tmpfs /tmp -p "$3:8080" \
      -e APORTAYA_ENTORNO="$4" -e APORTAYA_CORS_ORIGENES=https://web.ejemplo.test \
      -e JWKS_URI=http://identidad:8080/.well-known/jwks.json -e KONG_JWKS_ESPERA=30 -e KONG_JWKS_INTERVALO=15 \
      -e KONG_PREFIX=/tmp/kong -e KONG_PROXY_LISTEN=0.0.0.0:8080 -e KONG_ADMIN_LISTEN=0.0.0.0:8001 \
      -e KONG_STATUS_LISTEN=0.0.0.0:8100 -e KONG_HEADERS=off -e KONG_NGINX_HTTP_CLIENT_MAX_BODY_SIZE=12m \
      -e KONG_UPSTREAM_KEEPALIVE_IDLE_TIMEOUT=15 -e KONG_DNS_RESOLVER=127.0.0.11 -e KONG_DNS_VALID_TTL=5 \
      -e KONG_DNS_NOT_FOUND_TTL=5 -e KONG_PROXY_ACCESS_LOG=/dev/stdout -e KONG_PROXY_ERROR_LOG=/dev/stderr \
      "$2" >/dev/null
  }
  kong b7-kong-local b7/kong:local 8000 local
  kong b7-kong-test b7/kong:test 8001 test
  kong b7-kong-prod aportaya/kong:b7 8002 produccion
  for p in 8000 8001 8002; do
    for _ in $(seq 1 60); do
      [ "$(curl -s -o /dev/null -w '%{http_code}' "http://127.0.0.1:$p/api/v1/version")" = 200 ] && break
      sleep 1
    done
    echo "kong :$p /api/v1/version -> $(curl -s -o /dev/null -w '%{http_code}' "http://127.0.0.1:$p/api/v1/version")"
  done
}

"${1:?arriba|abajo}"
