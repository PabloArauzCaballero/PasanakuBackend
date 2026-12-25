#!/usr/bin/env bash
# Prueba, con el nginx de verdad, qué guarda el navegador del backoffice.
#   scripts/latencia/probar-nginx.sh <conf> <carpeta servida>
# Necesita Docker. Levanta un contenedor propio y lo quita al salir.
set -euo pipefail
conf=$(realpath "$1"); web=$(realpath "$2")
nombre="probar-nginx-$$"; trap 'docker rm -f "$nombre" >/dev/null 2>&1' EXIT
docker run -d --name "$nombre" -p 127.0.0.1::8080 -v "$conf:/etc/nginx/conf.d/default.conf:ro" -v "$web:/usr/share/nginx/html:ro" nginxinc/nginx-unprivileged:1.27-alpine >/dev/null
base="http://$(docker port "$nombre" 8080 | head -1)"
for _ in $(seq 50); do curl -sf "$base/" -o /dev/null && break; sleep 0.1; done
docker exec "$nombre" nginx -t 2>&1 | tail -1
fallas=0
# caso <qué se prueba> <ruta> <Accept-Encoding> <estado> <cabecera> <valor esperado, o - si no tiene que venir>
caso() {
  local r estado valor
  r=$(curl -s -o /dev/null -D - -H "Accept-Encoding: $3" "$base$2" | tr -d '\r')
  estado=$(awk 'NR==1{print $2}' <<<"$r")
  valor=$(grep -i "^$5:" <<<"$r" | sed 's/^[^:]*: //' | paste -sd'|' || true)
  if [[ $estado == "$4" && ${valor:--} == "$6" ]]; then echo "ok    $1"; else echo "FALLA $1: $estado «$valor», se esperaba $4 «$6»"; fallas=$((fallas+1)); fi
}
UN_ANIO="public, max-age=31536000, immutable"
caso "la página se pregunta siempre" / gzip 200 Cache-Control no-cache
caso "una ruta de la app también" /una/ruta gzip 200 Cache-Control no-cache
caso "el ícono, sin huella, se pregunta" /favicon.ico identity 200 Cache-Control no-cache
js=$(cd "$web" && ls main-*.js)
caso "el código, un año" "/$js" gzip 200 Cache-Control "$UN_ANIO"
caso "el código, comprimido" "/$js" gzip 200 Content-Encoding gzip
caso "el código de la versión anterior no está, y no se guarda" /chunk-AAAAAAAA.js gzip 404 Cache-Control no-store
caso "un nombre parecido a una huella no alcanza" /marca-simbolos.svg gzip 200 Cache-Control no-cache
for c in X-Frame-Options:DENY X-Content-Type-Options:nosniff Referrer-Policy:strict-origin-when-cross-origin "Strict-Transport-Security:max-age=31536000; includeSubDomains"; do
  caso "el código conserva ${c%%:*}" "/$js" gzip 200 "${c%%:*}" "${c#*:}"
done
if grep -q 'location /api/' "$conf"; then
  estado=$(curl -s -o /dev/null -w '%{http_code}' "$base/api/v1/x")
  caso "la API no se guarda nunca, ni con error" /api/v1/x gzip "$estado" Cache-Control no-store
fi
curl -s "$base/" >/dev/null
etiqueta=$(curl -sI "$base/$js" | tr -d '\r' | awk 'tolower($1)=="etag:"{print $2}')
echo "al preguntar de nuevo por el código: $(curl -s -o /dev/null -w '%{http_code}' -H "If-None-Match: $etiqueta" "$base/$js")"
[[ $fallas == 0 ]] && echo "TODO OK" || { echo "$fallas FALLAS"; exit 1; }
