-- carpeta_chat · módulo 17 — Conversaciones del marketplace
-- clase de dominio: CarpetaChat
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS conversaciones.carpeta_chat (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  socio_comercial_id                 UUID NOT NULL,
  nombre                             VARCHAR(40) NOT NULL,
  orden                              SMALLINT NOT NULL,
  activa                             BOOLEAN DEFAULT FALSE NOT NULL,
  creada_por                         UUID NOT NULL,
  creada_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_carpeta_chat PRIMARY KEY (id),
  CONSTRAINT ck_carpeta_chat_orden CHECK (orden >= 0)
);

COMMENT ON TABLE conversaciones.carpeta_chat IS 'Módulo 17 — Conversaciones del marketplace. Una carpeta con nombre y orden en la bandeja del socio.';
COMMENT ON COLUMN conversaciones.carpeta_chat.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN conversaciones.carpeta_chat.socio_comercial_id IS 'IDX, M14';
COMMENT ON COLUMN conversaciones.carpeta_chat.nombre IS 'UQ+socio_comercial_id';
COMMENT ON COLUMN conversaciones.carpeta_chat.orden IS 'CK: >= 0';
COMMENT ON COLUMN conversaciones.carpeta_chat.creada_por IS 'FK';
