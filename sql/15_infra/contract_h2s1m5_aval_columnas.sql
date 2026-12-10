-- H2.S1.M5 · CONTRACT: quita las columnas vecinas del aval entre participantes (D13).
-- Generado por scripts/generar_ddl.py — no editar a mano (RETIRO_H2S1M5_COLUMNAS en scripts/modelo.py).
-- DESTRUCTIVO: solo con `psql -v contraer_h2s1m5=1 -f sql/aplicar.sql`, o sea con el respaldo hecho y restaurado en prueba (97.3.6).
-- Quita configuracion_grupo.requiere_avalista, politica_cobertura.exige_aval_previo. Aborta todo aplicar.sql sin borrar nada si alguna fila tiene la columna en TRUE
-- (un grupo que exigia aval no se pierde en silencio) o si no obtiene el lock en 20s. DROP COLUMN sin CASCADE.
-- Si la tabla ya no existe (H2.S1.M9) o la columna ya no esta, no hace nada. Los valores historicos de CHECK
-- (SER_AVALISTA, EJECUCION_AVAL, AVISO_A_AVALISTA) se conservan: viven en filas append-only.
-- REVERSA: restaurar las columnas desde el pg_dump previo.

\if :{?contraer_h2s1m5}
DO $h2s1m5c$
DECLARE
  n BIGINT;
  rls_previo TEXT := current_setting('row_security');
BEGIN
  PERFORM set_config('row_security', 'off', true);
  PERFORM set_config('lock_timeout', '20s', true);
  IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'grupos'
             AND table_name = 'configuracion_grupo' AND column_name = 'requiere_avalista') THEN
    BEGIN
      LOCK TABLE grupos.configuracion_grupo IN ACCESS EXCLUSIVE MODE;
    EXCEPTION WHEN lock_not_available THEN
      RAISE EXCEPTION 'H2.S1.M5 contract: sin lock sobre grupos.configuracion_grupo en %; no se borra nada', current_setting('lock_timeout');
    END;
    EXECUTE 'SELECT count(*) FROM grupos.configuracion_grupo WHERE requiere_avalista IS DISTINCT FROM FALSE' INTO n;
    IF n > 0 THEN
      RAISE EXCEPTION 'H2.S1.M5 contract: % filas de grupos.configuracion_grupo con requiere_avalista distinto de FALSE; no se borra nada (la decision es de Pablo, con respaldo)', n;
    END IF;
    ALTER TABLE grupos.configuracion_grupo DROP COLUMN requiere_avalista;
    RAISE NOTICE 'H2.S1.M5 contract: configuracion_grupo.requiere_avalista quitada';
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'garantia'
             AND table_name = 'politica_cobertura' AND column_name = 'exige_aval_previo') THEN
    BEGIN
      LOCK TABLE garantia.politica_cobertura IN ACCESS EXCLUSIVE MODE;
    EXCEPTION WHEN lock_not_available THEN
      RAISE EXCEPTION 'H2.S1.M5 contract: sin lock sobre garantia.politica_cobertura en %; no se borra nada', current_setting('lock_timeout');
    END;
    EXECUTE 'SELECT count(*) FROM garantia.politica_cobertura WHERE exige_aval_previo IS DISTINCT FROM FALSE' INTO n;
    IF n > 0 THEN
      RAISE EXCEPTION 'H2.S1.M5 contract: % filas de garantia.politica_cobertura con exige_aval_previo distinto de FALSE; no se borra nada (la decision es de Pablo, con respaldo)', n;
    END IF;
    ALTER TABLE garantia.politica_cobertura DROP COLUMN exige_aval_previo;
    RAISE NOTICE 'H2.S1.M5 contract: politica_cobertura.exige_aval_previo quitada';
  END IF;
  PERFORM set_config('row_security', rls_previo, true);
END $h2s1m5c$;
\endif
