-- mensaje_chat · módulo 17 — Conversaciones del marketplace
-- clase de dominio: MensajeChat
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS conversaciones.mensaje_chat (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  conversacion_id                    UUID NOT NULL,
  secuencia                          BIGINT NOT NULL,
  autor_id                           UUID NOT NULL,
  lado                               VARCHAR(10) NOT NULL,
  id_cliente                         UUID NOT NULL,
  tipo                               VARCHAR(15) NOT NULL,
  texto                              VARCHAR(4000),
  latitud                            NUMERIC(8,5),
  longitud                           NUMERIC(8,5),
  etiqueta_ubicacion                 VARCHAR(200),
  estado_moderacion                  VARCHAR(15) NOT NULL,
  borrado_para_todos_en              TIMESTAMPTZ,
  contenido_purgado_en               TIMESTAMPTZ,
  retener_hasta                      TIMESTAMPTZ NOT NULL,
  enviado_en                         TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_mensaje_chat PRIMARY KEY (id),
  CONSTRAINT ck_mensaje_chat_secuencia CHECK (secuencia >= 1),
  CONSTRAINT ck_mensaje_chat_lado CHECK (lado IN ('CLIENTE', 'SOCIO')),
  CONSTRAINT ck_mensaje_chat_tipo CHECK (tipo IN ('AUDIO', 'IMAGEN', 'INSTANTANEA', 'SISTEMA', 'TEXTO', 'UBICACION')),
  CONSTRAINT ck_mensaje_chat_estado_moderacion CHECK (estado_moderacion IN ('EN_REVISION', 'RETIRADO', 'VISIBLE'))
);

COMMENT ON TABLE conversaciones.mensaje_chat IS 'Módulo 17 — Conversaciones del marketplace. Un mensaje de texto, imagen, instantánea, audio, ubicación o de sistema, con su secuencia dentro de la conversación.';
COMMENT ON COLUMN conversaciones.mensaje_chat.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN conversaciones.mensaje_chat.conversacion_id IS 'FK, IDX';
COMMENT ON COLUMN conversaciones.mensaje_chat.secuencia IS 'CK: >= 1, UQ+conversacion_id';
COMMENT ON COLUMN conversaciones.mensaje_chat.autor_id IS 'FK, IDX';
COMMENT ON COLUMN conversaciones.mensaje_chat.lado IS 'CK';
COMMENT ON COLUMN conversaciones.mensaje_chat.id_cliente IS 'UQ+autor_id';
COMMENT ON COLUMN conversaciones.mensaje_chat.tipo IS 'CK';
COMMENT ON COLUMN conversaciones.mensaje_chat.texto IS 'NULL';
COMMENT ON COLUMN conversaciones.mensaje_chat.latitud IS 'NULL';
COMMENT ON COLUMN conversaciones.mensaje_chat.longitud IS 'NULL';
COMMENT ON COLUMN conversaciones.mensaje_chat.etiqueta_ubicacion IS 'NULL';
COMMENT ON COLUMN conversaciones.mensaje_chat.estado_moderacion IS 'CK, IDX';
COMMENT ON COLUMN conversaciones.mensaje_chat.borrado_para_todos_en IS 'NULL';
COMMENT ON COLUMN conversaciones.mensaje_chat.contenido_purgado_en IS 'NULL';
COMMENT ON COLUMN conversaciones.mensaje_chat.retener_hasta IS 'IDX';
