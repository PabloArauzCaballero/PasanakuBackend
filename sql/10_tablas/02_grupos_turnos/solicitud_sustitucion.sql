-- solicitud_sustitucion · módulo 02 — Grupos, Cupos, Turnos y Gobernanza
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS grupos.solicitud_sustitucion (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  grupo_id                           UUID NOT NULL,
  saliente_participante_id           UUID NOT NULL,
  entrante_participante_id           UUID NOT NULL,
  clave_idempotencia                 UUID NOT NULL,
  motivo                             VARCHAR(1000) NOT NULL,
  solicitada_por                     UUID NOT NULL,
  solicitada_en                      TIMESTAMPTZ DEFAULT now() NOT NULL,
  correlacion_id                     UUID NOT NULL,
  rechazada_por                      UUID,
  rechazada_en                       TIMESTAMPTZ,
  motivo_rechazo                     VARCHAR(500),
  vence_en                           TIMESTAMPTZ NOT NULL,
  vencimiento_avisado_en             TIMESTAMPTZ,
  CONSTRAINT pk_solicitud_sustitucion PRIMARY KEY (id)
);

COMMENT ON TABLE grupos.solicitud_sustitucion IS 'Módulo 02 — Grupos, Cupos, Turnos y Gobernanza. El pedido de cambiar a quién administra un grupo: quién sale, quién entraría, por qué y quién lo pidió.';
COMMENT ON COLUMN grupos.solicitud_sustitucion.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN grupos.solicitud_sustitucion.grupo_id IS 'IDX';
COMMENT ON COLUMN grupos.solicitud_sustitucion.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
COMMENT ON COLUMN grupos.solicitud_sustitucion.rechazada_por IS 'NULL';
COMMENT ON COLUMN grupos.solicitud_sustitucion.rechazada_en IS 'NULL';
COMMENT ON COLUMN grupos.solicitud_sustitucion.motivo_rechazo IS 'NULL';
COMMENT ON COLUMN grupos.solicitud_sustitucion.vencimiento_avisado_en IS 'NULL';
