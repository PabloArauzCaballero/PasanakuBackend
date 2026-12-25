-- adjunto_chat · módulo 17 — Conversaciones del marketplace
-- clase de dominio: AdjuntoChat
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS conversaciones.adjunto_chat (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  conversacion_id                    UUID NOT NULL,
  mensaje_chat_id                    UUID,
  subido_por                         UUID NOT NULL,
  clave_objeto                       VARCHAR(500) NOT NULL,
  tipo_detectado                     VARCHAR(60) NOT NULL,
  bytes                              BIGINT NOT NULL,
  hash_archivo                       CHAR(64) NOT NULL,
  duracion_ms                        INTEGER,
  ancho                              INTEGER,
  alto                               INTEGER,
  estado                             VARCHAR(10) NOT NULL,
  creado_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_adjunto_chat PRIMARY KEY (id),
  CONSTRAINT ck_adjunto_chat_bytes CHECK (bytes > 0),
  CONSTRAINT ck_adjunto_chat_estado CHECK (estado IN ('ADJUNTO', 'DE_BAJA', 'PENDIENTE'))
);

COMMENT ON TABLE conversaciones.adjunto_chat IS 'Módulo 17 — Conversaciones del marketplace. La foto, instantánea o audio subido para un mensaje, guardado en MinIO con su clave de objeto, tipo real, tamaño y SHA-256 (ADR-034).';
COMMENT ON COLUMN conversaciones.adjunto_chat.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN conversaciones.adjunto_chat.conversacion_id IS 'FK, IDX';
COMMENT ON COLUMN conversaciones.adjunto_chat.mensaje_chat_id IS 'FK, NULL, UQ';
COMMENT ON COLUMN conversaciones.adjunto_chat.subido_por IS 'FK, IDX';
COMMENT ON COLUMN conversaciones.adjunto_chat.bytes IS 'CK: > 0';
COMMENT ON COLUMN conversaciones.adjunto_chat.duracion_ms IS 'NULL';
COMMENT ON COLUMN conversaciones.adjunto_chat.ancho IS 'NULL';
COMMENT ON COLUMN conversaciones.adjunto_chat.alto IS 'NULL';
COMMENT ON COLUMN conversaciones.adjunto_chat.estado IS 'CK, IDX';
