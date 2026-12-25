-- aprobacion_factura_proveedor · módulo 13 — Contabilidad Financiera y ERP
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS erp.aprobacion_factura_proveedor (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  factura_proveedor_id               UUID NOT NULL,
  aprobada_por                       UUID NOT NULL,
  aprobada_en                        TIMESTAMPTZ NOT NULL,
  exige_segunda                      BOOLEAN,
  CONSTRAINT pk_aprobacion_factura_proveedor PRIMARY KEY (id)
);

COMMENT ON TABLE erp.aprobacion_factura_proveedor IS 'Módulo 13 — Contabilidad Financiera y ERP. [append-only] Quién aprobó la factura y cuándo, y si por su importe hacía falta otra firma. Una sola por factura.';
COMMENT ON COLUMN erp.aprobacion_factura_proveedor.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN erp.aprobacion_factura_proveedor.factura_proveedor_id IS 'FK, UQ';
COMMENT ON COLUMN erp.aprobacion_factura_proveedor.aprobada_por IS 'FK, IDX';
