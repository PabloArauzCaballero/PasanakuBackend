#!/usr/bin/env bash
# Le pone la huella de su contenido al nombre de main.dart.js, de flutter_bootstrap.js y a la carpeta de los assets,
# para que nginx pueda dejar que el navegador los guarde un año: otro contenido es otro nombre, así que nunca queda uno
# viejo. Solo index.html se vuelve a preguntar. Lo que se puede comprimir queda además precomprimido con brotli (`.br`).
#
#   bash docker/huella-web.sh build/web
#
# Flutter lo hace solo desde la 3.50 (`--web-content-hash`); el proyecto fija la 3.44.8. El
# nombre que carga la app sale de `mainJsPath`, en la configuración que `flutter build` escribe
# dentro de flutter_bootstrap.js. Si un Flutter nuevo cambia esa forma, esto CORTA la
# construcción: una imagen que apunta a un archivo que no existe es una página en blanco.
set -euo pipefail
web="${1:?falta la carpeta de la web construida}"
origen="$web/main.dart.js"
arranque="$web/flutter_bootstrap.js"
[ -f "$origen" ] || { echo "huella-web: no está $origen" >&2; exit 1; }
[ -f "$arranque" ] || { echo "huella-web: no está $arranque" >&2; exit 1; }

veces=$(grep -o '"mainJsPath":"main\.dart\.js"' "$arranque" | wc -l)
[ "$veces" -eq 1 ] || { echo "huella-web: esperaba un mainJsPath en flutter_bootstrap.js y hay $veces" >&2; exit 1; }

huella=$(sha256sum "$origen" | cut -c1-16)
nombre="main.dart.$huella.js"
mv "$origen" "$web/$nombre"
sed -i "s/\"mainJsPath\":\"main\\.dart\\.js\"/\"mainJsPath\":\"$nombre\"/" "$arranque"
grep -q "\"mainJsPath\":\"$nombre\"" "$arranque"
echo "huella-web: $nombre"

# Los assets: la carpeta entera cambia de nombre y la app la busca ahí (`assetBase`, el motor le agrega `assets/`).
command -v brotli >/dev/null || { echo "huella-web: falta brotli" >&2; exit 1; }
[ -d "$web/assets" ] || { echo "huella-web: no está $web/assets" >&2; exit 1; }
[ "$(grep -c '_flutter\.loader\.load({' "$arranque")" -eq 1 ] || { echo "huella-web: no reconozco la carga del motor" >&2; exit 1; }
base="r-$( (cd "$web/assets" && find . -type f -print0 | LC_ALL=C sort -z | xargs -0 sha256sum) | sha256sum | cut -c1-16)"
mkdir "$web/$base"
mv "$web/assets" "$web/$base/assets"
sed -i "s#_flutter\.loader\.load({#_flutter.loader.load({\n  config: { assetBase: \"$base/\" },#" "$arranque"
grep -q "assetBase: \"$base/\"" "$arranque"

# El arranque, con su huella, que ya cubre las dos de arriba.
pagina="$web/index.html"
[ "$(grep -c 'src="flutter_bootstrap\.js"' "$pagina")" -eq 1 ] || { echo "huella-web: index.html no carga flutter_bootstrap.js" >&2; exit 1; }
arranque_nuevo="flutter_bootstrap.$(sha256sum "$arranque" | cut -c1-16).js"
mv "$arranque" "$web/$arranque_nuevo"
sed -i "s#src=\"flutter_bootstrap\.js\"#src=\"$arranque_nuevo\"#" "$pagina"

# Todos los .js, .json, .ttf y .otf con huella tienen su .br: nginx cuenta con eso.
brotli -q 11 -k "$web/$nombre" "$web/$arranque_nuevo"
find "$web/$base" -type f \( -name '*.js' -o -name '*.json' -o -name '*.ttf' -o -name '*.otf' \) -exec brotli -q 11 -k {} +
echo "huella-web: $base $arranque_nuevo"
