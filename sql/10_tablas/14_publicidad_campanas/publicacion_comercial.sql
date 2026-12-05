-- publicacion_comercial · módulo 14 — Publicidad y Campañas
-- clase de dominio: PublicacionComercial
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.publicacion_comercial (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  socio_comercial_id                 UUID NOT NULL,
  pieza_creativa_id                  UUID NOT NULL,
  categoria_id                       UUID,
  precio                             NUMERIC(14,2) NOT NULL,
  moneda                             CHAR(3) NOT NULL,
  entrega_estimada_dias              SMALLINT NOT NULL,
  vigente_desde                      TIMESTAMPTZ NOT NULL,
  vigente_hasta                      TIMESTAMPTZ,
  estado                             VARCHAR(15) NOT NULL,
  stock_total                        INTEGER,
  stock_reservado                    INTEGER DEFAULT 0 NOT NULL,
  creada_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_publicacion_comercial PRIMARY KEY (id),
  CONSTRAINT ck_publicacion_comercial_precio CHECK (precio > 0),
  CONSTRAINT ck_publicacion_comercial_entrega_estimada_dias CHECK (entrega_estimada_dias > 0),
  CONSTRAINT ck_publicacion_comercial_estado CHECK (estado IN ('BORRADOR', 'PAUSADA', 'PUBLICADA', 'RETIRADA'))
);

COMMENT ON TABLE publicidad.publicacion_comercial IS 'Módulo 14 — Publicidad y Campañas. Lo que un socio comercial ACTIVO ofrece en la tienda de la app, con precio en bolivianos.';
COMMENT ON COLUMN publicidad.publicacion_comercial.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.publicacion_comercial.socio_comercial_id IS 'FK, IDX';
COMMENT ON COLUMN publicidad.publicacion_comercial.pieza_creativa_id IS 'FK, IDX';
COMMENT ON COLUMN publicidad.publicacion_comercial.precio IS 'CK: > 0';
COMMENT ON COLUMN publicidad.publicacion_comercial.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
COMMENT ON COLUMN publicidad.publicacion_comercial.entrega_estimada_dias IS 'CK: > 0';
COMMENT ON COLUMN publicidad.publicacion_comercial.vigente_desde IS 'Desde cuándo rige esta versión de la fila: las condiciones se versionan, no se pisan.';
COMMENT ON COLUMN publicidad.publicacion_comercial.vigente_hasta IS 'Hasta cuándo rigió esta versión; vacía mientras sigue vigente.';
COMMENT ON COLUMN publicidad.publicacion_comercial.estado IS 'CK, IDX';
