#!/usr/bin/env bash
# T2 · el dinero entero contra servicios reales, un comando: carga, compra con entrega, retiro, aporte y entrega del turno.
# Cada pedido se manda dos veces y al final cuadra el libro.   dinero_entero.sh <TMP>   Sale 0 solo si todo PASA. Tarda unos 12 minutos (la entrega la paga un proceso automatico).
set -uo pipefail; TMP=$1; R=$(cd "$(dirname "$0")" && pwd); O=$TMP/entero; mkdir -p "$O"; MAL=0
uno() { local n=$1; shift; "$@" >"$O/$n.txt" 2>&1 || { MAL=1; tail -3 "$O/$n.txt" | cut -c1-300; }; grep -E '^==> |^RESULTADO|^\[' "$O/$n.txt" | cut -c1-700; if grep -qE '^==> .*: FAIL|^\[[a-z0-9-]+\] FALLA' "$O/$n.txt"; then MAL=1; fi; }
if ! python3 -c "import json,sys; e=json.load(open(sys.argv[1])); sys.exit(not(e.get('socio') and e.get('prod')))" "$TMP/t2-estado.json" 2>/dev/null; then uno base python3 -B "$R/recorridos_t2.py" "$TMP" d e; fi
uno billetera python3 -B "$R/dinero_entero_billetera.py" "$TMP"
uno grupo python3 -B "$R/con_factor.py" "$R/dinero_entero_grupo.py" "$TMP"
python3 -B "$R/control.py" cuadre || MAL=1
[ $MAL = 0 ] && echo "DINERO ENTERO: PASA" || echo "DINERO ENTERO: NO PASA"; exit $MAL
