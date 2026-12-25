-- acceso_de_persona · módulo 08 — Garantía, Incumplimiento, Cobranza y Sanciones
-- clase de dominio: AccesoDePersona
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS garantia.acceso_de_persona (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  usuario_id                         UUID NOT NULL,
  acceso                             VARCHAR(12) NOT NULL,
  desde                              TIMESTAMPTZ NOT NULL,
  evento_id                          UUID NOT NULL,
  registrada_en                      TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_acceso_de_persona PRIMARY KEY (id),
  CONSTRAINT ck_acceso_de_persona_acceso CHECK (acceso IN ('COMPLETO', 'NINGUNO', 'RESTRINGIDO'))
);

COMMENT ON TABLE garantia.acceso_de_persona IS 'Módulo 08 — Garantía, Incumplimiento, Cobranza y Sanciones. [append-only] Lo que identidad avisa sobre la cuenta de una persona: desde cuándo entra completa, entra solo a defenderse y pagar, o no puede entrar. Una fila por cambio.';
COMMENT ON COLUMN garantia.acceso_de_persona.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN garantia.acceso_de_persona.usuario_id IS 'FK, IDX';
COMMENT ON COLUMN garantia.acceso_de_persona.acceso IS 'CK';
