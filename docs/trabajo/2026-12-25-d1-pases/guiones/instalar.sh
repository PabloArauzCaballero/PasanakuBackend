#!/usr/bin/env bash
# Baja la guia y los guiones del pase a /opt/aportaya/pase. No toca TEST. Se puede repetir: conserva lo ya anotado.
# Instala un commit exacto y no una rama: se corre lo que se reviso. Lo escribe fijar.sh; otro solo se pasa como argumento en los ensayos.
FIJADO=04eaa32b886415915da0967376264c19bc171fc7
set -euo pipefail
RAIZ=${APORTAYA_RAIZ:-/opt/aportaya}
DOCS=docs/trabajo/2026-12-25-d1-pases
VERSION=${1:-$FIJADO}
[[ $VERSION =~ ^[0-9a-f]{40}$ ]] || { echo "PARAR: el commit de los guiones esta mal escrito"; exit 1; }
cd "$RAIZ"
mkdir -p respaldos pase/estado; chmod 700 respaldos; [ ! -d secretos ] || chmod 700 secretos
exec 8> pase/.corriendo; flock -n 8 || { echo "PARAR: hay una etapa corriendo; no se cambian los guiones"; exit 1; }
git -C repo fetch -q origin "$VERSION" || { echo "PARAR: GitHub no encuentra el commit $VERSION"; exit 1; }
[ "$(git -C repo rev-parse FETCH_HEAD)" = "$VERSION" ] || { echo "PARAR: GitHub devolvio otro commit"; exit 1; }
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
git -C repo archive "$VERSION" "$DOCS/GUIA-DEL-PASE.md" "$DOCS/guiones" "$DOCS/consultas" "$DOCS/ensayo/probar-correo.py" | tar -x -C "$T"
G=$T/$DOCS/guiones
PASE=$(tr -d '[:space:]' < "$G/PASE")
[[ $PASE =~ ^[0-9a-f]{40}$ ]] || { echo "PARAR: el codigo del pase esta mal escrito"; exit 1; }
git -C repo fetch -q origin "$PASE" || { echo "PARAR: GitHub no encuentra el codigo $PASE"; exit 1; }
# Con un pase que ya cambio la base y no llego a «abrir», cambiar el codigo dejaria sus etapas sin poder terminar.
ANTERIOR=$(tr -d '[:space:]' 2> /dev/null < pase/PASE || true)
if [ -n "$ANTERIOR" ] && [ "$ANTERIOR" != "$PASE" ] && [ -e pase/estado/base-tocada ] && [ "$(cut -d' ' -f1,2 pase/estado/abrir 2> /dev/null)" != "SEGUIR $ANTERIOR" ]; then
  echo "PARAR: el pase de ${ANTERIOR:0:9} no esta terminado («abrir» no esta en SEGUIR). No se cambian los guiones"; exit 1; fi
mkdir "$T/nuevo"
python3 "$G/extraer.py" "$T/$DOCS/GUIA-DEL-PASE.md" "$T/nuevo/bloques"
cp "$G/pase.sh" "$G/juicios.sh" "$G/mirar.sh" "$G/restaurar.sh" "$G/PASE" "$T/nuevo/"
echo "$VERSION" > "$T/nuevo/version-de-la-guia"
# Todo lo que las etapas ejecutan se copia ahora, y queda en la huella: ninguna lo vuelve a buscar en GitHub.
mkdir -p "$T/nuevo/textos/guia/ensayo" "$T/nuevo/textos/pase"
cp -r "$T/$DOCS/consultas" "$T/nuevo/textos/guia/"; cp "$T/$DOCS/ensayo/probar-correo.py" "$T/nuevo/textos/guia/ensayo/"
CUENTAS=despliegue/ensayos/aprovisionar_cuentas_servicio_test.sh
mapfile -t LISTA < <(grep -ohE 'texto pase [^ |]+' "$T"/nuevo/bloques/*.sh | awk '{print $3}' | grep -v '\$' | sort -u)
git -C repo archive "$PASE" "${LISTA[@]}" docs/operacion $CUENTAS | tar -x -C "$T/nuevo/textos/pase"
find "$T/nuevo/textos/pase/docs/operacion" -type f ! -name '*.sql' -delete; find "$T/nuevo/textos" -type d -empty -delete
cp "$T/nuevo/textos/pase/$CUENTAS" "$T/nuevo/cuentas.sh"
for f in "$T"/nuevo/*.sh; do bash -n "$f"; done
(cd "$T/nuevo" && find . -type f | LC_ALL=C sort | xargs sha256sum) > "$T/huella"
# La huella se borra primero y se escribe al final: si esto se corta, ninguna etapa arranca.
rm -f pase/huella
rm -rf pase/bloques pase/textos
cp -a "$T/nuevo/." pase/
cp "$T/huella" pase/huella
(cd pase && sha256sum --quiet -c huella) || { echo "PARAR: la copia quedo distinta"; exit 1; }
echo "codigo del pase: ${PASE:0:9} · guia: $VERSION"
echo SEGUIR
