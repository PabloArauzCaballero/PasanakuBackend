-- excepcion_segregacion · módulo 01 — Identidad, Usuarios y Seguridad
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS identidad.excepcion_segregacion (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  usuario_id                         UUID NOT NULL,
  rol_id                             UUID NOT NULL,
  motivo                             VARCHAR(160) NOT NULL,
  estado                             VARCHAR(10) NOT NULL,
  pedida_por                         UUID NOT NULL,
  pedida_en                          TIMESTAMPTZ NOT NULL,
  vence_en                           TIMESTAMPTZ NOT NULL,
  resuelta_por                       UUID,
  resuelta_en                        TIMESTAMPTZ,
  motivo_resolucion                  VARCHAR(160),
  CONSTRAINT pk_excepcion_segregacion PRIMARY KEY (id),
  CONSTRAINT ck_excepcion_segregacion_estado CHECK (estado IN ('PENDIENTE', 'APROBADA', 'RECHAZADA', 'VENCIDA'))
);

COMMENT ON TABLE identidad.excepcion_segregacion IS 'Módulo 01 — Identidad, Usuarios y Seguridad. El pedido de que una persona reúna por un plazo corto un rol que completa un par incompatible que admite excepción.';
COMMENT ON COLUMN identidad.excepcion_segregacion.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN identidad.excepcion_segregacion.usuario_id IS 'FK, IDX';
COMMENT ON COLUMN identidad.excepcion_segregacion.rol_id IS 'FK, IDX';
COMMENT ON COLUMN identidad.excepcion_segregacion.estado IS 'CK: PENDIENTE|APROBADA|RECHAZADA|VENCIDA';
COMMENT ON COLUMN identidad.excepcion_segregacion.pedida_por IS 'FK';
COMMENT ON COLUMN identidad.excepcion_segregacion.resuelta_por IS 'NULL, FK';
COMMENT ON COLUMN identidad.excepcion_segregacion.resuelta_en IS 'NULL';
COMMENT ON COLUMN identidad.excepcion_segregacion.motivo_resolucion IS 'NULL';
