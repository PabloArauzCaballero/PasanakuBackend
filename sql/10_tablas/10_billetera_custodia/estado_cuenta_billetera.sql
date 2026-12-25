-- estado_cuenta_billetera · módulo 10 — Billetera, Custodia y Dinero Electrónico
-- clase de dominio: EstadoCuentaBilletera
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS nucleo_financiero.estado_cuenta_billetera (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  cuenta_billetera_id                UUID NOT NULL,
  solicitado_por                     UUID,
  periodo_desde                      DATE NOT NULL,
  periodo_hasta                      DATE NOT NULL,
  moneda                             CHAR(3),
  formato                            VARCHAR(3),
  huella_codigo                      VARCHAR(64),
  motivo_tercero                     VARCHAR(25),
  titular_nombre                     VARCHAR(161),
  saldo_inicial                      NUMERIC(16,2) DEFAULT 0 NOT NULL,
  total_creditos                     NUMERIC(16,2) DEFAULT 0 NOT NULL,
  total_debitos                      NUMERIC(16,2) DEFAULT 0 NOT NULL,
  saldo_final                        NUMERIC(16,2) DEFAULT 0 NOT NULL,
  cantidad_movimientos               INTEGER DEFAULT 0 NOT NULL,
  url_archivo                        VARCHAR(255),
  hash_archivo                       VARCHAR(64) NOT NULL,
  emitido_en                         TIMESTAMPTZ DEFAULT now() NOT NULL,
  entregado_en                       TIMESTAMPTZ,
  CONSTRAINT pk_estado_cuenta_billetera PRIMARY KEY (id),
  CONSTRAINT ck_estado_cuenta_billetera_formato CHECK (formato IN ('CSV', 'PDF')),
  CONSTRAINT ck_estado_cuenta_billetera_motivo_tercero CHECK (motivo_tercero IN ('CONTROL_INTERNO', 'PEDIDO_DEL_TITULAR', 'RECLAMO', 'REQUERIMIENTO_AUTORIDAD'))
);

COMMENT ON TABLE nucleo_financiero.estado_cuenta_billetera IS 'Módulo 10 — Billetera, Custodia y Dinero Electrónico. [append-only] La constancia de cada extracto emitido: qué período, con qué saldos, quién lo pidió y con qué huella. El archivo no se guarda.';
COMMENT ON COLUMN nucleo_financiero.estado_cuenta_billetera.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN nucleo_financiero.estado_cuenta_billetera.cuenta_billetera_id IS 'FK, IDX';
COMMENT ON COLUMN nucleo_financiero.estado_cuenta_billetera.url_archivo IS 'NULL';
COMMENT ON COLUMN nucleo_financiero.estado_cuenta_billetera.entregado_en IS 'NULL';
