-- segunda_aprobacion_factura · módulo 13 — Contabilidad Financiera y ERP
-- clase de dominio: SegundaAprobacionFactura
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS erp.segunda_aprobacion_factura (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  factura_proveedor_id               UUID NOT NULL,
  aprobada_por                       UUID NOT NULL,
  aprobada_en                        TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_segunda_aprobacion_factura PRIMARY KEY (id)
);

COMMENT ON TABLE erp.segunda_aprobacion_factura IS 'Módulo 13 — Contabilidad Financiera y ERP. [append-only] La otra firma de una compra grande: una persona distinta de todas las demás.';
COMMENT ON COLUMN erp.segunda_aprobacion_factura.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN erp.segunda_aprobacion_factura.factura_proveedor_id IS 'FK, UQ';
COMMENT ON COLUMN erp.segunda_aprobacion_factura.aprobada_por IS 'FK, IDX';
