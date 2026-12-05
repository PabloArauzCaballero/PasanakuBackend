-- preferencia_chat · módulo 17 — Conversaciones del marketplace
-- clase de dominio: PreferenciaChat
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS conversaciones.preferencia_chat (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  usuario_id                         UUID NOT NULL,
  visto_desactivado_global           BOOLEAN DEFAULT FALSE NOT NULL,
  actualizado_en                     TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_preferencia_chat PRIMARY KEY (id)
);

COMMENT ON TABLE conversaciones.preferencia_chat IS 'Módulo 17 — Conversaciones del marketplace. La preferencia global de chat de una persona: apagar el «visto» en todas sus conversaciones.';
COMMENT ON COLUMN conversaciones.preferencia_chat.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN conversaciones.preferencia_chat.usuario_id IS 'FK, UQ';
