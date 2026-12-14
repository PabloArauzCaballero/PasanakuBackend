-- elemento_catalogo_operativo · módulo 09 — Auditoría, Reportes y Cumplimiento
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS auditoria.elemento_catalogo_operativo (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  catalogo_operativo_id              UUID NOT NULL,
  clave                              VARCHAR(40) NOT NULL,
  codigo                             VARCHAR(60) NOT NULL,
  nombre                             VARCHAR(120) NOT NULL,
  descripcion                        VARCHAR(400) NOT NULL,
  activo                             BOOLEAN DEFAULT FALSE NOT NULL,
  orden                              INTEGER NOT NULL,
  atributos                          JSONB,
  vigente_desde                      TIMESTAMPTZ NOT NULL,
  actualizado_en                     TIMESTAMPTZ NOT NULL,
  actualizado_por                    UUID,
  dado_de_baja_en                    TIMESTAMPTZ,
  version                            INTEGER DEFAULT 0 NOT NULL,
  CONSTRAINT pk_elemento_catalogo_operativo PRIMARY KEY (id),
  CONSTRAINT ck_elemento_catalogo_operativo_orden CHECK (orden >= 0)
);

COMMENT ON TABLE auditoria.elemento_catalogo_operativo IS 'Módulo 09 — Auditoría, Reportes y Cumplimiento. Un valor persistido de un catálogo, con código, nombre, descripción, orden, atributos y estado activo. Conserva quién lo actualizó, cuándo y su versión.';
COMMENT ON COLUMN auditoria.elemento_catalogo_operativo.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN auditoria.elemento_catalogo_operativo.catalogo_operativo_id IS 'FK, IDX';
COMMENT ON COLUMN auditoria.elemento_catalogo_operativo.clave IS 'UQ+catalogo_operativo_id';
COMMENT ON COLUMN auditoria.elemento_catalogo_operativo.codigo IS 'UQ+catalogo_operativo_id';
COMMENT ON COLUMN auditoria.elemento_catalogo_operativo.orden IS 'CK: >= 0';
COMMENT ON COLUMN auditoria.elemento_catalogo_operativo.atributos IS 'NULL';
COMMENT ON COLUMN auditoria.elemento_catalogo_operativo.vigente_desde IS 'Desde cuándo rige esta versión de la fila: las condiciones se versionan, no se pisan.';
COMMENT ON COLUMN auditoria.elemento_catalogo_operativo.actualizado_por IS 'FK, NULL';
COMMENT ON COLUMN auditoria.elemento_catalogo_operativo.dado_de_baja_en IS 'NULL';
