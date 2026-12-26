#!/usr/bin/env bash
# Corre el bloque «volver» de la guia, tal cual, contra un PostgreSQL descartable. Uso: probar-volver.sh <bloque> <juicios>
B=$1; J=$2; R=/opt/aportaya; [ -e $R ] && { echo "$R ya existe"; exit 1; }
trap 'docker rm -f aportaya-postgres aportaya-pgbouncer >/dev/null 2>&1; rm -rf /opt/aportaya' EXIT
mkdir -p $R/respaldos $R/repo/servicios/aportes; systemctl() { :; }; . $J
docker run -d --name aportaya-postgres --tmpfs /var/lib/postgresql/data -e POSTGRES_PASSWORD=x -e POSTGRES_USER=admin postgres:16 >/dev/null
docker run -d --name aportaya-pgbouncer --entrypoint sleep postgres:16 1000 >/dev/null
PG=aportaya-postgres; ADMIN=admin; until docker exec $PG psql -h 127.0.0.1 -U admin -c 'select 1' >/dev/null 2>&1; do sleep 1; done
P() { docker exec -i $PG psql -U admin -qtA "$@"; }
for caso in sano cortado ausente; do
  for b in $(P -d postgres -c "select datname from pg_database where datname like 'pasanaku%'"); do docker exec $PG dropdb -U admin "$b"; done; P -d postgres -c 'create database pasanaku' >/dev/null
  P -d pasanaku -c 'create table pago as select g id, md5(g::text) d from generate_series(1,20000) g; create table libro as select g id, md5(g::text) d from generate_series(1,20000) g' 
  D=$R/respaldos/x.dump; docker exec $PG pg_dump -U admin -Fc pasanaku > $D; echo "$D viejo" > $R/respaldos/pase-en-curso.txt
  P -d pasanaku -c 'insert into pago values (0,0)'
  [ $caso = cortado ] && truncate -s $(($(stat -c %s $D) * 6 / 10)) $D; [ $caso = ausente ] && rm $D
  (. $B) > $R/salida.txt 2>&1 < /dev/null
  echo "== respaldo $caso -> $(j_vuelta $R/salida.txt)"; grep -iE 'error|No such' $R/salida.txt | head -3 | cut -c1-150
  echo "   bases: $(P -d postgres -c "select string_agg(datname, ' ' order by datname) from pg_database where datname like 'pasanaku%'")"
  echo "   pasanaku queda con: pago=$(P -d pasanaku -c 'select count(*) from pago' 2>&1 | head -1 | cut -c1-60) libro=$(P -d pasanaku -c 'select count(*) from libro' 2>&1 | head -1 | cut -c1-60)"
done
