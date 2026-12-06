-- reaccion_chat · módulo 17 — Conversaciones del marketplace
-- clase de dominio: ReaccionChat
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS conversaciones.reaccion_chat (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  mensaje_chat_id                    UUID NOT NULL,
  usuario_id                         UUID NOT NULL,
  reaccion                           VARCHAR(15) NOT NULL,
  creada_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_reaccion_chat PRIMARY KEY (id),
  CONSTRAINT ck_reaccion_chat_reaccion CHECK (reaccion IN ('GRACIAS', 'ME_DIVIERTE', 'ME_ENCANTA', 'ME_ENTRISTECE', 'ME_GUSTA', 'ME_SORPRENDE'))
);

COMMENT ON TABLE conversaciones.reaccion_chat IS 'Módulo 17 — Conversaciones del marketplace. La reacción de una persona a un mensaje, de una lista cerrada.';
COMMENT ON COLUMN conversaciones.reaccion_chat.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN conversaciones.reaccion_chat.mensaje_chat_id IS 'FK, IDX';
COMMENT ON COLUMN conversaciones.reaccion_chat.usuario_id IS 'FK, UQ+mensaje_chat_id';
COMMENT ON COLUMN conversaciones.reaccion_chat.reaccion IS 'CK';
