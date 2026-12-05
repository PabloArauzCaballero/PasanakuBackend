#!/bin/bash
# uso: correr.sh <arbol> <demora_ms> <n>
S=$(dirname "$0"); K=$(python3 -c "import secrets;print('k'+secrets.token_hex(20))"); C=$(python3 -c "import secrets;print('c'+secrets.token_hex(20))")
LOG=$(mktemp -p "$S"); DB=$(mktemp -u -p "$S" XXXX.sqlite)
PASANAKU_AMBIENTE=simulado PROVEEDOR_API_KEY=$K PROVEEDOR_CONTROL_KEY=$C PROVEEDOR_FIRMA_SECRETO=$K$C DEMORA_CIERRE_MS=$2 \
  python3 -I "$S/lanzar.py" "$1" --database "$DB" --port 0 > "$LOG" 2>&1 &
PID=$!
until P=$(sed -n 's/.*127\.0\.0\.1:\([0-9]*\);.*/\1/p' "$LOG") && [ -n "$P" ]; do kill -0 $PID 2>/dev/null || { cat "$LOG"; exit 1; }; sleep 0.1; done
java -cp "$S" Repro "$P" "$3" "$C" 2>&1 | grep -v Picked
kill $PID; wait $PID 2>/dev/null; rm -f "$LOG" "$DB"*
