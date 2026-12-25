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

COMMENT ON TABLE publicidad.paquete_socio IS 'Módulo 14 — Publicidad y Campañas. Que un partner se anuncie dentro de la app sin inventar un segundo cobro';
COMMENT ON COLUMN publicidad.paquete_socio.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.paquete_socio.codigo IS 'UQ';
COMMENT ON COLUMN publicidad.paquete_socio.max_productos IS 'NULL';
COMMENT ON COLUMN publicidad.paquete_socio.max_sucursales IS 'NULL';
COMMENT ON COLUMN publicidad.paquete_socio.max_usuarios IS 'NULL';
COMMENT ON COLUMN publicidad.paquete_socio.estado IS 'CK';
COMMENT ON COLUMN publicidad.paquete_socio.creado_por IS 'FK, NULL';
COMMENT ON COLUMN publicidad.paquete_socio.actualizado_por IS 'FK, NULL';
COMMENT ON COLUMN publicidad.paquete_socio.actualizado_en IS 'NULL';
