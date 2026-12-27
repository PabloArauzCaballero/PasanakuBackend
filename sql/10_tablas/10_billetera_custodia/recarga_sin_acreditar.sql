-- recarga_sin_acreditar · módulo 10 — Billetera, Custodia y Dinero Electrónico
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS nucleo_financiero.recarga_sin_acreditar (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  orden_recarga_id                   UUID NOT NULL,
  cuenta_billetera_id                UUID NOT NULL,
  transaccion_proveedor              VARCHAR(80) NOT NULL,
  monto                              NUMERIC(16,2) NOT NULL,
  moneda                             CHAR(3) NOT NULL,
  motivo                             VARCHAR(25) NOT NULL,
  estado                             VARCHAR(10) NOT NULL,
  asiento_contable_id                UUID,
  transaccion_id                     UUID,
  pagada_en                          TIMESTAMPTZ NOT NULL,
  recibida_en                        TIMESTAMPTZ NOT NULL,
  resuelta_en                        TIMESTAMPTZ,
  CONSTRAINT pk_recarga_sin_acreditar PRIMARY KEY (id),
  CONSTRAINT ck_recarga_sin_acreditar_monto CHECK (monto > 0),
  CONSTRAINT ck_recarga_sin_acreditar_motivo CHECK (motivo IN ('IMPORTE_DISTINTO', 'LIMITE_SUPERADO', 'BILLETERA_NO_OPERATIVA', 'ORDEN_CERRADA', 'SEGUNDO_PAGO', 'SIN_CUENTA_CONTABLE')),
  CONSTRAINT ck_recarga_sin_acreditar_estado CHECK (estado IN ('PENDIENTE', 'ACREDITADA', 'ANULADA'))
);

COMMENT ON TABLE nucleo_financiero.recarga_sin_acreditar IS 'Módulo 10 — Billetera, Custodia y Dinero Electrónico. Un pago de una recarga que el banco cobró y que no se pudo sumar al saldo: el importe es otro, supera un tope, la billetera está cerrada, la orden ya no admite pagos o ya estaba pagada.';
COMMENT ON COLUMN nucleo_financiero.recarga_sin_acreditar.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN nucleo_financiero.recarga_sin_acreditar.orden_recarga_id IS 'FK, IDX';
COMMENT ON COLUMN nucleo_financiero.recarga_sin_acreditar.cuenta_billetera_id IS 'FK, IDX';
COMMENT ON COLUMN nucleo_financiero.recarga_sin_acreditar.transaccion_proveedor IS 'UQ, un cobro del banco deja a lo sumo una fila';
COMMENT ON COLUMN nucleo_financiero.recarga_sin_acreditar.monto IS 'CK: > 0';
COMMENT ON COLUMN nucleo_financiero.recarga_sin_acreditar.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
COMMENT ON COLUMN nucleo_financiero.recarga_sin_acreditar.motivo IS 'CK: IMPORTE_DISTINTO|LIMITE_SUPERADO|BILLETERA_NO_OPERATIVA|ORDEN_CERRADA|SEGUNDO_PAGO|SIN_CUENTA_CONTABLE';
COMMENT ON COLUMN nucleo_financiero.recarga_sin_acreditar.estado IS 'CK: PENDIENTE|ACREDITADA|ANULADA, IDX';
COMMENT ON COLUMN nucleo_financiero.recarga_sin_acreditar.asiento_contable_id IS 'FK, NULL';
COMMENT ON COLUMN nucleo_financiero.recarga_sin_acreditar.transaccion_id IS 'FK, NULL';
COMMENT ON COLUMN nucleo_financiero.recarga_sin_acreditar.resuelta_en IS 'NULL';
