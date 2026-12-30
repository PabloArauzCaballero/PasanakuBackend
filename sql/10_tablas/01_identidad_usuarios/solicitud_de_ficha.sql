-- solicitud_de_ficha · módulo 01 — Identidad, Usuarios y Seguridad
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS identidad.solicitud_de_ficha (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  usuario_id                         UUID NOT NULL,
  departamento                       VARCHAR(60) NOT NULL,
  cargo                              VARCHAR(80) NOT NULL,
  motivo                             VARCHAR(160) NOT NULL,
  estado                             VARCHAR(10) NOT NULL,
  pedida_por                         UUID NOT NULL,
  pedida_en                          TIMESTAMPTZ NOT NULL,
  resuelta_por                       UUID,
  resuelta_en                        TIMESTAMPTZ,
  motivo_resolucion                  VARCHAR(160),
  CONSTRAINT pk_solicitud_de_ficha PRIMARY KEY (id),
  CONSTRAINT ck_solicitud_de_ficha_estado CHECK (estado IN ('PENDIENTE', 'APROBADA', 'RECHAZADA'))
);

COMMENT ON TABLE identidad.solicitud_de_ficha IS 'Módulo 01 — Identidad, Usuarios y Seguridad. El pedido de cargar la ficha laboral a una cuenta que tiene un cargo interno y no la tiene.';
COMMENT ON COLUMN identidad.solicitud_de_ficha.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN identidad.solicitud_de_ficha.usuario_id IS 'FK, IDX';
COMMENT ON COLUMN identidad.solicitud_de_ficha.estado IS 'CK: PENDIENTE|APROBADA|RECHAZADA';
COMMENT ON COLUMN identidad.solicitud_de_ficha.pedida_por IS 'FK';
COMMENT ON COLUMN identidad.solicitud_de_ficha.resuelta_por IS 'NULL, FK';
COMMENT ON COLUMN identidad.solicitud_de_ficha.resuelta_en IS 'NULL';
COMMENT ON COLUMN identidad.solicitud_de_ficha.motivo_resolucion IS 'NULL';
