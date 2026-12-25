-- caso_contable · módulo 03 — Aportes, Pagos QR y Conciliación
-- clase de dominio: CasoContable
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS nucleo_financiero.caso_contable (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  control_contable_id                UUID NOT NULL,
  comparacion                        VARCHAR(12) NOT NULL,
  clave                              VARCHAR(40) NOT NULL,
  moneda                             CHAR(3) NOT NULL,
  diferencia_al_abrir                NUMERIC(18,2) NOT NULL,
  estado                             VARCHAR(10) NOT NULL,
  abierto_en                         TIMESTAMPTZ DEFAULT now() NOT NULL,
  explicado_por                      UUID,
  explicado_en                       TIMESTAMPTZ,
  explicacion                        VARCHAR(500),
  devuelto_por                       UUID,
  motivo_devolucion                  VARCHAR(500),
  cerrado_por                        UUID,
  cerrado_en                         TIMESTAMPTZ,
  CONSTRAINT pk_caso_contable PRIMARY KEY (id),
  CONSTRAINT ck_caso_contable_comparacion CHECK (comparacion IN ('MASA', 'BILLETERA', 'CUSTODIA')),
  CONSTRAINT ck_caso_contable_estado CHECK (estado IN ('ABIERTO', 'EXPLICADO', 'CERRADO'))
);

COMMENT ON TABLE nucleo_financiero.caso_contable IS 'Módulo 03 — Aportes, Pagos QR y Conciliación. El expediente de una diferencia confirmada.';
COMMENT ON COLUMN nucleo_financiero.caso_contable.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN nucleo_financiero.caso_contable.control_contable_id IS 'FK, IDX';
COMMENT ON COLUMN nucleo_financiero.caso_contable.comparacion IS 'CK: MASA|BILLETERA|CUSTODIA';
COMMENT ON COLUMN nucleo_financiero.caso_contable.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
COMMENT ON COLUMN nucleo_financiero.caso_contable.estado IS 'CK: ABIERTO|EXPLICADO|CERRADO, IDX';
COMMENT ON COLUMN nucleo_financiero.caso_contable.explicado_por IS 'FK, NULL';
COMMENT ON COLUMN nucleo_financiero.caso_contable.explicado_en IS 'NULL';
COMMENT ON COLUMN nucleo_financiero.caso_contable.explicacion IS 'NULL';
COMMENT ON COLUMN nucleo_financiero.caso_contable.devuelto_por IS 'FK, NULL';
COMMENT ON COLUMN nucleo_financiero.caso_contable.motivo_devolucion IS 'NULL';
COMMENT ON COLUMN nucleo_financiero.caso_contable.cerrado_por IS 'FK, NULL';
COMMENT ON COLUMN nucleo_financiero.caso_contable.cerrado_en IS 'NULL';
