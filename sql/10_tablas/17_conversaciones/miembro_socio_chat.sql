-- miembro_socio_chat · módulo 17 — Conversaciones del marketplace
-- clase de dominio: MiembroSocioChat
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS conversaciones.miembro_socio_chat (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  socio_comercial_id                 UUID NOT NULL,
  usuario_id                         UUID NOT NULL,
  rol                                VARCHAR(10) NOT NULL,
  activo                             BOOLEAN DEFAULT FALSE NOT NULL,
  version_origen                     BIGINT NOT NULL,
  actualizado_en                     TIMESTAMPTZ NOT NULL,
  version_sin_aplicar                BIGINT,
  CONSTRAINT pk_miembro_socio_chat PRIMARY KEY (id),
  CONSTRAINT ck_miembro_socio_chat_rol CHECK (rol IN ('ADMIN', 'ATENCION', 'VENTAS')),
  CONSTRAINT ck_miembro_socio_chat_version_origen CHECK (version_origen >= 0)
);

COMMENT ON TABLE conversaciones.miembro_socio_chat IS 'Módulo 17 — Conversaciones del marketplace. Réplica local de los miembros de cada socio y su rol (ADMIN, VENTAS, ATENCION).';
COMMENT ON COLUMN conversaciones.miembro_socio_chat.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN conversaciones.miembro_socio_chat.socio_comercial_id IS 'IDX, M14';
COMMENT ON COLUMN conversaciones.miembro_socio_chat.usuario_id IS 'FK, IDX, UQ+socio_comercial_id';
COMMENT ON COLUMN conversaciones.miembro_socio_chat.rol IS 'CK';
COMMENT ON COLUMN conversaciones.miembro_socio_chat.version_origen IS 'CK: >= 0';
