-- H4.S5.M6 · CONTRACT: quita las tablas AML, listas y ROS del esquema `auditoria`.
-- Generado por scripts/generar_ddl.py — no editar a mano. Lo enciende CONTRAER_H4S5M6 (scripts/modelo.py),
-- y solo despues del conteo en TEST. Corre DESPUES de la migracion: compara cada fila de origen POR CONTENIDO
-- (EXCEPT) y, si una falta o difiere, aborta todo aplicar.sql sin borrar nada. DROP sin CASCADE, hijas antes
-- que padres. Antes de comparar toma LOCK EXCLUSIVE de las cinco (F-2 de REV-I9) y lo mantiene hasta el DROP:
-- todo corre en la transaccion unica de aplicar.sql. Si no obtiene un lock en 20s aborta sin borrar nada.
-- Exige READ COMMITTED (F-3 de REV-I11): con otro nivel aborta antes del LOCK, sin borrar nada.
-- REVERSA: restaurar las tablas desde el respaldo previo (pg_dump -t auditoria.<tabla>) y apagar la bandera.

DO $h4s5m6c$
DECLARE
  t TEXT;
  r RECORD;
  cols TEXT;
  n_sin_par BIGINT;
  n_distintas BIGINT;
  rls_previo TEXT := current_setting('row_security');
  lock_previo TEXT := current_setting('lock_timeout');
BEGIN
  -- Guarda (F-3 de REV-I11): el LOCK de la 0.a pasada solo protege si la comparacion toma snapshot
  -- DESPUES del lock, y eso pasa solo en READ COMMITTED. En REPEATABLE READ o SERIALIZABLE el snapshot
  -- es el de la primera sentencia de la transaccion (anterior al LOCK): el EXCEPT veria datos viejos y
  -- el DROP se llevaria un UPDATE confirmado mientras se esperaba el lock. aplicar.sql ya abre con
  -- BEGIN ISOLATION LEVEL READ COMMITTED; esto cubre correr el contract por cualquier otro camino.
  IF current_setting('transaction_isolation') <> 'read committed' THEN
    RAISE EXCEPTION 'H4.S5.M6 contract: requiere READ COMMITTED y la transaccion es %; no se borra nada',
      current_setting('transaction_isolation');
  END IF;
  PERFORM set_config('row_security', 'off', true);
  -- 0.a pasada (F-2 de REV-I9): LOCK EXCLUSIVE de las cinco, en el orden de borrado (hijas antes que
  -- padres) para que dos despliegues no se crucen. Espera a quien tenga una escritura sin confirmar, asi
  -- la comparacion ve lo confirmado, y nadie mas escribe hasta el DROP: el lock dura hasta el COMMIT de
  -- aplicar.sql (transaccion unica). Las lecturas siguen. lock_timeout acotado: detras de una transaccion
  -- larga el despliegue aborta (exit != 0, ROLLBACK, nada borrado) en lugar de quedar colgado.
  PERFORM set_config('lock_timeout', '20s', true);
  FOREACH t IN ARRAY ARRAY['coincidencia_lista', 'alerta_cumplimiento', 'reporte_operacion_sospechosa', 'lista_restrictiva_externa', 'regla_cumplimiento'] LOOP
    CONTINUE WHEN to_regclass(format('auditoria.%I', t)) IS NULL;
    BEGIN
      EXECUTE format('LOCK TABLE auditoria.%I IN EXCLUSIVE MODE', t);
    EXCEPTION WHEN lock_not_available THEN
      RAISE EXCEPTION 'H4.S5.M6 contract %: sin lock sobre auditoria.% en % (hay una transaccion abierta sobre ella); '
        'no se borra nada', t, t, current_setting('lock_timeout');
    END;
  END LOOP;
  -- 1.a pasada: se comparan las cinco ANTES de borrar ninguna, POR CONTENIDO y no solo por `id`
  -- (F-1 de REV-I7): un UPDATE sobre la tabla vieja despues del migrate no llega a la nueva, y
  -- comparar por `id` lo daba por copiado. Una sola fila de origen sin su gemela exacta aborta todo.
  -- Si la nueva cambio legitimamente despues del migrate tambien aborta: lo decide una persona.
  FOREACH t IN ARRAY ARRAY['coincidencia_lista', 'alerta_cumplimiento', 'reporte_operacion_sospechosa', 'lista_restrictiva_externa', 'regla_cumplimiento'] LOOP
    CONTINUE WHEN to_regclass(format('auditoria.%I', t)) IS NULL;
    -- Todas las columnas del ORIGEN, en su orden. Una que no exista en el destino es un dato que se
    -- perderia con el DROP: se cuenta y aborta.
    SELECT string_agg(quote_ident(o.column_name), ', ' ORDER BY o.ordinal_position),
           count(*) FILTER (WHERE NOT EXISTS (SELECT 1 FROM information_schema.columns c
                                              WHERE c.table_schema = 'cumplimiento' AND c.table_name = t
                                                AND c.column_name = o.column_name))
      INTO cols, n_sin_par
      FROM information_schema.columns o
     WHERE o.table_schema = 'auditoria' AND o.table_name = t;
    IF n_sin_par > 0 THEN
      RAISE EXCEPTION 'H4.S5.M6 contract %: % columnas de auditoria.% no existen en cumplimiento.%; no se borra nada',
        t, n_sin_par, t, t;
    END IF;
    EXECUTE format('SELECT count(*) FROM (SELECT %2$s FROM auditoria.%1$I '
                   'EXCEPT SELECT %2$s FROM cumplimiento.%1$I) x', t, cols) INTO n_distintas;
    IF n_distintas > 0 THEN
      RAISE EXCEPTION 'H4.S5.M6 contract %: % filas de auditoria.% no estan iguales en cumplimiento.% '
        '(faltan o cambiaron despues del migrate); no se borra nada', t, n_distintas, t, t;
    END IF;
  END LOOP;
  -- Una base que viene de antes de la mudanza tiene claves foraneas de cumplimiento que todavia apuntan a la tabla vieja, y
  -- con ellas el DROP falla. Se sueltan aca; 20_claves las vuelve a crear hacia la tabla nueva, en esta misma transaccion.
  FOR r IN SELECT k.conrelid::regclass AS hija, k.conname FROM pg_constraint k
            JOIN pg_class p ON p.oid = k.confrelid JOIN pg_namespace np ON np.oid = p.relnamespace
            JOIN pg_class c ON c.oid = k.conrelid JOIN pg_namespace nc ON nc.oid = c.relnamespace
           WHERE k.contype = 'f' AND np.nspname = 'auditoria' AND nc.nspname = 'cumplimiento' AND p.relname = ANY (ARRAY['coincidencia_lista', 'alerta_cumplimiento', 'reporte_operacion_sospechosa', 'lista_restrictiva_externa', 'regla_cumplimiento']) LOOP
    EXECUTE format('ALTER TABLE %s DROP CONSTRAINT %I', r.hija, r.conname);
    RAISE NOTICE 'H4.S5.M6 contract: % de % se suelta y 20_claves la recrea', r.conname, r.hija;
  END LOOP;
  -- 2.a pasada: hijas antes que padres, sin CASCADE.
  FOREACH t IN ARRAY ARRAY['coincidencia_lista', 'alerta_cumplimiento', 'reporte_operacion_sospechosa', 'lista_restrictiva_externa', 'regla_cumplimiento'] LOOP
    IF to_regclass(format('auditoria.%I', t)) IS NULL THEN
      RAISE NOTICE 'H4.S5.M6 contract %: auditoria.% ya no existe', t, t;
      CONTINUE;
    END IF;
    EXECUTE format('DROP TABLE auditoria.%I', t);
    RAISE NOTICE 'H4.S5.M6 contract %: auditoria.% eliminada (0 filas distintas)', t, t;
  END LOOP;
  PERFORM set_config('lock_timeout', lock_previo, true);
  PERFORM set_config('row_security', rls_previo, true);
END $h4s5m6c$;
