-- H2.S1.M9 · retiro de la cobertura del fondo vieja (el modelo A de F3 la reemplaza).
-- Generado por scripts/generar_ddl.py — no editar a mano (RETIRO_H2S1M9_* en scripts/modelo.py).
--
-- EXPAND (siempre, no destruye nada): la FK a la politica vieja pasa a admitir nulos, para que el codigo nuevo
-- escriba fondos sin ella.
-- CONTRACT (DESTRUCTIVO, solo con `psql -v contraer_h2s1m9=1 -f sql/aplicar.sql`, o sea con el respaldo hecho y
-- restaurado en prueba, 97.3.6): aborta todo aplicar.sql sin borrar nada si algun importe
-- obligacion_aporte.monto_cubierto_garantia es distinto de cero; si no, quita monto_cubierto_garantia (y su CHECK), vuelve a crear la columna
-- generada saldo_pendiente sin ese termino, quita fondo_garantia.politica_cobertura_id (y con ella su FK) y hace DROP TABLE
-- garantia.politica_cobertura sin CASCADE (y quita fondeo_entrega.monto_cubierto_mutual, con la misma guarda de importes). Si no obtiene los locks en 20s aborta sin borrar nada.
-- REVERSA: restaurar las dos tablas y las columnas desde el pg_dump previo.

DO $h2s1m9e$
BEGIN
  IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'garantia'
             AND table_name = 'fondo_garantia' AND column_name = 'politica_cobertura_id') THEN
    ALTER TABLE garantia.fondo_garantia ALTER COLUMN politica_cobertura_id DROP NOT NULL;
  END IF;
END $h2s1m9e$;

\if :{?contraer_h2s1m9}
DO $h2s1m9c$
DECLARE
  n BIGINT;
  rls_previo TEXT := current_setting('row_security');
BEGIN
  PERFORM set_config('row_security', 'off', true);
  PERFORM set_config('lock_timeout', '20s', true);
  IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'aportes'
             AND table_name = 'obligacion_aporte' AND column_name = 'monto_cubierto_garantia') THEN
    BEGIN
      LOCK TABLE aportes.obligacion_aporte IN ACCESS EXCLUSIVE MODE;
    EXCEPTION WHEN lock_not_available THEN
      RAISE EXCEPTION 'H2.S1.M9 contract: sin lock sobre aportes.obligacion_aporte en %; no se borra nada', current_setting('lock_timeout');
    END;
    EXECUTE 'SELECT count(*) FROM aportes.obligacion_aporte WHERE monto_cubierto_garantia <> 0' INTO n;
    IF n > 0 THEN
      RAISE EXCEPTION 'H2.S1.M9 contract: % obligaciones con monto_cubierto_garantia distinto de cero; no se borra nada (la decision es de Pablo, con respaldo)', n;
    END IF;
    ALTER TABLE aportes.obligacion_aporte DROP COLUMN saldo_pendiente;
    ALTER TABLE aportes.obligacion_aporte DROP CONSTRAINT IF EXISTS ck_obligacion_aporte_monto_cubierto_garantia;
    ALTER TABLE aportes.obligacion_aporte DROP COLUMN monto_cubierto_garantia;
    ALTER TABLE aportes.obligacion_aporte ADD COLUMN saldo_pendiente NUMERIC(14,2) GENERATED ALWAYS AS (monto_esperado + monto_recargo - monto_pagado - monto_condonado) STORED;
    COMMENT ON COLUMN aportes.obligacion_aporte.saldo_pendiente IS 'GENERATED';
    RAISE NOTICE 'H2.S1.M9 contract: obligacion_aporte.monto_cubierto_garantia quitada y saldo_pendiente regenerada';
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'garantia'
             AND table_name = 'fondo_garantia' AND column_name = 'politica_cobertura_id') THEN
    ALTER TABLE garantia.fondo_garantia DROP COLUMN politica_cobertura_id;
    RAISE NOTICE 'H2.S1.M9 contract: fondo_garantia.politica_cobertura_id quitada';
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'entregas'
             AND table_name = 'fondeo_entrega' AND column_name = 'monto_cubierto_mutual') THEN
    EXECUTE 'SELECT count(*) FROM entregas.fondeo_entrega WHERE monto_cubierto_mutual <> 0' INTO n;
    IF n > 0 THEN
      RAISE EXCEPTION 'H2.S1.M9 contract: % fondeos con monto_cubierto_mutual distinto de cero; no se borra nada (la decision es de Pablo, con respaldo)', n;
    END IF;
    ALTER TABLE entregas.fondeo_entrega DROP COLUMN monto_cubierto_mutual;
    RAISE NOTICE 'H2.S1.M9 contract: fondeo_entrega.monto_cubierto_mutual quitada';
  END IF;
  IF to_regclass('garantia.politica_cobertura') IS NOT NULL THEN
    DROP TABLE garantia.politica_cobertura;
    RAISE NOTICE 'H2.S1.M9 contract: garantia.politica_cobertura eliminada';
  END IF;
  PERFORM set_config('row_security', rls_previo, true);
END $h2s1m9c$;
\endif
