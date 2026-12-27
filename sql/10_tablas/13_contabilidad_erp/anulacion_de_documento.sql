-- anulacion_de_documento · módulo 13 — Contabilidad Financiera y ERP
-- clase de dominio: AnulacionDeDocumento
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS erp.anulacion_de_documento (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  documento_tipo                     VARCHAR(20) NOT NULL,
  documento_id                       UUID NOT NULL,
  motivo                             VARCHAR(300) NOT NULL,
  caso                               VARCHAR(15),
  numero_devolucion                  VARCHAR(40),
  sin_otra_persona                   BOOLEAN,
  solicitada_por                     UUID NOT NULL,
  solicitada_en                      TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_anulacion_de_documento PRIMARY KEY (id),
  CONSTRAINT ck_anulacion_de_documento_documento_tipo CHECK (documento_tipo IN ('COBRO', 'CUENTA_POR_COBRAR', 'FACTURA', 'PAGO')),
  CONSTRAINT ck_anulacion_de_documento_caso CHECK (caso IN ('DATO_EQUIVOCADO', 'DINERO_VOLVIO', 'NUNCA_ENTRO', 'NUNCA_SALIO'))
);

-- Evolucion: CHECK ampliado (ver CK_AMPLIADOS en modelo.py).
ALTER TABLE erp.anulacion_de_documento DROP CONSTRAINT IF EXISTS ck_anulacion_de_documento_documento_tipo;
ALTER TABLE erp.anulacion_de_documento ADD CONSTRAINT ck_anulacion_de_documento_documento_tipo CHECK (documento_tipo IN ('COBRO', 'CUENTA_POR_COBRAR', 'FACTURA', 'PAGO'));

-- Evolucion: CHECK ampliado (ver CK_AMPLIADOS en modelo.py).
ALTER TABLE erp.anulacion_de_documento DROP CONSTRAINT IF EXISTS ck_anulacion_de_documento_caso;
ALTER TABLE erp.anulacion_de_documento ADD CONSTRAINT ck_anulacion_de_documento_caso CHECK (caso IN ('DATO_EQUIVOCADO', 'DINERO_VOLVIO', 'NUNCA_ENTRO', 'NUNCA_SALIO'));

COMMENT ON TABLE erp.anulacion_de_documento IS 'Módulo 13 — Contabilidad Financiera y ERP. [append-only] Quién pidió anular una factura, un pago, una cuenta por cobrar o un cobro, y por qué. El documento no se toca.';
COMMENT ON COLUMN erp.anulacion_de_documento.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN erp.anulacion_de_documento.documento_tipo IS 'CK';
COMMENT ON COLUMN erp.anulacion_de_documento.documento_id IS 'IDX';
COMMENT ON COLUMN erp.anulacion_de_documento.caso IS 'CK, NULL';
COMMENT ON COLUMN erp.anulacion_de_documento.numero_devolucion IS 'NULL';
COMMENT ON COLUMN erp.anulacion_de_documento.solicitada_por IS 'FK, IDX';
