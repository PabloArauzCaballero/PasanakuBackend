-- aviso_de_umbral · módulo 09 — Auditoría, Reportes y Cumplimiento
-- clase de dominio: AvisoDeUmbral
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS auditoria.aviso_de_umbral (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  persona_id                         UUID NOT NULL,
  codigo                             VARCHAR(40) NOT NULL,
  unidad                             VARCHAR(15) NOT NULL,
  sentido                            VARCHAR(5) NOT NULL,
  umbral                             NUMERIC(16,4) NOT NULL,
  activo                             BOOLEAN DEFAULT FALSE NOT NULL,
  creado_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_aviso_de_umbral PRIMARY KEY (id),
  CONSTRAINT ck_aviso_de_umbral_sentido CHECK (sentido IN ('BAJO', 'SOBRE'))
);

COMMENT ON TABLE auditoria.aviso_de_umbral IS 'Módulo 09 — Auditoría, Reportes y Cumplimiento. Poder demostrar todo lo anterior ante un reclamo o un regulador';
COMMENT ON COLUMN auditoria.aviso_de_umbral.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN auditoria.aviso_de_umbral.persona_id IS 'UQ+codigo, IDX';
COMMENT ON COLUMN auditoria.aviso_de_umbral.sentido IS 'CK';
