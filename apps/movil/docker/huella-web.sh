#!/usr/bin/env bash
# Le pone la huella de su contenido al nombre de main.dart.js, para que nginx pueda dejar que el
# navegador lo guarde un año: otro contenido es otro nombre, así que nunca queda uno viejo.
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
