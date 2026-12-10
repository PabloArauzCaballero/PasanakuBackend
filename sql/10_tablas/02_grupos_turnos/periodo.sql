-- periodo · módulo 02 — Grupos, Cupos, Turnos y Gobernanza
-- clase de dominio: Periodo
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS grupos.periodo (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  grupo_id                           UUID NOT NULL,
  numero                             SMALLINT NOT NULL,
  fecha_inicio                       DATE NOT NULL,
  fecha_limite_pago                  DATE NOT NULL,
  fecha_fin_gracia                   DATE NOT NULL,
  fecha_entrega_prevista             DATE NOT NULL,
  estado                             VARCHAR(15) NOT NULL,
  monto_objetivo                     NUMERIC(14,2) DEFAULT 0 NOT NULL,
  moneda                             CHAR(3),
  monto_recaudado                    NUMERIC(14,2) DEFAULT 0 NOT NULL,
  cupos_morosos                      SMALLINT NOT NULL,
  cuotas_confirmadas                 SMALLINT,
  cuotas_confirmadas_en              TIMESTAMPTZ,
  CONSTRAINT pk_periodo PRIMARY KEY (id),
  CONSTRAINT ck_periodo_estado CHECK (estado IN ('ABIERTO', 'CANCELADO', 'CERRADO', 'EN_GRACIA', 'LIQUIDADO', 'PROGRAMADO')),
  CONSTRAINT ck_periodo_monto_objetivo CHECK (monto_objetivo >= 0),
  CONSTRAINT ck_periodo_monto_recaudado CHECK (monto_recaudado >= 0)
);

-- Evolucion: CHECK ampliado (ver CK_AMPLIADOS en modelo.py).
ALTER TABLE grupos.periodo DROP CONSTRAINT IF EXISTS ck_periodo_monto_objetivo;
ALTER TABLE grupos.periodo ADD CONSTRAINT ck_periodo_monto_objetivo CHECK (monto_objetivo >= 0);

-- Evolucion: CHECK ampliado (ver CK_AMPLIADOS en modelo.py).
ALTER TABLE grupos.periodo DROP CONSTRAINT IF EXISTS ck_periodo_monto_recaudado;
ALTER TABLE grupos.periodo ADD CONSTRAINT ck_periodo_monto_recaudado CHECK (monto_recaudado >= 0);

COMMENT ON TABLE grupos.periodo IS 'Módulo 02 — Grupos, Cupos, Turnos y Gobernanza. Un ciclo de aporte del grupo: del 1 al N, con sus fechas de vencimiento y gracia, y cuánto se recaudó.';
COMMENT ON COLUMN grupos.periodo.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN grupos.periodo.grupo_id IS 'FK, IDX';
COMMENT ON COLUMN grupos.periodo.numero IS 'UQ+grupo_id';
COMMENT ON COLUMN grupos.periodo.fecha_limite_pago IS 'IDX';
COMMENT ON COLUMN grupos.periodo.estado IS 'CK, IDX';
COMMENT ON COLUMN grupos.periodo.monto_objetivo IS 'CK: >= 0';
COMMENT ON COLUMN grupos.periodo.monto_recaudado IS 'CK: >= 0';
