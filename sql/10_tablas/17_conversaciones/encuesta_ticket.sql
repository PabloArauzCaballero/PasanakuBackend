-- encuesta_ticket · módulo 17 — Conversaciones del marketplace
-- clase de dominio: EncuestaTicket
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS conversaciones.encuesta_ticket (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  ticket_atencion_id                 UUID NOT NULL,
  puntaje                            SMALLINT NOT NULL,
  comentario                         VARCHAR(500),
  creada_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_encuesta_ticket PRIMARY KEY (id),
  CONSTRAINT ck_encuesta_ticket_puntaje CHECK (puntaje >= 1)
);

COMMENT ON TABLE conversaciones.encuesta_ticket IS 'Módulo 17 — Conversaciones del marketplace. [append-only] Cómo calificó la persona la atención de un ticket ya cerrado: de 1 a 5 y, si quiere, un comentario.';
COMMENT ON COLUMN conversaciones.encuesta_ticket.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN conversaciones.encuesta_ticket.ticket_atencion_id IS 'FK, UQ';
COMMENT ON COLUMN conversaciones.encuesta_ticket.puntaje IS 'CK: >= 1';
COMMENT ON COLUMN conversaciones.encuesta_ticket.comentario IS 'NULL';
