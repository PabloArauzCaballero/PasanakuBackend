#!/usr/bin/env bash
# Prueba el reintento ante «deadlock detected» con el `construir` y el `aplicar_esquema` REALES de reconstruir-si-cambio.sh, un
# PostgreSQL 16 y el esquema de verdad. El choque es real: otra sesion toma las tablas en el orden contrario, como un servicio
# viejo que sigue consultando. Ningun doble en la base.
#
#   docker build -f despliegue/Dockerfile.esquema -t aportaya/esquema:test .
#   despliegue/host/pruebas/probar_choque_del_esquema.sh
#
# Crea y borra la red aportaya-interna y un contenedor esquema-*: NUNCA correr en un host con AportaYa de verdad.
set -uo pipefail
GUION=$(cd "$(dirname "$0")/.." && pwd)/reconstruir-si-cambio.sh
docker ps -a --format '{{.Names}}' | grep -qE '^(esquema|identidad|gateway)-' && { echo "este host tiene contenedores de AportaYa: no se corre"; exit 2; }
docker network inspect aportaya-interna >/dev/null 2>&1 && { echo "ya existe la red aportaya-interna: no se corre"; exit 2; }
docker image inspect aportaya/esquema:test >/dev/null || exit 2
T=$(mktemp -d) PG=choque-pg-$$ JOB=esquema-choque-$$ FALLOS=0
limpiar() { docker rm -fv "$PG" "$JOB" >/dev/null 2>&1; docker network rm aportaya-interna >/dev/null 2>&1; rm -rf "$T"; }
trap limpiar EXIT
docker network create aportaya-interna >/dev/null
docker run -d --name "$PG" --network aportaya-interna -e POSTGRES_USER=pasanaku -e POSTGRES_PASSWORD=sintetica -e POSTGRES_DB=pasanaku \
  -e POSTGRES_INITDB_ARGS='--encoding=UTF8 --locale=C' postgres:16 -c fsync=off >/dev/null
trabajo() { docker rm -f "$JOB" >/dev/null 2>&1; docker create --name "$JOB" -e PGHOST="$PG" -e PGUSER=pasanaku -e PGPASSWORD="$1" \
  -e PGDATABASE=pasanaku -e ROLES_CLAVE=sintetica alpine:3.20 >/dev/null; }
q() { docker exec -i "$PG" psql -h 127.0.0.1 -U pasanaku -d pasanaku -v ON_ERROR_STOP=1 -qtA "$@"; }
until q -c 'select 1' >/dev/null 2>&1; do sleep 1; done

export APORTAYA_ESPERA_CONSTRUCCION=1
REG=$T/registro
marca() { echo "[$(date -u +%T)] $*" >> "$REG"; }
eval "$(sed -n '/^FALLAS=0$/,/^}$/p; /^aplicar_esquema() {$/,/^}$/p' "$GUION")"
declare -F construir aplicar_esquema >/dev/null || { echo "no encontre las funciones en $GUION"; exit 1; }

caso() { echo; echo "=== $1"; : > "$REG"; FALLAS=0 FALLIDAS="" NO_PASAJERAS=0; }
exigir() { local que=$1; shift; if "$@"; then echo "  bien  $que"; else echo "  MAL   $que"; FALLOS=$((FALLOS + 1)); fi; }
veces() { grep -cE -- "$1" "$REG" || true; }

# Toma una tabla, espera a que el cambio de esquema la quiera y le pide una de las que el ya tiene: el ciclo queda cerrado antes
# de que PostgreSQL lo busque (1 s), y el que pierde es el esquema, porque esta sesion espera mucho mas.
chocar() { # cuantas veces
  local n
  for n in $(seq "$1"); do
    q >/dev/null 2>&1 <<'SQL'
SET deadlock_timeout = '10min';
DO $$
DECLARE otro int; suya regclass;
BEGIN
  LOCK TABLE nucleo_financiero.orden_recarga IN ACCESS SHARE MODE;
  LOOP
    SELECT pid INTO otro FROM pg_locks WHERE relation = 'nucleo_financiero.orden_recarga'::regclass AND NOT granted
       AND mode = 'AccessExclusiveLock';
    EXIT WHEN otro IS NOT NULL;
    PERFORM pg_sleep(0.02);
  END LOOP;
  SELECT l.relation::regclass INTO suya FROM pg_locks l JOIN pg_class c ON c.oid = l.relation
   WHERE l.pid = otro AND l.granted AND l.mode = 'AccessExclusiveLock' AND c.relkind = 'r' LIMIT 1;
  EXECUTE format('LOCK TABLE %s IN ACCESS SHARE MODE', suya);
END $$;
SQL
  done
}

soltar() { # corta a la otra sesion si quedo esperando a un esquema que ya no viene
  kill "$1" 2>/dev/null; q -c "SELECT count(pg_terminate_backend(pid)) FROM pg_stat_activity WHERE query LIKE '%orden_recarga%' AND pid <> pg_backend_pid()" >/dev/null 2>&1
  wait "$1" 2>/dev/null
}

caso "sin choque: entra a la primera"
trabajo sintetica
construir aplicar_esquema; R=$?
exigir "entro" test "$R" = 0
exigir "un solo intento" test "$(veces '\] construyendo aplicar_esquema')" = 1

caso "un choque: se anota, se espera y entra al segundo intento"
chocar 1 & SESION=$!
construir aplicar_esquema; R=$?
soltar "$SESION"
exigir "el choque fue de verdad" test "$(veces 'ERROR: +deadlock detected')" = 1
exigir "la base quedo como estaba" test "$(veces 'FRENADO, la base quedo como estaba')" = 1
exigir "entro" test "$R" = 0
exigir "dos intentos" test "$(veces '\] construyendo aplicar_esquema')" = 2
exigir "dejo dicho que espero y reintento" test "$(veces 'fallo pasajero en aplicar_esquema: espero')" = 1
exigir "no cuenta como falla" test "$FALLAS" = 0

caso "choca siempre: a los tres intentos frena"
chocar 3 & SESION=$!
construir aplicar_esquema; R=$?
soltar "$SESION"
exigir "freno" test "$R" = 1
exigir "tres choques de verdad" test "$(veces 'ERROR: +deadlock detected')" = 3
exigir "tres intentos, no mas" test "$(veces '\] construyendo aplicar_esquema')" = 3
exigir "cuenta como una falla" test "$FALLAS" = 1

caso "otro error del esquema: frena a la primera, como siempre"
trabajo otra-clave
construir aplicar_esquema; R=$?
exigir "freno" test "$R" = 1
exigir "un solo intento" test "$(veces '\] construyendo aplicar_esquema')" = 1
exigir "no pasajera" test "$NO_PASAJERAS" = 1

caso "el mismo texto fuera del esquema no se reintenta"
otra_construccion() { echo 'ERROR:  deadlock detected'; return 1; }
construir otra_construccion; R=$?
exigir "freno a la primera" test "$R/$(veces '\] construyendo otra_construccion')" = 1/1

echo; echo "fallos: $FALLOS"; exit $((FALLOS > 0))
