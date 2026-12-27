-- corrida_pago_automatico · módulo 03 — Aportes, Pagos QR y Conciliación
-- clase de dominio: CorridaPagoAutomatico
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS aportes.corrida_pago_automatico (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  inicio_id                          UUID,
  dia                                DATE NOT NULL,
  corrida_en                         TIMESTAMPTZ NOT NULL,
  terminada                          BOOLEAN DEFAULT FALSE NOT NULL,
  pedidas                            INTEGER NOT NULL,
  no_corresponde                     INTEGER NOT NULL,
  sin_datos                          INTEGER NOT NULL,
  fallidas                           INTEGER NOT NULL,
  CONSTRAINT pk_corrida_pago_automatico PRIMARY KEY (id)
);

COMMENT ON TABLE aportes.corrida_pago_automatico IS 'Módulo 03 — Aportes, Pagos QR y Conciliación. [append-only] La constancia de cada corrida del pago automático: de qué día, a qué hora, si terminó y qué pasó con las cuotas que miró.';
COMMENT ON COLUMN aportes.corrida_pago_automatico.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN aportes.corrida_pago_automatico.dia IS 'IDX';
