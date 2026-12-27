-- orden_retiro · módulo 10 — Billetera, Custodia y Dinero Electrónico
-- clase de dominio: OrdenRetiro
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS nucleo_financiero.orden_retiro (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  cuenta_billetera_id                UUID NOT NULL,
  instrumento_destino_id             UUID NOT NULL,
  retencion_id                       UUID,
  transaccion_id                     UUID,
  solicitada_por                     UUID NOT NULL,
  aprobada_por                       UUID,
  proveedor_id                       UUID,
  monto_solicitado                   NUMERIC(16,2) DEFAULT 0 NOT NULL,
  costo_retiro                       NUMERIC(10,2) DEFAULT 0 NOT NULL,
  monto_neto                         NUMERIC(16,2) DEFAULT 0 NOT NULL,
  moneda                             CHAR(3) NOT NULL,
  estado                             VARCHAR(20) NOT NULL,
  mfa_verificado                     BOOLEAN DEFAULT FALSE NOT NULL,
  ventana_enfriamiento_hasta         TIMESTAMPTZ,
  motivo_retencion                   VARCHAR(40),
  cotizacion_id                      UUID,
  referencia_proveedor               VARCHAR(80),
  clave_idempotencia                 VARCHAR(100) NOT NULL,
  solicitada_en                      TIMESTAMPTZ DEFAULT now() NOT NULL,
  pagada_en                          TIMESTAMPTZ,
  liberacion_propuesta_por           UUID,
  liberacion_propuesta_en            TIMESTAMPTZ,
  liberada_por                       UUID,
  liberada_en                        TIMESTAMPTZ,
  enviada_en                         TIMESTAMPTZ,
  CONSTRAINT pk_orden_retiro PRIMARY KEY (id),
  CONSTRAINT ck_orden_retiro_monto_solicitado CHECK (monto_solicitado > 0),
  CONSTRAINT ck_orden_retiro_estado CHECK (estado IN ('AUTORIZADA', 'BORRADOR', 'EN_PROCESO', 'PAGADA', 'PENDIENTE', 'RECHAZADA', 'REVERSADA'))
);

-- Evolucion: CHECK ESTRECHADO (ver CK_ESTRECHADOS en modelo.py). El ADD revalida
-- las filas existentes: falla si queda alguna con un valor retirado, sin tocar el CHECK viejo.
ALTER TABLE nucleo_financiero.orden_retiro DROP CONSTRAINT IF EXISTS ck_orden_retiro_estado,
  ADD CONSTRAINT ck_orden_retiro_estado CHECK (estado IN ('AUTORIZADA', 'BORRADOR', 'EN_PROCESO', 'PAGADA', 'PENDIENTE', 'RECHAZADA', 'REVERSADA'));

COMMENT ON TABLE nucleo_financiero.orden_retiro IS 'Módulo 10 — Billetera, Custodia y Dinero Electrónico. El *cash-in* y el *cash-out*: los dos puntos donde el dinero cruza la frontera entre el mundo bancario y el saldo de la app.';
COMMENT ON COLUMN nucleo_financiero.orden_retiro.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN nucleo_financiero.orden_retiro.cuenta_billetera_id IS 'FK, IDX';
COMMENT ON COLUMN nucleo_financiero.orden_retiro.instrumento_destino_id IS 'FK';
COMMENT ON COLUMN nucleo_financiero.orden_retiro.retencion_id IS 'FK, NULL, UQ';
COMMENT ON COLUMN nucleo_financiero.orden_retiro.transaccion_id IS 'FK, NULL';
COMMENT ON COLUMN nucleo_financiero.orden_retiro.solicitada_por IS 'FK, IDX';
COMMENT ON COLUMN nucleo_financiero.orden_retiro.aprobada_por IS 'FK, NULL';
COMMENT ON COLUMN nucleo_financiero.orden_retiro.proveedor_id IS 'FK, NULL, M3';
COMMENT ON COLUMN nucleo_financiero.orden_retiro.monto_solicitado IS 'CK: > 0';
COMMENT ON COLUMN nucleo_financiero.orden_retiro.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
COMMENT ON COLUMN nucleo_financiero.orden_retiro.estado IS 'CK, IDX';
COMMENT ON COLUMN nucleo_financiero.orden_retiro.ventana_enfriamiento_hasta IS 'NULL';
COMMENT ON COLUMN nucleo_financiero.orden_retiro.motivo_retencion IS 'NULL';
COMMENT ON COLUMN nucleo_financiero.orden_retiro.cotizacion_id IS 'NULL, polimorfica';
COMMENT ON COLUMN nucleo_financiero.orden_retiro.referencia_proveedor IS 'UQ, NULL';
COMMENT ON COLUMN nucleo_financiero.orden_retiro.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
COMMENT ON COLUMN nucleo_financiero.orden_retiro.pagada_en IS 'NULL';
