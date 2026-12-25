-- resolucion_pago_sin_aplicar · módulo 03 — Aportes, Pagos QR y Conciliación
-- clase de dominio: ResolucionPagoSinAplicar
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS aportes.resolucion_pago_sin_aplicar (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  pago_sin_aplicar_id                UUID NOT NULL,
  accion                             VARCHAR(20) NOT NULL,
  motivo                             VARCHAR(300) NOT NULL,
  estado                             VARCHAR(10) NOT NULL,
  propuesta_por                      UUID NOT NULL,
  propuesta_en                       TIMESTAMPTZ NOT NULL,
  revisada_por                       UUID,
  revisada_en                        TIMESTAMPTZ,
  motivo_rechazo                     VARCHAR(300),
  clave_idempotencia                 UUID NOT NULL,
  CONSTRAINT pk_resolucion_pago_sin_aplicar PRIMARY KEY (id),
  CONSTRAINT ck_resolucion_pago_sin_aplicar_accion CHECK (accion IN ('APLICAR_A_LA_CUOTA', 'ANULAR')),
  CONSTRAINT ck_resolucion_pago_sin_aplicar_estado CHECK (estado IN ('PENDIENTE', 'APROBADA', 'RECHAZADA'))
);

COMMENT ON TABLE aportes.resolucion_pago_sin_aplicar IS 'Módulo 03 — Aportes, Pagos QR y Conciliación. La propuesta de una persona de Tesorería para resolver un pago sin aplicar, y quién la aprobó o la rechazó.';
COMMENT ON COLUMN aportes.resolucion_pago_sin_aplicar.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN aportes.resolucion_pago_sin_aplicar.pago_sin_aplicar_id IS 'FK, IDX';
COMMENT ON COLUMN aportes.resolucion_pago_sin_aplicar.accion IS 'CK: APLICAR_A_LA_CUOTA|ANULAR';
COMMENT ON COLUMN aportes.resolucion_pago_sin_aplicar.estado IS 'CK: PENDIENTE|APROBADA|RECHAZADA, IDX';
COMMENT ON COLUMN aportes.resolucion_pago_sin_aplicar.revisada_por IS 'NULL';
COMMENT ON COLUMN aportes.resolucion_pago_sin_aplicar.revisada_en IS 'NULL';
COMMENT ON COLUMN aportes.resolucion_pago_sin_aplicar.motivo_rechazo IS 'NULL';
COMMENT ON COLUMN aportes.resolucion_pago_sin_aplicar.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
