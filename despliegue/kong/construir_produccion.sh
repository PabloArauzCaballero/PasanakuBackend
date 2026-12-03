#!/usr/bin/env bash
# Construye la imagen de PRODUCCION de Kong (ADR-060, H3.S2.M6): aportaya/kong:<version> con
# kong.desplegado.yml, el unico artefacto sin rutas de la pasarela simulada. Es la imagen que
# referencia el manifiesto del gateway (scripts/generar_k8s.py: aportaya/kong:${VERSION}).
#
#   despliegue/kong/construir_produccion.sh <version>
#
# Falla cerrado dos veces: CONFIG va explicito (aunque el default del Dockerfile ya es el de
# produccion) y, construida la imagen, compara la config que quedo adentro con kong.desplegado.yml
# byte a byte. Si no coincide, borra la etiqueta y sale 1: esa imagen no se publica.
set -Eeuo pipefail

VERSION="${1:?uso: construir_produccion.sh <version>}"
case "$VERSION" in
  test|local) echo "la version '$VERSION' es de TEST/local: esas imagenes llevan su CONFIG propia" >&2; exit 2 ;;
esac
DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
IMAGEN="aportaya/kong:$VERSION"

docker build -f "$DIR/Dockerfile" --build-arg CONFIG=kong.desplegado.yml -t "$IMAGEN" "$DIR"

adentro="$(mktemp)"
trap 'rm -f "$adentro"' EXIT
docker run --rm --entrypoint cat "$IMAGEN" /opt/aportaya/kong.yml > "$adentro"
if ! cmp -s "$adentro" "$DIR/kong.desplegado.yml"; then
  docker image rm "$IMAGEN" >/dev/null 2>&1 || true
  echo "FALLA: $IMAGEN no trae kong.desplegado.yml; se borro la etiqueta" >&2
  exit 1
fi
echo "OK: $IMAGEN trae kong.desplegado.yml (sin rutas del simulador; /qr/simulador -> 404 en el borde)"
