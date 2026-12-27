#!/bin/sh
# Arma, al arrancar el contenedor, los dos archivos con los que el teléfono comprueba que la app puede abrir los enlaces
# de este dominio (CU-188). Lo corre el arranque de la imagen de nginx (/docker-entrypoint.d).
#   ANDROID_HUELLAS_SHA256  una o varias huellas separadas por coma; vacía, queda la de TEST que trae la imagen
#   APPLE_TEAM_ID           10 caracteres; vacío, el archivo de Apple responde 404
# Un valor mal escrito corta el arranque: publicado, el teléfono lo rechaza sin avisar a nadie.
set -eu

destino="${ASOCIACION_DIR:-/tmp/asociacion}"
web="${WEB_DIR:-/usr/share/nginx/html}"
mkdir -p "$destino"
rm -f "$destino/apple-app-site-association" "$destino/assetlinks.json"

huellas="$(printf '%s' "${ANDROID_HUELLAS_SHA256:-}" | tr -d ' ' | tr 'a-f' 'A-F')"
if [ -z "$huellas" ]; then
  cp "$web/assetlinks.json" "$destino/assetlinks.json"
else
  una='([0-9A-F]{2}:){31}[0-9A-F]{2}'
  printf '%s' "$huellas" | grep -Eq "^$una(,$una)*\$" || { echo 'ANDROID_HUELLAS_SHA256 no son huellas SHA-256' >&2; exit 1; }
  lista="\"$(printf '%s' "$huellas" | sed 's/,/", "/g')\""
  printf '[{"relation":["delegate_permission/common.handle_all_urls"],"target":{"namespace":"android_app","package_name":"bo.aportaya.aportaya_movil","sha256_cert_fingerprints":[%s]}}]\n' \
    "$lista" > "$destino/assetlinks.json"
fi

equipo="${APPLE_TEAM_ID:-}"
if [ -n "$equipo" ]; then
  printf '%s' "$equipo" | grep -Eq '^[A-Z0-9]{10}$' || { echo 'APPLE_TEAM_ID tiene que ser de 10 letras mayúsculas o números' >&2; exit 1; }
  printf '{"applinks":{"details":[{"appIDs":["%s.bo.aportaya.aportayaMovil"],"components":[{"/":"/e/*"},{"/":"/q/*"}]}]}}\n' \
    "$equipo" > "$destino/apple-app-site-association"
fi
