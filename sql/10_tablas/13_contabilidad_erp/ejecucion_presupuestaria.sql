-- ejecucion_presupuestaria · módulo 13 — Contabilidad Financiera y ERP
-- clase de dominio: EjecucionPresupuestaria
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS erp.ejecucion_presupuestaria (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  factura_proveedor_id               UUID NOT NULL,
  partida_presupuestaria_id          UUID NOT NULL,
  movimiento                         VARCHAR(12) NOT NULL,
  monto                              NUMERIC(14,2) NOT NULL,
  moneda                             CHAR(3) NOT NULL,
  registrada_en                      TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_ejecucion_presupuestaria PRIMARY KEY (id),
  CONSTRAINT ck_ejecucion_presupuestaria_movimiento CHECK (movimiento IN ('DEVOLUCION', 'IMPUTACION')),
  CONSTRAINT ck_ejecucion_presupuestaria_monto CHECK (monto > 0)
);

COMMENT ON TABLE erp.ejecucion_presupuestaria IS 'Módulo 13 — Contabilidad Financiera y ERP. [append-only] Cuánto gastó cada factura en su partida, y la devolución si la factura se anula. Una vez cada una.';
COMMENT ON COLUMN erp.ejecucion_presupuestaria.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN erp.ejecucion_presupuestaria.factura_proveedor_id IS 'FK, IDX';
COMMENT ON COLUMN erp.ejecucion_presupuestaria.partida_presupuestaria_id IS 'FK, IDX';
COMMENT ON COLUMN erp.ejecucion_presupuestaria.movimiento IS 'CK, UQ+factura_proveedor_id+partida_presupuestaria_id';
COMMENT ON COLUMN erp.ejecucion_presupuestaria.monto IS 'CK: > 0';
COMMENT ON COLUMN erp.ejecucion_presupuestaria.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
