#!/usr/bin/env bash
# Baja la guia y los guiones del pase a /opt/aportaya/pase. No toca TEST. Se puede repetir: conserva lo ya anotado.
# Uso: instalar.sh <commit de 40 letras y numeros>. Un commit y no una rama: se corre lo que se reviso.
set -euo pipefail
RAIZ=${APORTAYA_RAIZ:-/opt/aportaya}
DOCS=docs/trabajo/2026-12-25-d1-pases
VERSION=${1:-}
[[ $VERSION =~ ^[0-9a-f]{40}$ ]] || { echo "PARAR: falta el commit de la hoja corta, completo"; exit 1; }
cd "$RAIZ"
mkdir -p respaldos pase/estado
exec 8> pase/.corriendo; flock -n 8 || { echo "PARAR: hay una etapa corriendo; no se cambian los guiones"; exit 1; }
git -C repo fetch -q origin "$VERSION" || { echo "PARAR: GitHub no encuentra el commit $VERSION"; exit 1; }
[ "$(git -C repo rev-parse FETCH_HEAD)" = "$VERSION" ] || { echo "PARAR: GitHub devolvio otro commit"; exit 1; }
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
git -C repo archive "$VERSION" "$DOCS/GUIA-DEL-PASE.md" "$DOCS/guiones" | tar -x -C "$T"
G=$T/$DOCS/guiones
PASE=$(tr -d '[:space:]' < "$G/PASE")
[[ $PASE =~ ^[0-9a-f]{40}$ ]] || { echo "PARAR: el codigo del pase esta mal escrito"; exit 1; }
git -C repo fetch -q origin "$PASE" || { echo "PARAR: GitHub no encuentra el codigo $PASE"; exit 1; }
mkdir "$T/nuevo"
python3 "$G/extraer.py" "$T/$DOCS/GUIA-DEL-PASE.md" "$T/nuevo/bloques"
cp "$G/pase.sh" "$G/juicios.sh" "$G/PASE" "$T/nuevo/"
echo "$VERSION" > "$T/nuevo/version-de-la-guia"
for f in "$T"/nuevo/*.sh; do bash -n "$f"; done
(cd "$T/nuevo" && find . -type f | LC_ALL=C sort | xargs sha256sum) > "$T/huella"
# La huella se borra primero y se escribe al final: si esto se corta, ninguna etapa arranca.
rm -f pase/huella
rm -rf pase/bloques
cp -a "$T/nuevo/." pase/
cp "$T/huella" pase/huella
(cd pase && sha256sum --quiet -c huella) || { echo "PARAR: la copia quedo distinta"; exit 1; }
echo "codigo del pase: ${PASE:0:9} · guia: $VERSION"
echo SEGUIR
