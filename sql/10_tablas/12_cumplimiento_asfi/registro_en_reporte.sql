-- registro_en_reporte · módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS cumplimiento.registro_en_reporte (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  reporte_regulatorio_id             UUID NOT NULL,
  registro_operacion_id              UUID NOT NULL,
  incluido_en                        TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_registro_en_reporte PRIMARY KEY (id)
);

COMMENT ON TABLE cumplimiento.registro_en_reporte IS 'Módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero. [append-only] Qué registros de operaciones entraron en cada reporte regulatorio.';
COMMENT ON COLUMN cumplimiento.registro_en_reporte.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN cumplimiento.registro_en_reporte.reporte_regulatorio_id IS 'FK, IDX';
COMMENT ON COLUMN cumplimiento.registro_en_reporte.registro_operacion_id IS 'FK, IDX';
