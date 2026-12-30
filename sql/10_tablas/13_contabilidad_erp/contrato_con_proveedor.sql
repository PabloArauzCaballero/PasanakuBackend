-- contrato_con_proveedor · módulo 13 — Contabilidad Financiera y ERP
-- clase de dominio: ContratoConProveedor
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS erp.contrato_con_proveedor (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  tercero_comercial_id               UUID NOT NULL,
  numero                             VARCHAR(30) NOT NULL,
  objeto                             VARCHAR(300) NOT NULL,
  fecha_inicio                       DATE NOT NULL,
  fecha_fin                          DATE NOT NULL,
  monto                              NUMERIC(14,2),
  moneda                             CHAR(3),
  reemplaza_a                        UUID,
  registrado_por                     UUID NOT NULL,
  registrado_en                      TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_contrato_con_proveedor PRIMARY KEY (id)
);

COMMENT ON TABLE erp.contrato_con_proveedor IS 'Módulo 13 — Contabilidad Financiera y ERP. [append-only] Que cerrar un mes no dependa de un Excel armado a mano';
COMMENT ON COLUMN erp.contrato_con_proveedor.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN erp.contrato_con_proveedor.tercero_comercial_id IS 'FK, IDX';
COMMENT ON COLUMN erp.contrato_con_proveedor.monto IS 'NULL';
COMMENT ON COLUMN erp.contrato_con_proveedor.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
COMMENT ON COLUMN erp.contrato_con_proveedor.reemplaza_a IS 'NULL';
COMMENT ON COLUMN erp.contrato_con_proveedor.registrado_por IS 'FK, IDX';
