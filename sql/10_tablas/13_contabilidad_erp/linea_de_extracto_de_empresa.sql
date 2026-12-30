-- linea_de_extracto_de_empresa · módulo 13 — Contabilidad Financiera y ERP
-- clase de dominio: LineaDeExtractoDeEmpresa
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS erp.linea_de_extracto_de_empresa (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  extracto_de_empresa_id             UUID NOT NULL,
  orden                              INTEGER NOT NULL,
  fecha                              DATE NOT NULL,
  referencia                         VARCHAR(40),
  descripcion                        VARCHAR(160) NOT NULL,
  sentido                            VARCHAR(8) NOT NULL,
  monto                              NUMERIC(14,2) NOT NULL,
  moneda                             CHAR(3) NOT NULL,
  CONSTRAINT pk_linea_de_extracto_de_empresa PRIMARY KEY (id),
  CONSTRAINT ck_linea_de_extracto_de_empresa_sentido CHECK (sentido IN ('EGRESO', 'INGRESO')),
  CONSTRAINT ck_linea_de_extracto_de_empresa_monto CHECK (monto > 0)
);

COMMENT ON TABLE erp.linea_de_extracto_de_empresa IS 'Módulo 13 — Contabilidad Financiera y ERP. [append-only] Cada movimiento de ese archivo, tal como lo informó el banco.';
COMMENT ON COLUMN erp.linea_de_extracto_de_empresa.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN erp.linea_de_extracto_de_empresa.extracto_de_empresa_id IS 'FK, IDX';
COMMENT ON COLUMN erp.linea_de_extracto_de_empresa.referencia IS 'NULL';
COMMENT ON COLUMN erp.linea_de_extracto_de_empresa.sentido IS 'CK';
COMMENT ON COLUMN erp.linea_de_extracto_de_empresa.monto IS 'CK: > 0';
COMMENT ON COLUMN erp.linea_de_extracto_de_empresa.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
