#!/usr/bin/env bash
# L13 · Runs every seeded report definition (auditoria.definicion_reporte) against a REAL PostgreSQL
# as svc_auditoria, binding parameters the way EjecutorDeConsulta does: `:name` (not `::cast`) becomes
# CAST($n AS <declared type>) and the value travels as a bind value. Then checks the grants stay narrow.
#
# Needs a base with sql/aplicar.sql and sql/60_semillas/sembrar.sql applied, reachable through the usual
# libpq variables (PGHOST, PGPORT, PGUSER, PGDATABASE) with a role that can SET ROLE svc_auditoria.
#   PGHOST=/var/run/postgresql PGDATABASE=aportaya scripts/verificar_reportes_sql.sh
# Exit 0 only if all definitions run and the three negative checks are denied.
set -euo pipefail

psql -X -v ON_ERROR_STOP=1 -At <<'SQL'
CREATE OR REPLACE FUNCTION pg_temp.probar_reportes() RETURNS TABLE(tipo text, resultado text)
LANGUAGE plpgsql AS $$
DECLARE d record; consulta text; v text[]; m text[]; t text; n int; filas int;
BEGIN
  FOR d IN SELECT x.tipo, x.consulta_base, x.parametros_esperados FROM auditoria.definicion_reporte x
            WHERE x.activa ORDER BY x.tipo LOOP
    consulta := d.consulta_base; v := '{}'; n := 0;
    LOOP
      m := regexp_match(consulta, '(?<!:):([a-zA-Z_][a-zA-Z0-9_]*)');
      EXIT WHEN m IS NULL;
      SELECT q.tipo INTO t FROM jsonb_to_recordset(d.parametros_esperados) AS q(nombre text, tipo text)
       WHERE q.nombre = m[1];
      n := n + 1;
      -- Synthetic values (not real people): a fixed UUID, a date, a period label.
      v := v || CASE t WHEN 'UUID' THEN '00000000-0000-4000-8000-000000000001' WHEN 'FECHA' THEN '2026-01-01'
                       WHEN 'ENTERO' THEN '1' WHEN 'DECIMAL' THEN '1.00' WHEN 'BOOLEANO' THEN 'true' ELSE '2026-11' END;
      consulta := regexp_replace(consulta, '(?<!:):' || m[1] || '\M', format('CAST($%s AS %s)', n,
        CASE t WHEN 'UUID' THEN 'uuid' WHEN 'FECHA' THEN 'date' WHEN 'ENTERO' THEN 'bigint'
               WHEN 'DECIMAL' THEN 'numeric' WHEN 'BOOLEANO' THEN 'boolean' ELSE 'text' END));
    END LOOP;
    BEGIN
      EXECUTE 'SELECT count(*) FROM (' || consulta || ') s' INTO filas
        USING v[1]::varchar, v[2]::varchar, v[3]::varchar, v[4]::varchar;
      tipo := d.tipo; resultado := 'OK filas=' || filas; RETURN NEXT;
    EXCEPTION WHEN OTHERS THEN
      tipo := d.tipo; resultado := 'FALLA ' || SQLSTATE || ' ' || SQLERRM; RETURN NEXT;
    END;
  END LOOP;
END $$;

CREATE OR REPLACE FUNCTION pg_temp.denegado(sentencia text) RETURNS text LANGUAGE plpgsql AS $$
BEGIN
  EXECUTE sentencia;
  RETURN 'FALLA: permitido -> ' || sentencia;
EXCEPTION WHEN insufficient_privilege THEN
  RETURN 'OK denegado 42501 -> ' || sentencia;
END $$;

BEGIN;
SET LOCAL ROLE svc_auditoria;
SET LOCAL search_path TO auditoria, catalogo, comun;
SELECT set_config('app.rol', 'AUDITOR', true) \g /dev/null
CREATE TEMP TABLE resultado ON COMMIT DROP AS
  SELECT 'reporte' AS clase, tipo, resultado FROM pg_temp.probar_reportes()
  UNION ALL SELECT 'negativo', 'columna no otorgada', pg_temp.denegado('SELECT correo FROM identidad.usuario LIMIT 1')
  UNION ALL SELECT 'negativo', 'escritura', pg_temp.denegado('UPDATE grupos.grupo SET estado = estado WHERE false');
RESET ROLE;
GRANT INSERT ON resultado TO svc_grupos;
SET LOCAL ROLE svc_grupos;
INSERT INTO resultado
  SELECT 'negativo', 'otro servicio', pg_temp.denegado('SELECT tipo FROM nucleo_financiero.transaccion_billetera LIMIT 1');
RESET ROLE;
SELECT clase || ' | ' || tipo || ' | ' || resultado FROM resultado ORDER BY clase DESC, tipo;
SELECT CASE WHEN count(*) FILTER (WHERE resultado NOT LIKE 'OK%') = 0
            THEN 'RESUMEN: ' || count(*) || '/' || count(*) || ' OK'
            ELSE 'RESUMEN: ' || count(*) FILTER (WHERE resultado NOT LIKE 'OK%') || ' FALLAS' END
  FROM resultado;
DO $$ BEGIN
  IF EXISTS (SELECT 1 FROM resultado WHERE resultado NOT LIKE 'OK%') THEN
    RAISE EXCEPTION 'verificar_reportes_sql: hay fallas';
  END IF;
END $$;
ROLLBACK;

-- With data. SYNTHETIC rows (no real person, fixed UUIDs), inserted as the admin role with FK triggers
-- off and rolled back at the end: one custody account and one default record of the probe group.
-- The report must return them to a privileged session and RLS must hide the record from anyone else.
BEGIN;
SET LOCAL session_replication_role = replica;
INSERT INTO nucleo_financiero.cuenta_custodia (tipo, entidad_financiera, numero_cuenta_cifrado, version_llave,
    numero_enmascarado, moneda, saldo_segun_banco, saldo_segun_libro, fecha_saldo, contrato_referencia, estado, abierta_en)
  VALUES ('CUENTA_ENCAJE', 'BANCO SINTETICO', 'sintetico', 1, '****0000', 'BOB', 100.10, 100.00,
          '2026-01-01 12:00-04', 'SINTETICO-L13', 'ACTIVA', '2025-01-01');
INSERT INTO garantia.registro_incumplimiento (codigo_expediente, usuario_id, participante_id, grupo_id, tipo, severidad,
    estado, origen_deteccion, dias_mora_al_detectar, dias_mora_actuales, numero_reincidencia)
  SELECT 'SINT-L13-0001', gen_random_uuid(), gen_random_uuid(), '00000000-0000-4000-8000-000000000001',
         (regexp_match(pg_get_constraintdef(c1.oid), '''([A-Z_]+)'''))[1],
         (regexp_match(pg_get_constraintdef(c2.oid), '''([A-Z_]+)'''))[1],
         (regexp_match(pg_get_constraintdef(c3.oid), '''([A-Z_]+)'''))[1],
         (regexp_match(pg_get_constraintdef(c4.oid), '''([A-Z_]+)'''))[1], 0, 0, 0
    FROM pg_constraint c1, pg_constraint c2, pg_constraint c3, pg_constraint c4
   WHERE c1.conname = 'ck_registro_incumplimiento_tipo' AND c2.conname = 'ck_registro_incumplimiento_severidad'
     AND c3.conname = 'ck_registro_incumplimiento_estado' AND c4.conname = 'ck_registro_incumplimiento_origen_deteccion';
SET LOCAL session_replication_role = origin;
SET LOCAL ROLE svc_auditoria;
SET LOCAL search_path TO auditoria, catalogo, comun;
SELECT set_config('app.rol', 'AUDITOR', true) \g /dev/null
CREATE TEMP TABLE con_datos ON COMMIT DROP AS
  SELECT 'AUDITOR' AS sesion, tipo, resultado FROM pg_temp.probar_reportes()
   WHERE tipo IN ('CONCILIACION_DIARIA', 'INCUMPLIMIENTOS_Y_SANCIONES');
SELECT set_config('app.rol', 'PARTICIPANTE', true) \g /dev/null
INSERT INTO con_datos
  SELECT 'PARTICIPANTE', tipo, resultado FROM pg_temp.probar_reportes() WHERE tipo = 'INCUMPLIMIENTOS_Y_SANCIONES';
RESET ROLE;
SELECT 'con datos | ' || sesion || ' | ' || tipo || ' | ' || resultado FROM con_datos ORDER BY sesion, tipo;
DO $$ BEGIN
  IF (SELECT count(*) FROM con_datos WHERE (sesion = 'AUDITOR' AND resultado = 'OK filas=1')
                                        OR (sesion = 'PARTICIPANTE' AND resultado = 'OK filas=0')) <> 3 THEN
    RAISE EXCEPTION 'verificar_reportes_sql: con datos, el resultado no es el esperado (o el RLS no filtra)';
  END IF;
END $$;
SELECT 'RESUMEN con datos: 3/3 OK (AUDITOR ve 1 y 1, PARTICIPANTE ve 0 por RLS)';
ROLLBACK;
SQL
