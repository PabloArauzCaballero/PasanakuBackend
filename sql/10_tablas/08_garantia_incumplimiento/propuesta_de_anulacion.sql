-- propuesta_de_anulacion · módulo 08 — Garantía, Incumplimiento, Cobranza y Sanciones
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS garantia.propuesta_de_anulacion (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  registro_id                        UUID NOT NULL,
  numero                             SMALLINT NOT NULL,
  motivo                             VARCHAR(300) NOT NULL,
  propuesta_por                      UUID NOT NULL,
  propuesta_en                       TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_propuesta_de_anulacion PRIMARY KEY (id)
);

COMMENT ON TABLE garantia.propuesta_de_anulacion IS 'Módulo 08 — Garantía, Incumplimiento, Cobranza y Sanciones. [append-only] El pedido de una persona de Cumplimiento de anular un expediente, con su motivo. No cambia el estado ni se comunica.';
COMMENT ON COLUMN garantia.propuesta_de_anulacion.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN garantia.propuesta_de_anulacion.registro_id IS 'FK, IDX';
COMMENT ON COLUMN garantia.propuesta_de_anulacion.propuesta_por IS 'FK';
