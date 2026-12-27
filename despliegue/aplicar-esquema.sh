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

# FRENAR antes de tocar nada si a quien aplica el esquema le falta BYPASSRLS.
#
# Las tablas tienen seguridad por fila forzada, tambien para su dueno. Sin ese permiso las semillas fallan DESPUES
# de cambiar las tablas, y la base queda a medias: ni sirve el codigo viejo ni el nuevo puede asignar roles, y
# ningun cliente nuevo quedaria activo. No hace falta superusuario: ALTER ROLE <usuario> BYPASSRLS.
# No poder preguntar (clave equivocada, base inexistente) es otro problema y se dice distinto.
if ! permiso=$(psql -tAc 'select rolsuper or rolbypassrls from pg_roles where rolname = current_user'); then
  echo "esquema: FRENADO, no se cambio nada. No pude consultar ${PGDATABASE} como ${PGUSER}: el error esta arriba"
  exit 5
fi
if [ "${permiso}" != "t" ]; then
  echo "esquema: FRENADO, no se cambio nada. A ${PGUSER} le falta BYPASSRLS"
  echo "esquema: quien administra PostgreSQL corre: ALTER ROLE ${PGUSER} BYPASSRLS"
  exit 4
fi

# Los controles de roles incompatibles corren con los permisos del DUENO de la funcion, que puede no ser quien aplica
# hoy. Si a ese dueno le falta BYPASSRLS, todo parece bien y ninguna asignacion de rol funciona.
revisar_duenos() { # mensaje
  local ordenes
  ordenes=$(psql -v ON_ERROR_STOP=1 -tAc "select distinct format('ALTER ROLE %I BYPASSRLS;', r.rolname) from pg_proc p join pg_roles r on r.oid = p.proowner
    where p.prosecdef and p.proname like 'fn\_seg\_%\_sin\_conflicto' and not (r.rolsuper or r.rolbypassrls) order by 1") || return 1
  [ -z "${ordenes}" ] && return 0
  echo "esquema: $1. Quien administra PostgreSQL corre:"
  echo "${ordenes}" | sed 's/^/esquema:   /'
  return 1
}
revisar_duenos "FRENADO, no se cambio nada: el dueno de los controles de roles no tiene BYPASSRLS" || exit 6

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
# Sin la base de referencia no hay con que comparar: FRENA, en vez de seguir y decir «listo» sobre una base que quedo distinta.
# Sobre una base vacia no hace nada.
# Tablas particionadas: se cambia la MADRE y PostgreSQL lo propaga. Una columna no se agrega a una
# particion y un CHECK heredado no se borra desde ella (TEST, 2026-11-25).
# Una columna que ya estaba con un tipo mas chico se ensancha (texto mas largo, numero con mas enteros): no puede perder
# datos. Cualquier otra diferencia de tipo que quede al final FRENA: el codigo contaria con algo que la base no tiene.
#
# TODO va en la transaccion de aplicar.sql: la expansion al principio, los CHECK nuevos y la comparacion de tipos al final.
# Si algo no entra, la base queda como estaba. Los CHECK nuevos van despues porque aplicar.sql trae las correcciones que
# dejan en regla las filas viejas (una base de `main` con una cuenta VERIFICADA sin referencia se corrige ahi).
W=$(mktemp -d)
: > "$W/esperado.tsv"; : > "$W/antes.sql"; : > "$W/despues.sql"

cat > "$W/preparar.sql" <<'SQL'
SET LOCAL client_min_messages = notice; -- la lista de lo que no entra tiene que verse siempre
CREATE FUNCTION pg_temp.no_entra(que text) RETURNS void LANGUAGE plpgsql AS $$ BEGIN
  RAISE NOTICE 'esquema: NO ENTRA: %', que;
  PERFORM set_config('esquema.no_entran', (coalesce(nullif(current_setting('esquema.no_entran', true), ''), '0')::int + 1)::text, true);
END $$;
CREATE FUNCTION pg_temp.frenar_si_algo_no_entra() RETURNS void LANGUAGE plpgsql AS $$ BEGIN
  IF coalesce(nullif(current_setting('esquema.no_entran', true), ''), '0') <> '0' THEN
    RAISE EXCEPTION 'esquema: FRENADO, no se cambio nada: % cosas no entran', current_setting('esquema.no_entran');
  END IF;
END $$;
SQL
cat > "$W/esperado.sql" <<SQL
CREATE TEMP TABLE esquema_esperado (esquema text, tabla text, columna text, tipo text, typmod int, obligatoria boolean);
\copy esquema_esperado from '$W/esperado.tsv'
SQL
cat > "$W/ensanchar.sql" <<'SQL'
DO $$ DECLARE r record; BEGIN
  FOR r IN SELECT e.*, format_type(a.atttypid, a.atttypmod) AS hoy
      FROM esquema_esperado e JOIN pg_attribute a ON a.attrelid = to_regclass(format('%I.%I', e.esquema, e.tabla)) AND a.attname = e.columna AND NOT a.attisdropped
     WHERE a.atttypid = 'varchar'::regtype AND a.atttypmod <> -1 AND (e.tipo = 'text' OR e.tipo LIKE 'character varying%' AND (e.typmod = -1 OR e.typmod > a.atttypmod))
        OR a.atttypid = 'numeric'::regtype AND a.atttypmod <> -1 AND e.tipo LIKE 'numeric%'
           AND (e.typmod = -1 OR e.typmod > a.atttypmod AND ((e.typmod - 4) & 65535) = ((a.atttypmod - 4) & 65535))
     ORDER BY 1, 2, 3 LOOP
    EXECUTE format('ALTER TABLE %I.%I ALTER COLUMN %I TYPE %s', r.esquema, r.tabla, r.columna, r.tipo);
    RAISE NOTICE 'esquema: tipo ensanchado %.%.%: % -> %', r.esquema, r.tabla, r.columna, r.hoy, r.tipo;
  END LOOP;
END $$;
SQL
cat > "$W/comparar-tipos.sql" <<'SQL'
DO $$ DECLARE r record; BEGIN
  FOR r IN SELECT e.*, format_type(a.atttypid, a.atttypmod) AS hoy,
             a.atttypid = 'varchar'::regtype AND e.tipo LIKE 'character varying%' AND e.typmod <> -1 AND (a.atttypmod = -1 OR a.atttypmod > e.typmod) AS sobra
      FROM esquema_esperado e JOIN pg_attribute a ON a.attrelid = to_regclass(format('%I.%I', e.esquema, e.tabla)) AND a.attname = e.columna AND NOT a.attisdropped
     WHERE format_type(a.atttypid, a.atttypmod) <> e.tipo ORDER BY 1, 2, 3 LOOP
    IF r.sobra THEN RAISE NOTICE 'esquema: AVISO %.%.% es % y alcanzaba con %', r.esquema, r.tabla, r.columna, r.hoy, r.tipo;
    ELSE PERFORM pg_temp.no_entra(format('%s.%s.%s es %s y el codigo espera %s', r.esquema, r.tabla, r.columna, r.hoy, r.tipo)); END IF;
  END LOOP;
END $$;
SQL

comparar_con_la_referencia() {
  local ref="${PGDATABASE}_ref" hay
  # pg_tables y no information_schema, que esconde las tablas sobre las que no se tiene permiso y la haria parecer vacia.
  hay=$(psql -tAc "select count(*) from pg_tables where schemaname = 'identidad'") || return 1
  if [ "${hay}" -eq 0 ]; then echo "esquema: base vacia, nada que expandir"; return 0; fi
  psql -qc "DROP DATABASE IF EXISTS \"${ref}\"" >/dev/null 2>&1
  if ! psql -qc "CREATE DATABASE \"${ref}\"" >/dev/null 2>&1; then
    echo "esquema: no pude crear la base de referencia. Si es por permiso, quien administra PostgreSQL corre: ALTER ROLE ${PGUSER} CREATEDB"; return 1
  fi
  if ! psql -d "${ref}" -v ON_ERROR_STOP=1 -q -f /sql/aplicar.sql >/dev/null 2>&1; then
    echo "esquema: el esquema nuevo no se pudo aplicar ni en una base vacia"
    psql -qc "DROP DATABASE IF EXISTS \"${ref}\"" >/dev/null 2>&1; return 1
  fi
  psql -d "${ref}" -tA -v ON_ERROR_STOP=1 > "$W/antes.sql" <<'SQL' || return 1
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
-- lista no puede fallar por datos, y si estrecha una y hay filas fuera, FRENA y es lo correcto: lo resuelve una
-- persona. Solo los que YA existen: uno nuevo se agrega despues de las correcciones.
SELECT format($f$DO $q$ DECLARE d text; BEGIN
  IF to_regclass(%L) IS NOT NULL THEN
    SELECT pg_get_constraintdef(k.oid) INTO d FROM pg_constraint k
     WHERE k.conrelid = %L::regclass AND k.conname = %L;
    -- PostgreSQL reescribe la lista de un IN en el CREATE TABLE y en un ADD CONSTRAINT con
    -- casts y parentesis distintos: se comparan sin ellos para que la segunda corrida no
    -- recree lo que no cambio. Un cambio de valores o de numeros si difiere.
    IF d IS NOT NULL AND regexp_replace(d, '::(character varying|text)(\[\])?|[()]', '', 'g')
       IS DISTINCT FROM regexp_replace(%L, '::(character varying|text)(\[\])?|[()]', '', 'g') THEN
      BEGIN
        ALTER TABLE %I.%I DROP CONSTRAINT %I;
        ALTER TABLE %I.%I ADD CONSTRAINT %I %s;
        RAISE NOTICE 'esquema: restriccion actualizada %%', %L;
      EXCEPTION WHEN check_violation THEN PERFORM pg_temp.no_entra('hay filas que no cumplen ' || %L);
      END;
    END IF;
  END IF; END $q$;$f$,
  n.nspname || '.' || c.relname, n.nspname || '.' || c.relname, k.conname,
  pg_get_constraintdef(k.oid),
  n.nspname, c.relname, k.conname,
  n.nspname, c.relname, k.conname, pg_get_constraintdef(k.oid),
  n.nspname || '.' || c.relname || '.' || k.conname, n.nspname || '.' || c.relname || '.' || k.conname)
  FROM pg_constraint k
  JOIN pg_class c ON c.oid = k.conrelid AND c.relkind IN ('r', 'p')
  JOIN pg_namespace n ON n.oid = c.relnamespace
 WHERE k.contype = 'c' AND k.coninhcount = 0 AND n.nspname !~ '^pg_' AND n.nspname NOT IN ('information_schema', 'public')
 ORDER BY n.nspname, c.relname, k.conname;
SQL
  psql -d "${ref}" -tA -v ON_ERROR_STOP=1 > "$W/despues.sql" <<'SQL' || return 1
SELECT format($f$DO $q$ BEGIN
  IF to_regclass(%L) IS NOT NULL AND NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = to_regclass(%L) AND conname = %L) THEN
    BEGIN
      ALTER TABLE %I.%I ADD CONSTRAINT %I %s;
      RAISE NOTICE 'esquema: restriccion agregada %%', %L;
    EXCEPTION WHEN check_violation THEN PERFORM pg_temp.no_entra('hay filas que no cumplen ' || %L);
    END;
  END IF; END $q$;$f$,
  n.nspname || '.' || c.relname, n.nspname || '.' || c.relname, k.conname,
  n.nspname, c.relname, k.conname, pg_get_constraintdef(k.oid),
  n.nspname || '.' || c.relname || '.' || k.conname, n.nspname || '.' || c.relname || '.' || k.conname)
  FROM pg_constraint k
  JOIN pg_class c ON c.oid = k.conrelid AND c.relkind IN ('r', 'p')
  JOIN pg_namespace n ON n.oid = c.relnamespace
 WHERE k.contype = 'c' AND k.coninhcount = 0 AND n.nspname !~ '^pg_' AND n.nspname NOT IN ('information_schema', 'public')
 ORDER BY n.nspname, c.relname, k.conname;
SQL
  psql -d "${ref}" -q -v ON_ERROR_STOP=1 > "$W/esperado.tsv" <<'SQL' || return 1
COPY (SELECT n.nspname, c.relname, a.attname, format_type(a.atttypid, a.atttypmod), a.atttypmod, a.attnotnull
  FROM pg_attribute a JOIN pg_class c ON c.oid = a.attrelid AND c.relkind IN ('r', 'p') AND NOT c.relispartition JOIN pg_namespace n ON n.oid = c.relnamespace
 WHERE a.attnum > 0 AND NOT a.attisdropped AND n.nspname !~ '^pg_' AND n.nspname NOT IN ('information_schema', 'public')) TO STDOUT;
SQL
  psql -qc "DROP DATABASE IF EXISTS \"${ref}\"" >/dev/null 2>&1 || true
}
comparar_con_la_referencia || { echo "esquema: FRENADO, no se cambio nada: no pude comparar la base con el codigo"; exit 1; }

# aplicar.sql es generado y trae su propio BEGIN y COMMIT: se arma uno igual, con la expansion adentro.
awk -v w="$W" '
  /^\\ir / { sub(/^\\ir /, "\\i /sql/") }
  /^COMMIT;$/ { print "-- los eventos pendientes no dejan cambiar una tabla\nSET CONSTRAINTS ALL IMMEDIATE;\n\\i " w "/despues.sql\n\\i " w "/comparar-tipos.sql\nSELECT pg_temp.frenar_si_algo_no_entra() \\g /dev/null"; c++ }
  { print }
  /^SET search_path / { print "\\i " w "/preparar.sql\n\\i " w "/esperado.sql\n\\i " w "/antes.sql\nSELECT pg_temp.frenar_si_algo_no_entra() \\g /dev/null\n\\i " w "/ensanchar.sql"; b++ }
  END { if (b != 1 || c != 1) exit 1 }' /sql/aplicar.sql > "$W/aplicar.sql" \
  || { echo "esquema: FRENADO, no se cambio nada: aplicar.sql cambio de forma y no se donde sumar la expansion"; exit 1; }

# Antes y fuera de la transaccion de aplicar.sql: ahi adentro el indice bloquearia las escrituras de la tabla.
echo "esquema: indices en linea (sql/15_infra/indices_en_linea.sql)"
psql -v ON_ERROR_STOP=1 -q -f /sql/15_infra/indices_en_linea.sql

echo "esquema: aplicando sql/aplicar.sql"
# Sin el DETAIL: trae valores de la fila que fallo.
psql -v ON_ERROR_STOP=1 -q -f "$W/aplicar.sql" 2>&1 | sed -E '/DETAIL: /d; s/^psql:[^ ]*: NOTICE: +esquema: (NO ENTRA|AVISO)/esquema: \1/; s/^psql:[^ ]*: NOTICE: +esquema: /esquema:   + /' | tee "$W/log" \
  || { echo "esquema: FRENADO, la base quedo como estaba"; exit 3; }
cuantas() { grep -c "^esquema:   + $1" "$W/log" || true; }
echo "esquema: columnas expandidas: $(cuantas 'columna agregada') · tipos ensanchados: $(cuantas 'tipo ensanchado')"
echo "esquema: restricciones CHECK actualizadas: $(cuantas 'restriccion actualizada') · agregadas: $(cuantas 'restriccion agregada')"

echo "esquema: catalogos minimos (sql/60_semillas)"
psql -v ON_ERROR_STOP=1 -q -f /sql/60_semillas/sembrar.sql

# Una columna obligatoria sin valor por omision entro opcional, porque habia filas. Con las semillas ya cargadas se cierra, si
# ninguna quedo vacia. La que tenga filas vacias se avisa y sigue opcional: completarla es trabajo de una correccion.
psql -v ON_ERROR_STOP=1 -q -f - <<SQL 2>&1 | sed -E 's/^psql:[^ ]*: NOTICE: +//'
\i $W/esperado.sql
DO \$\$ DECLARE r record; vacias boolean; BEGIN
  FOR r IN SELECT e.* FROM esquema_esperado e JOIN pg_attribute a ON a.attrelid = to_regclass(format('%I.%I', e.esquema, e.tabla)) AND a.attname = e.columna
            WHERE e.obligatoria AND NOT a.attnotnull AND NOT a.attisdropped ORDER BY 1, 2, 3 LOOP
    EXECUTE format('SELECT EXISTS (SELECT 1 FROM %I.%I WHERE %I IS NULL)', r.esquema, r.tabla, r.columna) INTO vacias;
    IF vacias THEN RAISE NOTICE 'esquema: AVISO %.%.% deberia ser obligatoria y tiene filas vacias', r.esquema, r.tabla, r.columna;
    ELSE EXECUTE format('ALTER TABLE %I.%I ALTER COLUMN %I SET NOT NULL', r.esquema, r.tabla, r.columna);
      RAISE NOTICE 'esquema:   + columna obligatoria %.%.%', r.esquema, r.tabla, r.columna; END IF;
  END LOOP;
END \$\$;
SQL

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
# Otra vez, porque aplicar pudo crear la funcion recien ahora.
revisar_duenos "aplicado, pero NO SIRVE: ninguna asignacion de rol va a funcionar" || exit 6
echo "esquema: listo"
