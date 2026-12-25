-- sucursal_socio · módulo 14 — Publicidad y Campañas
-- clase de dominio: SucursalSocio
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.sucursal_socio (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  socio_comercial_id                 UUID NOT NULL,
  nombre                             VARCHAR(80) NOT NULL,
  direccion                          VARCHAR(250) NOT NULL,
  ciudad                             VARCHAR(60) NOT NULL,
  referencia                         VARCHAR(200),
  latitud                            NUMERIC(8,6) NOT NULL,
  longitud                           NUMERIC(9,6) NOT NULL,
  horario                            JSONB NOT NULL,
  estado                             VARCHAR(10) NOT NULL,
  clave_idempotencia                 VARCHAR(100) NOT NULL,
  creada_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  actualizada_en                     TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_sucursal_socio PRIMARY KEY (id),
  CONSTRAINT ck_sucursal_socio_estado CHECK (estado IN ('ACTIVA', 'INACTIVA'))
);

COMMENT ON TABLE publicidad.sucursal_socio IS 'Módulo 14 — Publicidad y Campañas. un local de un negocio verificado, con dirección, ubicación, horario y estado.

Para qué sirve: que quien compra elija dónde retirar y que la tienda ordene por cercanía.';
COMMENT ON COLUMN publicidad.sucursal_socio.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.sucursal_socio.socio_comercial_id IS 'el negocio dueño.';
COMMENT ON COLUMN publicidad.sucursal_socio.nombre IS 'cómo la llama el negocio; único dentro de él, sin distinguir mayúsculas ni acentos.';
COMMENT ON COLUMN publicidad.sucursal_socio.direccion IS 'la dirección que ve quien compra.';
COMMENT ON COLUMN publicidad.sucursal_socio.ciudad IS 'la ciudad o localidad, escrita por el negocio (no es un catálogo oficial).';
COMMENT ON COLUMN publicidad.sucursal_socio.referencia IS 'cómo llegar.';
COMMENT ON COLUMN publicidad.sucursal_socio.latitud IS 'grados WGS 84 con seis decimales.';
COMMENT ON COLUMN publicidad.sucursal_socio.longitud IS 'grados WGS 84 con seis decimales.';
COMMENT ON COLUMN publicidad.sucursal_socio.horario IS 'lista de tramos {dia, abre, cierra} en hora de Bolivia; dia de 1 (lunes) a 7 (domingo). Vacía = a consultar.';
COMMENT ON COLUMN publicidad.sucursal_socio.estado IS 'ACTIVA o INACTIVA; inactiva no se ofrece para compras nuevas.';
COMMENT ON COLUMN publicidad.sucursal_socio.clave_idempotencia IS 'la clave del alta; repetirla devuelve la misma sucursal.';
COMMENT ON COLUMN publicidad.sucursal_socio.creada_en IS 'cuándo se dio de alta.';
COMMENT ON COLUMN publicidad.sucursal_socio.actualizada_en IS 'la última edición.';
