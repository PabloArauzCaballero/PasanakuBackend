-- logro_de_grupo · módulo 06 — Transparencia y Reputación
-- clase de dominio: LogroDeGrupo
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS transparencia.logro_de_grupo (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  grupo_id                           UUID NOT NULL,
  ciclo                              SMALLINT NOT NULL,
  tipo                               VARCHAR(20) NOT NULL,
  clave_idempotencia                 VARCHAR(100) NOT NULL,
  otorgado_en                        TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_logro_de_grupo PRIMARY KEY (id),
  CONSTRAINT ck_logro_de_grupo_ciclo CHECK (ciclo > 0),
  CONSTRAINT ck_logro_de_grupo_tipo CHECK (tipo IN ('GRUPO_PERFECTO'))
);

COMMENT ON TABLE transparencia.logro_de_grupo IS 'Módulo 06 — Transparencia y Reputación. Un logro que gana el grupo entero, no una persona: hoy GRUPO_PERFECTO (el ciclo cerró con todos puntuales en todos sus periodos).';
COMMENT ON COLUMN transparencia.logro_de_grupo.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN transparencia.logro_de_grupo.grupo_id IS 'IDX';
COMMENT ON COLUMN transparencia.logro_de_grupo.ciclo IS 'CK: > 0';
COMMENT ON COLUMN transparencia.logro_de_grupo.tipo IS 'CK';
COMMENT ON COLUMN transparencia.logro_de_grupo.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
