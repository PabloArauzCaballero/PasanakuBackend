#!/usr/bin/env bash
# Aplica el esquema NUEVO sobre una COPIA de la base, antes del corte. La base viva solo se lee (pg_dump).
#
#   ensayar-en-copia.sh <contenedor de PostgreSQL> <base> <carpeta del codigo nuevo>
#
# Prueba con los datos reales todas las restricciones que el codigo nuevo agrega, y de paso que el respaldo restaura y cuanto
# tarda. Sale 0 y dice SEGUIR, o sale distinto de 0 y dice PARAR con la restriccion y CUANTAS filas no la cumplen.
#
# La copia va en un PostgreSQL TEMPORAL y no en otra base del mismo: el esquema hace ALTER ROLE ... SET search_path, y los
# roles son de todo el servidor de base; ensayar ahi cambiaria a los servicios que estan corriendo. No publica puertos, no usa
# la red de los servicios y su volumen se borra con el, tambien si algo falla. No imprime filas ni valores.
# Lo unico que no puede limpiar es que lo maten con kill -9 o se apague el servidor: queda la copia, con datos reales. Por eso
# lo primero que hace es buscar una y, si la hay, no sigue hasta que se borre con la orden que muestra.
set -uo pipefail
[ $# = 3 ] || { sed -n '2,5p' "$0"; exit 2; }
PG=$1 BASE=$2 CODIGO=$3
N=ensayo-esquema-$$ IMAGEN=aportaya/esquema:ensayo-$$
T=$(mktemp -d); chmod 700 "$T"
limpiar() {
  docker rm -f -v "$N" >/dev/null 2>&1
  docker network rm "$N" >/dev/null 2>&1
  docker rmi "$IMAGEN" >/dev/null 2>&1
  rm -rf "$T"
}
trap limpiar EXIT
trap 'exit 130' INT TERM
parar() { echo "PARAR: $*"; exit 1; }
tardo() { echo "  $1: $(($(date +%s) - $2)) s"; }

VIEJAS=$(docker ps -aq --filter 'name=^ensayo-esquema-') || parar "Docker no responde"
[ -z "$VIEJAS" ] || parar "hay una copia con datos reales de un ensayo que no termino. Si no hay otro corriendo, borrarla con: docker rm -f -v $(echo $VIEJAS)"

ADMIN=$(docker exec "$PG" printenv POSTGRES_USER) || parar "no encuentro el contenedor $PG"
vivo() { docker exec "$PG" psql -U "$ADMIN" -d "$BASE" -X -tAc "$1"; }
copia() { docker exec -i "$N" psql -U "$ADMIN" -d "$1" -X -tA -v ON_ERROR_STOP=1; }

# Hace falta lugar para la copia y sus indices, y que al servidor le siga sobrando.
PESO=$(vivo "select pg_database_size(current_database()) / 1048576") || parar "no pude leer la base $BASE"
LIBRE=$(df -Pm "$(docker info -f '{{.DockerRootDir}}')" | awk 'NR == 2 {print $4}')
NECESITA=$((PESO * 3 + ${APORTAYA_RESERVA_MB:-5120}))
echo "base: ${PESO} MB · libres: ${LIBRE} MB · hacen falta: ${NECESITA} MB"
[ "$LIBRE" -ge "$NECESITA" ] || parar "no hay lugar en disco para la copia"

docker build -q -f "$CODIGO/despliegue/Dockerfile.esquema" -t "$IMAGEN" "$CODIGO" >/dev/null || parar "no se pudo construir el esquema nuevo"
docker network create --internal "$N" >/dev/null || parar "no se pudo crear la red del ensayo"
CLAVE=$(head -c 24 /dev/urandom | od -An -tx1 | tr -d ' \n')
(umask 077; printf 'POSTGRES_USER=%s\nPOSTGRES_PASSWORD=%s\nPOSTGRES_DB=postgres\n' "$ADMIN" "$CLAVE" > "$T/pg.env"
  printf 'PGHOST=%s\nPGUSER=%s\nPGPASSWORD=%s\nPGDATABASE=copia\n' "$N" "$ADMIN" "$CLAVE" > "$T/esquema.env")
docker run -d --name "$N" --network "$N" --env-file "$T/pg.env" "$(docker inspect -f '{{.Config.Image}}' "$PG")" >/dev/null || parar "no arranco el PostgreSQL temporal"
for i in $(seq 1 60); do
  docker exec "$N" psql -h 127.0.0.1 -U "$ADMIN" -d postgres -tAc 'select 1' >/dev/null 2>&1 && break
  [ "$i" = 60 ] && parar "el PostgreSQL temporal no respondio"
  sleep 1
done

echo "restaurando la copia"
D=$(date +%s)
# Sin claves: los roles hacen falta para los permisos, no para entrar.
docker exec "$PG" pg_dumpall -U "$ADMIN" --roles-only --no-role-passwords 2>"$T/log" | grep -vE "^CREATE ROLE \"?$ADMIN\"?;" | copia postgres >/dev/null 2>>"$T/log" \
  || parar "no se pudieron copiar los roles"
docker exec "$N" createdb -U "$ADMIN" -T template0 copia || parar "no se pudo crear la copia"
docker exec "$PG" pg_dump -U "$ADMIN" -Fc "$BASE" 2>>"$T/log" | docker exec -i "$N" pg_restore -U "$ADMIN" -d copia --exit-on-error 2>>"$T/log" \
  || parar "el respaldo NO restaura: $(grep -m1 -oE 'error: [^:]*' "$T/log")"
tardo "respaldar y restaurar" "$D"

filas() { copia copia <<'SQL' | LC_ALL=C sort
select format('select %L||'' ''||count(*) from %I.%I;', schemaname||'.'||tablename, schemaname, tablename)
  from pg_tables where schemaname not in ('pg_catalog', 'information_schema') \gexec
SQL
}
filas > "$T/antes" || parar "no pude contar las filas de la copia"
echo "  tablas: $(wc -l < "$T/antes") · filas: $(awk '{s += $2} END {print s + 0}' "$T/antes")"

# Cuantas filas no cumplen cada CHECK y cuantas claves se repiten en cada indice unico del esquema nuevo. Solo numeros.
contar_en_falta() {
  copia postgres <<< 'create database referencia template template0' >/dev/null 2>&1
  docker run --rm --network "$N" --env-file "$T/esquema.env" -e PGDATABASE=referencia "$IMAGEN" >/dev/null 2>&1 || return 0
  copia referencia > "$T/contar.sql" <<'SQL'
SELECT format($f$DO $q$ DECLARE n bigint; BEGIN
  EXECUTE %L INTO n; IF n > 0 THEN RAISE NOTICE 'FALTA %% filas no cumplen %%', n, %L; END IF;
  EXCEPTION WHEN undefined_table OR undefined_column THEN NULL; END $q$;$f$,
  format('SELECT count(*) FROM %I.%I WHERE NOT (%s)', s.nspname, c.relname, regexp_replace(pg_get_constraintdef(k.oid), '^CHECK (.*?)( NO INHERIT)?( NOT VALID)?$', '\1')),
  s.nspname || '.' || c.relname || ' ' || k.conname)
  FROM pg_constraint k JOIN pg_class c ON c.oid = k.conrelid JOIN pg_namespace s ON s.oid = c.relnamespace
 WHERE k.contype = 'c' AND k.convalidated AND k.coninhcount = 0 AND s.nspname NOT IN ('pg_catalog', 'information_schema');
SELECT format($f$DO $q$ DECLARE n bigint; BEGIN
  EXECUTE %L INTO n; IF n > 0 THEN RAISE NOTICE 'FALTA %% claves repetidas en %%', n, %L; END IF;
  EXCEPTION WHEN undefined_table OR undefined_column THEN NULL; END $q$;$f$,
  format('SELECT count(*) FROM (SELECT 1 FROM %I.%I WHERE (%s) AND (%s) GROUP BY %s HAVING count(*) > 1) r', s.nspname, c.relname,
    coalesce(pg_get_expr(i.indpred, i.indrelid), 'true'),
    CASE WHEN i.indnullsnotdistinct THEN 'true' ELSE (SELECT string_agg('(' || pg_get_indexdef(i.indexrelid, p, true) || ') IS NOT NULL', ' AND ') FROM generate_series(1, i.indnkeyatts) p) END,
    (SELECT string_agg(pg_get_indexdef(i.indexrelid, p, true), ', ') FROM generate_series(1, i.indnkeyatts) p)),
  s.nspname || '.' || c.relname || ' ' || x.relname)
  FROM pg_index i JOIN pg_class c ON c.oid = i.indrelid JOIN pg_class x ON x.oid = i.indexrelid JOIN pg_namespace s ON s.oid = c.relnamespace
 WHERE i.indisunique AND NOT i.indisprimary AND NOT c.relispartition AND s.nspname NOT IN ('pg_catalog', 'information_schema', 'pg_toast');
SQL
  copia copia < "$T/contar.sql" 2>&1 | grep -oE 'FALTA .*' | sed 's/^FALTA /  /'
}

echo "aplicando el esquema nuevo"
for vuelta in primera segunda; do
  D=$(date +%s)
  if ! docker run --rm --network "$N" --env-file "$T/esquema.env" "$IMAGEN" > "$T/log" 2>&1; then
    # Solo la linea del error: el DETAIL de PostgreSQL trae valores de la fila.
    grep -oE 'ERROR: .*' "$T/log" | grep -v 'Failing row' | head -3 | sed 's/^/  /'
    grep -E '^esquema: (FRENADO|NO ENTRA)' "$T/log" | sort -u | sed 's/^/  /'
    echo "filas en falta, contadas antes de las correcciones que trae el esquema:"
    contar_en_falta
    parar "el esquema nuevo no entra en esta base (vuelta $vuelta). La base viva no se toco"
  fi
  tardo "$vuelta vuelta" "$D"
  grep -hE '^esquema:   \+ tipo ensanchado' "$T/log" | sed 's/^esquema:   + /  /'
done

filas > "$T/despues" || parar "no pude contar las filas despues"
MENOS=$(LC_ALL=C join "$T/antes" "$T/despues" | awk '$3 < $2 {print "  " $1 ": " $2 " -> " $3}')
[ -z "$MENOS" ] || { echo "tablas con menos filas que antes:"; echo "$MENOS"; }
grep -hE '^esquema: AVISO' "$T/log" | sed 's/^esquema: /  /'
# Una tabla que ya no esta: el codigo la quita a proposito (un contract_*.sql la borra, con SU esquema) o es una perdida.
# Los contract nombran la tabla entera ('garantia.x') o la lista de nombres con un DROP TABLE del esquema ('x' y garantia.%I).
la_quita() { # esquema.tabla
  local f
  for f in "$CODIGO"/sql/15_infra/contract_*.sql; do
    grep -q 'DROP TABLE' "$f" || continue
    grep -qF "'$1'" "$f" && return 0
    grep -qF "'${1#*.}'" "$f" && grep -qE "DROP TABLE (IF EXISTS )?${1%%.*}\.%I" "$f" && return 0
  done
  return 1
}
PERDIDAS=""
while read -r tabla n; do
  [ -n "$tabla" ] || continue
  if la_quita "$tabla"; then
    echo "  se quita a proposito: $tabla ($n filas)"
  else
    PERDIDAS="$PERDIDAS $tabla($n)"
  fi
done < <(LC_ALL=C join -v 1 "$T/antes" "$T/despues" | awk '$2 > 0')
[ -z "$MENOS" ] || parar "hay tablas con menos filas que antes"
[ -z "$PERDIDAS" ] || parar "desaparecen tablas con filas y ningun contract lo declara:$PERDIDAS"
echo "SEGUIR"
