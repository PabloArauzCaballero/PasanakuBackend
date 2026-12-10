-- F2.M3 / F2.M5 · CONTRACT: quita el respaldo empresarial y el aval entre participantes (D5/F2, D13; Pablo, 2026-12-08).
-- Generado por scripts/generar_ddl.py — no editar a mano. Lo enciende CONTRAER_F2M3 (scripts/modelo.py).
-- DESTRUCTIVO: borra las filas de las tablas y el valor de las columnas. NO se aplica sin el respaldo restaurado y el
-- conteo previo (regla 97.3.6): eso lo hace el orquestador, no este archivo. Antes de borrar deja en el log cuantas
-- filas tenia cada tabla (RAISE NOTICE) para que el conteo previo quede en la salida de la aplicacion.
-- Los asientos contables NO se tocan (el mayor es append-only, regla 91.1.3). Columnas primero (sus CHECK caen con
-- ellas), luego DROP TABLE sin CASCADE, hijas antes que padres: si algo todavia depende de una tabla, falla y no se
-- borra nada (una sola transaccion). Toma LOCK EXCLUSIVE de cada una; si no lo obtiene en 20s aborta.
-- En una base nueva no hay nada que quitar.
-- REVERSA: restaurar tablas y columnas desde el pg_dump previo y apagar la bandera.

DO $f2m3c$
DECLARE
  t TEXT;
  partes TEXT[];
  n BIGINT;
  rls_previo TEXT := current_setting('row_security');
BEGIN
  PERFORM set_config('row_security', 'off', true);
  PERFORM set_config('lock_timeout', '20s', true);
  FOREACH t IN ARRAY ARRAY['garantia.recuperacion_respaldo', 'garantia.movimiento_reserva', 'garantia.cobertura_respaldo_linea', 'garantia.cobertura_respaldo', 'garantia.reserva_respaldo', 'garantia.capacidad_respaldo', 'garantia.plan_contingencia', 'garantia.ejecucion_aval', 'garantia.aval_participante', 'garantia.politica_cobertura'] LOOP
    CONTINUE WHEN to_regclass(t) IS NULL;
    BEGIN
      EXECUTE format('LOCK TABLE %s IN EXCLUSIVE MODE', t);
    EXCEPTION WHEN lock_not_available THEN
      RAISE EXCEPTION 'F2.M3 contract: sin lock sobre % en %; no se borra nada', t, current_setting('lock_timeout');
    END;
    EXECUTE format('SELECT count(*) FROM %s', t) INTO n;
    RAISE NOTICE 'F2.M3 contract %: % filas (se borran)', t, n;
  END LOOP;
  FOREACH t IN ARRAY ARRAY['entregas.fondeo_entrega.monto_cubierto_empresa', 'entregas.fondeo_entrega.cobertura_respaldo_id', 'grupos.configuracion_grupo.requiere_avalista', 'garantia.politica_cobertura.exige_aval_previo', 'identidad.referencia_personal.acepta_ser_avalista', 'garantia.fondo_garantia.politica_cobertura_id'] LOOP
    partes := string_to_array(t, '.');
    CONTINUE WHEN to_regclass(partes[1] || '.' || partes[2]) IS NULL;
    EXECUTE format('ALTER TABLE %I.%I DROP COLUMN IF EXISTS %I', partes[1], partes[2], partes[3]);
    RAISE NOTICE 'F2.M3 contract %: columna quitada', t;
  END LOOP;
  FOREACH t IN ARRAY ARRAY['garantia.recuperacion_respaldo', 'garantia.movimiento_reserva', 'garantia.cobertura_respaldo_linea', 'garantia.cobertura_respaldo', 'garantia.reserva_respaldo', 'garantia.capacidad_respaldo', 'garantia.plan_contingencia', 'garantia.ejecucion_aval', 'garantia.aval_participante', 'garantia.politica_cobertura'] LOOP
    CONTINUE WHEN to_regclass(t) IS NULL;
    EXECUTE format('DROP TABLE %s', t);
    RAISE NOTICE 'F2.M3 contract %: eliminada', t;
  END LOOP;
  PERFORM set_config('row_security', rls_previo, true);
END $f2m3c$;
