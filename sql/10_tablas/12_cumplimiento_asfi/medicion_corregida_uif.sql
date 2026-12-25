-- medicion_corregida_uif · módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero
-- clase de dominio: MedicionCorregidaUif
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS cumplimiento.medicion_corregida_uif (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  transaccion_id                     UUID NOT NULL,
  cotizacion_anterior_id             UUID NOT NULL,
  usuario_id                         UUID NOT NULL,
  cambio_anterior                    NUMERIC(12,6) NOT NULL,
  usd_anterior                       NUMERIC(16,2) NOT NULL,
  medida_anterior_en                 TIMESTAMPTZ NOT NULL,
  cotizacion_nueva_id                UUID NOT NULL,
  cambio_nuevo                       NUMERIC(12,6) NOT NULL,
  usd_nuevo                          NUMERIC(16,2) NOT NULL,
  corregida_en                       TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_medicion_corregida_uif PRIMARY KEY (id),
  CONSTRAINT ck_medicion_corregida_uif_cambio_anterior CHECK (cambio_anterior > 0),
  CONSTRAINT ck_medicion_corregida_uif_usd_anterior CHECK (usd_anterior >= 0),
  CONSTRAINT ck_medicion_corregida_uif_cambio_nuevo CHECK (cambio_nuevo > 0),
  CONSTRAINT ck_medicion_corregida_uif_usd_nuevo CHECK (usd_nuevo >= 0)
);

COMMENT ON TABLE cumplimiento.medicion_corregida_uif IS 'Módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero. [append-only] Lo que se había medido con una cotización que después se corrigió, al lado de lo que da con la corregida; y, para cada formulario ya generado que esa medida toca, si con la medida nueva sigue alcanzando el umbral.';
COMMENT ON COLUMN cumplimiento.medicion_corregida_uif.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN cumplimiento.medicion_corregida_uif.transaccion_id IS 'una sola corrección por operación y cotización; repetir no duplica.';
COMMENT ON COLUMN cumplimiento.medicion_corregida_uif.cotizacion_anterior_id IS 'una sola corrección por operación y cotización; repetir no duplica.';
COMMENT ON COLUMN cumplimiento.medicion_corregida_uif.usuario_id IS 'IDX';
COMMENT ON COLUMN cumplimiento.medicion_corregida_uif.cambio_anterior IS 'la medida vieja. cambio_nuevo, usd_nuevo, corregida_en: la nueva.';
COMMENT ON COLUMN cumplimiento.medicion_corregida_uif.usd_anterior IS 'la medida vieja. cambio_nuevo, usd_nuevo, corregida_en: la nueva.';
COMMENT ON COLUMN cumplimiento.medicion_corregida_uif.medida_anterior_en IS 'la medida vieja. cambio_nuevo, usd_nuevo, corregida_en: la nueva.';
COMMENT ON COLUMN cumplimiento.medicion_corregida_uif.cambio_nuevo IS 'CK: > 0';
COMMENT ON COLUMN cumplimiento.medicion_corregida_uif.usd_nuevo IS 'CK: >= 0';
COMMENT ON COLUMN cumplimiento.medicion_corregida_uif.corregida_en IS 'IDX';
