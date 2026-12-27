-- indicador_publicado · módulo 09 — Auditoría, Reportes y Cumplimiento
-- clase de dominio: IndicadorPublicado
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS auditoria.indicador_publicado (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  definicion_indicador_id            UUID NOT NULL,
  codigo                             VARCHAR(40) NOT NULL,
  unidad                             VARCHAR(15) NOT NULL,
  periodo                            VARCHAR(10) NOT NULL,
  valor                              NUMERIC(16,4) NOT NULL,
  casos                              INTEGER NOT NULL,
  publicado_en                       TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_indicador_publicado PRIMARY KEY (id)
);

COMMENT ON TABLE auditoria.indicador_publicado IS 'Módulo 09 — Auditoría, Reportes y Cumplimiento. [append-only] Lo que ven las áreas de cada indicador que tiene personas detrás: un valor por mes, publicado una semana después del cierre, y el del año, que es la suma de esos meses.';
COMMENT ON COLUMN auditoria.indicador_publicado.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN auditoria.indicador_publicado.definicion_indicador_id IS 'FK, IDX';
COMMENT ON COLUMN auditoria.indicador_publicado.codigo IS 'UQ+unidad+periodo';
