#!/usr/bin/env bash
# aplicar-esquema.sh frena ANTES de escribir si el dueno del esquema no puede ver todos los accesos (R-SEG-21, ADR-095).
#
# Corre el guion REAL contra un PostgreSQL descartable, con tres duenos:
#   1. sin BYPASSRLS: sale con error y la base queda como estaba, sin una tabla ni un esquema;
#   2. con BYPASSRLS y sin ser superusuario: aplica entero;
#   3. sobre la base del caso 2, un control que quedo con un dueno sin el permiso: aplica, avisa que no sirve y sale con error;
#   4. una base a la que no se puede preguntar: lo dice, y no lo confunde con la falta del permiso.
# El freno es el de aplicar-esquema.sh (4 = falta el permiso, 5 = no se pudo consultar, 6 = un control ajeno). Mientras ese
# cambio no este en la rama, GUION=<ruta> apunta a la version que lo trae.
# Uso: despliegue/host/pruebas/probar_duenio_del_esquema.sh   (necesita docker; IMAGEN_PG cambia la imagen)
set -uo pipefail

RAIZ=$(cd "$(dirname "$0")/../../.." && pwd)
IMAGEN=${IMAGEN_PG:-mirror.gcr.io/library/postgres:16}
GUION=${GUION:-$RAIZ/despliegue/aplicar-esquema.sh}
C="prueba-duenio-$$"
FALLAS=0
trap 'docker rm -f "$C" >/dev/null 2>&1' EXIT

docker run -d --name "$C" -e POSTGRES_HOST_AUTH_METHOD=trust \
  -v "$RAIZ/sql:/sql:ro" -v "$GUION:/aplicar-esquema.sh:ro" "$IMAGEN" >/dev/null || exit 1
for _ in $(seq 1 60); do docker exec "$C" pg_isready -q -h 127.0.0.1 -U postgres && break; sleep 1; done

como_super() { docker exec "$C" psql -X -h 127.0.0.1 -U postgres -v ON_ERROR_STOP=1 -qtA -d "$1" -c "$2"; }
aplicar() {
  docker exec -e PGHOST=127.0.0.1 -e PGUSER="$1" -e PGDATABASE="$2" "$C" bash /aplicar-esquema.sh 2>&1
}
comprobar() {
  if [ "$2" = "$3" ]; then echo "  OK    $1"; else echo "  FALLA $1: esperaba «$2», hay «$3»"; FALLAS=$((FALLAS + 1)); fi
}
ESQUEMAS="select count(*) from pg_namespace where nspname !~ '^pg_' and nspname not in ('information_schema','public')"
CONTROLES="select count(*) from pg_proc p join pg_roles r on r.oid = p.proowner where p.proname in ('fn_seg_asignacion_sin_conflicto','fn_seg_permiso_de_rol_sin_conflicto') and r.rolname = 'duenio_ve'"

como_super postgres "CREATE ROLE duenio_comun LOGIN CREATEDB CREATEROLE NOBYPASSRLS"
como_super postgres "CREATE ROLE duenio_ve LOGIN CREATEDB CREATEROLE BYPASSRLS"
como_super postgres "CREATE DATABASE una OWNER duenio_comun"
como_super postgres "CREATE DATABASE dos OWNER duenio_ve"

echo "1. dueno sin BYPASSRLS"
salida=$(aplicar duenio_comun una); codigo=$?
comprobar "sale con 4" 4 "$codigo"
comprobar "dice que falta" 1 "$(grep -c 'le falta BYPASSRLS' <<<"$salida")"
comprobar "no llega a aplicar" 0 "$(grep -c 'aplicando sql/aplicar.sql' <<<"$salida")"
comprobar "la base queda sin tocar" 0 "$(como_super una "$ESQUEMAS")"

echo "2. dueno con BYPASSRLS, sin ser superusuario"
salida=$(aplicar duenio_ve dos); codigo=$?
comprobar "aplica entero" 0 "$codigo"
[ "$codigo" = 0 ] || tail -5 <<<"$salida"
comprobar "los dos controles son suyos" 2 "$(como_super dos "$CONTROLES")"

echo "3. un control que quedo con otro dueno"
como_super dos "GRANT USAGE, CREATE ON SCHEMA identidad TO duenio_comun; ALTER FUNCTION identidad.fn_seg_asignacion_sin_conflicto() OWNER TO duenio_comun"
salida=$(aplicar duenio_ve dos); codigo=$?
comprobar "sale con 6" 6 "$codigo"
comprobar "nombra al dueno" 1 "$(grep -c 'ALTER ROLE duenio_comun BYPASSRLS' <<<"$salida")"

echo "4. una base que no existe"
salida=$(aplicar duenio_ve ninguna); codigo=$?
comprobar "sale con 5" 5 "$codigo"
comprobar "no lo confunde con el permiso" 0 "$(grep -c 'le falta BYPASSRLS' <<<"$salida")"

echo "fallas: $FALLAS"
[ "$FALLAS" -eq 0 ]
