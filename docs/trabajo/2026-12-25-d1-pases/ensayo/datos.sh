#!/usr/bin/env bash
# Ensayo de DATOS del pase, en un PostgreSQL 16 descartable. Repetible con cualquier par de commits.
#   bash datos.sh <commit-de-test> <commit-de-dev> <carpeta-de-salida>
# Base de <commit-de-test> con semillas minimas y de desarrollo (sinteticas) -> respaldo -> restauracion comparada ->
# trabajo de esquema de <commit-de-dev> dos veces -> perdida, deriva y semillas -> vuelta atras del respaldo.
set -euo pipefail
ANTES=$1; DESPUES=$2; SAL=$3; C=${D1_CONTENEDOR:-d1-datos-$$}
# Todo en memoria: el contenedor es --rm, con la base y /tmp en tmpfs, y las fuentes en /dev/shm. No borra nada del disco.
mkdir -p "$SAL"; T=$(mktemp -d /dev/shm/d1-datos.XXXX); chmod 755 "$T"; trap 'docker stop "$C" >/dev/null 2>&1 || true' EXIT
RAIZ=$(git rev-parse --show-toplevel)
for v in antes:$ANTES despues:$DESPUES; do
  mkdir "$T/${v%%:*}"; git -C "$RAIZ" archive "${v#*:}" sql despliegue/aplicar-esquema.sh | tar -x -C "$T/${v%%:*}"
done
cp -r "$(dirname "$0")" "$T/ensayo"; chmod -R a+rX "$T"
docker run -d --rm --name "$C" --tmpfs /var/lib/postgresql/data --tmpfs /tmp:mode=1777 -v "$T:/t:ro" -e POSTGRES_USER=pasanaku -e POSTGRES_PASSWORD=ensayo -e POSTGRES_DB=pasanaku \
  -e POSTGRES_INITDB_ARGS='--encoding=UTF8 --locale=C' postgres:16 -c fsync=off -c max_connections=100 >/dev/null
until docker exec "$C" psql -h 127.0.0.1 -U pasanaku -tAc 'select 1' >/dev/null 2>&1; do sleep 1; done
docker exec "$C" ln -s /t/antes /antes; docker exec "$C" ln -s /t/despues /despues; docker exec "$C" ln -s /t/ensayo /ensayo
en() { docker exec -i -e PGUSER=pasanaku -e PGPASSWORD=ensayo "$C" "$@"; }
q() { local b=$1; shift; en psql -v ON_ERROR_STOP=1 -qtA -d "$b" "$@"; }
esquema() { en bash -c "ln -sfn /$1/sql /sql && PGHOST=127.0.0.1 PGDATABASE=$2 ROLES_CLAVE=ensayo bash /$1/despliegue/aplicar-esquema.sh"; }
huella() { q "$1" -f /ensayo/huella.sql | sort > "$SAL/$2"; }
paso() { echo "[$(date -u +%T)] $*"; }

paso "1. base de $ANTES: esquema, semillas minimas y de desarrollo"
esquema antes pasanaku > "$SAL/1-esquema-antes.txt" 2>&1
q pasanaku -c "ALTER DATABASE pasanaku SET app.entorno='dev'"
en sh -c 'cd /antes/sql && psql -v ON_ERROR_STOP=1 -q -d pasanaku -f 61_dev/sembrar_dev.sql' > "$SAL/1-semillas-dev.txt" 2>&1
q pasanaku -c "ALTER DATABASE pasanaku RESET app.entorno"
q pasanaku -c "create table public.d1_columnas as select table_schema s, table_name t, array_agg(column_name::text order by ordinal_position) c from information_schema.columns join information_schema.tables using (table_schema, table_name) where table_type='BASE TABLE' and table_schema !~ '^(pg_|information_schema)' group by 1,2"
huella pasanaku 1-huella-antes.txt
paso "   tablas: $(wc -l < "$SAL/1-huella-antes.txt"); filas: $(awk -F'|' '{s+=$2} END {print s}' "$SAL/1-huella-antes.txt")"

paso "2. respaldo y restauracion probada"
t0=$(date +%s%N); en pg_dump -Fc -d pasanaku -f /tmp/r.dump; t1=$(date +%s%N)
en createdb -T template0 restaurada; en pg_restore -d restaurada --exit-on-error /tmp/r.dump; t2=$(date +%s%N)
huella restaurada 2-huella-restaurada.txt
paso "   respaldo $(( (t1-t0)/1000000 )) ms, restauracion $(( (t2-t1)/1000000 )) ms; tablas distintas: $(diff "$SAL/1-huella-antes.txt" "$SAL/2-huella-restaurada.txt" | grep -c '^[<>]' || true)"

paso "3. trabajo de esquema de $DESPUES, primera pasada"
t0=$(date +%s%N); esquema despues pasanaku > "$SAL/3-esquema-despues.txt" 2>&1; t1=$(date +%s%N)
huella pasanaku 3-huella-despues.txt
paso "   $(( (t1-t0)/1000000 )) ms; $(tail -1 "$SAL/3-esquema-despues.txt")"
q pasanaku -f /ensayo/columnas-perdidas.sql > "$SAL/3-columnas-perdidas.txt"
join -t'|' -a1 -e AUSENTE -o 0,1.2,2.2,1.3,2.3 "$SAL/1-huella-antes.txt" "$SAL/3-huella-despues.txt" \
  | awk -F'|' '$3=="AUSENTE"||$3<$2 {print "PIERDE FILAS " $0; next} $2==$3&&$4!=$5 {print "MISMAS FILAS, CAMBIA CONTENIDO " $1; next} $3>$2 {print "GANA FILAS " $1 " " $2 " -> " $3}' > "$SAL/3-cambios-en-datos.txt"
paso "   pierden filas: $(grep -c '^PIERDE' "$SAL/3-cambios-en-datos.txt" || true); cambian contenido: $(grep -c '^MISMAS' "$SAL/3-cambios-en-datos.txt" || true); ganan filas: $(grep -c '^GANA' "$SAL/3-cambios-en-datos.txt" || true); columnas borradas: $(grep -c . "$SAL/3-columnas-perdidas.txt" || true)"

paso "4. segunda pasada del mismo trabajo (esquema y semillas)"
esquema despues pasanaku > "$SAL/4-esquema-segunda.txt" 2>&1; huella pasanaku 4-huella-segunda.txt
paso "   tablas que cambian en la segunda: $(diff "$SAL/3-huella-despues.txt" "$SAL/4-huella-segunda.txt" | grep -c '^[<>]' || true)"

paso "5. deriva contra una base limpia de $DESPUES"
en createdb -T template0 limpia; esquema despues limpia > "$SAL/5-esquema-limpia.txt" 2>&1
q pasanaku -c 'drop table public.d1_columnas'
for b in pasanaku limpia; do q $b -f /ensayo/catalogo.sql | sort > "$SAL/5-catalogo-$b.txt"; done
diff "$SAL/5-catalogo-limpia.txt" "$SAL/5-catalogo-pasanaku.txt" > "$SAL/5-deriva.txt" || true
paso "   objetos: $(wc -l < "$SAL/5-catalogo-limpia.txt"); lineas de deriva: $(grep -c '^[<>]' "$SAL/5-deriva.txt" || true)"
rm "$SAL"/5-catalogo-*.txt

paso "6. asientos: debe y haber tras el pase"
q pasanaku -F' | ' -f /ensayo/cuadre.sql | tee "$SAL/6-cuadre.txt"

paso "7. vuelta atras: respaldo restaurado, cambio de nombre y esquema de $ANTES encima"
t0=$(date +%s%N); en createdb -T template0 vuelta; en pg_restore -d vuelta --exit-on-error /tmp/r.dump
en psql -q -d postgres -c 'ALTER DATABASE pasanaku RENAME TO pasanaku_pase' -c 'ALTER DATABASE vuelta RENAME TO pasanaku'; t1=$(date +%s%N)
esquema antes pasanaku > "$SAL/7-esquema-vuelta.txt" 2>&1; huella pasanaku 7-huella-vuelta.txt
paso "   $(( (t1-t0)/1000000 )) ms; tablas distintas contra el punto de partida: $(diff "$SAL/1-huella-antes.txt" "$SAL/7-huella-vuelta.txt" | grep -c '^[<>]' || true)"
paso "fin"
