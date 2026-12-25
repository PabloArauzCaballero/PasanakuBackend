-- resolucion_de_tope · módulo 13 — Contabilidad Financiera y ERP
-- clase de dominio: ResolucionDeTope
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS erp.resolucion_de_tope (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  tope_de_compra_id                  UUID NOT NULL,
  resultado                          VARCHAR(12) NOT NULL,
  resuelto_por                       UUID NOT NULL,
  resuelto_en                        TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_resolucion_de_tope PRIMARY KEY (id),
  CONSTRAINT ck_resolucion_de_tope_resultado CHECK (resultado IN ('CONFIRMADO', 'DESCARTADO'))
);

COMMENT ON TABLE erp.resolucion_de_tope IS 'Módulo 13 — Contabilidad Financiera y ERP. [append-only] Quién confirmó o descartó un cambio del tope: otra persona que quien lo propuso.';
COMMENT ON COLUMN erp.resolucion_de_tope.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN erp.resolucion_de_tope.tope_de_compra_id IS 'FK, UQ';
COMMENT ON COLUMN erp.resolucion_de_tope.resultado IS 'CK';
COMMENT ON COLUMN erp.resolucion_de_tope.resuelto_por IS 'FK, IDX';
