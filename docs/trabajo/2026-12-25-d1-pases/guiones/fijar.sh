#!/usr/bin/env bash
# Deja fijo que se instala en el servidor. Lo corre la orquestadora en su copia del repositorio, NUNCA en el servidor.
#   fijar.sh <commit del pase, 40 letras y numeros>   cambia guiones/PASE y fija todo
#   fijar.sh                                          fija todo con el codigo que ya esta en guiones/PASE
# Hace hasta tres commits: los guiones, instalar.sh con el commit de los guiones, y la hoja corta con el commit de instalar.sh. No sube nada.
set -euo pipefail
cd "$(dirname "$0")/.."
no() { echo "PARAR: $*"; exit 1; }
[ -z "$(git status --porcelain -uno)" ] || no "hay cambios sin guardar en esta copia"
if [ $# -gt 0 ]; then
  [[ $1 =~ ^[0-9a-f]{40}$ ]] || no "el commit del pase va completo: 40 letras y numeros"
  git cat-file -e "$1^{commit}" 2> /dev/null || no "ese commit no esta en esta copia; antes, git fetch origin $1"
  echo "$1" > guiones/PASE
fi
PASE=$(cat guiones/PASE)
ANTES=$(sed -n 's/^ANTES=//p' guiones/mirar.sh)
[ "$PASE" != "$ANTES" ] || no "guiones/PASE es lo que ya esta instalado (${ANTES:0:9}): hay que dar el commit del pase nuevo"
mirar_suelto() { # el paso 0 como un solo bloque para pegar, antes de instalar nada: sale de mirar.sh
  printf '%s\n' '# Mirar cómo está TEST (solo lee)' '' 'Se copia **todo** el bloque, se pega en el servidor y se manda lo que muestra a la orquestadora. No detiene, no arranca y no escribe en la base: solo descarga el código de `test`. No muestra claves ni datos de personas. Termina en `CAMINO 1`, `2` o `3`.' '' '```bash' "cd /opt/aportaya && PASE=$1 SOLO_MIRAR=1 bash <<'FIN_MIRAR'"
  cat guiones/mirar.sh; printf '%s\n' 'FIN_MIRAR' '```'
}
guardar() { git diff --quiet HEAD -- "$1" || git commit -q -m "docs(pase): $2 [skip ci]" ${ATRIBUCION:+-m "$ATRIBUCION"} -- "$1"; } # ATRIBUCION: las lineas que pida el entorno de quien fija
guardar guiones/PASE "codigo del pase ${PASE:0:9}"
mirar_suelto "$PASE" > MIRAR.md; git add MIRAR.md; guardar MIRAR.md "el paso 0 como un solo bloque"
# Si despues de lo fijado solo cambiaron instalar.sh, la hoja o los reportes, lo que se instala es lo mismo y no se mueve.
INSTALA=(GUIA-DEL-PASE.md guiones/PASE guiones/pase.sh guiones/juicios.sh guiones/mirar.sh guiones/restaurar.sh guiones/extraer.py consultas ensayo/probar-correo.py
  ../../../despliegue/host/liberar-ip-de-la-base.sh ../../../despliegue/host/aportaya-ip-de-la-base.service)
G=$(git log -1 --format=%H -- "${INSTALA[@]}")
sed -i "s/^FIJADO=.*/FIJADO=$G/" guiones/instalar.sh
grep -qx "FIJADO=$G" guiones/instalar.sh || no "instalar.sh no quedo con el commit de los guiones"
guardar guiones/instalar.sh "instalar.sh fija los guiones ${G:0:9}"
I=$(git log -1 --format=%H -- guiones/instalar.sh)
[ "$(grep -cE '^I=[0-9a-f]{40}; ' HOJA-CORTA.md)" = 1 ] || no "la hoja corta no tiene su linea «I=»"
sed -i -E "s/^I=[0-9a-f]{40}; /I=$I; /; s/^(El paso 1 termina con: \`codigo del pase: )[0-9a-f]{9} · guia: [0-9a-f]{40}/\1${PASE:0:9} · guia: $G/" HOJA-CORTA.md
grep -qE "^I=$I; " HOJA-CORTA.md && grep -qF "El paso 1 termina con: \`codigo del pase: ${PASE:0:9} · guia: $G\`" HOJA-CORTA.md || { git checkout -q -- HOJA-CORTA.md; no "la hoja corta no quedo con los codigos nuevos: revisar sus lineas «I=» y «El paso 1 termina con»"; }
sed -i '/^> \*\*Todavía sin código final/,+0d' HOJA-CORTA.md
guardar HOJA-CORTA.md "la hoja corta fija instalar.sh ${I:0:9}"
echo "codigo del pase: $PASE"; echo "guiones:         $G"; echo "instalar.sh:     $I"; echo "hoja corta:      $(git log -1 --format=%H -- HOJA-CORTA.md)"
echo "SEGUIR: ahora, subirlo con: git push origin HEAD"
