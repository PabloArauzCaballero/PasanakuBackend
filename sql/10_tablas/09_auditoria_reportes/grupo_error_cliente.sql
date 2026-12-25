-- grupo_error_cliente · módulo 09 — Auditoría, Reportes y Cumplimiento
-- clase de dominio: GrupoErrorCliente
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS auditoria.grupo_error_cliente (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  huella                             CHAR(64) NOT NULL,
  superficie                         VARCHAR(12) NOT NULL,
  tipo                               VARCHAR(80) NOT NULL,
  codigo                             VARCHAR(20),
  pantalla                           VARCHAR(120) NOT NULL,
  muestra                            TEXT NOT NULL,
  estado                             VARCHAR(12) NOT NULL,
  veces                              BIGINT NOT NULL,
  primera_vez_en                     TIMESTAMPTZ NOT NULL,
  ultima_vez_en                      TIMESTAMPTZ NOT NULL,
  ultima_version                     VARCHAR(40) NOT NULL,
  versiones_vistas                   JSONB,
  resuelto_en                        TIMESTAMPTZ,
  version                            INTEGER DEFAULT 0 NOT NULL,
  CONSTRAINT pk_grupo_error_cliente PRIMARY KEY (id),
  CONSTRAINT ck_grupo_error_cliente_superficie CHECK (superficie IN ('APP_ANDROID', 'APP_IOS', 'APP_WEB', 'BACKOFFICE', 'SITIO')),
  CONSTRAINT ck_grupo_error_cliente_estado CHECK (estado IN ('EN_CURSO', 'NUEVO', 'REAPARECIO', 'RESUELTO')),
  CONSTRAINT ck_grupo_error_cliente_veces CHECK (veces >= 0)
);

COMMENT ON TABLE auditoria.grupo_error_cliente IS 'Módulo 09 — Auditoría, Reportes y Cumplimiento. Un mismo error de la app, el sitio o el backoffice, agrupado por huella: superficie, tipo (la clase del error), codigo de la API si lo hay y pantalla con los identificadores quitados. veces cuenta cuántas ocurrió y muestra guarda los últimos pasos del código, nunca el mensaje del error.';
COMMENT ON COLUMN auditoria.grupo_error_cliente.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN auditoria.grupo_error_cliente.huella IS 'UQ';
COMMENT ON COLUMN auditoria.grupo_error_cliente.superficie IS 'CK';
COMMENT ON COLUMN auditoria.grupo_error_cliente.codigo IS 'NULL';
COMMENT ON COLUMN auditoria.grupo_error_cliente.estado IS 'CK, IDX';
COMMENT ON COLUMN auditoria.grupo_error_cliente.veces IS 'CK: >= 0';
COMMENT ON COLUMN auditoria.grupo_error_cliente.ultima_vez_en IS 'IDX';
COMMENT ON COLUMN auditoria.grupo_error_cliente.resuelto_en IS 'NULL';
