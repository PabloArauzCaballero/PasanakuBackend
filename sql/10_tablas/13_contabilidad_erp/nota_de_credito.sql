-- nota_de_credito · módulo 13 — Contabilidad Financiera y ERP
-- clase de dominio: NotaDeCredito
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS erp.nota_de_credito (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  cuenta_por_cobrar_id               UUID NOT NULL,
  monto                              NUMERIC(14,2) NOT NULL,
  moneda                             CHAR(3) NOT NULL,
  emitida_en                         TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_nota_de_credito PRIMARY KEY (id),
  CONSTRAINT ck_nota_de_credito_monto CHECK (monto > 0)
);

COMMENT ON TABLE erp.nota_de_credito IS 'Módulo 13 — Contabilidad Financiera y ERP. [append-only] Lo que se le baja a una cuenta por cobrar porque se facturó de más. Su identificador es el de la corrección que la pidió: la misma no entra dos veces. La cuenta no se toca.';
COMMENT ON COLUMN erp.nota_de_credito.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN erp.nota_de_credito.cuenta_por_cobrar_id IS 'FK, IDX';
COMMENT ON COLUMN erp.nota_de_credito.monto IS 'CK: > 0';
COMMENT ON COLUMN erp.nota_de_credito.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
