#!/usr/bin/env bash
# Que le toca a cada maquina de «Los cinco corredores»: imprime los argumentos de Gradle de una parte y un corredor.
#
#   ./gradlew $(bash scripts/ci/parte_de_corredores.sh 2 integrationTest)
#
# Las partes 2 a 4 nombran sus servicios. La 1 es TODO lo demas: pide el corredor entero y descuenta esos. Asi un modulo
# nuevo cae solo en la 1 y ninguna prueba queda sin correr. Un servicio nombrado que ya no existe hace fallar a Gradle.
# El reparto busca que tarden parecido; `test_parte_de_corredores.sh` comprueba que no haya repetidos ni inexistentes.
set -euo pipefail

partes() {
  case "$1" in
    2) echo "nucleo-financiero transparencia conversaciones organizador" ;;
    3) echo "identidad erp tarifas inversiones auditoria" ;;
    4) echo "publicidad garantia kyc entregas notificaciones" ;;
    *) echo "parte desconocida: $1 (van de 1 a 4)" >&2; return 2 ;;
  esac
}

parte="${1:-}"
corredor="${2:?falta el corredor, por ejemplo integrationTest}"

if [ "$parte" = 1 ]; then
  salida="$corredor"
  for n in 2 3 4; do
    for s in $(partes "$n"); do salida+=" -x :servicios:$s:$corredor"; done
  done
else
  servicios=$(partes "$parte")
  salida=""
  for s in $servicios; do salida+=" :servicios:$s:$corredor"; done
fi
echo "${salida# }"
