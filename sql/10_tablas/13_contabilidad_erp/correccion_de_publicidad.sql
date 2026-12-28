-- correccion_de_publicidad · módulo 13 — Contabilidad Financiera y ERP
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS erp.correccion_de_publicidad (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  factura_publicidad_id              UUID NOT NULL,
  recibida_en                        TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_correccion_de_publicidad PRIMARY KEY (id)
);

COMMENT ON TABLE erp.correccion_de_publicidad IS 'Módulo 13 — Contabilidad Financiera y ERP. [append-only] Que publicidad corrigió una factura, anotado apenas llega. Mientras no tenga su nota_de_credito, la cuenta de esa factura no se cobra.';
COMMENT ON COLUMN erp.correccion_de_publicidad.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN erp.correccion_de_publicidad.factura_publicidad_id IS 'IDX';
