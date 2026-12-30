-- cotizacion_manual · módulo 11 — Tarifas, Comisiones, Impuestos y Facturación
-- clase de dominio: CotizacionManual
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS tarifas.cotizacion_manual (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  fecha                              DATE NOT NULL,
  bolivianos_por_dolar               NUMERIC(12,6) NOT NULL,
  fuente_nombre                      VARCHAR(120) NOT NULL,
  fuente_url                         VARCHAR(500) NOT NULL,
  pedida_por                         UUID NOT NULL,
  pedida_en                          TIMESTAMPTZ NOT NULL,
  resuelta_por                       UUID,
  resuelta_en                        TIMESTAMPTZ,
  motivo_rechazo                     VARCHAR(500),
  motivo_autorizacion                VARCHAR(500),
  corrige_id                         UUID,
  motivo_correccion                  VARCHAR(500),
  reemplazada_en                     TIMESTAMPTZ,
  estado                             VARCHAR(12) NOT NULL,
  clave_idempotencia                 UUID NOT NULL,
  CONSTRAINT pk_cotizacion_manual PRIMARY KEY (id),
  CONSTRAINT ck_cotizacion_manual_bolivianos_por_dolar CHECK (bolivianos_por_dolar > 0),
  CONSTRAINT ck_cotizacion_manual_estado CHECK (estado IN ('AUTORIZADA', 'PEDIDA', 'RECHAZADA', 'REEMPLAZADA'))
);

COMMENT ON TABLE tarifas.cotizacion_manual IS 'Módulo 11 — Tarifas, Comisiones, Impuestos y Facturación. El pedido de cargar a mano cuántos bolivianos vale un dólar un día en que falta la cotización oficial.';
COMMENT ON COLUMN tarifas.cotizacion_manual.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN tarifas.cotizacion_manual.fecha IS 'IDX';
COMMENT ON COLUMN tarifas.cotizacion_manual.bolivianos_por_dolar IS 'CK: > 0';
COMMENT ON COLUMN tarifas.cotizacion_manual.resuelta_por IS 'NULL';
COMMENT ON COLUMN tarifas.cotizacion_manual.resuelta_en IS 'NULL';
COMMENT ON COLUMN tarifas.cotizacion_manual.motivo_rechazo IS 'NULL';
COMMENT ON COLUMN tarifas.cotizacion_manual.motivo_autorizacion IS 'NULL';
COMMENT ON COLUMN tarifas.cotizacion_manual.corrige_id IS 'FK, NULL';
COMMENT ON COLUMN tarifas.cotizacion_manual.motivo_correccion IS 'NULL';
COMMENT ON COLUMN tarifas.cotizacion_manual.reemplazada_en IS 'NULL';
COMMENT ON COLUMN tarifas.cotizacion_manual.estado IS 'CK, IDX';
COMMENT ON COLUMN tarifas.cotizacion_manual.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
