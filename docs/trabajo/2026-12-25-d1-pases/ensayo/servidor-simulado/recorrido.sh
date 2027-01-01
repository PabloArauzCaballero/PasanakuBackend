#!/usr/bin/env bash
# El pase de corrido sobre un servidor recien armado, con reloj. El despliegue no construye imagenes y las esperas estan en cero:
# mide los comandos de la guia contra PostgreSQL de verdad, no la construccion.
. /opt/aportaya/sim/entorno; P=$(cat pase/PASE)
etapa() { # nombre · palabra
  local t r; t=$(/usr/bin/date +%s); echo "${2:-}" | DOMINIO_DE_TEST=ensayo.invalid bash pase/pase.sh "$1" > "sim/r-$1.log" 2>&1; r=$?
  echo "== $1: $(($(/usr/bin/date +%s) - t)) s · salida $r"; grep -E '^(PARAR|AVISAR|SEGUIR)' "sim/r-$1.log" | cut -c1-200 | tail -8; }
etapa mirar; grep -E 'esquema|ultimo|CAMINO|overlap|SIN DESPLEGAR|caido' sim/r-mirar.log | cut -c1-200
etapa cuentas; grep _ARCHIVOS_ secretos/almacen-test.env >> sim/coolify.env
etapa preparar
grep -E 'tenido? un fallo anotado|D-1 aplicada' sim/r-preparar.log respaldos/pase/preparar-*.txt 2> /dev/null | cut -c1-200 | head -4
bash sim/fusionar; for e in preparar canales; do echo "SEGUIR $P $(/usr/bin/date +%s) x" > pase/estado/$e; done # los PARAR de preparar son del simulador
etapa cerrar CERRAR
etapa desplegar
etapa comprobar
grep -h -A1 '^columnas ' respaldos/pase/comprobar-*.txt | cut -c1-200
