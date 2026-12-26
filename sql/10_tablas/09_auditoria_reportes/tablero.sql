-- tablero · módulo 09 — Auditoría, Reportes y Cumplimiento
-- clase de dominio: Tablero
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS auditoria.tablero (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  dueno_id                           UUID NOT NULL,
  nombre                             VARCHAR(60) NOT NULL,
  granularidad                       VARCHAR(5) NOT NULL,
  clave_idempotencia                 UUID NOT NULL,
  creado_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  actualizado_en                     TIMESTAMPTZ NOT NULL,
  version                            INTEGER DEFAULT 0 NOT NULL,
  CONSTRAINT pk_tablero PRIMARY KEY (id),
  CONSTRAINT ck_tablero_granularidad CHECK (granularidad IN ('ANIO', 'DIA', 'MES'))
);

COMMENT ON TABLE auditoria.tablero IS 'Módulo 09 — Auditoría, Reportes y Cumplimiento. Un tablero que armó una persona del backoffice: su nombre, quién lo hizo y si mira el día, el mes o el año.';
COMMENT ON COLUMN auditoria.tablero.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN auditoria.tablero.dueno_id IS 'UQ+clave_idempotencia, IDX';
COMMENT ON COLUMN auditoria.tablero.granularidad IS 'CK';
COMMENT ON COLUMN auditoria.tablero.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
