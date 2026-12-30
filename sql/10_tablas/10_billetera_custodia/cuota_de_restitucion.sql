-- cuota_de_restitucion · módulo 10 — Billetera, Custodia y Dinero Electrónico
-- clase de dominio: CuotaDeRestitucion
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS nucleo_financiero.cuota_de_restitucion (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  acto_id                            UUID NOT NULL,
  numero                             SMALLINT NOT NULL,
  vence_en                           DATE NOT NULL,
  monto                              NUMERIC(16,2) NOT NULL,
  CONSTRAINT pk_cuota_de_restitucion PRIMARY KEY (id)
);

COMMENT ON TABLE nucleo_financiero.cuota_de_restitucion IS 'Módulo 10 — Billetera, Custodia y Dinero Electrónico. Cada pago prometido en un acuerdo: cuándo y cuánto.';
COMMENT ON COLUMN nucleo_financiero.cuota_de_restitucion.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN nucleo_financiero.cuota_de_restitucion.acto_id IS 'FK, UQ+numero';
