-- H3.S8.M3 · CONTRACT: quita la tabla de exenciones de comision de `tarifas` (D21: sin descuentos ni exenciones).
-- Generado por scripts/generar_ddl.py — no editar a mano. Lo enciende CONTRAER_H3S8M3 (scripts/modelo.py).
-- Toma LOCK EXCLUSIVE, cuenta las filas y, si hay UNA sola, aborta todo aplicar.sql sin borrar nada: una
-- exencion cargada a mano la resuelve Pablo con respaldo restaurado (97.3.6). Sin filas: DROP TABLE sin CASCADE.
-- Si no obtiene el lock en 20s aborta sin borrar nada. En una base nueva no hay nada que quitar.
-- REVERSA: restaurar la tabla desde el respaldo previo (pg_dump -t tarifas.exencion_comision) y apagar la bandera.

DO $h3s8m3c$
DECLARE
  t TEXT;
  n BIGINT;
  rls_previo TEXT := current_setting('row_security');
BEGIN
  PERFORM set_config('row_security', 'off', true);
  PERFORM set_config('lock_timeout', '20s', true);
  FOREACH t IN ARRAY ARRAY['exencion_comision'] LOOP
    CONTINUE WHEN to_regclass(format('tarifas.%I', t)) IS NULL;
    BEGIN
      EXECUTE format('LOCK TABLE tarifas.%I IN EXCLUSIVE MODE', t);
    EXCEPTION WHEN lock_not_available THEN
      RAISE EXCEPTION 'H3.S8.M3 contract %: sin lock sobre tarifas.% en %; no se borra nada', t, t, current_setting('lock_timeout');
    END;
    EXECUTE format('SELECT count(*) FROM tarifas.%I', t) INTO n;
    RAISE NOTICE 'H3.S8.M3 contract %: % filas', t, n;
    IF n > 0 THEN
      RAISE EXCEPTION 'H3.S8.M3 contract %: tarifas.% tiene % filas; no se borra nada (la decision de borrarlas es de Pablo, con respaldo)', t, t, n;
    END IF;
    EXECUTE format('DROP TABLE tarifas.%I', t);
    RAISE NOTICE 'H3.S8.M3 contract %: tarifas.% eliminada (0 filas)', t, t;
  END LOOP;
  PERFORM set_config('row_security', rls_previo, true);
END $h3s8m3c$;
