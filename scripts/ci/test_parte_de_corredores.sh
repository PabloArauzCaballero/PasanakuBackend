#!/usr/bin/env bash
# Las cuatro partes de «Los cinco corredores» cubren todos los servicios, cada uno una sola vez.
set -euo pipefail
cd "$(dirname "$0")/../.."
g=scripts/ci/parte_de_corredores.sh

nombrados=$(for n in 2 3 4; do bash "$g" "$n" test; done | tr ' ' '\n' | sort)
[ -z "$(uniq -d <<<"$nombrados")" ] || { echo "FALLO: un servicio esta en dos partes"; exit 1; }

descontados=$(bash "$g" 1 test | tr ' ' '\n' | grep '^:' | sort)
[ "$descontados" = "$nombrados" ] || { echo "FALLO: la parte 1 no descuenta exactamente lo que corren las otras"; exit 1; }
[ "$(bash "$g" 1 test | cut -d' ' -f1)" = test ] || { echo "FALLO: la parte 1 no pide el corredor entero"; exit 1; }

while IFS=: read -r _ _ servicio _; do
  [ -d "servicios/$servicio" ] || { echo "FALLO: no existe el servicio $servicio"; exit 1; }
done <<<"$nombrados"

# La matriz del CI corre todas las partes: si falta una, la 1 igual descuenta sus servicios y nadie los corre.
grep -qE '^ +parte: \[1, 2, 3, 4\]$' .github/workflows/ci.yml || { echo "FALLO: el CI no corre las partes 1 a 4"; exit 1; }

for mala in 0 5 ""; do
  if bash "$g" "$mala" test >/dev/null 2>&1; then echo "FALLO: acepto la parte «$mala»"; exit 1; fi
done
echo "OK: $(wc -l <<<"$nombrados") servicios en las partes 2 a 4; el resto, en la 1"
