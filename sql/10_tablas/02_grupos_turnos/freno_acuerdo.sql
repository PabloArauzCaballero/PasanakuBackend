-- freno_acuerdo · módulo 02 — Grupos, Cupos, Turnos y Gobernanza
-- clase de dominio: FrenoAcuerdo
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS grupos.freno_acuerdo (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  acuerdo_id                         UUID NOT NULL,
  motivo                             VARCHAR(500) NOT NULL,
  frenado_por                        UUID NOT NULL,
  frenado_en                         TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_freno_acuerdo PRIMARY KEY (id)
);

COMMENT ON TABLE grupos.freno_acuerdo IS 'Módulo 02 — Grupos, Cupos, Turnos y Gobernanza. [append-only] La constancia de que Soporte o Riesgos frenaron una votación por abuso: cuál, por qué, quién y cuándo.';
COMMENT ON COLUMN grupos.freno_acuerdo.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN grupos.freno_acuerdo.acuerdo_id IS 'FK, UK';
