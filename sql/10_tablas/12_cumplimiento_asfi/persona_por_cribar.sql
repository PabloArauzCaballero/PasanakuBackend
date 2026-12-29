-- persona_por_cribar · módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero
-- clase de dominio: PersonaPorCribar
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS cumplimiento.persona_por_cribar (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  usuario_id                         UUID NOT NULL,
  verificacion_id                    UUID NOT NULL,
  pedido_en                          TIMESTAMPTZ NOT NULL,
  cribada_en                         TIMESTAMPTZ,
  ya_operaba                         BOOLEAN DEFAULT FALSE NOT NULL,
  CONSTRAINT pk_persona_por_cribar PRIMARY KEY (id)
);

COMMENT ON TABLE cumplimiento.persona_por_cribar IS 'Módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero. Una fila por cada verificación de identidad aprobada, mientras la persona espera su cribado y después.';
COMMENT ON COLUMN cumplimiento.persona_por_cribar.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN cumplimiento.persona_por_cribar.usuario_id IS 'por valor, sin clave foránea entre servicios. La verificación no se repite.';
COMMENT ON COLUMN cumplimiento.persona_por_cribar.verificacion_id IS 'por valor, sin clave foránea entre servicios. La verificación no se repite.';
COMMENT ON COLUMN cumplimiento.persona_por_cribar.pedido_en IS 'cuándo llegó el aviso y cuándo se cribó; vacío mientras espera.';
COMMENT ON COLUMN cumplimiento.persona_por_cribar.cribada_en IS 'cuándo llegó el aviso y cuándo se cribó; vacío mientras espera.';
