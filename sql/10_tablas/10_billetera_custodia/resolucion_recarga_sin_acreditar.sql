-- resolucion_recarga_sin_acreditar · módulo 10 — Billetera, Custodia y Dinero Electrónico
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS nucleo_financiero.resolucion_recarga_sin_acreditar (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  recarga_sin_acreditar_id           UUID NOT NULL,
  accion                             VARCHAR(20) NOT NULL,
  motivo                             VARCHAR(300) NOT NULL,
  estado                             VARCHAR(10) NOT NULL,
  propuesta_por                      UUID NOT NULL,
  propuesta_en                       TIMESTAMPTZ NOT NULL,
  revisada_por                       UUID,
  revisada_en                        TIMESTAMPTZ,
  motivo_rechazo                     VARCHAR(300),
  clave_idempotencia                 UUID NOT NULL,
  CONSTRAINT pk_resolucion_recarga_sin_acreditar PRIMARY KEY (id),
  CONSTRAINT ck_resolucion_recarga_sin_acreditar_accion CHECK (accion IN ('ACREDITAR', 'ANULAR')),
  CONSTRAINT ck_resolucion_recarga_sin_acreditar_estado CHECK (estado IN ('PENDIENTE', 'APROBADA', 'RECHAZADA'))
);

COMMENT ON TABLE nucleo_financiero.resolucion_recarga_sin_acreditar IS 'Módulo 10 — Billetera, Custodia y Dinero Electrónico. La propuesta de una persona de Tesorería para resolver una recarga sin acreditar, y quién la aprobó o la rechazó.';
COMMENT ON COLUMN nucleo_financiero.resolucion_recarga_sin_acreditar.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN nucleo_financiero.resolucion_recarga_sin_acreditar.recarga_sin_acreditar_id IS 'FK, IDX';
COMMENT ON COLUMN nucleo_financiero.resolucion_recarga_sin_acreditar.accion IS 'CK: ACREDITAR|ANULAR';
COMMENT ON COLUMN nucleo_financiero.resolucion_recarga_sin_acreditar.estado IS 'CK: PENDIENTE|APROBADA|RECHAZADA, IDX';
COMMENT ON COLUMN nucleo_financiero.resolucion_recarga_sin_acreditar.revisada_por IS 'NULL';
COMMENT ON COLUMN nucleo_financiero.resolucion_recarga_sin_acreditar.revisada_en IS 'NULL';
COMMENT ON COLUMN nucleo_financiero.resolucion_recarga_sin_acreditar.motivo_rechazo IS 'NULL';
COMMENT ON COLUMN nucleo_financiero.resolucion_recarga_sin_acreditar.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
