#!/usr/bin/env bash
# shellcheck source-path=SCRIPTDIR
# Vuelta atras a las imagenes de un commit ya desplegado, sin reconstruir.
#
#   volver-a.sh --listar
#   volver-a.sh --anterior
#   volver-a.sh <sha> [--aunque-falten]
#
# NO revierte el esquema (solo avanza). El compose que usa Coolify es el de la rama: si el commit
# malo cambio variables del entorno, revisarlas. El siguiente commit en `test` reconstruye TODO.
set -uo pipefail
RAIZ_HOST=${APORTAYA_RAIZ:-/opt/aportaya}
BIN=$RAIZ_HOST/bin
# shellcheck source=imagenes.sh
. "$(dirname "$(readlink -f "$0")")/imagenes.sh" || exit 1
REG=$RAIZ_HOST/logs/autodespliegue.log
marca() { echo "[$(date +%FT%T)] $*" | tee -a "$REG"; }

case ${1:-} in
  --listar)
    while read -r s; do
      n=$(docker image ls --format '{{.Repository}}:{{.Tag}}' | grep -c ":sha-${s:0:12}\$")
      echo "${s:0:12}  imagenes=$n"
    done <"$IMG_HISTORIAL"
    exit 0
    ;;
  --anterior) SHA=$(tail -n 2 "$IMG_HISTORIAL" | head -n 1) ;;
  "") echo "uso: volver-a.sh --listar | --anterior | <sha> [--aunque-falten]" >&2; exit 2 ;;
  *) SHA=$(grep "^$1" "$IMG_HISTORIAL" | tail -n 1) ;;
esac
[ -n "${SHA:-}" ] || { echo "ese sha no esta en $IMG_HISTORIAL" >&2; exit 2; }

exec 9>>"$RAIZ_HOST/reconstruir.lock"
flock -w 60 9 || { echo "hay una reconstruccion en curso; reintentar despues" >&2; exit 1; }

FALTAN=""
for repo in $(imagenes_aportaya); do
  [ "$repo" = aportaya/esquema ] && continue
  docker image inspect "$repo:test" >/dev/null 2>&1 || continue
  docker image inspect "$repo:sha-${SHA:0:12}" >/dev/null 2>&1 || FALTAN="$FALTAN $repo"
done
if [ -n "$FALTAN" ] && [ "${2:-}" != "--aunque-falten" ]; then
  echo "no hay imagen de ${SHA:0:12} para:$FALTAN (con --aunque-falten quedan las actuales)" >&2
  exit 1
fi

restaurar_test "$SHA"
echo "$SHA $(date +%s)" >"$RAIZ_HOST/vuelta-atras"
marca "VUELTA ATRAS a ${SHA:0:12} (el esquema no se toca)"
if "$BIN/disparar-despliegue.sh" >>"$REG" 2>&1; then
  marca "despliegue disparado; verificar en Coolify que termine"
else
  marca "las imagenes quedaron en ${SHA:0:12} pero el disparo del despliegue FALLO: repetirlo"
  exit 1
fi
