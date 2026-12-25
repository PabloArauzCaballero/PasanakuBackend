#!/usr/bin/env bash
# El escaneo de secretos de la corrida lanzada a mano. En push y en PR lo hace gitleaks-action con el rango nuevo; a mano no
# recibe rango y revisaba la historia de TODAS las ramas del repositorio.
#
#   bash scripts/ci/escanear_secretos.sh [<commit>]      (por omision, HEAD)
#
# Escanea entero lo que hay entre REVISADO y el commit, y falla con cualquier hallazgo. REVISADO es el ultimo commit cuya
# historia COMPLETA se reviso: no alcanza con «un push que salio verde», porque ese push solo miro sus propios commits.
# Si REVISADO no esta en la historia del commit, falla: sin punto de partida no se puede decir que se reviso.
# Se adelanta con una revision escrita de todo lo anterior, nunca para callar un hallazgo.
set -euo pipefail
cd "$(dirname "$0")/../.."

# 2026-12-25 · R4 reviso los 102 hallazgos de su historia uno por uno: ninguna credencial real
# (docs/trabajo/2026-12-25-t1-base-del-ci/REPORTE.md).
REVISADO=${REVISADO:-971a29d0a02a3051173635d83de6d2bc942072c3}
# gitleaks 8.24.3, fijado por digest: la misma version que instala gitleaks-action.
IMAGEN=mirror.gcr.io/zricethezav/gitleaks@sha256:e1b35e12a8c6fa8901f060459cfb6b2fc4c484d3afbe3b029733a3bbfab07055

commit=$(git rev-parse --verify "${1:-HEAD}^{commit}")
if [ "$(git rev-parse --is-shallow-repository)" = true ]; then
  echo "::error title=Escaneo de secretos::el clon no trae la historia: falta fetch-depth: 0."; exit 1
fi
if ! git merge-base --is-ancestor "$REVISADO" "$commit" 2> /dev/null; then
  echo "::error title=Escaneo de secretos::${REVISADO:0:9} no esta en la historia de ${commit:0:9}: no hay punto de partida revisado."; exit 1
fi
echo "Escaneo de ${REVISADO:0:9} a ${commit:0:9}: $(git rev-list --count "$REVISADO..$commit") commit(s)."

# --remerge-diff: de cada fusion, solo lo que se cambio a mano al resolverla. Sin nada, git no muestra las fusiones; con -m,
# unir una rama vieja mostraria como nuevo todo lo que dev ya tenia. Escribe objetos temporales: el montaje no es de solo
# lectura.
docker run --rm -v "$(git rev-parse --show-toplevel):/repo" -w /repo \
  -e GIT_CONFIG_COUNT=1 -e GIT_CONFIG_KEY_0=safe.directory -e GIT_CONFIG_VALUE_0=/repo \
  "$IMAGEN" git --no-banner --redact --verbose --log-opts="--remerge-diff $REVISADO..$commit" .
