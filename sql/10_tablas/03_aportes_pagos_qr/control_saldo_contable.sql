-- control_saldo_contable · módulo 03 — Aportes, Pagos QR y Conciliación
-- clase de dominio: ControlSaldoContable
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS nucleo_financiero.control_saldo_contable (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  corrido_en                         TIMESTAMPTZ NOT NULL,
  cuentas_revisadas                  INTEGER NOT NULL,
  cuentas_distintas                  INTEGER NOT NULL,
  detalle                            JSONB NOT NULL,
  CONSTRAINT pk_control_saldo_contable PRIMARY KEY (id)
);

COMMENT ON TABLE nucleo_financiero.control_saldo_contable IS 'Módulo 03 — Aportes, Pagos QR y Conciliación. [append-only] La constancia de cada comparación entre el saldo guardado de las cuentas contables y la suma del mayor: cuándo corrió, cuántas cuentas miró y cuántas no coinciden.';
COMMENT ON COLUMN nucleo_financiero.control_saldo_contable.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN nucleo_financiero.control_saldo_contable.corrido_en IS 'IDX';
