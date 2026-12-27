-- resultado_control_contable · módulo 03 — Aportes, Pagos QR y Conciliación
-- clase de dominio: ResultadoControlContable
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS nucleo_financiero.resultado_control_contable (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  control_contable_id                UUID NOT NULL,
  comparacion                        VARCHAR(12) NOT NULL,
  clave                              VARCHAR(40) NOT NULL,
  moneda                             CHAR(3) NOT NULL,
  segun_libro                        NUMERIC(18,2) NOT NULL,
  segun_origen                       NUMERIC(18,2),
  fecha_origen                       DATE,
  resultado                          VARCHAR(10) NOT NULL,
  confirmada                         BOOLEAN DEFAULT FALSE NOT NULL,
  CONSTRAINT pk_resultado_control_contable PRIMARY KEY (id),
  CONSTRAINT ck_resultado_control_contable_comparacion CHECK (comparacion IN ('MASA', 'BILLETERA', 'CUSTODIA')),
  CONSTRAINT ck_resultado_control_contable_resultado CHECK (resultado IN ('IGUAL', 'DISTINTO', 'SIN_DATO'))
);

COMMENT ON TABLE nucleo_financiero.resultado_control_contable IS 'Módulo 03 — Aportes, Pagos QR y Conciliación. [append-only] Lo que dio cada comparación: qué dice el libro, qué dice el otro lado y si coinciden.';
COMMENT ON COLUMN nucleo_financiero.resultado_control_contable.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN nucleo_financiero.resultado_control_contable.control_contable_id IS 'FK, IDX';
COMMENT ON COLUMN nucleo_financiero.resultado_control_contable.comparacion IS 'CK: MASA|BILLETERA|CUSTODIA';
COMMENT ON COLUMN nucleo_financiero.resultado_control_contable.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
COMMENT ON COLUMN nucleo_financiero.resultado_control_contable.segun_origen IS 'NULL';
COMMENT ON COLUMN nucleo_financiero.resultado_control_contable.fecha_origen IS 'NULL';
COMMENT ON COLUMN nucleo_financiero.resultado_control_contable.resultado IS 'CK: IGUAL|DISTINTO|SIN_DATO';
