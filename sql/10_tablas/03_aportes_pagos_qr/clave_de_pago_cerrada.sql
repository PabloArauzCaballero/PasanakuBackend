-- clave_de_pago_cerrada · módulo 03 — Aportes, Pagos QR y Conciliación
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS aportes.clave_de_pago_cerrada (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  obligacion_id                      UUID NOT NULL,
  clave_idempotencia                 VARCHAR(100) NOT NULL,
  cerrada_por                        UUID NOT NULL,
  cerrada_en                         TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_clave_de_pago_cerrada PRIMARY KEY (id)
);

COMMENT ON TABLE aportes.clave_de_pago_cerrada IS 'Módulo 03 — Aportes, Pagos QR y Conciliación. [append-only] La constancia de que un pedido de pagar una cuota no se hizo y ya no se puede hacer.';
COMMENT ON COLUMN aportes.clave_de_pago_cerrada.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN aportes.clave_de_pago_cerrada.obligacion_id IS 'FK';
COMMENT ON COLUMN aportes.clave_de_pago_cerrada.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
COMMENT ON COLUMN aportes.clave_de_pago_cerrada.cerrada_por IS 'polimorfica';
