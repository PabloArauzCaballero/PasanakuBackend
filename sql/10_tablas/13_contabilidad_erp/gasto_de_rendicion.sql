-- gasto_de_rendicion · módulo 13 — Contabilidad Financiera y ERP
-- clase de dominio: GastoDeRendicion
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS erp.gasto_de_rendicion (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  rendicion_de_gastos_id             UUID NOT NULL,
  fecha                              DATE NOT NULL,
  emisor                             VARCHAR(120),
  descripcion                        VARCHAR(160) NOT NULL,
  numero_comprobante                 VARCHAR(40) NOT NULL,
  monto                              NUMERIC(14,2) NOT NULL,
  moneda                             CHAR(3) NOT NULL,
  CONSTRAINT pk_gasto_de_rendicion PRIMARY KEY (id),
  CONSTRAINT ck_gasto_de_rendicion_monto CHECK (monto > 0)
);

COMMENT ON TABLE erp.gasto_de_rendicion IS 'Módulo 13 — Contabilidad Financiera y ERP. [append-only] Cada gasto de una rendición, con su comprobante.';
COMMENT ON COLUMN erp.gasto_de_rendicion.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN erp.gasto_de_rendicion.rendicion_de_gastos_id IS 'FK, IDX';
COMMENT ON COLUMN erp.gasto_de_rendicion.monto IS 'CK: > 0';
COMMENT ON COLUMN erp.gasto_de_rendicion.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
