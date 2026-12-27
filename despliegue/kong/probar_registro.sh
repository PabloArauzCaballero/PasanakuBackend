#!/usr/bin/env bash
# Con un servicio caido, el registro de Kong no guarda lo que va despues del «?» (regla 90.2.1), y la falla se sigue viendo.
#   despliegue/kong/probar_registro.sh <imagen>      Necesita docker y curl. Sin red externa y sin claves.
# El servicio caido es de verdad: el nombre lleva a este mismo contenedor, donde nadie escucha en el 8080. Sin las
# revisiones activas de salud (interval 0), porque si se adelantan al pedido Kong responde 503 sin llamar a nadie.
set -euo pipefail
IMAGEN="${1:?uso: probar_registro.sh <imagen>}"
DATO=70000000SINTETICO N="registro-kong-$$" mal=0 c='' tmp=$(mktemp -d)
trap 'docker stop -t 1 "$N" >/dev/null 2>&1 || true' EXIT
ver() { if [ "$2" = "$3" ]; then echo "PASS  $1"; else echo "FAIL  $1: esperaba «$2», obtuve «$3»"; mal=1; fi; }

docker run --rm --entrypoint cat "$IMAGEN" /opt/aportaya/kong.yml | sed -E 's/interval: [0-9]+/interval: 0/' > "$tmp/kong.yml"
chmod 755 "$tmp"; chmod 644 "$tmp/kong.yml"
docker run --rm -d --init --name "$N" --tmpfs /tmp -p 127.0.0.1::9080 -v "$tmp/kong.yml:/opt/aportaya/kong.yml:ro" \
  --add-host cumplimiento:127.0.0.1 --add-host grupos:127.0.0.1 \
  -e APORTAYA_ENTORNO=test -e APORTAYA_CORS_ORIGENES=https://app.example.test -e JWKS_URI=http://127.0.0.1:9/ \
  -e KONG_JWKS_ESPERA=1 -e KONG_PREFIX=/tmp/kong -e KONG_PROXY_LISTEN=0.0.0.0:9080 -e KONG_PROXY_ERROR_LOG=/dev/stderr \
  -e "KONG_NGINX_HTTP_LOG_FORMAT=aportaya '\$request_method \$uri \$status rid=\$http_x_request_id arriba=\$upstream_addr'" \
  -e 'KONG_PROXY_ACCESS_LOG=/dev/stdout aportaya' "$IMAGEN" >/dev/null
url=http://$(docker port "$N" 9080/tcp | head -1)
for _ in $(seq 60); do c=$(curl -s -o /dev/null -w '%{http_code}' "$url/api/v1/version" || true); [ "$c" = 200 ] && break; sleep 1; done
ver "Kong arranca" 200 "$c"
for ruta in /api/v1/cumplimiento/contratos/vigentes /api/v1/grupos/sorteos/abc/paquete; do
  ver "servicio caido: $ruta" 502 "$(curl -s -o /dev/null -w '%{http_code}' -H "Referer: $url/x?telefono=$DATO" "$url$ruta?telefono=$DATO")"
done
docker stop -t 2 "$N" >/dev/null & salida=$(timeout 30 docker logs -f "$N" 2>&1 || true); wait
ver "el dato no queda escrito" 0 "$(grep -c "$DATO" <<<"$salida" || true)"
ver "la falla si, con a quien se llamo y el rid" 2 "$(grep -cE ' 502 rid=[0-9a-f-]{36} arriba=127\.0\.0\.1:8080' <<<"$salida" || true)"
[ "$mal" = 0 ] && echo "TODO PASS" || { echo "HAY FALLAS"; exit 1; }
