-- F2.L4.M01 · CONTRACT: quita la doble aprobacion humana de retiros (ADR-055/P-09, D5).
-- Generado por scripts/generar_ddl.py — no editar a mano. Lo enciende CONTRAER_F2L4M01 (scripts/modelo.py).
-- Toma LOCK EXCLUSIVE de nucleo_financiero.orden_retiro; si queda UNA orden EN_REVISION (esperaba la segunda firma, que ya no
-- existe) ABORTA todo aplicar.sql sin borrar nada: se resuelve antes (se autoriza o se rechaza).
-- Sin ordenes en revision: DROP CONSTRAINT ck_retiro_doble_aprobacion y DROP COLUMN requiere_doble_aprobacion (sin CASCADE). El valor de la columna
-- no se conserva; quien firmo una orden vieja sigue en `aprobada_por`. En una base nueva no hay nada que quitar.
-- Si no obtiene el lock en 20s aborta sin borrar nada.
-- REVERSA: restaurar la columna desde el pg_dump previo (el valor era derivable: monto >= umbral) y apagar la bandera.

DO $f2l4m01c$
DECLARE
  n BIGINT;
  rls_previo TEXT := current_setting('row_security');
BEGIN
  IF to_regclass('nucleo_financiero.orden_retiro') IS NULL THEN
    RETURN;
  END IF;
  PERFORM set_config('row_security', 'off', true);
  PERFORM set_config('lock_timeout', '20s', true);
  BEGIN
    LOCK TABLE nucleo_financiero.orden_retiro IN EXCLUSIVE MODE;
  EXCEPTION WHEN lock_not_available THEN
    RAISE EXCEPTION 'F2.L4.M01 contract: sin lock sobre nucleo_financiero.orden_retiro en %; no se borra nada', current_setting('lock_timeout');
  END;
  SELECT count(*) INTO n FROM nucleo_financiero.orden_retiro WHERE estado = 'EN_REVISION';
  IF n > 0 THEN
    RAISE EXCEPTION 'F2.L4.M01 contract: % ordenes de retiro EN_REVISION; resolverlas antes (no existe segunda firma); no se borra nada', n;
  END IF;
  ALTER TABLE nucleo_financiero.orden_retiro DROP CONSTRAINT IF EXISTS ck_retiro_doble_aprobacion;
  ALTER TABLE nucleo_financiero.orden_retiro DROP COLUMN IF EXISTS requiere_doble_aprobacion;
  RAISE NOTICE 'F2.L4.M01 contract: requiere_doble_aprobacion y ck_retiro_doble_aprobacion quitados de nucleo_financiero.orden_retiro';
  PERFORM set_config('row_security', rls_previo, true);
END $f2l4m01c$;
