-- pedido_anulacion_factura · módulo 11 — Tarifas, Comisiones, Impuestos y Facturación
-- clase de dominio: PedidoAnulacionFactura
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS tarifas.pedido_anulacion_factura (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  factura_id                         UUID NOT NULL,
  motivo                             VARCHAR(200) NOT NULL,
  pedida_por                         UUID NOT NULL,
  pedida_en                          TIMESTAMPTZ NOT NULL,
  resuelta_por                       UUID,
  resuelta_en                        TIMESTAMPTZ,
  motivo_rechazo                     VARCHAR(500),
  estado                             VARCHAR(12) NOT NULL,
  clave_idempotencia                 UUID NOT NULL,
  CONSTRAINT pk_pedido_anulacion_factura PRIMARY KEY (id),
  CONSTRAINT ck_pedido_anulacion_factura_estado CHECK (estado IN ('APROBADA', 'PEDIDA', 'RECHAZADA'))
);

COMMENT ON TABLE tarifas.pedido_anulacion_factura IS 'Módulo 11 — Tarifas, Comisiones, Impuestos y Facturación. El pedido de anular una factura ya emitida: una persona de Contabilidad lo pide y otra lo aprueba o lo rechaza.';
COMMENT ON COLUMN tarifas.pedido_anulacion_factura.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN tarifas.pedido_anulacion_factura.factura_id IS 'FK, IDX';
COMMENT ON COLUMN tarifas.pedido_anulacion_factura.resuelta_por IS 'NULL';
COMMENT ON COLUMN tarifas.pedido_anulacion_factura.resuelta_en IS 'NULL';
COMMENT ON COLUMN tarifas.pedido_anulacion_factura.motivo_rechazo IS 'NULL';
COMMENT ON COLUMN tarifas.pedido_anulacion_factura.estado IS 'CK, IDX';
COMMENT ON COLUMN tarifas.pedido_anulacion_factura.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
