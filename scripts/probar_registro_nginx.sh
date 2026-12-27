#!/usr/bin/env bash
# Los registros de los sitios guardan la ruta, nunca lo que va despues del «?» (regla 90.2.2). Corre la configuracion desplegada
# de cada sitio con su imagen real. El gateway es un DOBLE declarado: otro `server` en el mismo contenedor.
#   scripts/probar_registro_nginx.sh [conf...]      sin argumentos, los tres sitios desplegados. Necesita docker y curl.
set -euo pipefail
cd "$(dirname "$0")/.."
IMAGEN=$(sed -n 's/^FROM \(nginxinc[^ ]*\).*/\1/p' apps/movil/docker/Dockerfile.movil-web)
[ $# -gt 0 ] || set -- apps/movil/docker/nginx.conf apps/backoffice/docker/nginx.desplegado.conf apps/portal-socios/docker/nginx.desplegado.conf
DATO=70000000SINTETICO RID=0f8fad5b-d9cb-469f-a165-70867728950e n='' v=0 tmp=$(mktemp -d) mal=0
trap 'docker stop -t 1 "$n" >/dev/null 2>&1 || true' EXIT
chmod 755 "$tmp"
ver() { if [ "$2" = "$3" ]; then echo "PASS  $1"; else echo "FAIL  $1: esperaba «$2», obtuve «$3»"; mal=1; fi; }

probar() { # conf · puerto del gateway · estado esperado de la API
  local sitio=$1 puerto=$2 estado=$3 nombre url salida
  v=$((v + 1)) n=registro-nginx-$$-$v
  nombre="$(cut -d/ -f2 <<<"$sitio") (API $estado)"
  sed -e "s#http://gateway:8080#http://127.0.0.1:$puerto#; /^resolver /d" "$sitio" > "$tmp/default.conf"
  # Lo ultimo, para que el sitio siga siendo el primero que nginx elige.
  echo 'server { listen 127.0.0.1:18081; access_log off; return 200 "{}"; }' > "$tmp/zz-doble.conf"
  chmod 644 "$tmp"/*.conf
  docker run --rm -d --name "$n" -p 127.0.0.1::8080 -v "$tmp/default.conf:/etc/nginx/conf.d/default.conf:ro" \
    -v "$tmp/zz-doble.conf:/etc/nginx/conf.d/zz-doble.conf:ro" "$IMAGEN" >/dev/null
  url=http://$(docker port "$n" 8080/tcp | head -1)
  for _ in $(seq 50); do curl -s -o /dev/null "$url/" && break; sleep 0.1; done
  ver "$nombre: responde" "$estado" "$(curl -s -o /dev/null -w '%{http_code}' -H "Referer: $url/x?telefono=$DATO" "$url/api/v1/usuarios/prueba?telefono=$DATO")"
  curl -s -o /dev/null "$url/una/pagina?busqueda=$DATO"
  curl -s -o /dev/null "$url/no-esta-0123456789abcdef.js?lat=$DATO"
  curl -s -o /dev/null "$url/mal-armado%3Ftelefono=$DATO"
  curl -s -o /dev/null "$url/dos-veces%253ftelefono=$DATO"
  curl -s -o /dev/null "$url/almohadilla%23telefono=$DATO"
  curl -s -o /dev/null --request-target "/cruda#telefono=$DATO" "$url/"
  curl -s -o /dev/null -H "X-Request-Id: tel $DATO" "$url/rid-malo"
  curl -s -o /dev/null -H "X-Request-Id: 70000000" "$url/rid-numero"
  curl -s -o /dev/null -H "X-Request-Id: $RID" "$url/rid-bueno"
  docker stop -t 1 "$n" >/dev/null & salida=$(timeout 20 docker logs -f "$n" 2>&1 || true); wait
  ver "$nombre: el dato no queda escrito" 0 "$(grep -c "$DATO" <<<"$salida" || true)"
  ver "$nombre: la ruta y el estado si" 1 "$(grep -cE " GET /api/v1/usuarios/prueba $estado .*arriba=127\.0\.0\.1:$puerto " <<<"$salida" || true)"
  ver "$nombre: la pagina tambien" 1 "$(grep -cE ' GET /una/pagina 200 ' <<<"$salida" || true)"
  ver "$nombre: el enlace mal armado se corta en el signo" 4 "$(grep -cE ' GET /(mal-armado|dos-veces|almohadilla|cruda) [0-9]+ ' <<<"$salida" || true)"
  ver "$nombre: el identificador sin forma no se copia" 2 "$(grep -cE ' GET /rid-(malo|numero) 200 rid=- ' <<<"$salida" || true)"
  ver "$nombre: el identificador con forma si" 1 "$(grep -c " GET /rid-bueno 200 rid=$RID " <<<"$salida" || true)"
}
for c in "$@"; do probar "$c" 18081 200; probar "$c" 18099 502; done
[ "$mal" = 0 ] && echo "TODO PASS" || { echo "HAY FALLAS"; exit 1; }
