-- participante_conversacion · módulo 17 — Conversaciones del marketplace
-- clase de dominio: ParticipanteConversacion
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS conversaciones.participante_conversacion (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  conversacion_id                    UUID NOT NULL,
  usuario_id                         UUID NOT NULL,
  lado                               VARCHAR(10) NOT NULL,
  silenciada_hasta                   TIMESTAMPTZ,
  visto_desactivado                  BOOLEAN DEFAULT FALSE NOT NULL,
  ultima_secuencia_entregada         BIGINT NOT NULL,
  ultima_secuencia_leida             BIGINT NOT NULL,
  creado_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  actualizado_en                     TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_participante_conversacion PRIMARY KEY (id),
  CONSTRAINT ck_participante_conversacion_lado CHECK (lado IN ('CLIENTE', 'SOCIO')),
  CONSTRAINT ck_participante_conversacion_ultima_secuencia_entregada CHECK (ultima_secuencia_entregada >= 0),
  CONSTRAINT ck_participante_conversacion_ultima_secuencia_leida CHECK (ultima_secuencia_leida >= 0)
);

COMMENT ON TABLE conversaciones.participante_conversacion IS 'Módulo 17 — Conversaciones del marketplace. El estado de una persona dentro de una conversación: su lado, hasta dónde le llegó, hasta dónde leyó, si la silenció y si apagó el «visto» ahí.';
COMMENT ON COLUMN conversaciones.participante_conversacion.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN conversaciones.participante_conversacion.conversacion_id IS 'FK, IDX';
COMMENT ON COLUMN conversaciones.participante_conversacion.usuario_id IS 'FK, IDX, UQ+conversacion_id';
COMMENT ON COLUMN conversaciones.participante_conversacion.lado IS 'CK';
COMMENT ON COLUMN conversaciones.participante_conversacion.silenciada_hasta IS 'NULL';
COMMENT ON COLUMN conversaciones.participante_conversacion.ultima_secuencia_entregada IS 'CK: >= 0';
COMMENT ON COLUMN conversaciones.participante_conversacion.ultima_secuencia_leida IS 'CK: >= 0';
