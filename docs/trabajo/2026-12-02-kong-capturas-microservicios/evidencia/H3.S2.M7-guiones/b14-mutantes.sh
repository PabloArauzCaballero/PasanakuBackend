#!/usr/bin/env bash
# b14-mutantes.sh [Q...]: cada mutante de la ronda 4 (b14-mutar.py) -> imagen propia aportaya/kong:b14-mut ->
# probar_guardia.sh -> git checkout. Rojo = probar_guardia exit 1 con al menos una FALLA.
set -u
B="$(cd "$(dirname "$0")" && pwd)"; REPO="$(cd "$B/../../../../.." && pwd)"
cd "$REPO" || exit 2
LISTA="${*:-$(python3 -c "import re,sys;print(' '.join(re.findall(r'^ \"(Q[^\"]+)\"', open(sys.argv[1]).read(), re.M)))" "$B/b14-mutar.py")}"
for m in $LISTA; do
  archivos="$(python3 "$B/b14-mutar.py" "$REPO" "$m")" || { echo "MUTANTE $m: NO SE PUDO APLICAR"; continue; }
  docker build -q -f despliegue/kong/Dockerfile -t aportaya/kong:b14-mut despliegue/kong >/dev/null
  git checkout -- $archivos
  despliegue/kong/probar_guardia.sh aportaya/kong:b14-mut > "$B/mut.out" 2>&1; e=$?
  echo "MUTANTE $m: probar_guardia exit=$e FALLAs=$(grep -c '^FALLA' "$B/mut.out")"
  grep '^FALLA' "$B/mut.out" | cut -c1-110
done
rm -f "$B/mut.out"
docker image rm aportaya/kong:b14-mut >/dev/null 2>&1
echo "git status despues de restaurar: [$(git status --short despliegue/kong)]"
