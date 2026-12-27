-- cambio_proveedor · módulo 05 — Notificaciones y Comunicaciones
-- clase de dominio: CambioProveedor
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS notificaciones.cambio_proveedor (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  proveedor_id                       UUID NOT NULL,
  accion                             VARCHAR(10) NOT NULL,
  prioridad_anterior                 SMALLINT,
  prioridad_nueva                    SMALLINT,
  motivo                             VARCHAR(300) NOT NULL,
  estado                             VARCHAR(10) NOT NULL,
  propuesto_por                      UUID NOT NULL,
  propuesto_en                       TIMESTAMPTZ NOT NULL,
  revisado_por                       UUID,
  revisado_en                        TIMESTAMPTZ,
  motivo_rechazo                     VARCHAR(300),
  clave_idempotencia                 UUID NOT NULL,
  CONSTRAINT pk_cambio_proveedor PRIMARY KEY (id),
  CONSTRAINT ck_cambio_proveedor_accion CHECK (accion IN ('ENCENDER', 'APAGAR', 'PRIORIDAD')),
  CONSTRAINT ck_cambio_proveedor_estado CHECK (estado IN ('PENDIENTE', 'APLICADO', 'RECHAZADO'))
);

COMMENT ON TABLE notificaciones.cambio_proveedor IS 'Módulo 05 — Notificaciones y Comunicaciones. La propuesta de encender, apagar o cambiar la prioridad de un proveedor de mensajería, con su motivo y con quién la propuso y quién la resolvió.';
COMMENT ON COLUMN notificaciones.cambio_proveedor.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN notificaciones.cambio_proveedor.proveedor_id IS 'FK, IDX';
COMMENT ON COLUMN notificaciones.cambio_proveedor.accion IS 'CK: ENCENDER|APAGAR|PRIORIDAD';
COMMENT ON COLUMN notificaciones.cambio_proveedor.prioridad_anterior IS 'NULL';
COMMENT ON COLUMN notificaciones.cambio_proveedor.prioridad_nueva IS 'NULL';
COMMENT ON COLUMN notificaciones.cambio_proveedor.estado IS 'CK: PENDIENTE|APLICADO|RECHAZADO, IDX';
COMMENT ON COLUMN notificaciones.cambio_proveedor.revisado_por IS 'NULL';
COMMENT ON COLUMN notificaciones.cambio_proveedor.revisado_en IS 'NULL';
COMMENT ON COLUMN notificaciones.cambio_proveedor.motivo_rechazo IS 'NULL';
COMMENT ON COLUMN notificaciones.cambio_proveedor.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
