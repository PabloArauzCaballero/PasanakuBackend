#!/usr/bin/env bash
# El comparador de esquemas tiene que dar ROJO con cada clase de diferencia, y verde solo si no hay ninguna.
#
#   PGHOST=... PGUSER=... PGPASSWORD=... bash scripts/ci/test_esquema_comparar.sh
#
# Arma dos bases chicas iguales, cambia UNA cosa en la segunda y corre el comparador de verdad. Las borra al salir.
set -euo pipefail
cd "$(dirname "$0")/../.."
export PGDATABASE=postgres PGOPTIONS="-c client_min_messages=warning"
a=ci_comparar_a b=ci_comparar_b salida=$(mktemp)
borrar() { for x in $b $a; do psql -d postgres -qc "DROP DATABASE IF EXISTS $x WITH (FORCE)" > /dev/null; done; }
trap 'borrar; rm -f "$salida"' EXIT

borrar
psql -v ON_ERROR_STOP=1 -qc "CREATE DATABASE $a"
psql -d $a -v ON_ERROR_STOP=1 -q << 'SQL'
CREATE SCHEMA s;
CREATE EXTENSION pgcrypto SCHEMA s;
CREATE TABLE s.t (id int PRIMARY KEY, estado text NOT NULL DEFAULT 'A', monto numeric(14,2), nota varchar(5),
  CONSTRAINT ck_t_dos CHECK ((id > 0 OR monto > 0) AND estado = 'A'), CONSTRAINT ck_t_nota CHECK (nota IN ('A', 'B')),
  CONSTRAINT ck_t_estado CHECK (estado IN ('A', 'B')));
CREATE INDEX ix_t_monto ON s.t (monto);
CREATE FUNCTION s.f() RETURNS trigger LANGUAGE plpgsql AS 'BEGIN RETURN NEW; END';
CREATE TRIGGER tr_t BEFORE UPDATE ON s.t FOR EACH ROW EXECUTE FUNCTION s.f();
ALTER TABLE s.t ENABLE ROW LEVEL SECURITY;
CREATE POLICY p_t ON s.t USING (id > 0);
CREATE TABLE s.p (dia date) PARTITION BY RANGE (dia);
CREATE TABLE s.p_1 PARTITION OF s.p FOR VALUES FROM ('2026-01-01') TO ('2026-02-01');
CREATE TABLE s.p_2 PARTITION OF s.p FOR VALUES FROM ('2026-02-01') TO ('2026-03-01');
ALTER TABLE s.p_1 ENABLE ROW LEVEL SECURITY;
CREATE POLICY p_dos ON s.t USING ((id > 0 OR estado = 'A') AND monto > 0);
CREATE VIEW s.v AS SELECT id FROM s.t;
GRANT SELECT ON s.t TO pg_monitor;
GRANT UPDATE (monto) ON s.t TO pg_monitor;
SQL

mal=0
caso() { # verde|rojo, nombre, sql que cambia la segunda base
  local espera=$1 nombre=$2 sql=$3 dio=verde
  psql -v ON_ERROR_STOP=1 -q -c "DROP DATABASE IF EXISTS $b WITH (FORCE)" -c "CREATE DATABASE $b TEMPLATE $a"
  [ -z "$sql" ] || psql -d $b -v ON_ERROR_STOP=1 -qc "$sql"
  bash scripts/ci/esquema_sobre_base_existente.sh --comparar $a $b > "$salida" 2>&1 || dio=rojo
  if [ "$dio" = "$espera" ]; then echo "PASS $nombre: $dio"
  else mal=$((mal + 1)); echo "FAIL $nombre: dio $dio y se esperaba $espera"; tail -5 "$salida"; fi
}
caso verde "iguales" ""
caso rojo "columna de mas" "ALTER TABLE s.t ADD COLUMN zz int"
caso rojo "columna que admite nulos" "ALTER TABLE s.t ALTER COLUMN estado DROP NOT NULL"
caso rojo "valor por omision" "ALTER TABLE s.t ALTER COLUMN estado SET DEFAULT 'B'"
caso rojo "tipo de columna" "ALTER TABLE s.t ALTER COLUMN nota TYPE varchar(9)"
caso rojo "restriccion con otra lista" "ALTER TABLE s.t DROP CONSTRAINT ck_t_estado, ADD CONSTRAINT ck_t_estado CHECK (estado IN ('A', 'B', 'C'))"
caso rojo "indice que falta" "DROP INDEX s.ix_t_monto"
caso rojo "disparador apagado" "ALTER TABLE s.t DISABLE TRIGGER tr_t"
caso rojo "politica mas amplia" "ALTER POLICY p_t ON s.t USING (true)"
caso rojo "seguridad por fila apagada" "ALTER TABLE s.t DISABLE ROW LEVEL SECURITY"
caso rojo "cuerpo de una funcion" "CREATE OR REPLACE FUNCTION s.f() RETURNS trigger LANGUAGE plpgsql AS 'BEGIN RETURN NULL; END'"
caso rojo "vista" "CREATE OR REPLACE VIEW s.v AS SELECT id FROM s.t WHERE id > 1"
caso rojo "permiso de tabla" "GRANT DELETE ON s.t TO pg_monitor"
caso rojo "permiso de columna" "REVOKE UPDATE (monto) ON s.t FROM pg_monitor"
caso rojo "permiso a cualquiera" "GRANT SELECT ON s.t TO PUBLIC"
caso rojo "permiso de columna a cualquiera" "GRANT SELECT (monto) ON s.t TO PUBLIC"
caso rojo "permiso que se puede dar" "GRANT SELECT ON s.t TO pg_monitor WITH GRANT OPTION"
caso rojo "permiso por omision" "ALTER DEFAULT PRIVILEGES IN SCHEMA s GRANT SELECT ON TABLES TO pg_monitor"
caso rojo "politica con los parentesis movidos" "ALTER POLICY p_dos ON s.t USING (id > 0 OR (estado = 'A' AND monto > 0))"
caso rojo "restriccion con los parentesis movidos" "ALTER TABLE s.t DROP CONSTRAINT ck_t_dos, ADD CONSTRAINT ck_t_dos CHECK (id > 0 OR (monto > 0 AND estado = 'A'))"
caso rojo "particion que falta" "DROP TABLE s.p_2"
caso rojo "particion con otro rango" "ALTER TABLE s.p DETACH PARTITION s.p_2; ALTER TABLE s.p ATTACH PARTITION s.p_2 FOR VALUES FROM ('2026-02-01') TO ('2026-04-01')"
caso rojo "particion sin seguridad por fila" "ALTER TABLE s.p_1 DISABLE ROW LEVEL SECURITY"
caso rojo "permiso directo sobre una particion" "GRANT SELECT ON s.p_1 TO pg_monitor"
caso rojo "tipo nuevo" "CREATE TYPE s.e AS ENUM ('a')"
caso rojo "dominio nuevo" "CREATE DOMAIN s.d AS int CHECK (VALUE > 0)"
caso rojo "vista que corre como quien la llama" "ALTER VIEW s.v SET (security_invoker = true)"
caso rojo "esquema vacio de mas" "CREATE SCHEMA s2"
caso rojo "otro dueño" "ALTER TABLE s.t OWNER TO pg_monitor"
caso rojo "extension de mas" "CREATE EXTENSION pg_trgm SCHEMA s"
caso rojo "extension en otro esquema" "ALTER EXTENSION pgcrypto SET SCHEMA public"
caso rojo "identidad de replica" "ALTER TABLE s.t REPLICA IDENTITY FULL"
caso rojo "identidad de replica por otro indice" "ALTER TABLE s.t REPLICA IDENTITY USING INDEX t_pkey"
caso rojo "base vacia" "DROP SCHEMA s CASCADE"
# La misma lista escrita de otra forma es la misma restriccion: PostgreSQL la guarda con otros casts y parentesis.
caso verde "la misma lista, creada de otra manera" "ALTER TABLE s.t DROP CONSTRAINT ck_t_nota, ADD CONSTRAINT ck_t_nota CHECK (nota::text = ANY (ARRAY['A', 'B']))"
[ "$mal" = 0 ] || { echo "$mal caso(s) mal"; exit 1; }
