-- desafio_step_up · módulo 01 — Identidad, Usuarios y Seguridad
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS identidad.desafio_step_up (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  usuario_id                         UUID NOT NULL,
  proposito                          VARCHAR(20) NOT NULL,
  tipo_factor                        VARCHAR(20) NOT NULL,
  emitido_en                         TIMESTAMPTZ DEFAULT now() NOT NULL,
  expira_en                          TIMESTAMPTZ NOT NULL,
  consumido_en                       TIMESTAMPTZ,
  audiencia                          VARCHAR(40),
  acto                               VARCHAR(40),
  recurso_id                         UUID,
  monto                              NUMERIC(14,2),
  moneda                             CHAR(3),
  ligadura                           VARCHAR(64),
  CONSTRAINT pk_desafio_step_up PRIMARY KEY (id),
  CONSTRAINT ck_desafio_step_up_proposito CHECK (proposito IN ('RETIRO', 'PAGO_QR', 'TRANSFERENCIA', 'COMPRA', 'PAGO_CUOTA', 'PAGO_AUTOMATICO', 'COMPRA_EN_MERCADO', 'CUENTA_DESTINO', 'CAMBIO_CUENTA', 'ADMIN')),
  CONSTRAINT ck_desafio_step_up_monto CHECK (monto >= 0)
);

-- Evolucion: CHECK ampliado (ver CK_AMPLIADOS en modelo.py).
ALTER TABLE identidad.desafio_step_up DROP CONSTRAINT IF EXISTS ck_desafio_step_up_proposito;
ALTER TABLE identidad.desafio_step_up ADD CONSTRAINT ck_desafio_step_up_proposito CHECK (proposito IN ('RETIRO', 'PAGO_QR', 'TRANSFERENCIA', 'COMPRA', 'PAGO_CUOTA', 'PAGO_AUTOMATICO', 'COMPRA_EN_MERCADO', 'CUENTA_DESTINO', 'CAMBIO_CUENTA', 'ADMIN'));

COMMENT ON TABLE identidad.desafio_step_up IS 'Módulo 01 — Identidad, Usuarios y Seguridad. El desafío de segundo factor abierto para UNA operación sensible (retiro, cambio de cuenta o acto de operador), con lo que la evidencia que salga de él va a confirmar: el acto, el recurso y el monto atados (step-up v2) y, en un retiro, la huella de la cuenta, el destino, el monto, la moneda y la clave de idempotencia (la ligadura).';
COMMENT ON COLUMN identidad.desafio_step_up.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN identidad.desafio_step_up.usuario_id IS 'FK, IDX';
COMMENT ON COLUMN identidad.desafio_step_up.proposito IS 'CK: RETIRO|PAGO_QR|TRANSFERENCIA|COMPRA|PAGO_CUOTA|PAGO_AUTOMATICO|COMPRA_EN_MERCADO|CUENTA_DESTINO|CAMBIO_CUENTA|ADMIN';
COMMENT ON COLUMN identidad.desafio_step_up.expira_en IS 'IDX';
COMMENT ON COLUMN identidad.desafio_step_up.consumido_en IS 'NULL';
COMMENT ON COLUMN identidad.desafio_step_up.audiencia IS 'NULL';
COMMENT ON COLUMN identidad.desafio_step_up.acto IS 'NULL';
COMMENT ON COLUMN identidad.desafio_step_up.recurso_id IS 'NULL';
COMMENT ON COLUMN identidad.desafio_step_up.monto IS 'NULL, CK: >= 0';
COMMENT ON COLUMN identidad.desafio_step_up.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
COMMENT ON COLUMN identidad.desafio_step_up.ligadura IS 'NULL';
