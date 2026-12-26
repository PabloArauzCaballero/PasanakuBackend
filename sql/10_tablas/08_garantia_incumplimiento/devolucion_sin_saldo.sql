-- devolucion_sin_saldo · módulo 08 — Garantía, Incumplimiento, Cobranza y Sanciones
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS garantia.devolucion_sin_saldo (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  fondo_id                           UUID NOT NULL,
  camino                             VARCHAR(30) NOT NULL,
  transaccion_devolucion_id          UUID NOT NULL,
  monto                              NUMERIC(14,2) NOT NULL,
  moneda                             CHAR(3) NOT NULL,
  saldo_del_fondo                    NUMERIC(16,2) DEFAULT 0 NOT NULL,
  correlation_id                     UUID NOT NULL,
  detectado_en                       TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_devolucion_sin_saldo PRIMARY KEY (id),
  CONSTRAINT ck_devolucion_sin_saldo_camino CHECK (camino IN ('REEMBOLSO', 'REVERSO_TRANSACCION'))
);

COMMENT ON TABLE garantia.devolucion_sin_saldo IS 'Módulo 08 — Garantía, Incumplimiento, Cobranza y Sanciones. [append-only] Un recargo por mora que ya se le devolvió a la persona, pero que el fondo no pudo descontar porque ya lo había gastado.';
COMMENT ON COLUMN garantia.devolucion_sin_saldo.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN garantia.devolucion_sin_saldo.fondo_id IS 'FK, IDX';
COMMENT ON COLUMN garantia.devolucion_sin_saldo.camino IS 'CK';
COMMENT ON COLUMN garantia.devolucion_sin_saldo.transaccion_devolucion_id IS 'UK';
COMMENT ON COLUMN garantia.devolucion_sin_saldo.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
