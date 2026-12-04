-- representante_socio_comercial · módulo 14 — Publicidad y Campañas
-- clase de dominio: RepresentanteSocioComercial
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.representante_socio_comercial (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  socio_comercial_id                 UUID NOT NULL,
  usuario_id                         UUID NOT NULL,
  estado                             VARCHAR(10) NOT NULL,
  registrado_por                     UUID NOT NULL,
  creado_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_representante_socio_comercial PRIMARY KEY (id),
  CONSTRAINT ck_representante_socio_comercial_estado CHECK (estado IN ('ACTIVO', 'REVOCADO'))
);

COMMENT ON TABLE publicidad.representante_socio_comercial IS 'Módulo 14 — Publicidad y Campañas. Que un partner se anuncie dentro de la app sin inventar un segundo cobro';
COMMENT ON COLUMN publicidad.representante_socio_comercial.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.representante_socio_comercial.socio_comercial_id IS 'FK, IDX';
COMMENT ON COLUMN publicidad.representante_socio_comercial.usuario_id IS 'FK, IDX';
COMMENT ON COLUMN publicidad.representante_socio_comercial.estado IS 'CK';
COMMENT ON COLUMN publicidad.representante_socio_comercial.registrado_por IS 'FK';
