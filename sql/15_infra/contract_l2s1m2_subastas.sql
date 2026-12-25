-- tanda2-l2 H1.S1.M2 · CONTRACT: quita las tablas de la subasta de cupos y la cesion de turno de `entregas`.
-- Generado por scripts/generar_ddl.py — no editar a mano. Lo enciende CONTRAER_L2S1M2 (scripts/modelo.py).
-- Toma LOCK EXCLUSIVE de las cuatro, cuenta sus filas y, si hay UNA sola, aborta todo aplicar.sql sin borrar
-- nada. Sin filas: DROP TABLE sin CASCADE, hijas antes que padres (si algo todavia depende de una, falla).
-- Si no obtiene un lock en 20s aborta sin borrar nada. En una base nueva no hay nada que quitar.
-- REVERSA: restaurar las tablas desde el respaldo previo (pg_dump -t entregas.<tabla>) y apagar la bandera.

DO $l2s1m2c$
DECLARE
  t TEXT;
  n BIGINT;
  rls_previo TEXT := current_setting('row_security');
BEGIN
  PERFORM set_config('row_security', 'off', true);
  PERFORM set_config('lock_timeout', '20s', true);
  FOREACH t IN ARRAY ARRAY['puja_subasta', 'subasta_cupo', 'cesion_derecho', 'oferta_turno'] LOOP
    CONTINUE WHEN to_regclass(format('entregas.%I', t)) IS NULL;
    BEGIN
      EXECUTE format('LOCK TABLE entregas.%I IN EXCLUSIVE MODE', t);
    EXCEPTION WHEN lock_not_available THEN
      RAISE EXCEPTION 'L2.S1.M2 contract %: sin lock sobre entregas.% en %; no se borra nada', t, t, current_setting('lock_timeout');
    END;
  END LOOP;
  -- 1.a pasada: se cuentan las cuatro ANTES de borrar ninguna. Una sola fila aborta todo.
  FOREACH t IN ARRAY ARRAY['puja_subasta', 'subasta_cupo', 'cesion_derecho', 'oferta_turno'] LOOP
    CONTINUE WHEN to_regclass(format('entregas.%I', t)) IS NULL;
    EXECUTE format('SELECT count(*) FROM entregas.%I', t) INTO n;
    RAISE NOTICE 'L2.S1.M2 contract %: % filas', t, n;
    IF n > 0 THEN
      RAISE EXCEPTION 'L2.S1.M2 contract %: entregas.% tiene % filas; no se borra nada (D27 exige conteo 0)', t, t, n;
    END IF;
  END LOOP;
  -- 2.a pasada: hijas antes que padres, sin CASCADE.
  FOREACH t IN ARRAY ARRAY['puja_subasta', 'subasta_cupo', 'cesion_derecho', 'oferta_turno'] LOOP
    IF to_regclass(format('entregas.%I', t)) IS NULL THEN
      RAISE NOTICE 'L2.S1.M2 contract %: entregas.% ya no existe', t, t;
      CONTINUE;
    END IF;
    EXECUTE format('DROP TABLE entregas.%I', t);
    RAISE NOTICE 'L2.S1.M2 contract %: entregas.% eliminada (0 filas)', t, t;
  END LOOP;
  PERFORM set_config('row_security', rls_previo, true);
END $l2s1m2c$;
