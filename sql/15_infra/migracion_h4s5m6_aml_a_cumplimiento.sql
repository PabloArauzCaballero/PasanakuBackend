-- H4.S5.M6 · migrate: tablas AML, listas y ROS de `auditoria` a `cumplimiento`.
-- Generado por scripts/generar_ddl.py — no editar a mano.
--
-- No hay migraciones versionadas (docs/operacion/schema-changes.md): copia con nombre explicito e
-- idempotente. Expand: el modelo ya crea las tablas en `cumplimiento`. Migrate: esto. Contract: el DROP
-- de las de `auditoria` NO esta aca; lo corre el orquestador una vez, tras el conteo en TEST.
-- Conteos por NOTICE (origen, destino antes, copiadas, destino despues). Segunda corrida: 0 copiadas.
--
-- REVERSA: las filas de `auditoria` no se tocan (se copia, no se mueve), asi que no hay nada que restituir
-- mientras no se contraiga. Para volver al modelo anterior basta revertir el commit: `auditoria` sigue
-- intacta y lo copiado en `cumplimiento` es un duplicado exacto por `id`.

DO $h4s5m6$
DECLARE
  t TEXT;
  cols TEXT;
  n_origen BIGINT;
  n_antes BIGINT;
  n_copiadas BIGINT;
  n_despues BIGINT;
  n_faltan BIGINT;
  rls_previo TEXT := current_setting('row_security');
BEGIN
  PERFORM set_config('row_security', 'off', true);
  FOREACH t IN ARRAY ARRAY['regla_cumplimiento', 'lista_restrictiva_externa', 'reporte_operacion_sospechosa', 'alerta_cumplimiento', 'coincidencia_lista'] LOOP
    IF to_regclass(format('auditoria.%I', t)) IS NULL THEN
      RAISE NOTICE 'H4.S5.M6 %: no existe auditoria.% (base nueva o ya contraida); nada que copiar', t, t;
      CONTINUE;
    END IF;
    SELECT string_agg(quote_ident(c.column_name), ', ' ORDER BY c.ordinal_position) INTO cols
      FROM information_schema.columns c
     WHERE c.table_schema = 'cumplimiento' AND c.table_name = t
       AND EXISTS (SELECT 1 FROM information_schema.columns o
                    WHERE o.table_schema = 'auditoria' AND o.table_name = t
                      AND o.column_name = c.column_name);
    EXECUTE format('SELECT count(*) FROM auditoria.%I', t) INTO n_origen;
    EXECUTE format('SELECT count(*) FROM cumplimiento.%I', t) INTO n_antes;
    EXECUTE format('INSERT INTO cumplimiento.%1$I (%2$s) SELECT %2$s FROM auditoria.%1$I '
                   'ON CONFLICT (id) DO NOTHING', t, cols);
    GET DIAGNOSTICS n_copiadas = ROW_COUNT;
    EXECUTE format('SELECT count(*) FROM cumplimiento.%I', t) INTO n_despues;
    EXECUTE format('SELECT count(*) FROM auditoria.%1$I o '
                   'WHERE NOT EXISTS (SELECT 1 FROM cumplimiento.%1$I d WHERE d.id = o.id)', t) INTO n_faltan;
    RAISE NOTICE 'H4.S5.M6 %: origen=% destino_antes=% copiadas=% destino_despues=% faltan=%',
      t, n_origen, n_antes, n_copiadas, n_despues, n_faltan;
    IF n_faltan > 0 THEN
      RAISE EXCEPTION 'H4.S5.M6 %: % filas de auditoria.% no quedaron en cumplimiento.%', t, n_faltan, t, t;
    END IF;
  END LOOP;
  PERFORM set_config('row_security', rls_previo, true);
END $h4s5m6$;
