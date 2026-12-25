-- mensaje_oculto · módulo 17 — Conversaciones del marketplace
-- clase de dominio: MensajeOculto
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS conversaciones.mensaje_oculto (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  mensaje_chat_id                    UUID NOT NULL,
  usuario_id                         UUID NOT NULL,
  ocultado_en                        TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_mensaje_oculto PRIMARY KEY (id)
);

COMMENT ON TABLE conversaciones.mensaje_oculto IS 'Módulo 17 — Conversaciones del marketplace. La marca de que una persona borró un mensaje «para mí».';
COMMENT ON COLUMN conversaciones.mensaje_oculto.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN conversaciones.mensaje_oculto.mensaje_chat_id IS 'FK, IDX';
COMMENT ON COLUMN conversaciones.mensaje_oculto.usuario_id IS 'FK, IDX, UQ+mensaje_chat_id';
