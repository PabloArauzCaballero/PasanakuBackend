-- permiso_usuario_socio · módulo 14 — Publicidad y Campañas
-- clase de dominio: PermisoUsuarioSocio
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.permiso_usuario_socio (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  representante_socio_comercial_id   UUID NOT NULL,
  permiso                            VARCHAR(30) NOT NULL,
  otorgado_por                       UUID NOT NULL,
  otorgado_en                        TIMESTAMPTZ NOT NULL,
  revocado_por                       UUID,
  revocado_en                        TIMESTAMPTZ,
  CONSTRAINT pk_permiso_usuario_socio PRIMARY KEY (id),
  CONSTRAINT ck_permiso_usuario_socio_permiso CHECK (permiso IN ('ANALITICA_VER', 'BILLETERA_RETIRAR', 'BILLETERA_VER', 'CHAT_ATENDER', 'PERFIL_EDITAR', 'PERFIL_VER', 'PRODUCTOS_EDITAR', 'PRODUCTOS_PUBLICAR', 'PRODUCTOS_VER', 'PUBLICIDAD_GESTIONAR', 'RESENAS_RESPONDER', 'RESENAS_VER', 'SUCURSALES_GESTIONAR', 'SUCURSALES_VER', 'SUGERENCIAS_GESTIONAR', 'SUGERENCIAS_VER', 'USUARIOS_ADMINISTRAR', 'VENTAS_ENTREGAR', 'VENTAS_VER'))
);

COMMENT ON TABLE publicidad.permiso_usuario_socio IS 'Módulo 14 — Publicidad y Campañas. Que un partner se anuncie dentro de la app sin inventar un segundo cobro';
COMMENT ON COLUMN publicidad.permiso_usuario_socio.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.permiso_usuario_socio.representante_socio_comercial_id IS 'FK, IDX';
COMMENT ON COLUMN publicidad.permiso_usuario_socio.permiso IS 'CK';
COMMENT ON COLUMN publicidad.permiso_usuario_socio.otorgado_por IS 'FK';
COMMENT ON COLUMN publicidad.permiso_usuario_socio.revocado_por IS 'FK, NULL';
COMMENT ON COLUMN publicidad.permiso_usuario_socio.revocado_en IS 'NULL';
