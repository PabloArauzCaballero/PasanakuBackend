#!/usr/bin/env bash
# Aplica el esquema y los catalogos minimos sobre la base del entorno.
#
# Se conecta con PGHOST/PGUSER/PGPASSWORD/PGDATABASE, que inyecta el entorno. NUNCA
# lleva una credencial escrita: el dia que la lleve, esta imagen es el secreto.
#
# `ON_ERROR_STOP=1` en los dos pasos: un esquema aplicado a medias es peor que uno
# no aplicado, porque el servicio arranca y falla recien al tocar la tabla que falto.
set -euo pipefail

: "${PGHOST:?falta PGHOST}"
: "${PGUSER:?falta PGUSER}"
: "${PGDATABASE:?falta PGDATABASE}"

echo "esquema: esperando a ${PGHOST}"
for intento in $(seq 1 60); do
  pg_isready -q && break
  [ "$intento" = "60" ] && { echo "esquema: la base no respondio en 120 s"; exit 1; }
  sleep 2
done

# R-SEG-21 (ADR-095): antes de escribir nada, que el control de funciones incompatibles vaya a poder decidir.
#
# Corre con los permisos de su dueno, que es quien aplica el esquema. Si a ese rol lo alcanza la RLS, el control se niega a
# decidir y NINGUN rol se puede asignar, tampoco el del alta de un cliente: el esquema aplicaria bien y fallaria en vivo.
# CREATE OR REPLACE conserva al dueno anterior, asi que tambien se mira el de los controles que ya existan.
exigir_duenio_que_ve_los_accesos() {
  local ve ajenos
  ve=$(psql -X -v ON_ERROR_STOP=1 -tAc "select rolsuper or rolbypassrls from pg_roles where rolname = current_user") || return 1
  if [ "$ve" != "t" ]; then
    echo "esquema: ERROR el rol que aplica el esquema (${PGUSER}) necesita BYPASSRLS; sin eso no se podria asignar ningun rol (R-SEG-21)."
    echo "esquema: un superusuario lo da con: ALTER ROLE \"${PGUSER}\" BYPASSRLS;"
    return 1
  fi
  ajenos=$(psql -X -v ON_ERROR_STOP=1 -tA <<'SQL'
SELECT string_agg(format('%s (%s)', p.proname, r.rolname), ', ' ORDER BY p.proname)
  FROM pg_proc p
  JOIN pg_namespace n ON n.oid = p.pronamespace AND n.nspname = 'identidad'
  JOIN pg_roles r ON r.oid = p.proowner
 WHERE p.proname IN ('fn_seg_asignacion_sin_conflicto', 'fn_seg_permiso_de_rol_sin_conflicto')
   AND NOT (r.rolsuper OR r.rolbypassrls);
SQL
  ) || return 1
  if [ -n "$ajenos" ]; then
    echo "esquema: ERROR controles de R-SEG-21 cuyo dueno no tiene BYPASSRLS: ${ajenos}. Hay que cambiarles el dueno antes."
    return 1
  fi
  echo "esquema: el dueno de los controles de acceso ve todas las filas (R-SEG-21)"
}
exigir_duenio_que_ve_los_accesos || { echo "esquema: no se aplico nada"; exit 1; }

# EXPANDIR antes de aplicar (regla 97.3: expandir, migrar, contraer).
#
# Los CREATE TABLE son `IF NOT EXISTS`: sobre una base que ya tiene la tabla NO agregan las
# columnas que el modelo sumo despues, y el primer `COMMENT ON COLUMN` / indice / restriccion que
# las nombra aborta TODA la transaccion de aplicar.sql. Medido (docs/evidencia/carril-D3/FASE1.md):
#   grupos.invitacion.consumidor_id does not exist -> esquema sale con 3 -> ningun servicio arranca.
#
# Sin tocar el generador: se aplica aplicar.sql en una base de REFERENCIA descartable (la misma
# imagen, el mismo sql/) y, por cada columna de la referencia que la tabla real no tiene, se
# emite ADD COLUMN IF NOT EXISTS. Derivado y aditivo: no cambia tipos, no aprieta nada, no borra.
# Una columna NOT NULL sin DEFAULT entra opcional (no se puede imponer sobre filas existentes).
# Sin permiso para CREATE DATABASE solo avisa y sigue (el comportamiento anterior).
# Sobre una base vacia no hace nada.
# Tablas particionadas: se cambia la MADRE y PostgreSQL lo propaga. Una columna no se agrega a una
# particion y un CHECK heredado no se borra desde ella (TEST, 2026-11-25).
expandir_columnas() {
  local ref="${PGDATABASE}_ref" hay
  hay=$(psql -tAc "select count(*) from information_schema.tables where table_schema = 'identidad'" 2>/dev/null || echo 0)
  if [ "${hay:-0}" -eq 0 ]; then echo "esquema: base vacia, nada que expandir"; return 0; fi
  psql -qc "DROP DATABASE IF EXISTS \"${ref}\"" >/dev/null 2>&1
  if ! psql -qc "CREATE DATABASE \"${ref}\"" >/dev/null 2>&1; then
    echo "esquema: AVISO sin permiso para crear la base de referencia: no se expanden columnas"; return 0
  fi
  if ! psql -d "${ref}" -v ON_ERROR_STOP=1 -q -f /sql/aplicar.sql >/dev/null 2>&1; then
    echo "esquema: AVISO la referencia no aplico: no se expanden columnas"
    psql -qc "DROP DATABASE IF EXISTS \"${ref}\"" >/dev/null 2>&1; return 0
  fi
  psql -d "${ref}" -tA -v ON_ERROR_STOP=1 > /tmp/expandir.sql <<'SQL'
SELECT format($f$DO $q$ BEGIN
  IF to_regclass(%L) IS NOT NULL AND NOT EXISTS (SELECT 1 FROM information_schema.columns
       WHERE table_schema = %L AND table_name = %L AND column_name = %L) THEN
    ALTER TABLE %I.%I ADD COLUMN %I %s%s%s;
    RAISE NOTICE 'esquema: columna agregada %%', %L;
  END IF; END $q$;$f$,
  n.nspname || '.' || c.relname, n.nspname, c.relname, a.attname,
  n.nspname, c.relname, a.attname, format_type(a.atttypid, a.atttypmod),
  CASE WHEN d.adbin IS NOT NULL THEN ' DEFAULT ' || pg_get_expr(d.adbin, d.adrelid) ELSE '' END,
  CASE WHEN a.attnotnull AND d.adbin IS NOT NULL THEN ' NOT NULL' ELSE '' END,
  n.nspname || '.' || c.relname || '.' || a.attname)
  FROM pg_attribute a
  JOIN pg_class c ON c.oid = a.attrelid AND c.relkind IN ('r', 'p') AND NOT c.relispartition
  JOIN pg_namespace n ON n.oid = c.relnamespace
  LEFT JOIN pg_attrdef d ON d.adrelid = a.attrelid AND d.adnum = a.attnum
 WHERE a.attnum > 0 AND NOT a.attisdropped AND a.attgenerated = ''
   AND n.nspname !~ '^pg_' AND n.nspname NOT IN ('information_schema', 'public')
 ORDER BY n.nspname, c.relname, a.attnum;
-- Lo mismo para los CHECK en linea del CREATE TABLE (listas de valores que crecieron): el
-- CREATE TABLE IF NOT EXISTS no los refresca y la semilla nueva (p. ej. una cuenta de tipo
-- CUSTODIA_INVERSION) los viola. Se reemplaza el CHECK cuya definicion difiere; ensanchar una
-- lista no puede fallar por datos, y si estrecha una y hay filas fuera, FALLA y es lo correcto.
SELECT format($f$DO $q$ DECLARE d text; BEGIN
  IF to_regclass(%L) IS NOT NULL THEN
    SELECT pg_get_constraintdef(k.oid) INTO d FROM pg_constraint k
     WHERE k.conrelid = %L::regclass AND k.conname = %L;
    -- PostgreSQL reescribe la lista de un IN en el CREATE TABLE y en un ADD CONSTRAINT con
    -- casts y parentesis distintos: se comparan sin ellos para que la segunda corrida no
    -- recree lo que no cambio. Un cambio de valores o de numeros si difiere.
    IF regexp_replace(d, '::(character varying|text)(\[\])?|[()]', '', 'g')
       IS DISTINCT FROM regexp_replace(%L, '::(character varying|text)(\[\])?|[()]', '', 'g') THEN
      IF d IS NOT NULL THEN ALTER TABLE %I.%I DROP CONSTRAINT %I; END IF;
      ALTER TABLE %I.%I ADD CONSTRAINT %I %s;
      RAISE NOTICE 'esquema: restriccion actualizada %%', %L;
    END IF;
  END IF; END $q$;$f$,
  n.nspname || '.' || c.relname, n.nspname || '.' || c.relname, k.conname,
  pg_get_constraintdef(k.oid),
  n.nspname, c.relname, k.conname,
  n.nspname, c.relname, k.conname, pg_get_constraintdef(k.oid),
  n.nspname || '.' || c.relname || '.' || k.conname)
  FROM pg_constraint k
  JOIN pg_class c ON c.oid = k.conrelid AND c.relkind IN ('r', 'p')
  JOIN pg_namespace n ON n.oid = c.relnamespace
 WHERE k.contype = 'c' AND k.coninhcount = 0 AND n.nspname !~ '^pg_' AND n.nspname NOT IN ('information_schema', 'public')
 ORDER BY n.nspname, c.relname, k.conname;
SQL
  psql -qc "DROP DATABASE IF EXISTS \"${ref}\"" >/dev/null 2>&1
  psql -1 -v ON_ERROR_STOP=1 -q -f /tmp/expandir.sql > /tmp/expandir.log 2>&1
  if grep -q 'ERROR' /tmp/expandir.log; then grep 'ERROR' /tmp/expandir.log | head -5; echo "esquema: la expansion fallo"; return 1; fi
  echo "esquema: columnas expandidas: $(grep -c 'columna agregada' /tmp/expandir.log)"
  echo "esquema: restricciones CHECK actualizadas: $(grep -c 'restriccion actualizada' /tmp/expandir.log)"
  grep -E 'columna agregada|restriccion actualizada' /tmp/expandir.log | sed 's/^.*esquema: /esquema:   + /' | head -80 || true
  return 0
}
expandir_columnas || exit 1

echo "esquema: aplicando sql/aplicar.sql"
psql -v ON_ERROR_STOP=1 -q -f /sql/aplicar.sql

echo "esquema: catalogos minimos (sql/60_semillas)"
psql -v ON_ERROR_STOP=1 -q -f /sql/60_semillas/sembrar.sql

# Credencial de los roles de servicio que aun no la tienen.
#
# Los roles `svc_*` nacen NOLOGIN (sql/00_base/02_esquemas.sql) y la credencial la entrega el
# entorno. Cada servicio NUEVO trae su rol nuevo: `svc_inversiones` aparecio con este trabajo,
# nace NOLOGIN y sin clave, y el servicio no puede conectarse (PgBouncer: «no such user» /
# «password authentication failed») ni queda sano; con las olas del compose, ademas, arrastra a
# todos los que dependen de el. Un script a mano con la lista de los catorce roles viejos no lo
# cubre. Si el entorno define ROLES_CLAVE, aca se le da esa clave SOLO a los `svc_*` que todavia
# no tienen login o no tienen clave; los que ya la tienen no se tocan (no se rota nada). Sin
# ROLES_CLAVE no se hace nada: produccion sigue entregando la credencial por su gestor de secretos.
if [ -n "${ROLES_CLAVE:-}" ]; then
  psql -v ON_ERROR_STOP=1 -q -v clave="${ROLES_CLAVE}" <<'SQL' | sed 's/^/esquema: /'
SELECT format('ALTER ROLE %I LOGIN PASSWORD %L', rolname, :'clave')
  FROM pg_roles
 WHERE rolname LIKE 'svc\_%' AND NOT (rolcanlogin AND rolpassword IS NOT NULL)
 ORDER BY rolname
\gexec
SELECT 'roles svc_* con credencial: ' || count(*) FILTER (WHERE rolcanlogin AND rolpassword IS NOT NULL)
       || ' de ' || count(*) FROM pg_roles WHERE rolname LIKE 'svc\_%';
SQL
fi

# E6 (2026-12-25): la clave del rol que solo LEE lo que usan las alarmas (`rol_alarmas`: SELECT por columna, sin escritura).
# Se fija en cada corrida: cambiarla en el entorno y redesplegar la rota. Sin la variable, el rol sigue sin poder entrar.
if [ -n "${ALARMAS_BD_CLAVE:-}" ]; then
  psql -v ON_ERROR_STOP=1 -q -v clave="${ALARMAS_BD_CLAVE}" <<'SQL'
SELECT format('ALTER ROLE rol_alarmas LOGIN CONNECTION LIMIT 3 PASSWORD %L', :'clave')
\gexec
ALTER ROLE rol_alarmas SET default_transaction_read_only = on;
ALTER ROLE rol_alarmas SET statement_timeout = '30s';
SQL
  echo "esquema: rol_alarmas con credencial (solo lectura)"
fi

# Lo que se afirma se mide: un conteo de cero significa que algo se aplico contra
# otra base, y sin esto el trabajo terminaria en verde igual.
tablas=$(psql -tAc "select count(*) from information_schema.tables where table_schema not in ('pg_catalog','information_schema')")
echo "esquema: ${tablas} tablas en ${PGDATABASE}"
[ "${tablas}" -ge 300 ] || { echo "esquema: se esperaban 300+ tablas, hay ${tablas}"; exit 1; }
echo "esquema: listo"
