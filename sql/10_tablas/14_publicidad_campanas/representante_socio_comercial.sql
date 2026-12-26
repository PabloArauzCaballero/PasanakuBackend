-- representante_socio_comercial · módulo 14 — Publicidad y Campañas
-- clase de dominio: RepresentanteSocioComercial
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.representante_socio_comercial (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  socio_comercial_id                 UUID NOT NULL,
  usuario_id                         UUID NOT NULL,
  estado                             VARCHAR(10) NOT NULL,
  rol                                VARCHAR(10),
  alcance_sucursales                 VARCHAR(10),
  registrado_por                     UUID NOT NULL,
  creado_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  version                            INTEGER,
  revocado_en                        TIMESTAMPTZ,
  version_difundida                  INTEGER,
  CONSTRAINT pk_representante_socio_comercial PRIMARY KEY (id),
  CONSTRAINT ck_representante_socio_comercial_estado CHECK (estado IN ('ACTIVO', 'REVOCADO')),
  CONSTRAINT ck_representante_socio_comercial_rol CHECK (rol IN ('ADMIN', 'ATENCION', 'A_MEDIDA', 'VENTAS')),
  CONSTRAINT ck_representante_socio_comercial_alcance_sucursales CHECK (alcance_sucursales IN ('ELEGIDAS', 'TODAS'))
);

-- Evolucion: CHECK ampliado (ver CK_AMPLIADOS en modelo.py).
ALTER TABLE publicidad.representante_socio_comercial DROP CONSTRAINT IF EXISTS ck_representante_socio_comercial_rol;
ALTER TABLE publicidad.representante_socio_comercial ADD CONSTRAINT ck_representante_socio_comercial_rol CHECK (rol IN ('ADMIN', 'ATENCION', 'A_MEDIDA', 'VENTAS'));

COMMENT ON TABLE publicidad.representante_socio_comercial IS 'Módulo 14 — Publicidad y Campañas. el vínculo entre un usuario y el socio comercial al que representa, ACTIVO o REVOCADO, con quién lo registró.

Para qué sirve: es el control a nivel de objeto (BOLA) de la confirmación de entrega: solo un representante activo del socio dueño de la compra la confirma; cualquier otra persona recibe 404.';
COMMENT ON COLUMN publicidad.representante_socio_comercial.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.representante_socio_comercial.socio_comercial_id IS 'FK, IDX';
COMMENT ON COLUMN publicidad.representante_socio_comercial.usuario_id IS 'FK, IDX';
COMMENT ON COLUMN publicidad.representante_socio_comercial.estado IS 'CK';
COMMENT ON COLUMN publicidad.representante_socio_comercial.registrado_por IS 'FK';
