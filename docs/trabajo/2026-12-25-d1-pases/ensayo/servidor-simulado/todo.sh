#!/usr/bin/env bash
# Toda la bateria, sobre un servidor simulado nuevo. Uso: todo.sh <version vieja> <version del pase> <commit de la guia> <carpeta para las salidas>
set -u; Y=$(cd "$(dirname "$0")" && pwd); mkdir -p "$4"; cd /
[ ! -e /opt/aportaya ] || bash "$Y/desarmar.sh" > /dev/null 2>&1
bash "$Y/armar.sh" "$1" "$2" "$3" 2>&1 | tail -3
( . /opt/aportaya/sim/entorno; bash pase/pase.sh cuentas; grep _ARCHIVOS_ secretos/almacen-test.env >> sim/coolify.env; bash pase/pase.sh preparar < /dev/null ) > "$4/preparar.txt" 2>&1
bash "$Y/fallas.sh" > "$4/fallas.txt" 2>&1; bash "$Y/serie-de-cortes.sh" > "$4/cortes.txt" 2>&1; bash "$Y/frenos.sh" > "$4/frenos.txt" 2>&1; echo FIN
