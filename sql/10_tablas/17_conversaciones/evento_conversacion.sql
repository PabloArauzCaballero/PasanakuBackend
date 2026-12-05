-- evento_conversacion · módulo 17 — Conversaciones del marketplace
-- clase de dominio: EventoConversacion
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS conversaciones.evento_conversacion (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  conversacion_id                    UUID NOT NULL,
  version                            BIGINT NOT NULL,
  tipo                               VARCHAR(30) NOT NULL,
  mensaje_chat_id                    UUID,
  datos                              JSONB NOT NULL,
  ocurrido_en                        TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_evento_conversacion PRIMARY KEY (id),
  CONSTRAINT ck_evento_conversacion_version CHECK (version >= 1),
  CONSTRAINT ck_evento_conversacion_tipo CHECK (tipo IN ('CONVERSACION_ACTUALIZADA', 'ENTREGADO', 'MENSAJE_BORRADO', 'MENSAJE_NUEVO', 'MENSAJE_RETIRADO', 'REACCION', 'VISTO'))
);

COMMENT ON TABLE conversaciones.evento_conversacion IS 'Módulo 17 — Conversaciones del marketplace. [append-only] El registro ordenado de todo lo que cambió en una conversación: mensaje nuevo, borrado, retirado, reacción, entregado, visto.';
COMMENT ON COLUMN conversaciones.evento_conversacion.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN conversaciones.evento_conversacion.conversacion_id IS 'FK, IDX';
COMMENT ON COLUMN conversaciones.evento_conversacion.version IS 'CK: >= 1, UQ+conversacion_id';
COMMENT ON COLUMN conversaciones.evento_conversacion.tipo IS 'CK';
COMMENT ON COLUMN conversaciones.evento_conversacion.mensaje_chat_id IS 'FK, NULL';
COMMENT ON COLUMN conversaciones.evento_conversacion.ocurrido_en IS 'IDX';
