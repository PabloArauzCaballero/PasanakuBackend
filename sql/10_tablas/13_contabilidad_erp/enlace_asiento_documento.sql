-- enlace_asiento_documento · módulo 13 — Contabilidad Financiera y ERP
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS erp.enlace_asiento_documento (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  origen_tipo                        VARCHAR(20) NOT NULL,
  origen_id                          UUID NOT NULL,
  hecho                              VARCHAR(30) NOT NULL,
  asiento_contable_id                UUID NOT NULL,
  enlazado_en                        TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_enlace_asiento_documento PRIMARY KEY (id)
);

COMMENT ON TABLE erp.enlace_asiento_documento IS 'Módulo 13 — Contabilidad Financiera y ERP. [append-only] Qué asiento del libro corresponde a cada hecho de un documento del ERP.';
COMMENT ON COLUMN erp.enlace_asiento_documento.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN erp.enlace_asiento_documento.origen_tipo IS 'UQ+origen_id+hecho';
COMMENT ON COLUMN erp.enlace_asiento_documento.asiento_contable_id IS 'FK, UQ, M3';
