-- turno · módulo 02 — Grupos, Cupos, Turnos y Gobernanza
-- clase de dominio: Turno
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS grupos.turno (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  grupo_id                           UUID NOT NULL,
  periodo_id                         UUID NOT NULL,
  cupo_id                            UUID NOT NULL,
  orden_asignado                     SMALLINT NOT NULL,
  estado                             VARCHAR(15) NOT NULL,
  criterio_asignacion                VARCHAR(25) NOT NULL,
  monto_estimado_cobro               NUMERIC(14,2) DEFAULT 0 NOT NULL,
  moneda                             CHAR(3),
  confirmado_en                      TIMESTAMPTZ,
  entrega_id                         UUID,
  cobrado_por                        UUID,
  devuelto_en                        TIMESTAMPTZ,
  CONSTRAINT pk_turno PRIMARY KEY (id),
  CONSTRAINT ck_turno_estado CHECK (estado IN ('ANULADO', 'COBRADO', 'CONFIRMADO', 'DIFERIDO', 'EN_CURSO', 'PROGRAMADO')),
  CONSTRAINT ck_turno_monto_estimado_cobro CHECK (monto_estimado_cobro >= 0)
);

-- Evolucion: CHECK ampliado (ver CK_AMPLIADOS en modelo.py).
ALTER TABLE grupos.turno DROP CONSTRAINT IF EXISTS ck_turno_monto_estimado_cobro;
ALTER TABLE grupos.turno ADD CONSTRAINT ck_turno_monto_estimado_cobro CHECK (monto_estimado_cobro >= 0);

COMMENT ON TABLE grupos.turno IS 'Módulo 02 — Grupos, Cupos, Turnos y Gobernanza. El derecho de un cupo a cobrar la bolsa en un período determinado.';
COMMENT ON COLUMN grupos.turno.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN grupos.turno.grupo_id IS 'FK, IDX';
COMMENT ON COLUMN grupos.turno.periodo_id IS 'FK';
COMMENT ON COLUMN grupos.turno.cupo_id IS 'FK';
COMMENT ON COLUMN grupos.turno.estado IS 'CK';
COMMENT ON COLUMN grupos.turno.monto_estimado_cobro IS 'CK: >= 0';
COMMENT ON COLUMN grupos.turno.confirmado_en IS 'NULL';
