-- ticket_atencion · módulo 17 — Conversaciones del marketplace
-- clase de dominio: TicketAtencion
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS conversaciones.ticket_atencion (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  codigo                             VARCHAR(12) NOT NULL,
  persona_id                         UUID NOT NULL,
  id_cliente                         UUID NOT NULL,
  categoria                          VARCHAR(20) NOT NULL,
  asunto                             VARCHAR(120) NOT NULL,
  prioridad                          VARCHAR(10) NOT NULL,
  estado                             VARCHAR(20) NOT NULL,
  asignado_a                         UUID,
  referencia_tipo                    VARCHAR(20),
  referencia_id                      UUID,
  referencia_verificada              BOOLEAN,
  vencimiento_avisado                TIMESTAMPTZ,
  ultima_secuencia                   BIGINT NOT NULL,
  ultima_version                     BIGINT NOT NULL,
  leido_persona                      BIGINT NOT NULL,
  leido_soporte                      BIGINT NOT NULL,
  abierto_en                         TIMESTAMPTZ DEFAULT now() NOT NULL,
  ultimo_movimiento_en               TIMESTAMPTZ NOT NULL,
  vence_primera_respuesta_en         TIMESTAMPTZ NOT NULL,
  primera_respuesta_en               TIMESTAMPTZ,
  vence_resolucion_en                TIMESTAMPTZ NOT NULL,
  proximo_vencimiento_en             TIMESTAMPTZ,
  pausado_desde                      TIMESTAMPTZ,
  resuelto_en                        TIMESTAMPTZ,
  cerrado_en                         TIMESTAMPTZ,
  cuenta_suspendida                  BOOLEAN DEFAULT FALSE NOT NULL,
  CONSTRAINT pk_ticket_atencion PRIMARY KEY (id),
  CONSTRAINT ck_ticket_atencion_categoria CHECK (categoria IN ('ACCESO', 'BILLETERA', 'CUENTA', 'GRUPO', 'OTRO', 'PAGOS', 'SEGURIDAD', 'TIENDA')),
  CONSTRAINT ck_ticket_atencion_prioridad CHECK (prioridad IN ('ALTA', 'BAJA', 'MEDIA', 'URGENTE')),
  CONSTRAINT ck_ticket_atencion_estado CHECK (estado IN ('ABIERTO', 'CERRADO', 'EN_ATENCION', 'ESPERANDO_PERSONA', 'RESUELTO')),
  CONSTRAINT ck_ticket_atencion_referencia_tipo CHECK (referencia_tipo IN ('COMPRA', 'GRUPO', 'MOVIMIENTO')),
  CONSTRAINT ck_ticket_atencion_ultima_secuencia CHECK (ultima_secuencia >= 0),
  CONSTRAINT ck_ticket_atencion_ultima_version CHECK (ultima_version >= 0),
  CONSTRAINT ck_ticket_atencion_leido_persona CHECK (leido_persona >= 0),
  CONSTRAINT ck_ticket_atencion_leido_soporte CHECK (leido_soporte >= 0)
);

COMMENT ON TABLE conversaciones.ticket_atencion IS 'Módulo 17 — Conversaciones del marketplace. El pedido de ayuda de una persona a soporte, con su categoría, prioridad, estado, responsable y vencimientos.';
COMMENT ON COLUMN conversaciones.ticket_atencion.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN conversaciones.ticket_atencion.codigo IS 'UQ';
COMMENT ON COLUMN conversaciones.ticket_atencion.persona_id IS 'FK, IDX';
COMMENT ON COLUMN conversaciones.ticket_atencion.id_cliente IS 'UQ+persona_id';
COMMENT ON COLUMN conversaciones.ticket_atencion.categoria IS 'CK';
COMMENT ON COLUMN conversaciones.ticket_atencion.prioridad IS 'CK';
COMMENT ON COLUMN conversaciones.ticket_atencion.estado IS 'CK, IDX';
COMMENT ON COLUMN conversaciones.ticket_atencion.asignado_a IS 'FK, NULL, IDX';
COMMENT ON COLUMN conversaciones.ticket_atencion.referencia_tipo IS 'CK, NULL';
COMMENT ON COLUMN conversaciones.ticket_atencion.referencia_id IS 'NULL';
COMMENT ON COLUMN conversaciones.ticket_atencion.ultima_secuencia IS 'CK: >= 0';
COMMENT ON COLUMN conversaciones.ticket_atencion.ultima_version IS 'CK: >= 0';
COMMENT ON COLUMN conversaciones.ticket_atencion.leido_persona IS 'CK: >= 0';
COMMENT ON COLUMN conversaciones.ticket_atencion.leido_soporte IS 'CK: >= 0';
COMMENT ON COLUMN conversaciones.ticket_atencion.ultimo_movimiento_en IS 'IDX';
COMMENT ON COLUMN conversaciones.ticket_atencion.primera_respuesta_en IS 'NULL';
COMMENT ON COLUMN conversaciones.ticket_atencion.proximo_vencimiento_en IS 'NULL, IDX';
COMMENT ON COLUMN conversaciones.ticket_atencion.pausado_desde IS 'NULL';
COMMENT ON COLUMN conversaciones.ticket_atencion.resuelto_en IS 'NULL, IDX';
COMMENT ON COLUMN conversaciones.ticket_atencion.cerrado_en IS 'NULL';
