-- resolucion_de_cuenta_de_proveedor · módulo 13 — Contabilidad Financiera y ERP
-- clase de dominio: ResolucionDeCuentaDeProveedor
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS erp.resolucion_de_cuenta_de_proveedor (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  cuenta_de_proveedor_id             UUID NOT NULL,
  resultado                          VARCHAR(12) NOT NULL,
  resuelta_por                       UUID NOT NULL,
  resuelta_en                        TIMESTAMPTZ NOT NULL,
  pagable_desde                      TIMESTAMPTZ,
  CONSTRAINT pk_resolucion_de_cuenta_de_proveedor PRIMARY KEY (id),
  CONSTRAINT ck_resolucion_de_cuenta_de_proveedor_resultado CHECK (resultado IN ('CONFIRMADA', 'DESCARTADA'))
);

COMMENT ON TABLE erp.resolucion_de_cuenta_de_proveedor IS 'Módulo 13 — Contabilidad Financiera y ERP. [append-only] Quién confirmó o descartó esa cuenta: otra persona que quien la propuso. Dice desde cuándo se le puede pagar.';
COMMENT ON COLUMN erp.resolucion_de_cuenta_de_proveedor.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN erp.resolucion_de_cuenta_de_proveedor.cuenta_de_proveedor_id IS 'FK, UQ';
COMMENT ON COLUMN erp.resolucion_de_cuenta_de_proveedor.resultado IS 'CK';
COMMENT ON COLUMN erp.resolucion_de_cuenta_de_proveedor.resuelta_por IS 'FK, IDX';
COMMENT ON COLUMN erp.resolucion_de_cuenta_de_proveedor.pagable_desde IS 'NULL';
