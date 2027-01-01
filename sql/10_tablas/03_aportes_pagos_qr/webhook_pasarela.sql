-- webhook_pasarela · módulo 03 — Aportes, Pagos QR y Conciliación
-- clase de dominio: WebhookPasarela
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- PARTICIONADA por rango de recibido_en (mensual)
-- Generado por scripts/generar_ddl.py — no editar a mano.

-- F1.L1.M16 · EXPAND: una `webhook_pasarela` comun se aparta (sin borrar filas) antes de crear la particionada.
DO $m16e$
DECLARE
  i RECORD;
BEGIN
  IF (SELECT c.relkind FROM pg_class c WHERE c.oid = to_regclass('aportes.webhook_pasarela')) = 'r' THEN
    PERFORM set_config('lock_timeout', '20s', true);
    BEGIN
      LOCK TABLE aportes.webhook_pasarela IN ACCESS EXCLUSIVE MODE;
    EXCEPTION WHEN lock_not_available THEN
      RAISE EXCEPTION 'M16 expand: sin lock sobre aportes.webhook_pasarela en %; no se toca nada', current_setting('lock_timeout');
    END;
    IF to_regclass('aportes.webhook_pasarela_previa') IS NOT NULL THEN
      RAISE EXCEPTION 'M16 expand: ya existe aportes.webhook_pasarela_previa y webhook_pasarela no esta particionada; resolver a mano';
    END IF;
    ALTER TABLE aportes.webhook_pasarela RENAME TO webhook_pasarela_previa;
    FOR i IN SELECT ic.relname FROM pg_index x JOIN pg_class ic ON ic.oid = x.indexrelid
              WHERE x.indrelid = 'aportes.webhook_pasarela_previa'::regclass LOOP
      EXECUTE format('ALTER INDEX aportes.%I RENAME TO %I', i.relname, i.relname || '_previa');
    END LOOP;
    IF to_regclass('aportes.historial_estado_webhook') IS NOT NULL THEN
      ALTER TABLE aportes.historial_estado_webhook DROP CONSTRAINT IF EXISTS fk_historial_estado_webhook_webhook_id;
    END IF;
    RAISE NOTICE 'M16 expand: webhook_pasarela apartada como webhook_pasarela_previa (% filas, ninguna borrada)',
      (SELECT count(*) FROM aportes.webhook_pasarela_previa);
  END IF;
END $m16e$;

CREATE TABLE IF NOT EXISTS aportes.webhook_pasarela (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  proveedor_id                       UUID NOT NULL,
  evento                             VARCHAR(60) NOT NULL,
  payload_crudo                      JSONB NOT NULL,
  firma                              VARCHAR(255) NOT NULL,
  firma_valida                       BOOLEAN DEFAULT FALSE NOT NULL,
  recibido_en                        TIMESTAMPTZ DEFAULT now() NOT NULL,
  procesado_en                       TIMESTAMPTZ,
  intentos_procesamiento             SMALLINT DEFAULT 0 NOT NULL,
  estado                             VARCHAR(15) NOT NULL,
  clave_idempotencia                 VARCHAR(120) NOT NULL,
  error_procesamiento                TEXT,
  pago_id                            UUID,
  CONSTRAINT pk_webhook_pasarela PRIMARY KEY (id, recibido_en),
  CONSTRAINT ck_webhook_pasarela_estado CHECK (estado IN ('DESCARTADO', 'DUPLICADO', 'FALLIDO', 'PROCESADO', 'RECIBIDO'))
) PARTITION BY RANGE (recibido_en);

CREATE TABLE IF NOT EXISTS aportes.webhook_pasarela_desborde
  PARTITION OF aportes.webhook_pasarela DEFAULT;

DO $$
DECLARE
  d DATE := date_trunc('year', current_date)::date;
  desde TIMESTAMPTZ;
BEGIN
  FOR i IN 0..23 LOOP
    SELECT (regexp_match(pg_get_expr(c.relpartbound, c.oid), 'TO \(''([^'']+)''\)'))[1]::timestamptz
      INTO desde FROM pg_class c
     WHERE c.oid = to_regclass('aportes.webhook_pasarela_' || to_char(d + ((i - 1) || ' month')::interval, 'YYYYMM'));
    EXECUTE format(
      'CREATE TABLE IF NOT EXISTS aportes.webhook_pasarela_%s PARTITION OF aportes.webhook_pasarela FOR VALUES FROM (%L) TO (%L)',
      to_char(d + (i || ' month')::interval, 'YYYYMM'),
      coalesce(desde, (d + (i || ' month')::interval) AT TIME ZONE 'UTC'),
      (d + ((i + 1) || ' month')::interval) AT TIME ZONE 'UTC');
  END LOOP;
END $$;

-- F1.L1.M16 · MIGRATE: copia idempotente (por id + recibido_en) desde la previa, con conteos.
DO $m16c$
DECLARE
  m RECORD;
  n_origen BIGINT;
  n_antes BIGINT;
  n_copiadas BIGINT := 0;
  n_despues BIGINT;
  n_faltan BIGINT;
BEGIN
  IF to_regclass('aportes.webhook_pasarela_previa') IS NULL THEN
    RETURN;
  END IF;
  PERFORM set_config('row_security', 'off', true);
  -- Una particion por cada mes con datos dentro de la ventana de 24 meses (lo anterior va al desborde).
  FOR m IN SELECT DISTINCT date_trunc('month', recibido_en AT TIME ZONE 'UTC')::date AS mes
             FROM aportes.webhook_pasarela_previa
            WHERE recibido_en >= now() - interval '24 months' AND recibido_en < now() + interval '3 months' LOOP
    EXECUTE format('CREATE TABLE IF NOT EXISTS aportes.webhook_pasarela_%s PARTITION OF aportes.webhook_pasarela '
                   'FOR VALUES FROM (%L) TO (%L)', to_char(m.mes, 'YYYYMM'),
                   m.mes::timestamp AT TIME ZONE 'UTC', (m.mes + interval '1 month') AT TIME ZONE 'UTC');
  END LOOP;
  SELECT count(*) INTO n_origen FROM aportes.webhook_pasarela_previa;
  SELECT count(*) INTO n_antes FROM aportes.webhook_pasarela;
  IF n_antes < n_origen THEN
    INSERT INTO aportes.webhook_pasarela (id, proveedor_id, evento, payload_crudo, firma, firma_valida, recibido_en, procesado_en, intentos_procesamiento, estado, clave_idempotencia, error_procesamiento, pago_id)
    SELECT id, proveedor_id, evento, payload_crudo, firma, firma_valida, recibido_en, procesado_en, intentos_procesamiento, estado, clave_idempotencia, error_procesamiento, pago_id FROM aportes.webhook_pasarela_previa
    ON CONFLICT (id, recibido_en) DO NOTHING;
    GET DIAGNOSTICS n_copiadas = ROW_COUNT;
  END IF;
  SELECT count(*) INTO n_despues FROM aportes.webhook_pasarela;
  SELECT count(*) INTO n_faltan FROM aportes.webhook_pasarela_previa o
   WHERE NOT EXISTS (SELECT 1 FROM aportes.webhook_pasarela d WHERE d.id = o.id AND d.recibido_en = o.recibido_en);
  RAISE NOTICE 'M16 migrate: origen=% destino_antes=% copiadas=% destino_despues=% faltan=%',
    n_origen, n_antes, n_copiadas, n_despues, n_faltan;
  IF n_faltan > 0 THEN
    RAISE EXCEPTION 'M16 migrate: % filas de webhook_pasarela_previa no quedaron en la particionada', n_faltan;
  END IF;
END $m16c$;

COMMENT ON TABLE aportes.webhook_pasarela IS 'Módulo 03 — Aportes, Pagos QR y Conciliación. [append-only] Cada notificación que la pasarela envía al sistema, guardada en crudo antes de procesarla.';
COMMENT ON COLUMN aportes.webhook_pasarela.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN aportes.webhook_pasarela.proveedor_id IS 'FK, IDX';
COMMENT ON COLUMN aportes.webhook_pasarela.recibido_en IS 'IDX';
COMMENT ON COLUMN aportes.webhook_pasarela.procesado_en IS 'NULL';
COMMENT ON COLUMN aportes.webhook_pasarela.estado IS 'CK, IDX';
COMMENT ON COLUMN aportes.webhook_pasarela.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
COMMENT ON COLUMN aportes.webhook_pasarela.error_procesamiento IS 'NULL';
COMMENT ON COLUMN aportes.webhook_pasarela.pago_id IS 'FK, NULL';
