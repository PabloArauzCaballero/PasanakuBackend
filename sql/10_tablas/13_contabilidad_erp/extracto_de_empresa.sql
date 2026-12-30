-- extracto_de_empresa · módulo 13 — Contabilidad Financiera y ERP
-- clase de dominio: ExtractoDeEmpresa
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS erp.extracto_de_empresa (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  moneda                             CHAR(3) NOT NULL,
  desde                              DATE NOT NULL,
  hasta                              DATE NOT NULL,
  huella                             CHAR(64) NOT NULL,
  lineas                             INTEGER NOT NULL,
  cargado_por                        UUID NOT NULL,
  registrado_en                      TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_extracto_de_empresa PRIMARY KEY (id),
  CONSTRAINT ck_extracto_de_empresa_lineas CHECK (lineas > 0)
);

COMMENT ON TABLE erp.extracto_de_empresa IS 'Módulo 13 — Contabilidad Financiera y ERP. [append-only] El archivo de movimientos del banco de la empresa que alguien cargó, una sola vez.';
COMMENT ON COLUMN erp.extracto_de_empresa.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN erp.extracto_de_empresa.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
COMMENT ON COLUMN erp.extracto_de_empresa.huella IS 'UQ';
COMMENT ON COLUMN erp.extracto_de_empresa.lineas IS 'CK: > 0';
COMMENT ON COLUMN erp.extracto_de_empresa.cargado_por IS 'FK, IDX';
