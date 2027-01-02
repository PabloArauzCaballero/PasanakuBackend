#!/usr/bin/env bash
# Corre los guiones de la matriz contra la pila de despliegue/ensayos/ciclo_central_stack.sh. Solo CI.
set -u
cd "$(dirname "$0")/../../../.." || exit 2
mkdir -p evidencia-matriz
export PYTHONDONTWRITEBYTECODE=1
fallas=""
for g in avisos recarga_revision tienda backoffice traspaso; do
  echo "::group::$g"
  timeout 600 python3 "docs/trabajo/2027-01-02-matriz-pila/guiones/$g.py" 2>&1 | tee "evidencia-matriz/$g.txt"
  [ "${PIPESTATUS[0]}" = 0 ] || fallas="$fallas $g"
  echo "::endgroup::"
done
grep -H -E "^(FALLA |PASO .*FAIL|Traceback)|TODO OK|FALLAS:|Error:|^[0-9]+/[0-9]+" evidencia-matriz/*.txt
[ -z "$fallas" ] || { echo "Con fallas:$fallas"; exit 1; }
