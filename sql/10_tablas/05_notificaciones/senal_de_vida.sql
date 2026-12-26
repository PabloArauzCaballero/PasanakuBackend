-- senal_de_vida · módulo 05 — Notificaciones y Comunicaciones
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS notificaciones.senal_de_vida (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  emisor                             VARCHAR(40) NOT NULL,
  ultima_en                          TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_senal_de_vida PRIMARY KEY (id)
);

COMMENT ON TABLE notificaciones.senal_de_vida IS 'Módulo 05 — Notificaciones y Comunicaciones. La última vez que un proceso vigilado avisó que terminó bien su trabajo. Hoy hay uno: el evaluador de alarmas.';
COMMENT ON COLUMN notificaciones.senal_de_vida.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN notificaciones.senal_de_vida.emisor IS 'UQ';
