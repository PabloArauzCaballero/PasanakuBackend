-- reverso_sin_recargo · módulo 08 — Garantía, Incumplimiento, Cobranza y Sanciones
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS garantia.reverso_sin_recargo (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  transaccion_original_id            UUID NOT NULL,
  transaccion_reverso_id             UUID NOT NULL,
  correlation_id                     UUID NOT NULL,
  recibido_en                        TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_reverso_sin_recargo PRIMARY KEY (id)
);

COMMENT ON TABLE garantia.reverso_sin_recargo IS 'Módulo 08 — Garantía, Incumplimiento, Cobranza y Sanciones. [append-only] El reverso de una transacción de billetera que llegó cuando el fondo todavía no tenía anotado el recargo que revierte.';
COMMENT ON COLUMN garantia.reverso_sin_recargo.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN garantia.reverso_sin_recargo.transaccion_original_id IS 'UK';
