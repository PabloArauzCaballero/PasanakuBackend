-- evento_ticket · módulo 17 — Conversaciones del marketplace
-- clase de dominio: EventoTicket
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS conversaciones.evento_ticket (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  ticket_atencion_id                 UUID NOT NULL,
  version                            BIGINT NOT NULL,
  tipo                               VARCHAR(20) NOT NULL,
  actor_id                           UUID,
  datos                              JSONB NOT NULL,
  ocurrido_en                        TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_evento_ticket PRIMARY KEY (id),
  CONSTRAINT ck_evento_ticket_version CHECK (version >= 1),
  CONSTRAINT ck_evento_ticket_tipo CHECK (tipo IN ('ABIERTO', 'ESTADO', 'MENSAJE', 'NOTA', 'PRIORIDAD', 'REASIGNADO', 'TOMADO'))
);

COMMENT ON TABLE conversaciones.evento_ticket IS 'Módulo 17 — Conversaciones del marketplace. [append-only] El historial del ticket: apertura, toma, reasignación, prioridad, estado, notas y mensajes.';
COMMENT ON COLUMN conversaciones.evento_ticket.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN conversaciones.evento_ticket.ticket_atencion_id IS 'FK, IDX';
COMMENT ON COLUMN conversaciones.evento_ticket.version IS 'CK: >= 1, UQ+ticket_atencion_id';
COMMENT ON COLUMN conversaciones.evento_ticket.tipo IS 'CK';
COMMENT ON COLUMN conversaciones.evento_ticket.actor_id IS 'FK, NULL';
