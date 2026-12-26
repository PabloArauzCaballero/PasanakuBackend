#!/bin/bash
# alarmas.sh PUNTA : aplica el esquema y corre probar_con_el_rol.py (lo que R6 vio y la boveda no)
S=${F1:?carpeta de trabajo}; W=$S/ala_$$; mkdir $W; git -C ${REPO:?ruta del repositorio} archive $1 | tar x -C $W; cd $W; export PGHOST=/var/tmp/f1pg PGPORT=55432 PGUSER=postgres; b=ala_$$
psql -q -d postgres -c "CREATE DATABASE $b"; (cd sql && psql -q -v ON_ERROR_STOP=1 -d $b -f aplicar.sql >/dev/null 2>$W/err) || { echo SQL MAL; tail -3 $W/err; }
P="psql -q -v ON_ERROR_STOP=1 -d $b"; $P -f sql/50_verificacion/verificaciones.sql >/dev/null 2>$W/err || { echo VERIF MAL; tail -3 $W/err; }
for i in 1 2; do $P -f sql/60_semillas/sembrar.sql >/dev/null 2>$W/err || { echo SEMILLAS MAL; tail -3 $W/err; }; done
$P -c "ALTER DATABASE $b SET app.entorno='dev'"; $P -f sql/61_dev/sembrar_dev.sql >/dev/null 2>$W/err || { echo DEV MAL; tail -3 $W/err; }; $P -c "ALTER DATABASE $b RESET app.entorno"
python3 despliegue/alertas/probar_con_el_rol.py --psql "psql -d $b" 2>&1 | tail -8; echo "alarmas salida=${PIPESTATUS[0]}"; cd /; psql -q -d postgres -c "DROP DATABASE $b"; rm -rf $W
