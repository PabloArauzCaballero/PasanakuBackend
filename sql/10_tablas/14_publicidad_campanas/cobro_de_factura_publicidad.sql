-- cobro_de_factura_publicidad · módulo 14 — Publicidad y Campañas
-- clase de dominio: CobroDeFacturaPublicidad
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.cobro_de_factura_publicidad (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  factura_publicidad_id              UUID,
  cobrado_en                         TIMESTAMPTZ,
  acreditada_en                      TIMESTAMPTZ,
  CONSTRAINT pk_cobro_de_factura_publicidad PRIMARY KEY (id)
);

COMMENT ON TABLE publicidad.cobro_de_factura_publicidad IS 'Módulo 14 — Publicidad y Campañas. lo que publicidad sabe del cobro de cada factura, a partir de los avisos de erp.

Para qué sirve: no dejar corregir una factura que ya tiene un cobro.';
COMMENT ON COLUMN publicidad.cobro_de_factura_publicidad.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.cobro_de_factura_publicidad.factura_publicidad_id IS 'la factura; vacío si el cobro llegó antes que el aviso de su cuenta.';
COMMENT ON COLUMN publicidad.cobro_de_factura_publicidad.cobrado_en IS 'cuándo se supo del primer cobro; vacío si todavía no hubo.';
COMMENT ON COLUMN publicidad.cobro_de_factura_publicidad.acreditada_en IS 'NULL';
