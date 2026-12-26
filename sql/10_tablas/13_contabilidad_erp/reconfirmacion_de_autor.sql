-- reconfirmacion_de_autor · módulo 13 — Contabilidad Financiera y ERP
-- clase de dominio: ReconfirmacionDeAutor
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS erp.reconfirmacion_de_autor (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  documento_tipo                     VARCHAR(20) NOT NULL,
  documento_id                       UUID NOT NULL,
  reconfirmada_por                   UUID NOT NULL,
  reconfirmada_en                    TIMESTAMPTZ NOT NULL,
  motivo                             VARCHAR(300) NOT NULL,
  CONSTRAINT pk_reconfirmacion_de_autor PRIMARY KEY (id),
  CONSTRAINT ck_reconfirmacion_de_autor_documento_tipo CHECK (documento_tipo IN ('CUENTA_POR_COBRAR', 'FACTURA', 'ORDEN', 'PRESUPUESTO', 'PROVEEDOR'))
);

-- Evolucion: CHECK ampliado (ver CK_AMPLIADOS en modelo.py).
ALTER TABLE erp.reconfirmacion_de_autor DROP CONSTRAINT IF EXISTS ck_reconfirmacion_de_autor_documento_tipo;
ALTER TABLE erp.reconfirmacion_de_autor ADD CONSTRAINT ck_reconfirmacion_de_autor_documento_tipo CHECK (documento_tipo IN ('CUENTA_POR_COBRAR', 'FACTURA', 'ORDEN', 'PRESUPUESTO', 'PROVEEDOR'));

COMMENT ON TABLE erp.reconfirmacion_de_autor IS 'Módulo 13 — Contabilidad Financiera y ERP. [append-only] Quién responde por un proveedor, una orden o una factura de antes, que no decía quién la cargó.';
COMMENT ON COLUMN erp.reconfirmacion_de_autor.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN erp.reconfirmacion_de_autor.documento_tipo IS 'CK, UQ+documento_id';
COMMENT ON COLUMN erp.reconfirmacion_de_autor.reconfirmada_por IS 'FK, IDX';
