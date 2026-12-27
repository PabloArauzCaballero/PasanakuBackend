#!/usr/bin/env bash
# Que hace Kong cuando un servicio contesta 503, se cae, vuelve o se cuelga, con Kong y el DNS de Docker de verdad.
#   bash despliegue/kong/probar_caida.sh [config.yml]     (por omision kong.test.yml; con kong.yml prueba dos copias)
# Levanta una red propia con Kong y dobles (doble-de-servicio.mjs) y la borra al salir. Necesita docker. ~4 minutos.
# Sale con 1 si una respuesta de error del servicio (500, 502, 503 o 504) lo saca entero, si uno que vuelve sano tarda mas de VUELTA_MAX segundos en
# atender, o si un servicio colgado hace esperar mas que su tiempo limite.
set -Eeuo pipefail
cd "$(dirname "$0")"
CONFIG="$(realpath "${1:-kong.test.yml}")"; VUELTA_MAX="${VUELTA_MAX:-10}"; N="caida-$$"; TMP="$(mktemp -d)"
fin() { docker rm -f "$N-kong" "$N-t" "$N-i" "$N-x" "$N-a" "$N-b" >/dev/null 2>&1 || true; docker network rm "$N" >/dev/null 2>&1 || true; rm -rf "$TMP"; }
trap fin EXIT
docker network create "$N" >/dev/null
servicio() { docker run -d --name "$N-$1" --network "$N" --network-alias "$2" -v "$PWD/doble-de-servicio.mjs:/d.mjs:ro" node:22-alpine node /d.mjs >/dev/null; }
servicio i identidad; servicio t transparencia; servicio a aportes; servicio b aportes-2
# Lo mismo que la imagen aportaya/kong (Dockerfile), montado en vez de copiado, para poder probar cualquier config.
docker run -d --name "$N-kong" --network "$N" -p 127.0.0.1::8080 --entrypoint /opt/aportaya/arrancar.sh \
  $(for f in arrancar.sh inyectar.lua rutas-solo-test.yml salud.sh; do echo "-v $PWD/$f:/opt/aportaya/$f:ro"; done) -v "$CONFIG:/opt/aportaya/kong.yml:ro" \
  -e KONG_DATABASE=off -e KONG_NGINX_WORKER_PROCESSES=2 -e APORTAYA_ENTORNO=test -e APORTAYA_CORS_ORIGENES=https://app.example.invalid \
  -e JWKS_URI=http://identidad:8080/.well-known/jwks.json -e KONG_JWKS_ESPERA=30 -e KONG_JWKS_INTERVALO=30 -e KONG_PREFIX=/tmp/kong \
  -e KONG_PROXY_LISTEN=0.0.0.0:8080 -e KONG_DNS_RESOLVER=127.0.0.11 -e KONG_DNS_VALID_TTL=5 -e KONG_DNS_NOT_FOUND_TTL=5 \
  -e KONG_UPSTREAM_KEEPALIVE_IDLE_TIMEOUT=15 -e KONG_PROXY_ACCESS_LOG=/dev/null kong:3.9.1 >/dev/null
API="http://$(docker port "$N-kong" 8080 | head -1)/api/v1"
BASE="$API/publico/grupos/00000000-0000-4000-8000-000000000001/verificacion"
pedir() { curl -s -o "$TMP/cuerpo" -m "${2:-20}" -w '%{http_code}' "$BASE$1" || true; }
ahora() { date +%s%N; }; desde() { echo $(( ($(ahora) - $1) / 1000000 )); }
esperar200() { local t; t="$(ahora)"; until [ "$(pedir '')" = 200 ]; do sleep .25; [ "$(desde "$t")" -lt 120000 ] || break; done; desde "$t"; }
sano() { until docker exec "$N-t" wget -q -O /dev/null -T 1 http://127.0.0.1:8080/actuator/health/readiness 2>/dev/null; do sleep .1; done; }
esperar200 >/dev/null; mal=0

for e in 500 502 503 504; do
  for _ in 1 2 3 4 5 6; do pedir "?estado=$e" >/dev/null; done
  r=""; for _ in 1 2 3 4 5; do r="$r $(pedir '')"; done
  echo "1) tras seis $e que contesta el servicio, el resto sigue atendiendo:$r"; [ "$r" = " 200 200 200 200 200" ] || mal=1
done
esperar200 >/dev/null

echo "2) se cae y vuelve; ms desde que esta sano hasta el primer 200:"
for modo in "docker kill y start, sin pedidos" "docker kill y start, con pedidos" "contenedor nuevo, con otra direccion"; do
  t=""; for quieto in 3 12 25; do
    docker kill "$N-t" >/dev/null; f="$(ahora)"
    while [ "$(desde "$f")" -lt "${quieto}000" ]; do case "$modo" in *"sin pedidos"*) sleep 1;; *) caido="$(pedir '')"; sleep .5;; esac; done
    if [[ "$modo" == contenedor* ]]; then docker rm -f "$N-t" "$N-x" >/dev/null 2>&1 || true
      docker run -d --name "$N-x" --network "$N" node:22-alpine sleep 600 >/dev/null; servicio t transparencia   # la direccion vieja queda ocupada
    else docker start "$N-t" >/dev/null; fi
    sano; v="$(esperar200)"; t="$t $v"; [ "$v" -le "${VUELTA_MAX}000" ] || mal=1
  done; echo "   $modo (caido 3, 12 y 25 s):$t"
done

docker kill "$N-t" >/dev/null; sleep 1; f="$(ahora)"; c="$(pedir '')"; echo "3) caido de verdad: $c en $(desde "$f") ms · $(head -c 160 "$TMP/cuerpo")"
sleep 7; f="$(ahora)"; c="$(pedir '')"; echo "   siete segundos despues: $c en $(desde "$f") ms · $(head -c 160 "$TMP/cuerpo")"
docker start "$N-t" >/dev/null; sano; esperar200 >/dev/null
f="$(ahora)"; c="$(pedir '?demora=20000' 25)"; echo "4) colgado: $c en $(desde "$f") ms · $(head -c 160 "$TMP/cuerpo")"
[ "$c" = 504 ] && [ "$(desde "$f")" -lt 17000 ] || mal=1
echo "   y enseguida un pedido normal: $(pedir '')"

if grep -q 'aportes-2:' "$CONFIG"; then
  # Dos copias: el aviso de la pasarela es la unica ruta publica de aportes. Cuenta los pedidos que NO dieron 200.
  avisar() { curl -s -o /dev/null -m 20 -X POST -w '%{http_code}\n' "$API/pagos/webhooks/ensayo$1" || true; }
  tanda() { for _ in $(seq "$1"); do avisar ''; sleep .2; done | grep -vc '^200$' || true; }
  sleep 6; for _ in $(seq 12); do avisar '?estado=503' >/dev/null; done
  n="$(tanda 20)"; echo "5) dos copias, tras doce 503 de negocio: $n de 20 fallan"; [ "$n" = 0 ] || mal=1
  docker kill "$N-b" >/dev/null; echo "   una copia se cae de verdad: $(tanda 40) de 40 fallan"
  docker start "$N-b" >/dev/null; docker kill "$N-a" >/dev/null; f="$(ahora)"; until [ "$(avisar '')" = 200 ]; do sleep .25; done
  echo "   vuelve esa y se va la otra: $(desde "$f") ms hasta el primer 200"
fi
exit "$mal"
