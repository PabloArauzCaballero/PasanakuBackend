-- propuesta_tarifario · módulo 11 — Tarifas, Comisiones, Impuestos y Facturación
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS tarifas.propuesta_tarifario (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  tarifario_base_id                  UUID NOT NULL,
  nombre                             VARCHAR(120) NOT NULL,
  tipo_cambio                        VARCHAR(20) NOT NULL,
  dias_preaviso                      SMALLINT NOT NULL,
  acta_comite                        VARCHAR(60) NOT NULL,
  url_publicacion                    VARCHAR(500) NOT NULL,
  hash_documento                     CHAR(64) NOT NULL,
  canal_aviso                        VARCHAR(30) NOT NULL,
  permite_rescision_sin_costo        BOOLEAN DEFAULT FALSE NOT NULL,
  delta_ingreso_estimado             NUMERIC(16,2) NOT NULL,
  moneda                             CHAR(3) NOT NULL,
  usuarios_impactados                INTEGER NOT NULL,
  estado                             VARCHAR(12) NOT NULL,
  propuesta_por                      UUID NOT NULL,
  propuesta_en                       TIMESTAMPTZ NOT NULL,
  resuelta_por                       UUID,
  resuelta_en                        TIMESTAMPTZ,
  motivo_devolucion                  VARCHAR(500),
  tarifario_id                       UUID,
  clave_idempotencia                 UUID,
  CONSTRAINT pk_propuesta_tarifario PRIMARY KEY (id),
  CONSTRAINT ck_propuesta_tarifario_tipo_cambio CHECK (tipo_cambio IN ('INCREMENTO', 'REDUCCION', 'NUEVO_CONCEPTO', 'ELIMINACION')),
  CONSTRAINT ck_propuesta_tarifario_estado CHECK (estado IN ('PROPUESTA', 'PUBLICADA', 'DEVUELTA'))
);

COMMENT ON TABLE tarifas.propuesta_tarifario IS 'Módulo 11 — Tarifas, Comisiones, Impuestos y Facturación. Una versión nueva del tarifario escrita por una persona y todavía sin decidir. No rige ni cobra nada.';
COMMENT ON COLUMN tarifas.propuesta_tarifario.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN tarifas.propuesta_tarifario.tarifario_base_id IS 'FK, IDX';
COMMENT ON COLUMN tarifas.propuesta_tarifario.tipo_cambio IS 'CK: INCREMENTO|REDUCCION|NUEVO_CONCEPTO|ELIMINACION';
COMMENT ON COLUMN tarifas.propuesta_tarifario.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
COMMENT ON COLUMN tarifas.propuesta_tarifario.estado IS 'CK: PROPUESTA|PUBLICADA|DEVUELTA, IDX';
COMMENT ON COLUMN tarifas.propuesta_tarifario.propuesta_por IS 'FK';
COMMENT ON COLUMN tarifas.propuesta_tarifario.resuelta_por IS 'FK, NULL';
COMMENT ON COLUMN tarifas.propuesta_tarifario.resuelta_en IS 'NULL';
COMMENT ON COLUMN tarifas.propuesta_tarifario.motivo_devolucion IS 'NULL';
COMMENT ON COLUMN tarifas.propuesta_tarifario.tarifario_id IS 'FK, NULL';
COMMENT ON COLUMN tarifas.propuesta_tarifario.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
