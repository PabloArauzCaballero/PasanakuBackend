-- progreso_tutorial · módulo 01 — Identidad, Usuarios y Seguridad
-- clase de dominio: ProgresoTutorial
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS identidad.progreso_tutorial (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  usuario_id                         UUID NOT NULL,
  tutorial_id                        VARCHAR(64) NOT NULL,
  version                            VARCHAR(16) NOT NULL,
  estado                             VARCHAR(15) NOT NULL,
  paso_id                            VARCHAR(64),
  indice                             INTEGER NOT NULL,
  iniciado_en                        TIMESTAMPTZ NOT NULL,
  terminado_en                       TIMESTAMPTZ,
  ultima_interaccion                 TIMESTAMPTZ NOT NULL,
  repeticiones                       INTEGER NOT NULL,
  CONSTRAINT pk_progreso_tutorial PRIMARY KEY (id),
  CONSTRAINT ck_progreso_tutorial_estado CHECK (estado IN ('pendiente', 'en-progreso', 'completado', 'omitido')),
  CONSTRAINT ck_progreso_tutorial_indice CHECK (indice >= 0),
  CONSTRAINT ck_progreso_tutorial_repeticiones CHECK (repeticiones >= 0)
);

COMMENT ON TABLE identidad.progreso_tutorial IS 'Módulo 01 — Identidad, Usuarios y Seguridad. El avance de una persona en cada tutorial guiado: estado, paso actual, repeticiones y última interacción. Una fila por (usuario, tutorial).';
COMMENT ON COLUMN identidad.progreso_tutorial.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN identidad.progreso_tutorial.usuario_id IS 'FK, IDX';
COMMENT ON COLUMN identidad.progreso_tutorial.tutorial_id IS 'UQ+usuario_id';
COMMENT ON COLUMN identidad.progreso_tutorial.estado IS 'CK: pendiente|en-progreso|completado|omitido';
COMMENT ON COLUMN identidad.progreso_tutorial.paso_id IS 'NULL';
COMMENT ON COLUMN identidad.progreso_tutorial.indice IS 'CK: >= 0';
COMMENT ON COLUMN identidad.progreso_tutorial.terminado_en IS 'NULL';
COMMENT ON COLUMN identidad.progreso_tutorial.repeticiones IS 'CK: >= 0';
