-- par_incompatible · módulo 01 — Identidad, Usuarios y Seguridad
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS identidad.par_incompatible (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  permiso_a_id                       UUID NOT NULL,
  permiso_b_id                       UUID NOT NULL,
  motivo                             VARCHAR(160) NOT NULL,
  admite_excepcion                   BOOLEAN DEFAULT FALSE NOT NULL,
  CONSTRAINT pk_par_incompatible PRIMARY KEY (id)
);

COMMENT ON TABLE identidad.par_incompatible IS 'Módulo 01 — Identidad, Usuarios y Seguridad. El catálogo de pares de permisos que una misma persona no puede reunir: quien autoriza una entrega no la ejecuta, quien registra un bloqueo por autoridad no lo levanta, quien da de alta anunciantes no aprueba campañas.';
COMMENT ON COLUMN identidad.par_incompatible.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN identidad.par_incompatible.permiso_a_id IS 'FK';
COMMENT ON COLUMN identidad.par_incompatible.permiso_b_id IS 'FK, UQ+permiso_a_id';
