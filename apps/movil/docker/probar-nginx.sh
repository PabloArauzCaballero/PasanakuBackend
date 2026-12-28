#!/usr/bin/env bash
# Prueba nginx.conf contra un nginx DE VERDAD: caché por tipo de archivo, 404 de lo que tiene
# huella y no está, y paso de WebSocket. El gateway es un DOBLE declarado (Node, sin
# dependencias) que devuelve las cabeceras que recibió: no prueba Kong ni `conversaciones`.
#
#   bash apps/movil/docker/probar-nginx.sh        # necesita nginx, node y curl
set -euo pipefail
aca="$(cd "$(dirname "$0")" && pwd)"
tmp="$(mktemp -d)"
pids=()
trap 'kill "${pids[@]}" 2>/dev/null || true; rm -rf "$tmp"' EXIT

mkdir -p "$tmp/web/assets"
echo '<html>inicio<script src="flutter_bootstrap.js"></script></html>' > "$tmp/web/index.html"
echo 'console.log(1)' > "$tmp/web/main.dart.js"
printf '%s\n' '_flutter.buildConfig = {"builds":[{"compileTarget":"dart2js","mainJsPath":"main.dart.js"}]};' \
  '_flutter.loader.load({' '});' > "$tmp/web/flutter_bootstrap.js"
echo '{}' > "$tmp/web/assets/FontManifest.json"
echo '{}' > "$tmp/web/version.json"
cp "$aca/assetlinks.json" "$tmp/web/assetlinks.json"
ASOCIACION_DIR="$tmp/asociacion" WEB_DIR="$tmp/web" APPLE_TEAM_ID=ABCDE12345 sh "$aca/asociacion-de-enlaces.sh"
bash "$aca/huella-web.sh" "$tmp/web"
conhuella="$(basename "$tmp"/web/main.dart.*.js)"
arranque="$(basename "$tmp"/web/flutter_bootstrap.*.js)"
assets="$(basename "$tmp"/web/r-*)"

cat > "$tmp/gateway.mjs" <<'JS'
import http from 'node:http';
import crypto from 'node:crypto';
const s = http.createServer((q, r) => {
  r.setHeader('content-type', 'application/json');
  r.end(JSON.stringify({ metodo: q.headers['x-metodo-original'], ruta: q.url, upgrade: q.headers.upgrade ?? null, connection: q.headers.connection ?? null }));
});
s.on('upgrade', (q, socket) => {
  const clave = crypto.createHash('sha1')
    .update(q.headers['sec-websocket-key'] + '258EAFA5-E914-47DA-95CA-C5AB0DC85B11').digest('base64');
  socket.write(`HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n` +
    `Sec-WebSocket-Accept: ${clave}\r\nSec-WebSocket-Protocol: ${q.headers['sec-websocket-protocol']}\r\n\r\n`);
  // Una trama de texto: si llega al cliente, el túnel anda en los dos sentidos.
  const eco = Buffer.from('hola');
  socket.write(Buffer.concat([Buffer.from([0x81, eco.length]), eco]));
});
s.listen(18081, '127.0.0.1');
JS
node "$tmp/gateway.mjs" & pids+=($!)

# Lo único que cambia respecto del archivo real es DÓNDE está cada cosa: carpeta, puerto, el
# nombre `gateway` y el resolver de Docker, que acá no existe.
sed -e "s#/usr/share/nginx/html#$tmp/web#; s#/tmp/asociacion#$tmp/asociacion#; s#listen 8080#listen 127.0.0.1:18080#; s#http://gateway:8080#http://127.0.0.1:18081#; s#/dev/stdout#$tmp/accesos.log#; s#/dev/stderr#$tmp/errores.log#; /^resolver /d" \
  "$aca/nginx.conf" > "$tmp/sitio.conf"
cat > "$tmp/nginx.conf" <<NG
daemon off; pid $tmp/pid; error_log $tmp/error.log;
events {}
http {
  types { text/html html; application/javascript js; application/json json; }
  access_log off;
  client_body_temp_path $tmp/b; proxy_temp_path $tmp/p; fastcgi_temp_path $tmp/f; uwsgi_temp_path $tmp/u; scgi_temp_path $tmp/s;
  include $tmp/sitio.conf;
}
NG
chmod -R a+rX "$tmp"
nginx -t -c "$tmp/nginx.conf" 2>&1 | tail -1
nginx -c "$tmp/nginx.conf" & pids+=($!)
for _ in $(seq 50); do
  curl -sf -o /dev/null http://127.0.0.1:18080/ && curl -sf -o /dev/null http://127.0.0.1:18081/ && break
  sleep 0.1
done

base=http://127.0.0.1:18080
fallas=0
ver() { # descripción · esperado · obtenido
  if [ "$2" = "$3" ]; then echo "PASS  $1 → $3"; else echo "FAIL  $1: esperaba «$2», obtuve «$3»"; fallas=$((fallas + 1)); fi
}
estado() { curl -s -o /dev/null -w '%{http_code}' "$@"; }
cabecera() { curl -s -D - -o /dev/null "$2" | tr -d '\r' | awk -v n="$1" 'tolower($1)==tolower(n)":"{sub(/^[^ ]+ /,"");print;exit}'; }

un_ano='public, max-age=31536000, immutable'
ver 'con huella: un año' "$un_ano" "$(cabecera cache-control "$base/$conhuella")"
ver 'con huella: nosniff' 'nosniff' "$(cabecera x-content-type-options "$base/$conhuella")"
for r in / /index.html /version.json /una/ruta/de/la/app; do
  ver "sin huella $r: revalida" 'no-cache' "$(cabecera cache-control "$base$r")"
done
etag="$(cabecera etag "$base/index.html")"
ver 'revalidar sin cambios: 304' 304 "$(estado -H "If-None-Match: $etag" "$base/index.html")"
ver 'el arranque y los assets: un año' "$un_ano $un_ano" "$(cabecera cache-control "$base/$arranque") $(cabecera cache-control "$base/$assets/assets/FontManifest.json")"
ver 'index.html nombra el arranque con huella' 1 "$(grep -c "src=\"$arranque\"" "$tmp/web/index.html")"
ver 'el arranque dice dónde están los assets' 1 "$(grep -c "assetBase: \"$assets/\"" "$tmp/web/$arranque")"
con_br() { curl -s -D - -o "$tmp/cuerpo" -H 'Accept-Encoding: gzip, br' "$1" | tr -d '\r'; }
for r in "$conhuella" "$arranque" "$assets/assets/FontManifest.json"; do
  ver "brotli $r" 'Content-Encoding: br' "$(con_br "$base/$r" | grep -i '^content-encoding')"
  ver "brotli $r: es el mismo contenido" "$(sha256sum < "$tmp/web/$r")" "$(brotli -dc "$tmp/cuerpo" | sha256sum)"
  curl -s -o "$tmp/sin-br" "$base/$r"
  ver "sin brotli $r: llega entero y sin marca" "$(sha256sum < "$tmp/web/$r")" "$(sha256sum < "$tmp/sin-br")"
  ver "sin brotli $r: sin Content-Encoding" '' "$(cabecera content-encoding "$base/$r")"
done
ver 'brotli: el tipo sigue siendo JavaScript' 'application/javascript' "$(cabecera content-type "$base/$conhuella")"
ver 'asset que no está: 404' 404 "$(estado "$base/$assets/assets/no.json")"
ver 'ese 404 no se marca comprimido' '' "$(con_br "$base/$assets/assets/no.json" | grep -i '^content-encoding')"
ver 'con huella que no está: 404' 404 "$(estado "$base/main.dart.0123456789abcdef.js")"
ver 'ese 404 no se guarda' '' "$(cabecera cache-control "$base/main.dart.0123456789abcdef.js")"
ver 'el nombre viejo ya no existe como script' "$(cat "$tmp/web/index.html")" "$(curl -s "$base/main.dart.js")"
ver 'API común: llega al gateway sin upgrade' \
  '{"ruta":"/api/v1/algo.0123456789abcdef.js","upgrade":null,"connection":"close"}' \
  "$(curl -s "$base/api/v1/algo.0123456789abcdef.js")"

ws="$base/api/v1/conversaciones/tiempo-real"
# La clave del saludo no es un secreto: 16 bytes al azar por conexión (RFC 6455 §4.1).
saludo="$(head -c 16 /dev/urandom | base64)"
respuesta="$(curl -s -i --http1.1 --max-time 2 -H 'Connection: Upgrade' -H 'Upgrade: websocket' -H 'Sec-WebSocket-Version: 13' \
  -H "Sec-WebSocket-Key: $saludo" -H 'Sec-WebSocket-Protocol: aportaya.chat.v1' "$ws" | tr -d '\r\0' || true)"
ver 'WebSocket: 101' 'HTTP/1.1 101 Switching Protocols' "$(head -1 <<<"$respuesta")"
ver 'WebSocket: subprotocolo' 'aportaya.chat.v1' "$(awk 'tolower($1)=="sec-websocket-protocol:"{print $2}' <<<"$respuesta")"
ver 'WebSocket: llega una trama' 1 "$(grep -ac 'hola' <<<"$respuesta")"
ver 'otra ruta de la API no hace upgrade' '200' "$(estado --http1.1 --max-time 2 -H 'Connection: Upgrade' -H 'Upgrade: websocket' "$base/api/v1/otra")"
cod=Ab3dEf7hJk
ver 'enlace corto /e/: llega sin marca' '"ruta":"/api/v1/enlaces/ir/'$cod'"' \
  "$(curl -s "$base/e/$cod" | grep -o '"ruta":"[^"]*"')"
ver 'enlace corto /q/: llega marcado como QR' '"ruta":"/api/v1/enlaces/ir/'$cod'?via=qr"' \
  "$(curl -s "$base/q/$cod?via=otra" | grep -o '"ruta":"[^"]*"')"
ver 'enlace corto: un HEAD se sabe' '"metodo":"GET"' "$(curl -s "$base/e/$cod" | grep -o '"metodo":"[^"]*"')"
aasa="$base/.well-known/apple-app-site-association"
ver 'asociación de Apple: con equipo, 200' 200 "$(estado "$aasa")"
ver 'asociación de Apple: es JSON' 'application/json' "$(cabecera content-type "$aasa")"
ver 'asociación de Apple: nombra la app' 1 "$(curl -s "$aasa" | grep -c 'ABCDE12345.bo.aportaya.aportayaMovil')"
huella="$(printf 'ab:%.0s' $(seq 31))cd"
ASOCIACION_DIR="$tmp/asociacion" WEB_DIR="$tmp/web" ANDROID_HUELLAS_SHA256="$huella" sh "$aca/asociacion-de-enlaces.sh"
chmod -R a+rX "$tmp/asociacion"
ver 'asociación de Apple: sin equipo, 404' 404 "$(estado "$aasa")"
ver 'asociación de Android: la huella del entorno' 1 "$(curl -s "$base/.well-known/assetlinks.json" | grep -ic "$huella")"
mala() { ASOCIACION_DIR="$tmp/mala" WEB_DIR="$tmp/web" env "$1" sh "$aca/asociacion-de-enlaces.sh" 2>/dev/null && echo acepta || echo corta; }
ver 'huella mal escrita: corta el arranque' corta "$(mala ANDROID_HUELLAS_SHA256='x"}]')"
ver 'equipo mal escrito: corta el arranque' corta "$(mala APPLE_TEAM_ID=corto)"
ver 'equipo de 9: corta el arranque' corta "$(mala APPLE_TEAM_ID=ABCDE1234)"
ver 'equipo de 11: corta el arranque' corta "$(mala APPLE_TEAM_ID=ABCDE123456)"
ver 'equipo en minúsculas: corta el arranque' corta "$(mala APPLE_TEAM_ID=abcde12345)"
ver 'enlace grupo: sigue igual' 302 "$(estado "$base/g")"

[ "$fallas" -eq 0 ] && echo "TODO PASS" || { echo "$fallas FALLAS"; exit 1; }
