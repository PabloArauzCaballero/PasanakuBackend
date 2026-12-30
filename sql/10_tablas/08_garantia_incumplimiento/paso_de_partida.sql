-- paso_de_partida · módulo 08 — Garantía, Incumplimiento, Cobranza y Sanciones
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS garantia.paso_de_partida (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  movimiento_fondo_id                UUID NOT NULL,
  paso                               VARCHAR(12) NOT NULL,
  origen                             VARCHAR(12),
  participante_id                    UUID,
  actor_id                           UUID,
  motivo                             VARCHAR(200),
  registrado_en                      TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_paso_de_partida PRIMARY KEY (id),
  CONSTRAINT ck_paso_de_partida_paso CHECK (paso IN ('ANOTADA', 'AUTORIZADA', 'PROPUESTA')),
  CONSTRAINT ck_paso_de_partida_origen CHECK (origen IN ('APORTE', 'REPOSICION', 'SOBRANTE'))
);

COMMENT ON TABLE garantia.paso_de_partida IS 'Módulo 08 — Garantía, Incumplimiento, Cobranza y Sanciones. [append-only] La historia de una partida a aclarar del modelo A: de quién era la plata, quién propuso devolverla y quién lo autorizó.';
COMMENT ON COLUMN garantia.paso_de_partida.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN garantia.paso_de_partida.movimiento_fondo_id IS 'FK, IDX';
COMMENT ON COLUMN garantia.paso_de_partida.paso IS 'CK';
COMMENT ON COLUMN garantia.paso_de_partida.origen IS 'CK, NULL';
COMMENT ON COLUMN garantia.paso_de_partida.participante_id IS 'FK, NULL';
COMMENT ON COLUMN garantia.paso_de_partida.actor_id IS 'FK, NULL';
COMMENT ON COLUMN garantia.paso_de_partida.motivo IS 'NULL';
