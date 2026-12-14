-- catalogo_operativo · módulo 09 — Auditoría, Reportes y Cumplimiento
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS auditoria.catalogo_operativo (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  codigo                             VARCHAR(50) NOT NULL,
  nombre                             VARCHAR(120) NOT NULL,
  dueno                              VARCHAR(80) NOT NULL,
  version                            VARCHAR(20) NOT NULL,
  estado                             VARCHAR(15) NOT NULL,
  descripcion                        VARCHAR(400) NOT NULL,
  tabla_fisica                       VARCHAR(80) NOT NULL,
  base_normativa                     VARCHAR(200) NOT NULL,
  origen                             VARCHAR(15) NOT NULL,
  procedencia                        VARCHAR(300) NOT NULL,
  vigente_desde                      TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_catalogo_operativo PRIMARY KEY (id),
  CONSTRAINT ck_catalogo_operativo_estado CHECK (estado IN ('VIGENTE', 'EN_REVISION', 'OBSOLETO')),
  CONSTRAINT ck_catalogo_operativo_origen CHECK (origen IN ('OFICIAL', 'INTERNO'))
);

COMMENT ON TABLE auditoria.catalogo_operativo IS 'Módulo 09 — Auditoría, Reportes y Cumplimiento. La definición persistida de un catálogo que Sistemas administra: código, nombre, responsable, versión, estado y procedencia. Distingue catálogos internos de fuentes oficiales mediante origen, procedencia y base_normativa.';
COMMENT ON COLUMN auditoria.catalogo_operativo.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN auditoria.catalogo_operativo.codigo IS 'UQ';
COMMENT ON COLUMN auditoria.catalogo_operativo.estado IS 'CK: VIGENTE | EN_REVISION | OBSOLETO';
COMMENT ON COLUMN auditoria.catalogo_operativo.origen IS 'CK: OFICIAL | INTERNO';
COMMENT ON COLUMN auditoria.catalogo_operativo.vigente_desde IS 'Desde cuándo rige esta versión de la fila: las condiciones se versionan, no se pisan.';
