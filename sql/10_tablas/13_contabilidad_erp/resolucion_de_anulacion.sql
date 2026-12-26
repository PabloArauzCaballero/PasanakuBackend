-- resolucion_de_anulacion · módulo 13 — Contabilidad Financiera y ERP
-- clase de dominio: ResolucionDeAnulacion
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS erp.resolucion_de_anulacion (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  anulacion_de_documento_id          UUID NOT NULL,
  resultado                          VARCHAR(12) NOT NULL,
  resuelta_por                       UUID NOT NULL,
  resuelta_en                        TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_resolucion_de_anulacion PRIMARY KEY (id),
  CONSTRAINT ck_resolucion_de_anulacion_resultado CHECK (resultado IN ('CONFIRMADA', 'DESCARTADA'))
);

COMMENT ON TABLE erp.resolucion_de_anulacion IS 'Módulo 13 — Contabilidad Financiera y ERP. [append-only] Quién la confirmó o la descartó. Una sola por pedido, y la confirma otra persona.';
COMMENT ON COLUMN erp.resolucion_de_anulacion.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN erp.resolucion_de_anulacion.anulacion_de_documento_id IS 'FK, UQ';
COMMENT ON COLUMN erp.resolucion_de_anulacion.resultado IS 'CK';
COMMENT ON COLUMN erp.resolucion_de_anulacion.resuelta_por IS 'FK, IDX';
