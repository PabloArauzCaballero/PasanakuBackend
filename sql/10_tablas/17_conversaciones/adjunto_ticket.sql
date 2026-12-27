-- adjunto_ticket · módulo 17 — Conversaciones del marketplace
-- clase de dominio: AdjuntoTicket
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS conversaciones.adjunto_ticket (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  ticket_atencion_id                 UUID NOT NULL,
  mensaje_ticket_id                  UUID,
  subido_por                         UUID NOT NULL,
  clave_objeto                       VARCHAR(500) NOT NULL,
  tipo_detectado                     VARCHAR(60) NOT NULL,
  bytes                              BIGINT NOT NULL,
  hash_archivo                       CHAR(64) NOT NULL,
  estado                             VARCHAR(10) NOT NULL,
  creado_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_adjunto_ticket PRIMARY KEY (id),
  CONSTRAINT ck_adjunto_ticket_bytes CHECK (bytes > 0),
  CONSTRAINT ck_adjunto_ticket_estado CHECK (estado IN ('ADJUNTO', 'DE_BAJA', 'PENDIENTE'))
);

COMMENT ON TABLE conversaciones.adjunto_ticket IS 'Módulo 17 — Conversaciones del marketplace. Una foto subida a un ticket.';
COMMENT ON COLUMN conversaciones.adjunto_ticket.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN conversaciones.adjunto_ticket.ticket_atencion_id IS 'FK, IDX';
COMMENT ON COLUMN conversaciones.adjunto_ticket.mensaje_ticket_id IS 'FK, NULL, UQ';
COMMENT ON COLUMN conversaciones.adjunto_ticket.subido_por IS 'FK, IDX';
COMMENT ON COLUMN conversaciones.adjunto_ticket.bytes IS 'CK: > 0';
COMMENT ON COLUMN conversaciones.adjunto_ticket.estado IS 'CK, IDX';
