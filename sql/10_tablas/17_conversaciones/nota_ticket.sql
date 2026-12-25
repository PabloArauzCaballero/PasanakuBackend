-- nota_ticket · módulo 17 — Conversaciones del marketplace
-- clase de dominio: NotaTicket
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS conversaciones.nota_ticket (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  ticket_atencion_id                 UUID NOT NULL,
  autor_id                           UUID NOT NULL,
  id_cliente                         UUID NOT NULL,
  texto                              VARCHAR(2000) NOT NULL,
  creada_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_nota_ticket PRIMARY KEY (id)
);

COMMENT ON TABLE conversaciones.nota_ticket IS 'Módulo 17 — Conversaciones del marketplace. [append-only] Una nota interna del equipo sobre un ticket.';
COMMENT ON COLUMN conversaciones.nota_ticket.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN conversaciones.nota_ticket.ticket_atencion_id IS 'FK, IDX';
COMMENT ON COLUMN conversaciones.nota_ticket.autor_id IS 'FK, IDX';
COMMENT ON COLUMN conversaciones.nota_ticket.id_cliente IS 'UQ+autor_id';
