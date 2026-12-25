#!/usr/bin/env bash
# El escaneo de la corrida a mano, sobre una historia armada a proposito. Los «secretos» se generan al correr.
#
#   bash scripts/ci/test_escanear_secretos.sh
set -euo pipefail
aqui=$(cd "$(dirname "$0")" && pwd)
raiz=$(cd "$aqui/../.." && pwd)
tmp=$(mktemp -d)
# Dentro del contenedor git corre como root: sus objetos temporales pueden quedar a nombre de otro usuario.
trap 'rm -rf "$tmp" 2> /dev/null || true' EXIT
g() { git -c user.name=prueba -c user.email=prueba@example.invalid -c commit.gpgsign=false "$@"; }
secreto() { printf 'api_key = "%s"\n' "$(head -c 400 /dev/urandom | base64 | tr -dc 'A-Za-z0-9' | cut -c1-40)"; }
guardar() { g add -A; g commit -qm "$1"; git rev-parse HEAD; }

git init -q -b dev "$tmp/r"
cd "$tmp/r"
mkdir -p scripts/ci
cp "$aqui/escanear_secretos.sh" scripts/ci/
cp "$raiz/.gitleaks.toml" .
antes=$(guardar inicio)
secreto > viejo.txt
export REVISADO
REVISADO=$(guardar "un hallazgo viejo, ya revisado")
echo limpio > a.txt
limpio=$(guardar limpio)
secreto > nuevo.txt
nuevo=$(guardar "un secreto nuevo")
git checkout -q -b lado "$limpio"; echo x > x.txt; guardar x > /dev/null
git checkout -q -b fusion "$limpio"; echo y > y.txt; guardar y > /dev/null
g merge -q --no-commit lado > /dev/null 2>&1; secreto >> y.txt
fusion=$(guardar "un secreto agregado al resolver la fusion")
git checkout -q -b vieja "$antes"; echo z > z.txt; guardar z > /dev/null
git checkout -q -b union "$limpio"; g merge -q --no-edit vieja > /dev/null
union=$(git rev-parse HEAD)

mal=0
caso() { # esperado, commit, nombre
  local salio=0
  bash scripts/ci/escanear_secretos.sh "$2" > "$tmp/salida" 2>&1 || salio=1
  # Un rojo cuenta solo si es por un hallazgo o por la falta de punto de partida, no porque el escaneo no pudo correr.
  if [ "$salio" = "$1" ] && grep -qE 'no leaks found|leaks found: [0-9]|punto de partida' "$tmp/salida"; then
    echo "PASS $3"
  else
    echo "FAIL $3"; tail -5 "$tmp/salida"; mal=1
  fi
}
caso 0 "$limpio" "sin nada nuevo pasa, aunque haya un hallazgo viejo ya revisado"
caso 1 "$nuevo" "un secreto nuevo da rojo"
caso 1 "$fusion" "un secreto agregado al resolver una fusion da rojo"
caso 0 "$union" "unir una rama vieja no vuelve a mostrar lo revisado"
caso 1 "$antes" "sin el punto de partida en la historia da rojo"
exit "$mal"
