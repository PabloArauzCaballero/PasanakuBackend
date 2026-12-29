-- decision_de_anulacion · módulo 08 — Garantía, Incumplimiento, Cobranza y Sanciones
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS garantia.decision_de_anulacion (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  propuesta_de_anulacion_id          UUID NOT NULL,
  decision                           VARCHAR(12) NOT NULL,
  propuesta_por                      UUID NOT NULL,
  decidida_por                       UUID NOT NULL,
  decidida_en                        TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_decision_de_anulacion PRIMARY KEY (id),
  CONSTRAINT ck_decision_de_anulacion_decision CHECK (decision IN ('CONFIRMADA', 'RECHAZADA'))
);

COMMENT ON TABLE garantia.decision_de_anulacion IS 'Módulo 08 — Garantía, Incumplimiento, Cobranza y Sanciones. [append-only] La respuesta a una propuesta: confirmada por otra persona, o rechazada. Una por propuesta.';
COMMENT ON COLUMN garantia.decision_de_anulacion.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN garantia.decision_de_anulacion.propuesta_de_anulacion_id IS 'FK, UQ';
COMMENT ON COLUMN garantia.decision_de_anulacion.decision IS 'CK';
COMMENT ON COLUMN garantia.decision_de_anulacion.propuesta_por IS 'FK';
COMMENT ON COLUMN garantia.decision_de_anulacion.decidida_por IS 'FK';
