-- mensaje_ticket · módulo 17 — Conversaciones del marketplace
-- clase de dominio: MensajeTicket
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS conversaciones.mensaje_ticket (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  ticket_atencion_id                 UUID NOT NULL,
  secuencia                          BIGINT NOT NULL,
  autor_id                           UUID NOT NULL,
  lado                               VARCHAR(10) NOT NULL,
  id_cliente                         UUID NOT NULL,
  texto                              VARCHAR(4000),
  enviado_en                         TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_mensaje_ticket PRIMARY KEY (id),
  CONSTRAINT ck_mensaje_ticket_secuencia CHECK (secuencia >= 1),
  CONSTRAINT ck_mensaje_ticket_lado CHECK (lado IN ('PERSONA', 'SOPORTE'))
);

COMMENT ON TABLE conversaciones.mensaje_ticket IS 'Módulo 17 — Conversaciones del marketplace. [append-only] Lo que se dijeron la persona y soporte.';
COMMENT ON COLUMN conversaciones.mensaje_ticket.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN conversaciones.mensaje_ticket.ticket_atencion_id IS 'FK, IDX';
COMMENT ON COLUMN conversaciones.mensaje_ticket.secuencia IS 'CK: >= 1, UQ+ticket_atencion_id';
COMMENT ON COLUMN conversaciones.mensaje_ticket.autor_id IS 'FK, IDX';
COMMENT ON COLUMN conversaciones.mensaje_ticket.lado IS 'CK';
COMMENT ON COLUMN conversaciones.mensaje_ticket.id_cliente IS 'UQ+autor_id';
COMMENT ON COLUMN conversaciones.mensaje_ticket.texto IS 'NULL';
