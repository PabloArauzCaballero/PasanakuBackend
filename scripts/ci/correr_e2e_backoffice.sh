#!/usr/bin/env bash
# Una de las tres partes de los E2E del backoffice (paso f6 del CI). Las tres juntas son la suite entera.
#
#   bash scripts/ci/correr_e2e_backoffice.sh 1|2|3 <carpeta del resultado>
#
# Medido en la corrida 51762294649: 664 pruebas en 27,5 min, y `barrido-3x2` solo ocupa 10. Playwright reparte por archivo,
# asi que con `--shard=n/3` a secas una parte queda con el triple de tiempo. Por eso el barrido va solo y el resto se parte en
# dos. Un archivo nuevo cae solo en la parte 2 o 3: no hay lista que mantener.
#
# Deja `lista.json` (todo lo que Playwright ve, sin partir) y `parte-<n>.json` (lo que corrio). `sumar_e2e.py` las compara.
set -euo pipefail
parte="${1:?falta la parte: 1, 2 o 3}"
salida="$(mkdir -p "${2:?falta la carpeta del resultado}" && cd "$2" && pwd)"
cd "$(dirname "$0")/../../apps/backoffice"

SOLO='barrido-3x2'
RESTO="^(?!.*$SOLO)"
case "$parte" in
  1) filtro=("$SOLO") ;;
  2) filtro=("$RESTO" --shard=1/2) ;;
  3) filtro=("$RESTO" --shard=2/2) ;;
  *) echo "la parte es 1, 2 o 3, no «$parte»" >&2; exit 2 ;;
esac

yarn playwright test --list --reporter=json > "$salida/lista.json"
PLAYWRIGHT_JSON_OUTPUT_FILE="$salida/parte-$parte.json" yarn playwright test --reporter=list,json "${filtro[@]}"
