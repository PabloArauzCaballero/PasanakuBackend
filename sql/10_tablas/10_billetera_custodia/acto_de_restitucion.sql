-- acto_de_restitucion · módulo 10 — Billetera, Custodia y Dinero Electrónico
-- clase de dominio: ActoDeRestitucion
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS nucleo_financiero.acto_de_restitucion (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  reverso_transaccion_id             UUID NOT NULL,
  tipo                               VARCHAR(12) NOT NULL,
  monto                              NUMERIC(16,2) NOT NULL,
  moneda                             CHAR(3) NOT NULL,
  motivo                             VARCHAR(300) NOT NULL,
  comprobante                        VARCHAR(80) NOT NULL,
  recibido_en                        DATE,
  tolerancia_dias                    SMALLINT,
  corrige_id                         UUID,
  clave_idempotencia                 VARCHAR(100) NOT NULL,
  estado                             VARCHAR(12) NOT NULL,
  solicitado_por                     UUID NOT NULL,
  solicitado_en                      TIMESTAMPTZ NOT NULL,
  resuelto_por                       UUID,
  resuelto_en                        TIMESTAMPTZ,
  motivo_rechazo                     VARCHAR(300),
  asiento_id                         UUID,
  CONSTRAINT pk_acto_de_restitucion PRIMARY KEY (id),
  CONSTRAINT ck_acto_de_restitucion_tipo CHECK (tipo IN ('RECUPERADA', 'ACUERDO', 'PAGO', 'ASUMIDA', 'CORRECCION')),
  CONSTRAINT ck_acto_de_restitucion_estado CHECK (estado IN ('SOLICITADO', 'AUTORIZADO', 'RECHAZADO'))
);

COMMENT ON TABLE nucleo_financiero.acto_de_restitucion IS 'Módulo 10 — Billetera, Custodia y Dinero Electrónico. Cada paso para cerrar un reverso que no se pudo hacer porque la plata ya se había gastado: lo recuperado, un acuerdo en pagos, cada pago, la pérdida que asume la empresa o la corrección de uno de esos.';
COMMENT ON COLUMN nucleo_financiero.acto_de_restitucion.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN nucleo_financiero.acto_de_restitucion.reverso_transaccion_id IS 'FK, IDX';
COMMENT ON COLUMN nucleo_financiero.acto_de_restitucion.tipo IS 'CK: RECUPERADA | ACUERDO | PAGO | ASUMIDA | CORRECCION';
COMMENT ON COLUMN nucleo_financiero.acto_de_restitucion.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
COMMENT ON COLUMN nucleo_financiero.acto_de_restitucion.recibido_en IS 'NULL';
COMMENT ON COLUMN nucleo_financiero.acto_de_restitucion.tolerancia_dias IS 'NULL';
COMMENT ON COLUMN nucleo_financiero.acto_de_restitucion.corrige_id IS 'FK, NULL, IDX';
COMMENT ON COLUMN nucleo_financiero.acto_de_restitucion.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
COMMENT ON COLUMN nucleo_financiero.acto_de_restitucion.estado IS 'CK: SOLICITADO | AUTORIZADO | RECHAZADO';
COMMENT ON COLUMN nucleo_financiero.acto_de_restitucion.solicitado_por IS 'FK';
COMMENT ON COLUMN nucleo_financiero.acto_de_restitucion.resuelto_por IS 'FK, NULL';
COMMENT ON COLUMN nucleo_financiero.acto_de_restitucion.resuelto_en IS 'NULL';
COMMENT ON COLUMN nucleo_financiero.acto_de_restitucion.motivo_rechazo IS 'NULL';
COMMENT ON COLUMN nucleo_financiero.acto_de_restitucion.asiento_id IS 'FK, NULL';
