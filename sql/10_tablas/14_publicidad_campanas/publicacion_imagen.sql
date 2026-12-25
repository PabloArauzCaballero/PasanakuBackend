-- publicacion_imagen · módulo 14 — Publicidad y Campañas
-- clase de dominio: PublicacionImagen
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.publicacion_imagen (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  publicacion_comercial_id           UUID NOT NULL,
  pieza_creativa_id                  UUID NOT NULL,
  orden                              SMALLINT NOT NULL,
  texto_alternativo                  VARCHAR(160),
  creada_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  quitada_en                         TIMESTAMPTZ,
  CONSTRAINT pk_publicacion_imagen PRIMARY KEY (id)
);

COMMENT ON TABLE publicidad.publicacion_imagen IS 'Módulo 14 — Publicidad y Campañas. una foto adicional de una publicación.

Para qué sirve: mostrar el producto desde varios ángulos. La portada sigue siendo la pieza de la publicación.';
COMMENT ON COLUMN publicidad.publicacion_imagen.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.publicacion_imagen.publicacion_comercial_id IS 'la publicación que ilustra.';
COMMENT ON COLUMN publicidad.publicacion_imagen.pieza_creativa_id IS 'la pieza con el archivo y su moderación; una pieza es una sola foto.';
COMMENT ON COLUMN publicidad.publicacion_imagen.orden IS 'su lugar, de 1 a 9 (R-PUB-18).';
COMMENT ON COLUMN publicidad.publicacion_imagen.texto_alternativo IS 'qué muestra, para quien no la ve.';
COMMENT ON COLUMN publicidad.publicacion_imagen.creada_en IS 'cuándo se subió.';
COMMENT ON COLUMN publicidad.publicacion_imagen.quitada_en IS 'cuándo el negocio la quitó; vacía mientras se muestra. Quitada libera su lugar, no se sirve y sale de la cola de moderación.';
