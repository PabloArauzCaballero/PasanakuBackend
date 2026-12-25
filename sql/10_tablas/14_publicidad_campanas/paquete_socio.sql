-- paquete_socio · módulo 14 — Publicidad y Campañas
-- clase de dominio: PaqueteSocio
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.paquete_socio (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  codigo                             VARCHAR(40) NOT NULL,
  nombre                             VARCHAR(60) NOT NULL,
  descripcion                        VARCHAR(300) NOT NULL,
  max_productos                      INTEGER,
  max_sucursales                     INTEGER,
  max_usuarios                       INTEGER,
  incluye_chat                       BOOLEAN DEFAULT FALSE NOT NULL,
  incluye_publicidad                 BOOLEAN DEFAULT FALSE NOT NULL,
  incluye_importacion                BOOLEAN DEFAULT FALSE NOT NULL,
  todas_las_categorias               BOOLEAN DEFAULT FALSE NOT NULL,
  estado                             VARCHAR(10) NOT NULL,
  version                            INTEGER DEFAULT 0 NOT NULL,
  creado_por                         UUID,
  creado_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  actualizado_por                    UUID,
  actualizado_en                     TIMESTAMPTZ,
  CONSTRAINT pk_paquete_socio PRIMARY KEY (id),
  CONSTRAINT ck_paquete_socio_estado CHECK (estado IN ('ACTIVO', 'RETIRADO'))
);

COMMENT ON TABLE publicidad.paquete_socio IS 'Módulo 14 — Publicidad y Campañas. un paquete de productos: qué puede vender y usar un negocio y con qué topes.

Para qué sirve: habilitarle a cada negocio lo que contrató, con una sola decisión.';
COMMENT ON COLUMN publicidad.paquete_socio.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.paquete_socio.codigo IS 'su identificador estable; único.';
COMMENT ON COLUMN publicidad.paquete_socio.nombre IS 'cómo se muestra.';
COMMENT ON COLUMN publicidad.paquete_socio.descripcion IS 'qué incluye, en una frase.';
COMMENT ON COLUMN publicidad.paquete_socio.max_productos IS 'tope de productos sin contar los retirados; vacío = sin tope.';
COMMENT ON COLUMN publicidad.paquete_socio.max_sucursales IS 'tope de sucursales; vacío = sin tope.';
COMMENT ON COLUMN publicidad.paquete_socio.max_usuarios IS 'tope de usuarios activos; vacío = sin tope.';
COMMENT ON COLUMN publicidad.paquete_socio.incluye_chat IS 'si puede conversar con clientes.';
COMMENT ON COLUMN publicidad.paquete_socio.incluye_publicidad IS 'si puede anunciar.';
COMMENT ON COLUMN publicidad.paquete_socio.incluye_importacion IS 'si puede cargar productos por archivo.';
COMMENT ON COLUMN publicidad.paquete_socio.todas_las_categorias IS 'si puede vender en cualquiera; si no, solo en las de [[paquete_socio_categoria]].';
COMMENT ON COLUMN publicidad.paquete_socio.estado IS 'ACTIVO o RETIRADO; el retirado no se habilita a nadie más y quien lo tiene lo conserva.';
COMMENT ON COLUMN publicidad.paquete_socio.version IS 'sube con cada edición.';
COMMENT ON COLUMN publicidad.paquete_socio.creado_por IS 'el operador que lo creó; vacío en el de la semilla.';
COMMENT ON COLUMN publicidad.paquete_socio.creado_en IS 'cuándo.';
COMMENT ON COLUMN publicidad.paquete_socio.actualizado_por IS 'el operador de la última edición.';
COMMENT ON COLUMN publicidad.paquete_socio.actualizado_en IS 'cuándo.';
