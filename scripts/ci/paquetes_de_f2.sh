#!/usr/bin/env bash
# El paso f2 del CI deja afuera a la app porque la prueba en su propio paso. Esto comprueba que sea la UNICA afuera y que esos
# pasos sigan corriendo los mismos guiones, para que nadie saque pruebas del CI sin que se note.
set -euo pipefail
cd "$(dirname "$0")/../.."
paquetes() { yarn turbo run "$1" --dry-run=json "${@:2}" 2>/dev/null | python3 -c '
import json, sys
texto = sys.stdin.read()
print("\n".join(sorted(t["package"] for t in json.loads(texto[texto.index("{"):])["tasks"] if t["task"] == sys.argv[1])))' "$1"; }
for tarea in test:front test:a11y; do
  afuera="$(comm -23 <(paquetes "$tarea") <(paquetes "$tarea" --filter='!@aportaya/movil'))"
  if [ "$afuera" != "@aportaya/movil" ]; then
    echo "::error title=Pruebas fuera del CI::$tarea deja afuera a «${afuera//$'\n'/ }» y tenia que ser solo @aportaya/movil" >&2
    exit 1
  fi
  if ! grep -qE "^        run: yarn workspace @aportaya/movil $tarea\$" .github/workflows/ci.yml; then
    echo "::error title=Pruebas fuera del CI::ningun paso de ci.yml corre «yarn workspace @aportaya/movil $tarea»" >&2
    exit 1
  fi
  echo "$tarea: afuera solo la app, que corre en su propio paso"
done
