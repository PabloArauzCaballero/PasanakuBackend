#!/usr/bin/env bash
# b12-mutantes.sh [b11]: cada mutante de la ronda 3 (b12-mutar.py; con `b11`, los M1-M10 de mutar.py de la ronda 2,
# para ver que la lista blanca no los tapa) -> imagen propia aportaya/kong:b12-mut -> probar_guardia.sh -> git checkout.
set -u
B="$(cd "$(dirname "$0")" && pwd)"; REPO="$(cd "$B/../../../../.." && pwd)"
cd "$REPO" || exit 2
if [ "${1:-}" = b11 ]; then
  MUTAR="$B/mutar.py"; LISTA="$(python3 -c "import re,sys;print(' '.join(re.findall(r'^ \"(M[^\"]+)\"', open(sys.argv[1]).read(), re.M)))" "$MUTAR")"
elif [ "${1:-}" = b11-m3-m4 ]; then
  MUTAR="$B/mutar.py"; LISTA="M3-terminadora-dentro-de-un-service-vale M4-sin-service-en-terminadora"
else
  MUTAR="$B/b12-mutar.py"; LISTA="$(python3 -c "import re,sys;print(' '.join(re.findall(r'^ \"(N[^\"]+)\"', open(sys.argv[1]).read(), re.M)))" "$MUTAR")"
fi
for m in $LISTA; do
  archivos="$(python3 "$MUTAR" "$REPO" "$m")" || { echo "MUTANTE $m: NO SE PUDO APLICAR"; continue; }
  docker build -q -f despliegue/kong/Dockerfile -t aportaya/kong:b12-mut despliegue/kong >/dev/null
  despliegue/kong/probar_guardia.sh aportaya/kong:b12-mut > "$B/mut.out" 2>&1; e=$?
  echo "MUTANTE $m: probar_guardia exit=$e FALLAs=$(grep -c '^FALLA' "$B/mut.out")"
  grep '^FALLA' "$B/mut.out" | cut -c1-110
  git checkout -- $archivos
done
rm -f "$B/mut.out"
docker image rm aportaya/kong:b12-mut >/dev/null 2>&1
echo "git status despues de restaurar: [$(git status --short despliegue/kong)]"
