#!/usr/bin/env bash
# Rebuilds the DISPOSABLE local base (container `pg`, 127.0.0.1:5433) the same way as CI + compose init:
# schema (sql/aplicar.sql) -> dev mark (despliegue/compose/init) -> base and dev seeds -> svc_* credentials
# (the ROLES_CLAVE block of despliegue/aplicar-esquema.sh with the compose's local value). Never against a shared base.
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"
docker rm -f pg >/dev/null 2>&1 || true
docker run -d --name pg -p 127.0.0.1:5433:5432 -e POSTGRES_DB=pasanaku -e POSTGRES_USER=pasanaku -e POSTGRES_PASSWORD=pasanaku postgres:16 >/dev/null
until docker exec pg pg_isready -U pasanaku -q; do sleep 1; done
export PGPASSWORD=pasanaku PGHOST=127.0.0.1 PGPORT=5433 PGUSER=pasanaku PGDATABASE=pasanaku
P="psql -v ON_ERROR_STOP=1 -q"
until $P -c 'select 1' >/dev/null 2>&1; do sleep 1; done
(cd sql && $P -f aplicar.sql 2>&1 | grep -v NOTICE || true)
$P -f despliegue/compose/init/00-arranque.sql
(cd sql/60_semillas && $P -f sembrar.sql 2>&1 | grep -v NOTICE || true)
(cd sql/61_dev && $P -f sembrar_dev.sql 2>&1 | grep -v NOTICE || true)
$P -v clave=pasanaku <<'SQL'
SELECT format('ALTER ROLE %I LOGIN PASSWORD %L', rolname, :'clave') FROM pg_roles
 WHERE rolname LIKE 'svc\_%' AND NOT (rolcanlogin AND rolpassword IS NOT NULL) ORDER BY rolname
\gexec
SQL
psql -Atc "select codigo||' v'||version||' '||estado from catalogo.tarifario"
