-- cobro_de_factura_publicidad · módulo 14 — Publicidad y Campañas
-- clase de dominio: CobroDeFacturaPublicidad
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.cobro_de_factura_publicidad (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  factura_publicidad_id              UUID,
  cobrado_en                         TIMESTAMPTZ,
  CONSTRAINT pk_cobro_de_factura_publicidad PRIMARY KEY (id)
);

COMMENT ON TABLE publicidad.cobro_de_factura_publicidad IS 'Módulo 14 — Publicidad y Campañas. Que un partner se anuncie dentro de la app sin inventar un segundo cobro';
COMMENT ON COLUMN publicidad.cobro_de_factura_publicidad.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.cobro_de_factura_publicidad.factura_publicidad_id IS 'FK, NULL, IDX';
COMMENT ON COLUMN publicidad.cobro_de_factura_publicidad.cobrado_en IS 'NULL';
