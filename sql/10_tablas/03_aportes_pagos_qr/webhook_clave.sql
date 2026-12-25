-- webhook_clave · módulo 03 — Aportes, Pagos QR y Conciliación
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS aportes.webhook_clave (
  proveedor_id                       UUID DEFAULT gen_random_uuid() NOT NULL,
  clave_idempotencia                 VARCHAR(120) NOT NULL,
  webhook_id                         UUID NOT NULL,
  recibido_en                        TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_webhook_clave PRIMARY KEY (proveedor_id, clave_idempotencia)
);

-- F1.L1.M16 · MIGRATE: la clave global de cada aviso copiado (idempotente; aborta si falta una).
DO $m16k$
DECLARE
  n_faltan BIGINT;
BEGIN
  IF to_regclass('aportes.webhook_pasarela_previa') IS NULL THEN
    RETURN;
  END IF;
  IF (SELECT count(*) FROM aportes.webhook_clave) < (SELECT count(*) FROM aportes.webhook_pasarela) THEN
    INSERT INTO aportes.webhook_clave (proveedor_id, clave_idempotencia, webhook_id, recibido_en)
    SELECT proveedor_id, clave_idempotencia, id, recibido_en FROM aportes.webhook_pasarela
    ON CONFLICT (proveedor_id, clave_idempotencia) DO NOTHING;
  END IF;
  SELECT count(*) INTO n_faltan FROM aportes.webhook_pasarela w
   WHERE NOT EXISTS (SELECT 1 FROM aportes.webhook_clave c
                      WHERE c.proveedor_id = w.proveedor_id AND c.clave_idempotencia = w.clave_idempotencia);
  RAISE NOTICE 'M16 migrate: webhook_clave=% avisos_sin_clave=%', (SELECT count(*) FROM aportes.webhook_clave), n_faltan;
  IF n_faltan > 0 THEN
    RAISE EXCEPTION 'M16 migrate: % avisos quedaron sin su clave de idempotencia', n_faltan;
  END IF;
END $m16k$;

COMMENT ON TABLE aportes.webhook_clave IS 'Módulo 03 — Aportes, Pagos QR y Conciliación. El índice de deduplicación de los avisos de la pasarela: una fila por (proveedor, clave del evento), con el aviso al que pertenece y el mes en que llegó.';
COMMENT ON COLUMN aportes.webhook_clave.proveedor_id IS 'PK';
COMMENT ON COLUMN aportes.webhook_clave.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
COMMENT ON COLUMN aportes.webhook_clave.webhook_id IS 'IDX';
COMMENT ON COLUMN aportes.webhook_clave.recibido_en IS 'IDX';
