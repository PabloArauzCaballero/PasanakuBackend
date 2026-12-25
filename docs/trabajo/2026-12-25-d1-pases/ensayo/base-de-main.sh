#!/usr/bin/env bash
# base-de-main.sh <carpeta con sql/ de main> <imagen de esquema> : actualiza una base de main con datos de desarrollo, dos veces.
# Exige: termina bien, no se pierden filas y no falta ninguna restriccion, indice, columna, disparador, politica ni funcion.
set -eu; N=d1main-$$; RED=${RED:-d1-ensayos}; docker network inspect $RED >/dev/null 2>&1 || docker network create --subnet 10.213.7.0/24 $RED >/dev/null
docker run -d --name $N --network $RED --tmpfs /var/lib/postgresql/data -v "$1/sql:/sql:ro" -e POSTGRES_USER=pasanaku -e POSTGRES_PASSWORD=sintetica -e POSTGRES_DB=vieja postgres:16 >/dev/null
trap 'docker stop -t 1 $N >/dev/null' EXIT
until docker exec $N psql -h 127.0.0.1 -U pasanaku -d vieja -tAc 'select 1' >/dev/null 2>&1; do sleep 1; done
f() { docker exec -w /sql $N psql -U pasanaku -d vieja -X -q -v ON_ERROR_STOP=1 -f "$1" >/tmp/$N.log 2>&1 || { grep ERROR /tmp/$N.log | head -3; exit 1; }; }
q() { docker exec -i $N psql -U pasanaku -d "$1" -X -tA -v ON_ERROR_STOP=1; }
echo "alter database vieja set app.entorno='dev'" | q vieja >/dev/null
f /sql/aplicar.sql; f /sql/60_semillas/sembrar.sql; f /sql/61_dev/sembrar_dev.sql
# Freno A PROPOSITO (F2.L4.M01): un retiro EN_REVISION espera una segunda firma que ya no existe, y lo resuelve una persona. Se resuelve aca.
[ "${DEJAR_EN_REVISION:-}" = 1 ] || echo "set session_replication_role=replica; update nucleo_financiero.orden_retiro set estado='RECHAZADA' where estado='EN_REVISION'" | q vieja >/dev/null
filas() { q vieja <<'E' | sort
select format('select %L||'' ''||count(*) from %I.%I;', schemaname||'.'||tablename, schemaname, tablename) from pg_tables where schemaname not in ('pg_catalog','information_schema') order by 1 \gexec
E
}
filas > /tmp/$N.antes; echo "main con datos: $(awk '{s+=$2} END {print s}' /tmp/$N.antes) filas"
aplicar() { docker run --rm --network $RED -e PGHOST=$N -e PGUSER=pasanaku -e PGPASSWORD=sintetica -e PGDATABASE=$1 -e ROLES_CLAVE=sintetica "$2" > /tmp/$N.log 2>&1 && r=0 || r=$?; echo "$1: salida $r · $(grep -E 'ERROR|CHECK act|CHECK agr|fallo|no cumplen|esquema: listo' /tmp/$N.log | tr '\n' '|')"; [ $r = 0 ]; }
aplicar vieja "$2"; aplicar vieja "$2"; filas > /tmp/$N.despues
echo "tablas con menos filas: $(join /tmp/$N.antes /tmp/$N.despues | awk '$3<$2' | tr '\n' ' ')"
echo 'create database nueva' | q postgres >/dev/null; aplicar nueva "$2"
piezas() { q "$1" <<'E' | sort
with e as (select oid, nspname from pg_namespace where nspname !~ '^pg_' and nspname not in ('information_schema','public'))
select 'columna '||nspname||'.'||relname||'.'||attname||' '||format_type(atttypid,atttypmod)||case when attnotnull then ' obligatoria' else '' end from pg_attribute a join pg_class c on c.oid=attrelid join e on e.oid=relnamespace where relkind in ('r','p') and not relispartition and attnum>0 and not attisdropped
union all select 'restriccion '||nspname||'.'||relname||'.'||conname from pg_constraint k join pg_class c on c.oid=conrelid join e on e.oid=relnamespace where not relispartition
union all select 'indice '||nspname||'.'||relname from pg_class c join e on e.oid=relnamespace where relkind in ('i','I') and not relispartition
union all select 'disparador '||nspname||'.'||relname||'.'||tgname from pg_trigger t join pg_class c on c.oid=tgrelid join e on e.oid=relnamespace where not tgisinternal and not relispartition
union all select 'politica '||nspname||'.'||relname||'.'||polname from pg_policy p join pg_class c on c.oid=polrelid join e on e.oid=relnamespace
union all select 'funcion '||nspname||'.'||proname||'('||pg_get_function_identity_arguments(p.oid)||')' from pg_proc p join e on e.oid=pronamespace;
E
}
piezas nueva > /tmp/$N.n; piezas vieja > /tmp/$N.v; echo "piezas esperadas: $(wc -l < /tmp/$N.n); faltan:"; comm -23 /tmp/$N.n /tmp/$N.v
