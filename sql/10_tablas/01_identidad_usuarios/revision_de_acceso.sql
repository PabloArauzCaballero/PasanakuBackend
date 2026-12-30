-- revision_de_acceso · módulo 01 — Identidad, Usuarios y Seguridad
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS identidad.revision_de_acceso (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  revisada_por                       UUID NOT NULL,
  revisada_en                        TIMESTAMPTZ NOT NULL,
  asignaciones_vivas                 INTEGER NOT NULL,
  asignaciones_sin_uso               INTEGER NOT NULL,
  dias_sin_uso                       INTEGER NOT NULL,
  observacion                        VARCHAR(200),
  clave_idempotencia                 VARCHAR(80) NOT NULL,
  CONSTRAINT pk_revision_de_acceso PRIMARY KEY (id),
  CONSTRAINT ck_revision_de_acceso_asignaciones_vivas CHECK (asignaciones_vivas >= 0),
  CONSTRAINT ck_revision_de_acceso_asignaciones_sin_uso CHECK (asignaciones_sin_uso >= 0),
  CONSTRAINT ck_revision_de_acceso_dias_sin_uso CHECK (dias_sin_uso >= 1)
);

COMMENT ON TABLE identidad.revision_de_acceso IS 'Módulo 01 — Identidad, Usuarios y Seguridad. [append-only] La constancia de que una persona revisó quién tiene acceso a qué: quién, cuándo y cuántos accesos vivos y sin uso había.';
COMMENT ON COLUMN identidad.revision_de_acceso.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN identidad.revision_de_acceso.revisada_por IS 'FK, IDX';
COMMENT ON COLUMN identidad.revision_de_acceso.revisada_en IS 'IDX';
COMMENT ON COLUMN identidad.revision_de_acceso.asignaciones_vivas IS 'CK: >= 0';
COMMENT ON COLUMN identidad.revision_de_acceso.asignaciones_sin_uso IS 'CK: >= 0';
COMMENT ON COLUMN identidad.revision_de_acceso.dias_sin_uso IS 'CK: >= 1';
COMMENT ON COLUMN identidad.revision_de_acceso.observacion IS 'NULL';
COMMENT ON COLUMN identidad.revision_de_acceso.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
