-- propuesta_grupo · módulo 02 — Grupos, Cupos, Turnos y Gobernanza
-- clase de dominio: PropuestaGrupo
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS grupos.propuesta_grupo (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  criterio_id                        UUID NOT NULL,
  monto_aporte                       NUMERIC(14,2) DEFAULT 0 NOT NULL,
  periodicidad                       VARCHAR(15) NOT NULL,
  puntaje_cohesion                   NUMERIC(5,2) NOT NULL,
  riesgo_estimado                    NUMERIC(5,2) NOT NULL,
  estado                             VARCHAR(20) NOT NULL,
  aceptaciones_recibidas             SMALLINT NOT NULL,
  expira_en                          TIMESTAMPTZ NOT NULL,
  grupo_materializado_id             UUID,
  CONSTRAINT pk_propuesta_grupo PRIMARY KEY (id),
  CONSTRAINT ck_propuesta_grupo_monto_aporte CHECK (monto_aporte >= 0),
  CONSTRAINT ck_propuesta_grupo_estado CHECK (estado IN ('ACEPTADA_PARCIAL', 'CONFIRMADA', 'DESCARTADA', 'PROPUESTA'))
);

-- Evolucion: CHECK ampliado (ver CK_AMPLIADOS en modelo.py).
ALTER TABLE grupos.propuesta_grupo DROP CONSTRAINT IF EXISTS ck_propuesta_grupo_monto_aporte;
ALTER TABLE grupos.propuesta_grupo ADD CONSTRAINT ck_propuesta_grupo_monto_aporte CHECK (monto_aporte >= 0);

COMMENT ON TABLE grupos.propuesta_grupo IS 'Módulo 02 — Grupos, Cupos, Turnos y Gobernanza. Un grupo candidato: un conjunto de postulaciones que el motor considera compatibles, todavía sin confirmar.';
COMMENT ON COLUMN grupos.propuesta_grupo.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN grupos.propuesta_grupo.criterio_id IS 'FK';
COMMENT ON COLUMN grupos.propuesta_grupo.monto_aporte IS 'CK: >= 0';
COMMENT ON COLUMN grupos.propuesta_grupo.estado IS 'CK';
COMMENT ON COLUMN grupos.propuesta_grupo.grupo_materializado_id IS 'FK, NULL';
