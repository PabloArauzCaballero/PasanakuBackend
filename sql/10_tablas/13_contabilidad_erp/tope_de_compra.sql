-- tope_de_compra · módulo 13 — Contabilidad Financiera y ERP
-- clase de dominio: TopeDeCompra
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS erp.tope_de_compra (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  monto                              NUMERIC(14,2) NOT NULL,
  moneda                             CHAR(3) NOT NULL,
  vigente_desde                      DATE NOT NULL,
  provisorio                         BOOLEAN DEFAULT FALSE NOT NULL,
  motivo                             VARCHAR(300) NOT NULL,
  propuesto_por                      UUID,
  cancela_a                          UUID,
  propuesto_en                       TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_tope_de_compra PRIMARY KEY (id),
  CONSTRAINT ck_tope_de_compra_monto CHECK (monto > 0)
);

COMMENT ON TABLE erp.tope_de_compra IS 'Módulo 13 — Contabilidad Financiera y ERP. [append-only] Desde qué importe una compra lleva dos aprobaciones, y desde qué día rige.';
COMMENT ON COLUMN erp.tope_de_compra.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN erp.tope_de_compra.monto IS 'CK: > 0';
COMMENT ON COLUMN erp.tope_de_compra.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
COMMENT ON COLUMN erp.tope_de_compra.vigente_desde IS 'Desde cuándo rige esta versión de la fila: las condiciones se versionan, no se pisan.';
COMMENT ON COLUMN erp.tope_de_compra.provisorio IS 'def: false';
COMMENT ON COLUMN erp.tope_de_compra.propuesto_por IS 'FK, NULL';
COMMENT ON COLUMN erp.tope_de_compra.cancela_a IS 'NULL';
