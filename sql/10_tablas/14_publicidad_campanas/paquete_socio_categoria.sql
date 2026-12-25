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

COMMENT ON TABLE publicidad.paquete_socio_categoria IS 'Módulo 14 — Publicidad y Campañas. Que un partner se anuncie dentro de la app sin inventar un segundo cobro';
COMMENT ON COLUMN publicidad.paquete_socio_categoria.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.paquete_socio_categoria.paquete_socio_id IS 'FK, IDX';
COMMENT ON COLUMN publicidad.paquete_socio_categoria.categoria_id IS 'FK, IDX';
COMMENT ON COLUMN publicidad.paquete_socio_categoria.retirada_en IS 'NULL';
