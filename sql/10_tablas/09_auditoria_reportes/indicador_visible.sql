-- indicador_visible · módulo 09 — Auditoría, Reportes y Cumplimiento
-- clase de dominio: IndicadorVisible
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS auditoria.indicador_visible (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  indicador_kpi_id                   UUID NOT NULL,
  publico                            VARCHAR(10) NOT NULL,
  visible_desde                      TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_indicador_visible PRIMARY KEY (id),
  CONSTRAINT ck_indicador_visible_publico CHECK (publico IN ('AREAS', 'LIBRO'))
);

COMMENT ON TABLE auditoria.indicador_visible IS 'Módulo 09 — Auditoría, Reportes y Cumplimiento. [append-only] A qué público se le muestra cada valor de un indicador, y desde cuándo. Hay dos: los cargos que ya ven cada movimiento en el libro contable, y las demás áreas.';
COMMENT ON COLUMN auditoria.indicador_visible.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN auditoria.indicador_visible.indicador_kpi_id IS 'FK, IDX';
COMMENT ON COLUMN auditoria.indicador_visible.publico IS 'CK, UQ+indicador_kpi_id';
