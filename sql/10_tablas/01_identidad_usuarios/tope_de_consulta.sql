-- tope_de_consulta · módulo 01 — Identidad, Usuarios y Seguridad
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS identidad.tope_de_consulta (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  usuario_id                         UUID NOT NULL,
  operacion                          VARCHAR(30) NOT NULL,
  ventana_desde                      TIMESTAMPTZ NOT NULL,
  cantidad                           INTEGER NOT NULL,
  CONSTRAINT pk_tope_de_consulta PRIMARY KEY (id),
  CONSTRAINT ck_tope_de_consulta_cantidad CHECK (cantidad >= 0)
);

COMMENT ON TABLE identidad.tope_de_consulta IS 'Módulo 01 — Identidad, Usuarios y Seguridad. El contador de cuántas veces un actor hizo una consulta sensible dentro de una ventana de una hora: hoy, la búsqueda de una persona por su teléfono.';
COMMENT ON COLUMN identidad.tope_de_consulta.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN identidad.tope_de_consulta.usuario_id IS 'FK, UQ+operacion+ventana_desde';
COMMENT ON COLUMN identidad.tope_de_consulta.cantidad IS 'CK: >= 0';
