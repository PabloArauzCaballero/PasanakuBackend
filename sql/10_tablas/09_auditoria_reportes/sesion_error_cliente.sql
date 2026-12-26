-- sesion_error_cliente · módulo 09 — Auditoría, Reportes y Cumplimiento
-- clase de dominio: SesionErrorCliente
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS auditoria.sesion_error_cliente (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  grupo_error_cliente_id             UUID NOT NULL,
  sesion_id                          UUID NOT NULL,
  version_app                        VARCHAR(40) NOT NULL,
  plataforma                         VARCHAR(40) NOT NULL,
  correlacion                        VARCHAR(36),
  veces                              BIGINT NOT NULL,
  ultima_vez_en                      TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_sesion_error_cliente PRIMARY KEY (id),
  CONSTRAINT ck_sesion_error_cliente_veces CHECK (veces >= 0)
);

COMMENT ON TABLE auditoria.sesion_error_cliente IS 'Módulo 09 — Auditoría, Reportes y Cumplimiento. Cuántas veces vio un error una sesión y desde qué versión. sesionId es un número al azar que el cliente inventa en cada arranque; no es la sesión de identidad. La correlacion sí lleva al pedido en los registros del servidor, que puede decir de quién fue: por eso el detalle vence a los 90 días y solo lo ve quien puede ver esos registros.';
COMMENT ON COLUMN auditoria.sesion_error_cliente.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN auditoria.sesion_error_cliente.grupo_error_cliente_id IS 'FK';
COMMENT ON COLUMN auditoria.sesion_error_cliente.sesion_id IS 'UQ+grupo_error_cliente_id+version_app';
COMMENT ON COLUMN auditoria.sesion_error_cliente.correlacion IS 'NULL';
COMMENT ON COLUMN auditoria.sesion_error_cliente.veces IS 'CK: >= 0';
COMMENT ON COLUMN auditoria.sesion_error_cliente.ultima_vez_en IS 'IDX';
