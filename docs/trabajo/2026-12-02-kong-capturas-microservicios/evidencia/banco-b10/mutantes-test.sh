#!/usr/bin/env bash
# B10 (ronda 8, H3.S2.M6 punto 2): el inventario del test (todo `git ls-files` + SIN-CLASIFICAR) contra los 21
# mutantes de construccion: R7-1..R7-9 (REV-B7) y R6-1..R6-6 + B9-1..B9-6 (ronda 7), con las definiciones LITERALES
# de banco-r7/mutantes-r7.sh y banco-b9/mutantes.sh. Solo el test (las imagenes y el arranque: mutantes-arranque.sh).
#   W=<worktree del HEAD>  W0=<worktree de d0175c4d3, el test que REV-B7 dio FAIL>  bash mutantes-test.sh [ids...]
set -uo pipefail
W="${W:?}"; W0="${W0:?}"; AQUI="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
L7="$(mktemp)"; L9="$(mktemp)"; trap 'rm -f "$L7" "$L9"' EXIT
sed -n '/^limpiar()/,/^IDS=/p' "$AQUI/../banco-r7/mutantes-r7.sh" | sed '$d' > "$L7"
sed -n '/^limpiar()/,/^IDS=/p' "$AQUI/../banco-b9/mutantes.sh" | sed '$d' > "$L9"
veredicto() { local s; s=$(cd "$1" && python3 -I scripts/test_generar_gateway.py 2>&1)
  printf '%s\n' "$s" | grep -E "^AssertionError|SIN-CLASIFICAR|^Ran " | head -2 | cut -c1-170 | sed 's/^/      /'
  printf '%s' "$s" | grep -q '^FAILED' && echo "    => MUERE" || echo "    => SOBREVIVE"; }
IDS=("$@"); [ ${#IDS[@]} -gt 0 ] || IDS=(R7-1 R7-2 R7-3 R7-4 R7-5 R7-6 R7-7 R7-8 R7-9 R6-1 R6-2 R6-3b R6-4 R6-5 R6-6 B9-1 B9-2 B9-3 B9-4 B9-5 B9-6)
for id in "${IDS[@]}"; do
  case "$id" in R7-*) LIB="$L7" ;; *) LIB="$L9" ;; esac
  echo "## $id"
  for w in "$W0" "$W"; do
    ( source "$LIB"; limpiar "$w"; cd "$w" && "m_$id" )
    [ "$w" = "$W0" ] && echo "  test viejo (d0175c4d3):" || echo "  test nuevo (HEAD):"
    veredicto "$w"
    ( source "$LIB"; limpiar "$w" )
  done
done
