-- H4.S5.M6 · CONTRACT: quita las tablas AML, listas y ROS del esquema `auditoria`.
-- Generado por scripts/generar_ddl.py — no editar a mano. Lo enciende CONTRAER_H4S5M6 (scripts/modelo.py),
-- y solo despues del conteo en TEST. Corre DESPUES de la migracion: vuelve a contar faltantes y, si hay uno,
-- aborta todo aplicar.sql sin borrar nada. DROP sin CASCADE, hijas antes que padres.
-- REVERSA: restaurar las tablas desde el respaldo previo (pg_dump -t auditoria.<tabla>) y apagar la bandera.

DO $h4s5m6c$
DECLARE
  t TEXT;
  n_faltan BIGINT;
  rls_previo TEXT := current_setting('row_security');
BEGIN
  PERFORM set_config('row_security', 'off', true);
  -- 1.a pasada: se cuentan las cinco ANTES de borrar ninguna. Una sola con faltantes aborta todo.
  FOREACH t IN ARRAY ARRAY['coincidencia_lista', 'alerta_cumplimiento', 'reporte_operacion_sospechosa', 'lista_restrictiva_externa', 'regla_cumplimiento'] LOOP
    CONTINUE WHEN to_regclass(format('auditoria.%I', t)) IS NULL;
    EXECUTE format('SELECT count(*) FROM auditoria.%1$I o '
                   'WHERE NOT EXISTS (SELECT 1 FROM cumplimiento.%1$I d WHERE d.id = o.id)', t) INTO n_faltan;
    IF n_faltan > 0 THEN
      RAISE EXCEPTION 'H4.S5.M6 contract %: % filas de auditoria.% no estan en cumplimiento.%; no se borra nada',
        t, n_faltan, t, t;
    END IF;
  END LOOP;
  -- 2.a pasada: hijas antes que padres, sin CASCADE.
  FOREACH t IN ARRAY ARRAY['coincidencia_lista', 'alerta_cumplimiento', 'reporte_operacion_sospechosa', 'lista_restrictiva_externa', 'regla_cumplimiento'] LOOP
    IF to_regclass(format('auditoria.%I', t)) IS NULL THEN
      RAISE NOTICE 'H4.S5.M6 contract %: auditoria.% ya no existe', t, t;
      CONTINUE;
    END IF;
    EXECUTE format('DROP TABLE auditoria.%I', t);
    RAISE NOTICE 'H4.S5.M6 contract %: auditoria.% eliminada (0 faltantes)', t, t;
  END LOOP;
  PERFORM set_config('row_security', rls_previo, true);
END $h4s5m6c$;
