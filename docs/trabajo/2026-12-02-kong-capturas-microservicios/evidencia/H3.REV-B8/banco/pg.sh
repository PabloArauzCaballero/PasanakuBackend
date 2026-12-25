#!/usr/bin/env bash
# REV-B8 §5a: Postgres 16 DESCARTABLE para jOOQ y para grupos real (rol svc_grupos con clave sintetica)
source "$(dirname "$0")/env.sh"
{
echo "# REV-B8 §5a Postgres 16 + sql/aplicar.sql + sembrar.sql — $(date -u +%FT%TZ)"
docker rm -f revb8-pg >/dev/null 2>&1
docker run -d --name revb8-pg -p 127.0.0.1:5433:5432 -e POSTGRES_DB=pasanaku -e POSTGRES_USER=pasanaku -e POSTGRES_PASSWORD=pasanaku \
  -e POSTGRES_INITDB_ARGS="--encoding=UTF8 --locale=C" -v "$R:/repo:ro" -v "$R/despliegue/compose/init:/docker-entrypoint-initdb.d:ro" \
  postgres:16 postgres -c max_connections=300 -c timezone=America/La_Paz >/dev/null
for i in $(seq 1 60); do docker exec revb8-pg pg_isready -U pasanaku -d pasanaku -h 127.0.0.1 >/dev/null 2>&1 && break; sleep 1; done
echo "pg_isready tras $i s"
docker exec -i revb8-pg psql -v ON_ERROR_STOP=1 -U pasanaku -d pasanaku -q -f /repo/sql/aplicar.sql >"$SB/aplicar.log" 2>&1; echo "aplicar.sql exit=$? (avisos: $(grep -c NOTICE $SB/aplicar.log))"
docker exec -i revb8-pg psql -v ON_ERROR_STOP=1 -U pasanaku -d pasanaku -q -f /repo/sql/60_semillas/sembrar.sql >"$SB/sembrar.log" 2>&1; echo "sembrar.sql exit=$?"
echo "tablas: $(docker exec revb8-pg psql -U pasanaku -d pasanaku -tAc "select count(*) from information_schema.tables where table_type='BASE TABLE' and table_schema not in ('pg_catalog','information_schema')")"
docker exec revb8-pg psql -U pasanaku -d pasanaku -qc "ALTER ROLE svc_grupos LOGIN PASSWORD 'revb8-sintetica'"; echo "svc_grupos LOGIN (clave sintetica del banco) exit=$?"
} 2>&1 | tee "$EV/20-banco-postgres.txt"
