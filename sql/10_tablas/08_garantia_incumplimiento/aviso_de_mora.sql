-- aviso_de_mora · módulo 08 — Garantía, Incumplimiento, Cobranza y Sanciones
-- clase de dominio: AvisoDeMora
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS garantia.aviso_de_mora (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  obligacion_id                      UUID NOT NULL,
  evento_id                          UUID NOT NULL,
  correlation_id                     UUID NOT NULL,
  grupo_id                           UUID NOT NULL,
  periodo_id                         UUID NOT NULL,
  cupo_id                            UUID NOT NULL,
  participante_id                    UUID NOT NULL,
  registro_id                        UUID,
  estado                             VARCHAR(25) NOT NULL,
  espera                             VARCHAR(15),
  intentos                           INTEGER DEFAULT 0 NOT NULL,
  proximo_intento_en                 TIMESTAMPTZ NOT NULL,
  esperando_desde                    TIMESTAMPTZ,
  recibido_en                        TIMESTAMPTZ DEFAULT now() NOT NULL,
  actualizado_en                     TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_aviso_de_mora PRIMARY KEY (id),
  CONSTRAINT ck_aviso_de_mora_estado CHECK (estado IN ('AVISADO', 'PENDIENTE', 'POR_CONFIRMAR', 'YA_NO_SE_DEBE', 'YA_TENIA_EXPEDIENTE')),
  CONSTRAINT ck_aviso_de_mora_espera CHECK (espera IN ('FALLO', 'GRACIA', 'PAGO_EN_CURSO', 'SIN_RESPUESTA', 'SIN_TITULAR'))
);

COMMENT ON TABLE garantia.aviso_de_mora IS 'Módulo 08 — Garantía, Incumplimiento, Cobranza y Sanciones. Lo que aportes avisó sobre una cuota atrasada, una fila por cuota, y en qué quedó: si falta confirmar que se debe, qué se espera y cuándo se vuelve a preguntar.';
COMMENT ON COLUMN garantia.aviso_de_mora.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN garantia.aviso_de_mora.obligacion_id IS 'UQ';
COMMENT ON COLUMN garantia.aviso_de_mora.registro_id IS 'FK, NULL, IDX';
COMMENT ON COLUMN garantia.aviso_de_mora.estado IS 'CK';
COMMENT ON COLUMN garantia.aviso_de_mora.espera IS 'CK, NULL';
COMMENT ON COLUMN garantia.aviso_de_mora.esperando_desde IS 'NULL';
