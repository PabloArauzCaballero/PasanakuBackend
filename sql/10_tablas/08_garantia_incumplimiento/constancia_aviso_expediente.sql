-- constancia_aviso_expediente · módulo 08 — Garantía, Incumplimiento, Cobranza y Sanciones
-- clase de dominio: ConstanciaAvisoExpediente
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS garantia.constancia_aviso_expediente (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  registro_id                        UUID NOT NULL,
  tipo                               VARCHAR(25) NOT NULL,
  origen                             VARCHAR(10) NOT NULL,
  guardado_en                        TIMESTAMPTZ NOT NULL,
  limite                             TIMESTAMPTZ NOT NULL,
  evento_id                          UUID NOT NULL,
  registrada_en                      TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_constancia_aviso_expediente PRIMARY KEY (id),
  CONSTRAINT ck_constancia_aviso_expediente_tipo CHECK (tipo IN ('DESCARGO_HABILITADO', 'DESCARGO_RESUELTO')),
  CONSTRAINT ck_constancia_aviso_expediente_origen CHECK (origen IN ('APP', 'AVISO'))
);

COMMENT ON TABLE garantia.constancia_aviso_expediente IS 'Módulo 08 — Garantía, Incumplimiento, Cobranza y Sanciones. [append-only] La prueba de que a la persona se le guardó el aviso de su expediente, y hasta cuándo puede responder contando desde ese momento. Hay una por plazo (el de descargo y el de apelación) y por origen: que el aviso se guardó, o que la persona abrió su caso en la app.';
COMMENT ON COLUMN garantia.constancia_aviso_expediente.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN garantia.constancia_aviso_expediente.registro_id IS 'FK, IDX';
COMMENT ON COLUMN garantia.constancia_aviso_expediente.tipo IS 'CK';
COMMENT ON COLUMN garantia.constancia_aviso_expediente.origen IS 'CK';
