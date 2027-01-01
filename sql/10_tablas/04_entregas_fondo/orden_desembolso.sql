-- orden_desembolso · módulo 04 — Entregas de Fondo
-- clase de dominio: OrdenDesembolso
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS entregas.orden_desembolso (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  entrega_id                         UUID NOT NULL,
  proveedor_id                       UUID NOT NULL,
  cuenta_destino_id                  UUID NOT NULL,
  monto                              NUMERIC(14,2) NOT NULL,
  moneda                             CHAR(3) NOT NULL,
  estado                             VARCHAR(25) NOT NULL,
  referencia_proveedor               VARCHAR(80),
  glosa                              VARCHAR(140) NOT NULL,
  clave_idempotencia                 VARCHAR(80) NOT NULL,
  creada_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  acreditada_en                      TIMESTAMPTZ,
  anulada_por                        UUID,
  anulada_en                         TIMESTAMPTZ,
  motivo_anulacion                   VARCHAR(300),
  cancelacion_proveedor_ref          VARCHAR(80),
  devuelta_en                        TIMESTAMPTZ,
  devolucion_ref                     VARCHAR(80),
  motivo_devolucion                  VARCHAR(40),
  constancia_referencia              VARCHAR(60),
  constancia_fecha                   DATE,
  constancia_cargada_por             UUID,
  constancia_cargada_en              TIMESTAMPTZ,
  reenvio_pedido                     UUID,
  reenvio_pedido_por                 UUID,
  reenvio_pedido_en                  TIMESTAMPTZ,
  reenvio_aprobado_por               UUID,
  reenvio_aprobado_en                TIMESTAMPTZ,
  reenvio_orden                      UUID,
  CONSTRAINT pk_orden_desembolso PRIMARY KEY (id),
  CONSTRAINT ck_orden_desembolso_estado CHECK (estado IN ('ACREDITADA', 'ANULACION_PENDIENTE', 'CANCELADA', 'CREADA', 'DEVUELTA_POR_BANCO', 'ENVIADA_A_PROVEEDOR', 'EN_PROCESO', 'RECHAZADA', 'RETENIDA'))
);

-- Evolucion: CHECK ampliado (ver CK_AMPLIADOS en modelo.py).
ALTER TABLE entregas.orden_desembolso DROP CONSTRAINT IF EXISTS ck_orden_desembolso_estado;
ALTER TABLE entregas.orden_desembolso ADD CONSTRAINT ck_orden_desembolso_estado CHECK (estado IN ('ACREDITADA', 'ANULACION_PENDIENTE', 'CANCELADA', 'CREADA', 'DEVUELTA_POR_BANCO', 'ENVIADA_A_PROVEEDOR', 'EN_PROCESO', 'RECHAZADA', 'RETENIDA'));

COMMENT ON TABLE entregas.orden_desembolso IS 'Módulo 04 — Entregas de Fondo. La instrucción concreta al proveedor de pagos para transferir el neto a la cuenta del beneficiario.';
COMMENT ON COLUMN entregas.orden_desembolso.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN entregas.orden_desembolso.entrega_id IS 'FK, IDX';
COMMENT ON COLUMN entregas.orden_desembolso.proveedor_id IS 'FK, M3';
COMMENT ON COLUMN entregas.orden_desembolso.cuenta_destino_id IS 'FK';
COMMENT ON COLUMN entregas.orden_desembolso.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
COMMENT ON COLUMN entregas.orden_desembolso.estado IS 'CK, IDX';
COMMENT ON COLUMN entregas.orden_desembolso.referencia_proveedor IS 'UQ, NULL';
COMMENT ON COLUMN entregas.orden_desembolso.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
COMMENT ON COLUMN entregas.orden_desembolso.acreditada_en IS 'NULL';
