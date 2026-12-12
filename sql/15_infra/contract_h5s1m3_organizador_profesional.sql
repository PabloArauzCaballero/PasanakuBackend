-- H5.S1.M3 · CONTRACT: quita las tablas del organizador profesional de `organizador` (D25, ADR-072; Pablo, 2026-12-10).
-- Generado por scripts/generar_ddl.py — no editar a mano. Lo enciende CONTRAER_H5S1M3 (scripts/modelo.py).
-- DESTRUCTIVO: borra las filas de las seis tablas. NO se aplica sin el respaldo restaurado y el conteo previo
-- (regla 97.3.6): eso lo hace el orquestador, no este archivo. Antes de borrar deja en el log cuantas filas tenia
-- cada tabla (RAISE NOTICE) para que el conteo previo quede en la salida de la aplicacion.
-- Orden: se quita el trigger tg_grupo_contrato_organizador de grupos.grupo (R-ORG-02), luego DROP TABLE sin CASCADE y al final las funciones,
-- hijas antes que padres (si algo todavia depende de una tabla, falla y no se borra nada: es una sola transaccion).
-- Toma LOCK EXCLUSIVE de las seis; si no lo obtiene en 20s aborta sin borrar nada. En una base nueva no hay nada
-- que quitar. Se queda A PROPOSITO lo que aun usa CU-93/CU-95/CU-96 o grupos (ver CONTRAER_H5S1M3 en modelo.py).
-- REVERSA: restaurar las seis tablas desde el pg_dump previo y apagar la bandera.

DO $h5s1m3c$
DECLARE
  t TEXT;
  n BIGINT;
  f OID;
  rls_previo TEXT := current_setting('row_security');
BEGIN
  PERFORM set_config('row_security', 'off', true);
  PERFORM set_config('lock_timeout', '20s', true);
  FOREACH t IN ARRAY ARRAY['decision_habilitacion', 'solicitud_organizador', 'diligencia_reforzada_comprobada', 'requisito_habilitacion', 'capacitacion_organizador', 'contrato_organizador'] LOOP
    CONTINUE WHEN to_regclass(format('organizador.%I', t)) IS NULL;
    BEGIN
      EXECUTE format('LOCK TABLE organizador.%I IN EXCLUSIVE MODE', t);
    EXCEPTION WHEN lock_not_available THEN
      RAISE EXCEPTION 'H5.S1.M3 contract %: sin lock sobre organizador.% en %; no se borra nada', t, t, current_setting('lock_timeout');
    END;
  END LOOP;
  IF to_regclass('grupos.grupo') IS NOT NULL THEN
    EXECUTE 'DROP TRIGGER IF EXISTS tg_grupo_contrato_organizador ON grupos.grupo';
  END IF;
  -- Una pasada para contar (queda en el log) y otra, hijas antes que padres, para borrar.
  FOREACH t IN ARRAY ARRAY['decision_habilitacion', 'solicitud_organizador', 'diligencia_reforzada_comprobada', 'requisito_habilitacion', 'capacitacion_organizador', 'contrato_organizador'] LOOP
    CONTINUE WHEN to_regclass(format('organizador.%I', t)) IS NULL;
    EXECUTE format('SELECT count(*) FROM organizador.%I', t) INTO n;
    RAISE NOTICE 'H5.S1.M3 contract %: % filas (se borran)', t, n;
  END LOOP;
  FOREACH t IN ARRAY ARRAY['decision_habilitacion', 'solicitud_organizador', 'diligencia_reforzada_comprobada', 'requisito_habilitacion', 'capacitacion_organizador', 'contrato_organizador'] LOOP
    CONTINUE WHEN to_regclass(format('organizador.%I', t)) IS NULL;
    EXECUTE format('DROP TABLE organizador.%I', t);
    RAISE NOTICE 'H5.S1.M3 contract %: organizador.% eliminada', t, t;
  END LOOP;
  -- Las funciones al final: el trigger de inmutabilidad del contrato cayo con su tabla.
  EXECUTE 'DROP FUNCTION IF EXISTS grupos.fn_org_validar_contrato_grupo()';
  FOR f IN SELECT p.oid FROM pg_proc p WHERE p.proname = ANY (ARRAY['fn_org_contrato_inmutable']) LOOP
    EXECUTE format('DROP FUNCTION %s', f::regprocedure);
  END LOOP;
  PERFORM set_config('row_security', rls_previo, true);
END $h5s1m3c$;
