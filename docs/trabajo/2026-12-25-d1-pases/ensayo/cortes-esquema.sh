#!/usr/bin/env bash
# El trabajo de esquema cortado a la mitad y vuelto a correr, en un PostgreSQL 16 descartable.
#   bash cortes-esquema.sh <commit-de-test> <commit-del-pase> <carpeta-de-salida>
# Para cada punto de corte: base de <commit-de-test> con datos sinteticos -> trabajo de <pase> cortado ahi (se matan sus
# procesos y sus conexiones) -> otra vez entero -> tiene que terminar «listo», sin filas perdidas y sin deriva contra una base limpia.
set -euo pipefail
ANTES=$1; DESPUES=$2; SAL=$3; C=cortes-esquema-$$
mkdir -p "$SAL"; T=$(mktemp -d /dev/shm/cortes.XXXX); chmod 755 "$T"; trap 'docker rm -f "$C" >/dev/null 2>&1 || true; rm -rf "$T"' EXIT
RAIZ=$(git rev-parse --show-toplevel)
for v in antes:$ANTES despues:$DESPUES; do mkdir "$T/${v%%:*}"; git -C "$RAIZ" archive "${v#*:}" sql despliegue/aplicar-esquema.sh | tar -x -C "$T/${v%%:*}"; done
cp -r "$(dirname "$0")" "$T/ensayo"; chmod -R a+rX "$T"
docker run -d --init --name "$C" --tmpfs /var/lib/postgresql/data --tmpfs /tmp:mode=1777 -v "$T:/t:ro" -e POSTGRES_USER=pasanaku -e POSTGRES_PASSWORD=ensayo -e POSTGRES_DB=pasanaku \
  -e POSTGRES_INITDB_ARGS='--encoding=UTF8 --locale=C' postgres:16 -c fsync=off >/dev/null
until docker exec "$C" psql -h 127.0.0.1 -U pasanaku -tAc 'select 1' >/dev/null 2>&1; do sleep 1; done
for d in antes despues ensayo; do docker exec "$C" ln -s /t/$d /$d; done
en() { docker exec -i -e PGUSER=pasanaku -e PGPASSWORD=ensayo "$C" "$@"; }
q() { local b=$1; shift; en psql -v ON_ERROR_STOP=1 -qtA -d "$b" "$@"; }
esquema() { en bash -c "ln -sfn /$1/sql /sql && PGHOST=127.0.0.1 PGDATABASE=$2 ROLES_CLAVE=ensayo bash /$1/despliegue/aplicar-esquema.sh"; }
huella() { q "$1" -f /ensayo/huella.sql | sort; }
catalogo() { q "$1" -f /ensayo/catalogo.sql | grep -v d1_columnas | sort; }
esquema antes pasanaku > "$SAL/antes.txt" 2>&1
q pasanaku -c "ALTER DATABASE pasanaku SET app.entorno='dev'"; en sh -c 'cd /antes/sql && psql -v ON_ERROR_STOP=1 -q -d pasanaku -f 61_dev/sembrar_dev.sql' > /dev/null 2>&1; q pasanaku -c "ALTER DATABASE pasanaku RESET app.entorno"
q pasanaku -c "create table public.d1_columnas as select table_schema s, table_name t, array_agg(column_name::text order by ordinal_position) c from information_schema.columns join information_schema.tables using (table_schema, table_name) where table_type='BASE TABLE' and table_schema !~ '^(pg_|information_schema)' group by 1,2" # lo que huella.sql compara
q postgres -c 'create database partida template pasanaku'
en createdb -T template0 limpia; esquema despues limpia > "$SAL/limpia.txt" 2>&1; catalogo limpia > "$T.catalogo"
huella partida > "$T.huella"
cortar() { # nombre · texto del registro que marca el punto · segundos despues
  local nombre=$1 marca=$2 espera=$3 r=$SAL/$1-cortado.txt p estado
  q postgres -c 'drop database pasanaku with (force)' -c 'create database pasanaku template partida'; q postgres -c 'drop database if exists pasanaku_ref with (force)'
  esquema despues pasanaku > "$r" 2>&1 & p=$!
  for _ in $(seq 600); do grep -q "$marca" "$r" && break; kill -0 $p 2>/dev/null || break; sleep 0.1; done; sleep "$espera"
  if kill -0 $p 2>/dev/null; then estado=cortado; else estado="YA HABIA TERMINADO"; fi
  docker exec "$C" bash -c 'for d in /proc/[0-9]*; do a=$(tr "\0" " " 2>/dev/null < $d/cmdline) || continue; case $a in psql\ * | */psql\ * | "bash /despues/despliegue/aplicar-esquema.sh "*) kill -9 ${d#/proc/} 2>/dev/null ;; esac; done; true'
  q postgres -c "select count(pg_terminate_backend(pid)) from pg_stat_activity where datname like 'pasanaku%' and pid <> pg_backend_pid()" > /dev/null; wait $p 2>/dev/null || true
  local tablas; tablas=$(q pasanaku -c "select count(*) from pg_tables where schemaname not in ('pg_catalog','information_schema')")
  local invalidos; invalidos=$(q pasanaku -c 'select count(*) from pg_index where not indisvalid')
  if esquema despues pasanaku > "$SAL/$nombre-repetido.txt" 2>&1; then r="listo"; else r="FALLA"; fi
  local pierde; pierde=$(join -t'|' -a1 -e AUSENTE -o 0,1.2,2.2 "$T.huella" <(huella pasanaku) | awk -F'|' '$3=="AUSENTE"||$3<$2' | wc -l)
  local deriva; deriva=$(diff "$T.catalogo" <(catalogo pasanaku) | grep -c '^[<>]' || true)
  echo "$nombre: $estado; al cortar $tablas tablas, $invalidos indices a medias; al repetir: $r; tablas que pierden filas: $pierde; deriva: $deriva; indices invalidos: $(q pasanaku -c 'select count(*) from pg_index where not indisvalid')"
}
cortar comparando 'esperando a' 2
cortar indices 'indices en linea' 0.3
cortar transaccion-al-empezar 'aplicando sql/aplicar.sql' 0.5
cortar transaccion-avanzada 'aplicando sql/aplicar.sql' 5
cortar semillas 'catalogos minimos' 0.5
rm -f "$T.catalogo" "$T.huella"
