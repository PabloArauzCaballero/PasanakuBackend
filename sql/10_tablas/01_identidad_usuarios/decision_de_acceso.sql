-- decision_de_acceso · módulo 01 — Identidad, Usuarios y Seguridad
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS identidad.decision_de_acceso (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  codigo                             VARCHAR(10) NOT NULL,
  aplicada_en                        TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_decision_de_acceso PRIMARY KEY (id)
);

COMMENT ON TABLE identidad.decision_de_acceso IS 'Módulo 01 — Identidad, Usuarios y Seguridad. La marca de que una decisión del dueño sobre quién hace qué ya se aplicó en esta base.';
COMMENT ON COLUMN identidad.decision_de_acceso.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN identidad.decision_de_acceso.codigo IS 'UQ';
COMMENT ON COLUMN identidad.decision_de_acceso.aplicada_en IS 'DEFAULT now()';
