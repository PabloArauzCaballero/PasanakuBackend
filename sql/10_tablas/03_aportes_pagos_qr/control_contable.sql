-- control_contable · módulo 03 — Aportes, Pagos QR y Conciliación
-- clase de dominio: ControlContable
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS nucleo_financiero.control_contable (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  corrido_en                         TIMESTAMPTZ NOT NULL,
  comparaciones                      INTEGER NOT NULL,
  distintas                          INTEGER NOT NULL,
  sin_dato                           INTEGER NOT NULL,
  CONSTRAINT pk_control_contable PRIMARY KEY (id)
);

COMMENT ON TABLE nucleo_financiero.control_contable IS 'Módulo 03 — Aportes, Pagos QR y Conciliación. [append-only] La constancia de cada noche en que el libro contable se comparó con las billeteras y con el banco.';
COMMENT ON COLUMN nucleo_financiero.control_contable.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN nucleo_financiero.control_contable.corrido_en IS 'IDX';
