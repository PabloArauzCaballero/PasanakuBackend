-- cuenta_de_proveedor · módulo 13 — Contabilidad Financiera y ERP
-- clase de dominio: CuentaDeProveedor
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS erp.cuenta_de_proveedor (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  tercero_comercial_id               UUID NOT NULL,
  entidad_financiera                 VARCHAR(60) NOT NULL,
  tipo_cuenta                        VARCHAR(15) NOT NULL,
  numero_cuenta_cifrado              VARCHAR(255) NOT NULL,
  version_llave                      SMALLINT NOT NULL,
  numero_enmascarado                 VARCHAR(30) NOT NULL,
  moneda                             CHAR(3) NOT NULL,
  motivo                             VARCHAR(300) NOT NULL,
  propuesta_por                      UUID NOT NULL,
  propuesta_en                       TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_cuenta_de_proveedor PRIMARY KEY (id),
  CONSTRAINT ck_cuenta_de_proveedor_tipo_cuenta CHECK (tipo_cuenta IN ('AHORRO', 'CORRIENTE'))
);

COMMENT ON TABLE erp.cuenta_de_proveedor IS 'Módulo 13 — Contabilidad Financiera y ERP. [append-only] La cuenta bancaria donde cobra un proveedor. El número va cifrado y se muestra enmascarado; cambiarla es agregar otra.';
COMMENT ON COLUMN erp.cuenta_de_proveedor.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN erp.cuenta_de_proveedor.tercero_comercial_id IS 'FK, IDX';
COMMENT ON COLUMN erp.cuenta_de_proveedor.tipo_cuenta IS 'CK';
COMMENT ON COLUMN erp.cuenta_de_proveedor.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
COMMENT ON COLUMN erp.cuenta_de_proveedor.propuesta_por IS 'FK, IDX';
