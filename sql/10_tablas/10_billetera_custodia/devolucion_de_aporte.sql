-- devolucion_de_aporte · módulo 10 — Billetera, Custodia y Dinero Electrónico
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS nucleo_financiero.devolucion_de_aporte (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  aporte_id                          UUID NOT NULL,
  via                                VARCHAR(15) NOT NULL,
  monto                              NUMERIC(14,2) NOT NULL,
  moneda                             CHAR(3) NOT NULL,
  transaccion_id                     UUID,
  solicitud_retiro_id                UUID,
  creado_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_devolucion_de_aporte PRIMARY KEY (id),
  CONSTRAINT ck_devolucion_de_aporte_via CHECK (via IN ('CIERRE', 'REEMBOLSO')),
  CONSTRAINT ck_devolucion_de_aporte_monto CHECK (monto >= 0)
);

COMMENT ON TABLE nucleo_financiero.devolucion_de_aporte IS 'Módulo 10 — Billetera, Custodia y Dinero Electrónico. [append-only] La constancia de que la plata de un aporte volvió a quien lo puso, y por qué camino: un reembolso o la devolución al terminar el grupo.';
COMMENT ON COLUMN nucleo_financiero.devolucion_de_aporte.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN nucleo_financiero.devolucion_de_aporte.aporte_id IS 'FK';
COMMENT ON COLUMN nucleo_financiero.devolucion_de_aporte.via IS 'CK';
COMMENT ON COLUMN nucleo_financiero.devolucion_de_aporte.monto IS 'CK: >= 0';
COMMENT ON COLUMN nucleo_financiero.devolucion_de_aporte.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
COMMENT ON COLUMN nucleo_financiero.devolucion_de_aporte.transaccion_id IS 'FK, NULL';
COMMENT ON COLUMN nucleo_financiero.devolucion_de_aporte.solicitud_retiro_id IS 'NULL, polimorfica';
