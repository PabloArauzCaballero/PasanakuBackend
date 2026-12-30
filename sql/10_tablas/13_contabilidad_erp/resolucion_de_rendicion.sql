-- resolucion_de_rendicion · módulo 13 — Contabilidad Financiera y ERP
-- clase de dominio: ResolucionDeRendicion
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS erp.resolucion_de_rendicion (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  rendicion_de_gastos_id             UUID NOT NULL,
  resultado                          VARCHAR(10) NOT NULL,
  motivo                             VARCHAR(300),
  resuelta_por                       UUID NOT NULL,
  resuelta_en                        TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_resolucion_de_rendicion PRIMARY KEY (id),
  CONSTRAINT ck_resolucion_de_rendicion_resultado CHECK (resultado IN ('APROBADA', 'RECHAZADA'))
);

COMMENT ON TABLE erp.resolucion_de_rendicion IS 'Módulo 13 — Contabilidad Financiera y ERP. [append-only] La aprobación o el rechazo de una rendición, dado por otra persona.';
COMMENT ON COLUMN erp.resolucion_de_rendicion.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN erp.resolucion_de_rendicion.rendicion_de_gastos_id IS 'FK, UQ';
COMMENT ON COLUMN erp.resolucion_de_rendicion.resultado IS 'CK';
COMMENT ON COLUMN erp.resolucion_de_rendicion.motivo IS 'NULL';
COMMENT ON COLUMN erp.resolucion_de_rendicion.resuelta_por IS 'FK, IDX';
