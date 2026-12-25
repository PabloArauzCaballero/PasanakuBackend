-- calificacion_turno · módulo 02 — Grupos, Cupos, Turnos y Gobernanza
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS grupos.calificacion_turno (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  grupo_id                           UUID NOT NULL,
  cupo_id                            UUID NOT NULL,
  participante_id                    UUID NOT NULL,
  orden_asignado                     SMALLINT NOT NULL,
  tiene_historial                    BOOLEAN DEFAULT FALSE NOT NULL,
  puntaje                            NUMERIC(6,2),
  modelo_version                     VARCHAR(20),
  calculado_en                       TIMESTAMPTZ,
  factores                           JSONB NOT NULL,
  fecha_ingreso                      TIMESTAMPTZ DEFAULT now() NOT NULL,
  congelado_en                       TIMESTAMPTZ NOT NULL,
  correlacion_id                     UUID NOT NULL,
  CONSTRAINT pk_calificacion_turno PRIMARY KEY (id)
);

COMMENT ON TABLE grupos.calificacion_turno IS 'Módulo 02 — Grupos, Cupos, Turnos y Gobernanza. [append-only] La foto de la calificación (puntaje interno de reputación) con la que se decidió el turno de cobro de cada cupo, congelada al iniciar el grupo.';
COMMENT ON COLUMN grupos.calificacion_turno.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN grupos.calificacion_turno.grupo_id IS 'FK, IDX';
COMMENT ON COLUMN grupos.calificacion_turno.cupo_id IS 'FK';
COMMENT ON COLUMN grupos.calificacion_turno.participante_id IS 'FK';
COMMENT ON COLUMN grupos.calificacion_turno.puntaje IS 'NULL';
COMMENT ON COLUMN grupos.calificacion_turno.modelo_version IS 'NULL';
COMMENT ON COLUMN grupos.calificacion_turno.calculado_en IS 'NULL';
