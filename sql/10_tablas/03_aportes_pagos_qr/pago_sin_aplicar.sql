-- pago_sin_aplicar · módulo 03 — Aportes, Pagos QR y Conciliación
-- clase de dominio: PagoSinAplicar
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS aportes.pago_sin_aplicar (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  webhook_id                         UUID NOT NULL,
  proveedor_id                       UUID NOT NULL,
  orden_cobro_id                     UUID,
  obligacion_id                      UUID,
  usuario_pagador_id                 UUID,
  referencia_proveedor               VARCHAR(120),
  monto                              NUMERIC(14,2),
  moneda                             CHAR(3),
  motivo                             VARCHAR(25) NOT NULL,
  estado                             VARCHAR(10) NOT NULL,
  pago_id                            UUID,
  recibido_en                        TIMESTAMPTZ DEFAULT now() NOT NULL,
  resuelto_en                        TIMESTAMPTZ,
  CONSTRAINT pk_pago_sin_aplicar PRIMARY KEY (id),
  CONSTRAINT ck_pago_sin_aplicar_motivo CHECK (motivo IN ('ORDEN_INEXISTENTE', 'SIN_PAGADOR', 'IMPORTE_ILEGIBLE', 'IMPORTE_DISTINTO', 'ORDEN_YA_PAGADA', 'CUOTA_CERRADA', 'PAGO_EN_PROCESO')),
  CONSTRAINT ck_pago_sin_aplicar_estado CHECK (estado IN ('PENDIENTE', 'APLICADO', 'ANULADO'))
);

COMMENT ON TABLE aportes.pago_sin_aplicar IS 'Módulo 03 — Aportes, Pagos QR y Conciliación. Un pago que la pasarela confirmó con firma válida y que no se pudo acreditar a ninguna cuota: la orden no existe, el importe es otro, la cuota ya estaba pagada.';
COMMENT ON COLUMN aportes.pago_sin_aplicar.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN aportes.pago_sin_aplicar.webhook_id IS 'UQ, un aviso de la pasarela deja a lo sumo un pago sin aplicar';
COMMENT ON COLUMN aportes.pago_sin_aplicar.proveedor_id IS 'FK, IDX';
COMMENT ON COLUMN aportes.pago_sin_aplicar.orden_cobro_id IS 'FK, IDX, NULL';
COMMENT ON COLUMN aportes.pago_sin_aplicar.obligacion_id IS 'FK, IDX, NULL';
COMMENT ON COLUMN aportes.pago_sin_aplicar.usuario_pagador_id IS 'NULL';
COMMENT ON COLUMN aportes.pago_sin_aplicar.referencia_proveedor IS 'NULL';
COMMENT ON COLUMN aportes.pago_sin_aplicar.monto IS 'NULL';
COMMENT ON COLUMN aportes.pago_sin_aplicar.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
COMMENT ON COLUMN aportes.pago_sin_aplicar.motivo IS 'CK: ORDEN_INEXISTENTE|SIN_PAGADOR|IMPORTE_ILEGIBLE|IMPORTE_DISTINTO|ORDEN_YA_PAGADA|CUOTA_CERRADA|PAGO_EN_PROCESO';
COMMENT ON COLUMN aportes.pago_sin_aplicar.estado IS 'CK: PENDIENTE|APLICADO|ANULADO, IDX';
COMMENT ON COLUMN aportes.pago_sin_aplicar.pago_id IS 'FK, NULL';
COMMENT ON COLUMN aportes.pago_sin_aplicar.resuelto_en IS 'NULL';
