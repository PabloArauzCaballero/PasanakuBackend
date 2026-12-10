-- logro_de_grupo · módulo 06 — Transparencia y Reputación
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS transparencia.logro_de_grupo (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  grupo_id                           UUID NOT NULL,
  ciclo                              SMALLINT NOT NULL,
  codigo                             VARCHAR(30) NOT NULL,
  clave_idempotencia                 VARCHAR(100) NOT NULL,
  otorgado_en                        TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_logro_de_grupo PRIMARY KEY (id),
  CONSTRAINT ck_logro_de_grupo_ciclo CHECK (ciclo >= 1)
);

COMMENT ON TABLE transparencia.logro_de_grupo IS 'Módulo 06 — Transparencia y Reputación. [append-only] El logro colectivo «Grupo perfecto» (codigo): un grupo cerró un ciclo con todas las personas puntuales en todos sus periodos. Una fila por grupo y ciclo, con una clave_idempotencia determinista (GRUPO_PERFECTO:<grupo>:<ciclo>).';
COMMENT ON COLUMN transparencia.logro_de_grupo.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN transparencia.logro_de_grupo.grupo_id IS 'FK, IDX';
COMMENT ON COLUMN transparencia.logro_de_grupo.ciclo IS 'CK: >= 1';
COMMENT ON COLUMN transparencia.logro_de_grupo.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
