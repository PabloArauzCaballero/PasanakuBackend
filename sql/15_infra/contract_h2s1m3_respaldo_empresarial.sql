-- H2.S1.M3 · CONTRACT del respaldo empresarial (ADR-055 E7): quita las siete tablas de respaldo y contingencia, las
-- columnas cobertura_respaldo_id, monto_cubierto_empresa de entregas.fondeo_entrega y las funciones de los triggers R-GAR-09/11/12.
-- Generado por scripts/generar_ddl.py — no editar a mano (RETIRO_H2S1M3_* en scripts/modelo.py).
--
-- DESTRUCTIVO: solo con `psql -v contraer_h2s1m3=1 -f sql/aplicar.sql`, o sea con el respaldo hecho y restaurado en prueba
-- (97.3.6). Sin la variable no hace nada. Con ella: toma LOCK EXCLUSIVE, cuenta las filas de cada tabla y, si hay UNA sola o
-- algun fondeo_entrega.monto_cubierto_empresa es distinto de cero, ABORTA todo aplicar.sql sin borrar nada (la plata de la empresa se
-- cierra con contra-asiento o la decide Pablo). Si no, DROP TABLE sin CASCADE. Si no obtiene el lock en 20s aborta.
-- REVERSA: restaurar desde el pg_dump previo.

\if :{?contraer_h2s1m3}
DO $h2s1m3c$
DECLARE
  t TEXT;
  n BIGINT;
  rls_previo TEXT := current_setting('row_security');
BEGIN
  PERFORM set_config('row_security', 'off', true);
  PERFORM set_config('lock_timeout', '20s', true);
  FOREACH t IN ARRAY ARRAY['recuperacion_respaldo', 'cobertura_respaldo_linea', 'movimiento_reserva', 'cobertura_respaldo', 'reserva_respaldo', 'capacidad_respaldo', 'plan_contingencia'] LOOP
    CONTINUE WHEN to_regclass(format('garantia.%I', t)) IS NULL;
    BEGIN
      EXECUTE format('LOCK TABLE garantia.%I IN EXCLUSIVE MODE', t);
    EXCEPTION WHEN lock_not_available THEN
      RAISE EXCEPTION 'H2.S1.M3 contract %: sin lock sobre garantia.% en %; no se borra nada', t, t, current_setting('lock_timeout');
    END;
    EXECUTE format('SELECT count(*) FROM garantia.%I', t) INTO n;
    IF n > 0 THEN
      RAISE EXCEPTION 'H2.S1.M3 contract %: garantia.% tiene % filas; no se borra nada (contra-asiento o decision de Pablo, con respaldo)', t, t, n;
    END IF;
  END LOOP;
  IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'entregas' AND table_name = 'fondeo_entrega'
             AND column_name = 'monto_cubierto_empresa') THEN
    EXECUTE 'SELECT count(*) FROM entregas.fondeo_entrega WHERE monto_cubierto_empresa <> 0' INTO n;
    IF n > 0 THEN
      RAISE EXCEPTION 'H2.S1.M3 contract: % fondeos con monto_cubierto_empresa distinto de cero; no se borra nada (contra-asiento o decision de Pablo, con respaldo)', n;
    END IF;
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'entregas' AND table_name = 'fondeo_entrega'
             AND column_name = 'cobertura_respaldo_id') THEN
    ALTER TABLE entregas.fondeo_entrega DROP COLUMN cobertura_respaldo_id;
    RAISE NOTICE 'H2.S1.M3 contract: fondeo_entrega.cobertura_respaldo_id quitada';
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'entregas' AND table_name = 'fondeo_entrega'
             AND column_name = 'monto_cubierto_empresa') THEN
    ALTER TABLE entregas.fondeo_entrega DROP COLUMN monto_cubierto_empresa;
    RAISE NOTICE 'H2.S1.M3 contract: fondeo_entrega.monto_cubierto_empresa quitada';
  END IF;
  FOREACH t IN ARRAY ARRAY['recuperacion_respaldo', 'cobertura_respaldo_linea', 'movimiento_reserva', 'cobertura_respaldo', 'reserva_respaldo', 'capacidad_respaldo', 'plan_contingencia'] LOOP
    CONTINUE WHEN to_regclass(format('garantia.%I', t)) IS NULL;
    EXECUTE format('DROP TABLE garantia.%I', t);
    RAISE NOTICE 'H2.S1.M3 contract %: garantia.% eliminada (0 filas)', t, t;
  END LOOP;
  DROP FUNCTION IF EXISTS aportes.fn_gar_aplicar_movimiento_reserva();
  DROP FUNCTION IF EXISTS aportes.fn_gar_lineas_cuadran();
  DROP FUNCTION IF EXISTS aportes.fn_gar_turno_del_grupo();
  PERFORM set_config('row_security', rls_previo, true);
END $h2s1m3c$;
\endif
