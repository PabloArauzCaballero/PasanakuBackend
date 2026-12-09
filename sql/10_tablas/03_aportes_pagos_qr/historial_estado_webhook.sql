-- historial_estado_webhook · módulo 03 — Aportes, Pagos QR y Conciliación
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS aportes.historial_estado_webhook (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  webhook_id                         UUID NOT NULL,
  estado_anterior                    VARCHAR(15) NOT NULL,
  estado_nuevo                       VARCHAR(15) NOT NULL,
  error_procesamiento                TEXT,
  pago_id                            UUID,
  fecha_hora                         TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_historial_estado_webhook PRIMARY KEY (id)
);

COMMENT ON TABLE aportes.historial_estado_webhook IS 'Módulo 03 — Aportes, Pagos QR y Conciliación. [append-only] Cómo terminó de procesarse cada aviso de la pasarela: de qué estado salió (RECIBIDO), a cuál llegó (PROCESADO, DESCARTADO o FALLIDO), el motivo y el pago que acreditó, si lo hubo.';
COMMENT ON COLUMN aportes.historial_estado_webhook.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN aportes.historial_estado_webhook.webhook_id IS 'FK, IDX';
COMMENT ON COLUMN aportes.historial_estado_webhook.error_procesamiento IS 'NULL';
COMMENT ON COLUMN aportes.historial_estado_webhook.pago_id IS 'FK, NULL';
