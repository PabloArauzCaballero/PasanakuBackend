-- logro_pendiente · módulo 06 — Transparencia y Reputación
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS transparencia.logro_pendiente (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  grupo_id                           UUID NOT NULL,
  ciclo                              SMALLINT NOT NULL,
  codigo                             VARCHAR(30) NOT NULL,
  estado                             VARCHAR(15) NOT NULL,
  correlation_id                     UUID NOT NULL,
  pendiente_desde                    TIMESTAMPTZ NOT NULL,
  revisado_en                        TIMESTAMPTZ,
  resuelto_en                        TIMESTAMPTZ,
  CONSTRAINT pk_logro_pendiente PRIMARY KEY (id),
  CONSTRAINT ck_logro_pendiente_ciclo CHECK (ciclo >= 1),
  CONSTRAINT ck_logro_pendiente_estado CHECK (estado IN ('PENDIENTE', 'OTORGADO', 'NO_CORRESPONDE'))
);

COMMENT ON TABLE transparencia.logro_pendiente IS 'Módulo 06 — Transparencia y Reputación. El recordatorio de que un grupo cerró su ciclo y todavía no se puede decir si fue «Grupo perfecto», porque algún atraso tiene su expediente en proceso. Una fila por grupo, ciclo y logro (codigo), con su estado: PENDIENTE hasta que se resuelve, y después OTORGADO o NO_CORRESPONDE.';
COMMENT ON COLUMN transparencia.logro_pendiente.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN transparencia.logro_pendiente.grupo_id IS 'FK, UQ+ciclo+codigo';
COMMENT ON COLUMN transparencia.logro_pendiente.ciclo IS 'CK: >= 1';
COMMENT ON COLUMN transparencia.logro_pendiente.estado IS 'CK: PENDIENTE|OTORGADO|NO_CORRESPONDE';
COMMENT ON COLUMN transparencia.logro_pendiente.revisado_en IS 'NULL';
COMMENT ON COLUMN transparencia.logro_pendiente.resuelto_en IS 'NULL';
