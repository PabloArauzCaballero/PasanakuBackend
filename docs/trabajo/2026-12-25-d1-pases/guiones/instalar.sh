#!/usr/bin/env bash
# Baja la guia y los guiones del pase a /opt/aportaya/pase. No toca TEST. Se puede repetir: conserva lo ya anotado.
set -euo pipefail
RAIZ=${APORTAYA_RAIZ:-/opt/aportaya}
RAMA=claude/s2-guia-pase-completo-20261226
DOCS=docs/trabajo/2026-12-25-d1-pases
cd "$RAIZ"
mkdir -p respaldos pase/estado
git -C repo fetch -q origin "$RAMA"
VERSION=$(git -C repo rev-parse FETCH_HEAD)
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
git -C repo archive "$VERSION" "$DOCS/GUIA-DEL-PASE.md" "$DOCS/guiones" | tar -x -C "$T"
G=$T/$DOCS/guiones
PASE=$(tr -d '[:space:]' < "$G/PASE")
[[ $PASE =~ ^[0-9a-f]{40}$ ]] || { echo "PARAR: el codigo del pase esta mal escrito"; exit 1; }
git -C repo fetch -q origin "$PASE" || { echo "PARAR: GitHub no encuentra el codigo $PASE"; exit 1; }
python3 "$G/extraer.py" "$T/$DOCS/GUIA-DEL-PASE.md" "$T/bloques"
for f in pase.sh juicios.sh; do bash -n "$G/$f"; done
rm -rf pase/bloques
cp -a "$T/bloques" pase/bloques
cp "$G/pase.sh" "$G/juicios.sh" "$G/PASE" pase/
echo "$VERSION" > pase/version-de-la-guia
echo "codigo del pase: ${PASE:0:9} · guia: ${VERSION:0:9}"
echo SEGUIR
