-- F1.L3.M08 (H1.S1.M17) · CONTRACT: quita la segunda fuente del recaudado (regla 91.1.5): grupos.periodo.monto_recaudado.
-- Generado por scripts/generar_ddl.py — no editar a mano. Lo enciende CONTRAER_L3M08 (scripts/modelo.py).
-- DESTRUCTIVO: borra el valor de la columna. NO se aplica sin el respaldo restaurado y probado (regla 97.3.6): lo hace el
-- orquestador, no este archivo. Antes de borrar deja en el log (RAISE NOTICE) cuantas filas tiene la tabla y cuantas
-- tenian monto_recaudado distinto de cero. Nadie leia la columna: el recaudado sale del mayor. Sin CASCADE.
-- Toma LOCK EXCLUSIVE de grupos.periodo; si no lo obtiene en 20s aborta sin borrar nada. Una base nueva no tiene nada que quitar.
-- REVERSA: restaurar la columna desde el pg_dump previo y apagar la bandera.

DO $l3m08c$
DECLARE
  total BIGINT;
  con_valor BIGINT;
  rls_previo TEXT := current_setting('row_security');
BEGIN
  IF to_regclass('grupos.periodo') IS NULL THEN
    RETURN;
  END IF;
  PERFORM set_config('row_security', 'off', true);
  PERFORM set_config('lock_timeout', '20s', true);
  BEGIN
    LOCK TABLE grupos.periodo IN EXCLUSIVE MODE;
  EXCEPTION WHEN lock_not_available THEN
    RAISE EXCEPTION 'F1.L3.M08 contract: sin lock sobre grupos.periodo en %; no se borra nada', current_setting('lock_timeout');
  END;
  IF EXISTS (SELECT 1 FROM information_schema.columns
             WHERE table_schema = 'grupos' AND table_name = 'periodo' AND column_name = 'monto_recaudado') THEN
    EXECUTE 'SELECT count(*), count(*) FILTER (WHERE monto_recaudado <> 0) FROM grupos.periodo' INTO total, con_valor;
    RAISE NOTICE 'F1.L3.M08 contract grupos.periodo: % filas, % con monto_recaudado distinto de cero (se borra el valor)', total, con_valor;
    ALTER TABLE grupos.periodo DROP CONSTRAINT IF EXISTS ck_periodo_monto_recaudado;
    ALTER TABLE grupos.periodo DROP COLUMN monto_recaudado;
    RAISE NOTICE 'F1.L3.M08 contract: monto_recaudado y ck_periodo_monto_recaudado quitados de grupos.periodo';
  END IF;
  PERFORM set_config('row_security', rls_previo, true);
END $l3m08c$;
