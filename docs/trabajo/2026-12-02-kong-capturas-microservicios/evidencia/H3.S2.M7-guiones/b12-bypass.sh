#!/usr/bin/env bash
# b12-bypass.sh <imagen> <salida-dir> [kong]: guardia (resty, APORTAYA_ENTORNO=produccion) sobre las variantes de
# b12-variantes.py y, con `kong`, un Kong 3.9.1 real SIN la guardia (APORTAYA_ENTORNO=test) con el upstream en el eco
# del host, para ver que la variante de verdad entrega la ruta solo-TEST. Un solo Kong a la vez (b12-bypass).
set -u
IMG="$1"; V="$2"; R="$(cd "$(dirname "$0")" && pwd)"; rm -rf "$V"; mkdir -p "$V"; chmod 755 "$V"
K="$(cd "$R/../../../../../despliegue/kong" && pwd)"
python3 "$R/b12-variantes.py" "$K/kong.desplegado.yml" "$V" host.docker.internal:18099
echo "== guardia (APORTAYA_ENTORNO=produccion): exit 4 = no arranca · 0/3 = arranca"
for f in "$V"/r*.yml; do
  case "$f" in *-eco.yml) continue ;; esac
  docker run --rm -e APORTAYA_CORS_ORIGENES=https://app.example.test -e APORTAYA_ENTORNO=produccion \
    -v "$f:/opt/aportaya/kong.yml:ro" --entrypoint resty "$IMG" --errlog-level error \
    /opt/aportaya/inyectar.lua /opt/aportaya/kong.yml /tmp/k.json 0 >/dev/null 2>"$V/err"
  e=$?
  echo "$(basename "$f" .yml): exit $e $(grep -o "route/service '[^']*' .\{0,200\}" "$V/err")"
done
[ "${3:-}" = kong ] || exit 0
: > "$V/eco.log"; python3 "$R/eco.py" 18099 >> "$V/eco.log" 2>&1 &
ECO=$!
trap 'docker rm -f b12-bypass >/dev/null 2>&1; kill $ECO 2>/dev/null' EXIT
U=7d1c2e4a-0000-4000-8000-00000000abcd
echo "== Kong real SIN la guardia (APORTAYA_ENTORNO=test): la config es la de produccion + la variante"
for k in r1-replace-uri-capturas r1b-replace-uri-expresion r2-service-path-pct69 r3-pre-function-set-path r4-captura-global-no-sufijo \
         r5-service-path-strip-path r6-post-function-upstream-uri r7-service-url-path-handling-v1; do
  docker rm -f b12-bypass >/dev/null 2>&1
  docker run -d --name b12-bypass -p 127.0.0.1:18098:8000 -e APORTAYA_ENTORNO=test \
    -e APORTAYA_CORS_ORIGENES=https://app.example.test -e KONG_JWKS_ESPERA=0 -e KONG_PROXY_LISTEN=0.0.0.0:8000 \
    -v "$V/$k-eco.yml:/opt/aportaya/kong.yml:ro" "$IMG" >/dev/null
  for i in $(seq 1 60); do curl -s -o /dev/null --max-time 2 http://127.0.0.1:18098/api/v1/version && break; sleep 1; done
  echo "-- $k: estado=$(docker inspect -f '{{.State.Status}}' b12-bypass)"
  echo "MARCA $k" >> "$V/eco.log"
  case "$k" in
    r1-*) caminos="/api/v1/zz/qr/simulador/pagos/$U /api/v1/zy/cuentas-bancarias/$U/verificacion-de-prueba" ;;
    r1b-*) caminos="/api/v1/zz1b/pagos/$U" ;;
    r2-*) caminos="/api/v1/zz2/pagos/$U" ;;
    r3-*) caminos="/api/v1/zz3/pagos/$U" ;;
    r4-*) caminos="/api/v1/zz4/cuentas-bancarias/$U/verificacion-de-prueba /api/v1/zz4/qr/simulador/pagos/$U" ;;
    r5-*) caminos="/api/v1/zz5/$U/verificacion-de-prueba" ;;
    r6-*) caminos="/api/v1/zz6/pagos/$U" ;;
    r7-*) caminos="/api/v1/zz7/$U/verificacion-de-prueba" ;;
  esac
  for p in $caminos "/api/v1/qr/simulador/pagos/$U" "/api/v1/cuentas-bancarias/$U/verificacion-de-prueba"; do
    echo "POST $p -> $(curl -s --max-time 5 -X POST -w ' HTTP %{http_code}' "http://127.0.0.1:18098$p")"
  done
done
docker rm -f b12-bypass >/dev/null 2>&1
echo "== llegadas al upstream (eco del host; MARCA separa las variantes)"; cat "$V/eco.log"
