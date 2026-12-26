-- indicador_kpi · módulo 09 — Auditoría, Reportes y Cumplimiento
-- clase de dominio: IndicadorKPI
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS auditoria.indicador_kpi (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  definicion_indicador_id            UUID NOT NULL,
  codigo                             VARCHAR(40) NOT NULL,
  nombre                             VARCHAR(80) NOT NULL,
  valor                              NUMERIC(16,4) NOT NULL,
  unidad                             VARCHAR(15) NOT NULL,
  dimension                          VARCHAR(20) NOT NULL,
  dimension_id                       UUID,
  periodo                            VARCHAR(10) NOT NULL,
  meta                               NUMERIC(16,4),
  variacion_periodo_anterior         NUMERIC(8,4),
  provisorio                         BOOLEAN DEFAULT FALSE NOT NULL,
  casos                              INTEGER,
  personas                           INTEGER,
  margen                             NUMERIC(8,2),
  es_saldo                           BOOLEAN DEFAULT FALSE NOT NULL,
  solo_libro                         BOOLEAN DEFAULT FALSE NOT NULL,
  cantidad_correcciones              SMALLINT DEFAULT 0 NOT NULL,
  calculado_en                       TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_indicador_kpi PRIMARY KEY (id),
  CONSTRAINT ck_indicador_kpi_dimension CHECK (dimension IN ('GLOBAL', 'POR_GRUPO', 'POR_ORGANIZADOR'))
);

COMMENT ON TABLE auditoria.indicador_kpi IS 'Módulo 09 — Auditoría, Reportes y Cumplimiento. [append-only] Los indicadores de negocio de la plataforma, por dimensión y período.';
COMMENT ON COLUMN auditoria.indicador_kpi.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN auditoria.indicador_kpi.definicion_indicador_id IS 'FK, IDX';
COMMENT ON COLUMN auditoria.indicador_kpi.codigo IS 'UQ+dimension+dimension_id+periodo+definicion_indicador_id+unidad+cantidad_correcciones';
COMMENT ON COLUMN auditoria.indicador_kpi.dimension IS 'CK';
COMMENT ON COLUMN auditoria.indicador_kpi.dimension_id IS 'NULL';
COMMENT ON COLUMN auditoria.indicador_kpi.meta IS 'NULL';
COMMENT ON COLUMN auditoria.indicador_kpi.variacion_periodo_anterior IS 'NULL';
COMMENT ON COLUMN auditoria.indicador_kpi.casos IS 'NULL';
