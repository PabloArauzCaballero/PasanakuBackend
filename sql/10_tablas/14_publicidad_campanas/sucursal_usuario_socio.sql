-- sucursal_usuario_socio · módulo 14 — Publicidad y Campañas
-- clase de dominio: SucursalUsuarioSocio
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.sucursal_usuario_socio (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  representante_socio_comercial_id   UUID NOT NULL,
  sucursal_id                        UUID NOT NULL,
  otorgado_por                       UUID NOT NULL,
  otorgado_en                        TIMESTAMPTZ NOT NULL,
  revocado_por                       UUID,
  revocado_en                        TIMESTAMPTZ,
  CONSTRAINT pk_sucursal_usuario_socio PRIMARY KEY (id)
);

COMMENT ON TABLE publicidad.sucursal_usuario_socio IS 'Módulo 14 — Publicidad y Campañas. Que un partner se anuncie dentro de la app sin inventar un segundo cobro';
COMMENT ON COLUMN publicidad.sucursal_usuario_socio.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.sucursal_usuario_socio.representante_socio_comercial_id IS 'FK, IDX';
COMMENT ON COLUMN publicidad.sucursal_usuario_socio.sucursal_id IS 'polimorfica, IDX';
COMMENT ON COLUMN publicidad.sucursal_usuario_socio.otorgado_por IS 'FK';
COMMENT ON COLUMN publicidad.sucursal_usuario_socio.revocado_por IS 'FK, NULL';
COMMENT ON COLUMN publicidad.sucursal_usuario_socio.revocado_en IS 'NULL';
