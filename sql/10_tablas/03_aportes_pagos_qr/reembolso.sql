-- reembolso · módulo 03 — Aportes, Pagos QR y Conciliación
-- clase de dominio: Reembolso
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS aportes.reembolso (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  pago_id                            UUID NOT NULL,
  monto                              NUMERIC(14,2) NOT NULL,
  moneda                             CHAR(3),
  motivo                             VARCHAR(30) NOT NULL,
  estado                             VARCHAR(15) NOT NULL,
  referencia_proveedor               VARCHAR(80),
  solicitado_por                     UUID NOT NULL,
  aprobado_por                       UUID,
  clave_idempotencia                 VARCHAR(100),
  fecha_solicitud                    TIMESTAMPTZ NOT NULL,
  fecha_ejecucion                    TIMESTAMPTZ,
  origen_clase                       VARCHAR(10),
  origen_id                          UUID,
  CONSTRAINT pk_reembolso PRIMARY KEY (id),
  CONSTRAINT ck_reembolso_monto CHECK (monto > 0),
  CONSTRAINT ck_reembolso_motivo CHECK (motivo IN ('DESCARGO_ACEPTADO', 'DISPUTA', 'DUPLICADO', 'ERROR_MONTO', 'GRUPO_CANCELADO')),
  CONSTRAINT ck_reembolso_estado CHECK (estado IN ('APROBADO', 'EJECUTADO', 'RECHAZADO', 'SOLICITADO')),
  CONSTRAINT ck_reembolso_origen_clase CHECK (origen_clase IN ('RECLAMO', 'TICKET'))
);

-- Evolucion: CHECK ampliado (ver CK_AMPLIADOS en modelo.py).
ALTER TABLE aportes.reembolso DROP CONSTRAINT IF EXISTS ck_reembolso_monto;
ALTER TABLE aportes.reembolso ADD CONSTRAINT ck_reembolso_monto CHECK (monto > 0);

-- Evolucion: CHECK ampliado (ver CK_AMPLIADOS en modelo.py).
ALTER TABLE aportes.reembolso DROP CONSTRAINT IF EXISTS ck_reembolso_motivo;
ALTER TABLE aportes.reembolso ADD CONSTRAINT ck_reembolso_motivo CHECK (motivo IN ('DESCARGO_ACEPTADO', 'DISPUTA', 'DUPLICADO', 'ERROR_MONTO', 'GRUPO_CANCELADO'));

COMMENT ON TABLE aportes.reembolso IS 'Módulo 03 — Aportes, Pagos QR y Conciliación. [append-only] La devolución de un pago, total o parcial.';
COMMENT ON COLUMN aportes.reembolso.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN aportes.reembolso.pago_id IS 'FK, IDX';
COMMENT ON COLUMN aportes.reembolso.monto IS 'CK: > 0';
COMMENT ON COLUMN aportes.reembolso.motivo IS 'CK';
COMMENT ON COLUMN aportes.reembolso.estado IS 'CK';
COMMENT ON COLUMN aportes.reembolso.referencia_proveedor IS 'NULL';
COMMENT ON COLUMN aportes.reembolso.solicitado_por IS 'FK';
COMMENT ON COLUMN aportes.reembolso.aprobado_por IS 'FK, NULL';
COMMENT ON COLUMN aportes.reembolso.fecha_ejecucion IS 'NULL';
