-- archivo_de_factura · módulo 13 — Contabilidad Financiera y ERP
-- clase de dominio: ArchivoDeFactura
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS erp.archivo_de_factura (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  factura_proveedor_id               UUID NOT NULL,
  clave_objeto                       VARCHAR(255) NOT NULL,
  hash_sha256                        CHAR(64) NOT NULL,
  tipo_contenido                     VARCHAR(40) NOT NULL,
  tamano_bytes                       INTEGER NOT NULL,
  subido_por                         UUID NOT NULL,
  subido_en                          TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_archivo_de_factura PRIMARY KEY (id),
  CONSTRAINT ck_archivo_de_factura_tamano_bytes CHECK (tamano_bytes > 0)
);

COMMENT ON TABLE erp.archivo_de_factura IS 'Módulo 13 — Contabilidad Financiera y ERP. [append-only] El papel que respalda una factura: dónde quedó guardado, su huella, quién lo subió y cuándo. No se cambia ni se borra.';
COMMENT ON COLUMN erp.archivo_de_factura.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN erp.archivo_de_factura.factura_proveedor_id IS 'FK, UQ+hash_sha256';
COMMENT ON COLUMN erp.archivo_de_factura.clave_objeto IS 'UQ';
COMMENT ON COLUMN erp.archivo_de_factura.tamano_bytes IS 'CK: > 0';
COMMENT ON COLUMN erp.archivo_de_factura.subido_por IS 'FK, IDX';
