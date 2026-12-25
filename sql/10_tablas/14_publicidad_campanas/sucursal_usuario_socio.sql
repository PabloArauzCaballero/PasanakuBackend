-- sucursal_usuario_socio · módulo 14 — Publicidad y Campañas
-- clase de dominio: SucursalUsuarioSocio
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.sucursal_usuario_socio (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  representante_socio_comercial_id   UUID NOT NULL,
  sucursal_socio_id                  UUID NOT NULL,
  otorgado_por                       UUID NOT NULL,
  otorgado_en                        TIMESTAMPTZ NOT NULL,
  revocado_por                       UUID,
  revocado_en                        TIMESTAMPTZ,
  CONSTRAINT pk_sucursal_usuario_socio PRIMARY KEY (id)
);

COMMENT ON TABLE publicidad.sucursal_usuario_socio IS 'Módulo 14 — Publicidad y Campañas. una sucursal a la que se limita un usuario con alcance_sucursales = ELEGIDAS.

Para qué sirve: que quien atiende una sucursal vea y toque solo lo de esa sucursal.';
COMMENT ON COLUMN publicidad.sucursal_usuario_socio.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.sucursal_usuario_socio.representante_socio_comercial_id IS 'el vínculo limitado.';
COMMENT ON COLUMN publicidad.sucursal_usuario_socio.sucursal_socio_id IS 'la sucursal; el servidor y la base exigen que sea del mismo negocio que el usuario.';
COMMENT ON COLUMN publicidad.sucursal_usuario_socio.otorgado_por IS 'quién la asignó.';
COMMENT ON COLUMN publicidad.sucursal_usuario_socio.otorgado_en IS 'cuándo.';
COMMENT ON COLUMN publicidad.sucursal_usuario_socio.revocado_por IS 'quién la quitó.';
COMMENT ON COLUMN publicidad.sucursal_usuario_socio.revocado_en IS 'cuándo; vacío mientras vale (R-PUB-33).';
