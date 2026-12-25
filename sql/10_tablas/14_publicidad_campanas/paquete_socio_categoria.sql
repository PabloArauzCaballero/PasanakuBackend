-- paquete_socio_categoria · módulo 14 — Publicidad y Campañas
-- clase de dominio: PaqueteSocioCategoria
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.paquete_socio_categoria (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  paquete_socio_id                   UUID NOT NULL,
  categoria_id                       UUID NOT NULL,
  agregada_en                        TIMESTAMPTZ NOT NULL,
  retirada_en                        TIMESTAMPTZ,
  CONSTRAINT pk_paquete_socio_categoria PRIMARY KEY (id)
);

COMMENT ON TABLE publicidad.paquete_socio_categoria IS 'Módulo 14 — Publicidad y Campañas. una categoría de la tienda incluida en un paquete.

Para qué sirve: limitar en qué rubros vende un negocio.';
COMMENT ON COLUMN publicidad.paquete_socio_categoria.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.paquete_socio_categoria.paquete_socio_id IS 'el paquete.';
COMMENT ON COLUMN publicidad.paquete_socio_categoria.categoria_id IS 'la categoría.';
COMMENT ON COLUMN publicidad.paquete_socio_categoria.agregada_en IS 'cuándo se incluyó.';
COMMENT ON COLUMN publicidad.paquete_socio_categoria.retirada_en IS 'cuándo se sacó; vacío mientras está incluida.';
