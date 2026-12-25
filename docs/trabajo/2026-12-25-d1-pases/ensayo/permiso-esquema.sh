#!/usr/bin/env bash
# permiso-esquema.sh <scratch con w-viejo y w-landing> <superusuario> : necesita un postgres:16 descartable llamado d1dueno
# base con el esquema viejo (el de test), dueno comun; se aplica el nuevo sin y con BYPASSRLS
set -u; S=$1; U=$2; C=d1dueno
x() { docker exec $C psql -U $U -d "$1" -X -tA -v ON_ERROR_STOP=1 -c "$2"; }
docker exec $C sh -c 'rm -rf /viejo /nuevo; mkdir /viejo /nuevo'
docker cp -q $S/w-viejo/sql $C:/viejo/sql; docker cp -q $S/w-landing/sql $C:/nuevo/sql; docker cp -q $S/w-landing/despliegue/aplicar-esquema.sh $C:/nuevo/a.sh; docker cp -q $S/w-viejo/despliegue/aplicar-esquema.sh $C:/viejo/a.sh
B=pase41b; x postgres "select 1 from pg_roles where rolname='dueno41'" | grep -q 1 || x postgres "create role dueno41 login createdb createrole bypassrls password 'sintetica'"
x postgres "alter role dueno41 bypassrls" >/dev/null; x postgres "create database $B owner dueno41"
corre() { docker exec -e PGHOST=127.0.0.1 -e PGUSER=dueno41 -e PGPASSWORD=sintetica -e PGDATABASE=$B $C sh -c "rm -rf /sql; ln -s /$1/sql /sql; cd /sql; bash /$1/a.sh" 2>&1 | grep -E 'esquema:|ERROR' | grep -v '  +' | tail -7; }
huella() { x $B "select md5(string_agg(t,'|' order by t)) from (select c.oid||c.relname||coalesce(c.relacl::text,'')||c.xmin::text t from pg_class c where relnamespace::regnamespace::text !~ '^pg_|information' union all select oid||xmin::text from pg_constraint) y"; }
echo "== base vieja"; corre viejo
x postgres "alter role dueno41 nobypassrls"; H=$(huella)
echo "== nuevo SIN BYPASSRLS"; corre nuevo; [ "$H" = "$(huella)" ] && echo "catalogo: SIN CAMBIOS" || echo "catalogo: CAMBIO"
x postgres "alter role dueno41 bypassrls"
echo "== nuevo CON BYPASSRLS"; corre nuevo; [ "$H" = "$(huella)" ] && echo "catalogo: sin cambios" || echo "catalogo: actualizado"
