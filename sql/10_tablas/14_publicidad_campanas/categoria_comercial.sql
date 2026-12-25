-- categoria_comercial · módulo 14 — Publicidad y Campañas
-- clase de dominio: CategoriaComercial
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.categoria_comercial (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  codigo                             VARCHAR(40) NOT NULL,
  nombre                             VARCHAR(60) NOT NULL,
  orden                              SMALLINT NOT NULL,
  icono_clave                        VARCHAR(60) NOT NULL,
  activa                             BOOLEAN DEFAULT FALSE NOT NULL,
  creada_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_categoria_comercial PRIMARY KEY (id),
  CONSTRAINT ck_categoria_comercial_orden CHECK (orden >= 0)
);

COMMENT ON TABLE publicidad.categoria_comercial IS 'Módulo 14 — Publicidad y Campañas. el catálogo de categorías de la tienda (Almacén y abarrotes, Tecnología, …) como concepto codificado: un codigo estable, el nombre que se muestra, su orden en el carrusel, la clave de su ícono 3D y si está activa.

Para qué sirve: que el carrusel de la app y el filtro categoria del catálogo hablen del mismo conjunto cerrado; que el ícono 3D se encuentre por código sin una tabla de rutas aparte.';
COMMENT ON COLUMN publicidad.categoria_comercial.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.categoria_comercial.codigo IS 'identificador estable en mayúsculas (ALMACEN, TECNOLOGIA…); nunca cambia aunque cambie el nombre. Es lo que viaja en la API (categoria=ALMACEN).';
COMMENT ON COLUMN publicidad.categoria_comercial.nombre IS 'el texto que ve la persona, tal cual.';
COMMENT ON COLUMN publicidad.categoria_comercial.orden IS 'la posición en el carrusel, de menor a mayor.';
COMMENT ON COLUMN publicidad.categoria_comercial.icono_clave IS 'la clave del ícono 3D; la app lo resuelve como assets/categorias/<icono_clave>.webp (contrato de assets del lote L4).';
COMMENT ON COLUMN publicidad.categoria_comercial.activa IS 'una categoría inactiva no aparece en el carrusel ni admite publicaciones nuevas; las que ya la tienen se siguen viendo.';
COMMENT ON COLUMN publicidad.categoria_comercial.creada_en IS 'cuándo se sembró.';
