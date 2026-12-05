#!/usr/bin/env bash
# Construye la imagen de PRODUCCION de Kong (ADR-060, H3.S2.M6): aportaya/kong:<version> con
# kong.desplegado.yml, el unico artefacto sin rutas de la pasarela simulada. Es la imagen que
# referencia el manifiesto del gateway (scripts/generar_k8s.py: aportaya/kong:${VERSION}).
#
#   despliegue/kong/construir_produccion.sh <version>
#
# Falla cerrado por el ARTEFACTO, no por la forma del Dockerfile (H3.S2.M6, ronda 7, REV-B6): construye SIN
# --build-arg (lo mismo que obtiene cualquiera que haga `docker build` pelado) y, construida la imagen, verifica por
# dentro que /opt/aportaya/kong.yml es kong.desplegado.yml byte a byte, que en /opt/aportaya no hay nada mas que la
# config, los dos guiones de arranque y la lista de rutas solo-TEST (iguales a los del repo) y que el ENTRYPOINT es el arranque que lee esa
# config. Si algo no coincide, borra la etiqueta y sale 1: esa imagen no se publica. Corre en la CI (paso 6k).
set -Eeuo pipefail

VERSION="${1:?uso: construir_produccion.sh <version>}"
case "$VERSION" in
  test|local) echo "la version '$VERSION' es de TEST/local: esas imagenes llevan su CONFIG propia" >&2; exit 2 ;;
esac
DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
IMAGEN="aportaya/kong:$VERSION"

docker build -f "$DIR/Dockerfile" -t "$IMAGEN" "$DIR"

falla() {
  docker image rm "$IMAGEN" >/dev/null 2>&1 || true
  echo "FALLA: $IMAGEN $1; se borro la etiqueta" >&2
  exit 1
}
adentro="$(mktemp -d)"
trap 'rm -rf "$adentro"' EXIT
contenedor="$(docker create "$IMAGEN")"
docker cp -q "$contenedor:/opt/aportaya/." "$adentro/" || { docker rm -f "$contenedor" >/dev/null; falla "no tiene /opt/aportaya"; }
docker rm -f "$contenedor" >/dev/null
archivos="$(cd "$adentro" && find . -mindepth 1 | sort | tr '\n' ' ')"
[ "$archivos" = "./arrancar.sh ./inyectar.lua ./kong.yml ./rutas-solo-test.yml ./salud.sh " ] || falla "trae en /opt/aportaya: $archivos"
cmp -s "$adentro/kong.yml" "$DIR/kong.desplegado.yml" || falla "no trae kong.desplegado.yml"
cmp -s "$adentro/arrancar.sh" "$DIR/arrancar.sh" || falla "trae otro arrancar.sh"
cmp -s "$adentro/inyectar.lua" "$DIR/inyectar.lua" || falla "trae otro inyectar.lua"
cmp -s "$adentro/rutas-solo-test.yml" "$DIR/rutas-solo-test.yml" || falla "trae otra lista de rutas solo-TEST"
cmp -s "$adentro/salud.sh" "$DIR/salud.sh" || falla "trae otro salud.sh"
entrada="$(docker image inspect -f '{{json .Config.Entrypoint}}' "$IMAGEN")"
[ "$entrada" = '["/opt/aportaya/arrancar.sh"]' ] || falla "arranca con $entrada"
# H3.S2.M6 (ronda 8): la guardia de ARRANQUE de esta misma imagen. Es lo que frena una imagen de produccion
# construida de cualquier otra forma con la pasarela simulada: fuera de local/test no arranca.
"$DIR/probar_guardia.sh" "$IMAGEN" || falla "no tiene la guardia de arranque (probar_guardia.sh en rojo)"
echo "OK: $IMAGEN trae kong.desplegado.yml (sin rutas del simulador; /qr/simulador -> 404 en el borde) y la guardia de arranque"
