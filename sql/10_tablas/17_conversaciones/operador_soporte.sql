-- operador_soporte · módulo 17 — Conversaciones del marketplace
-- clase de dominio: OperadorSoporte
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS conversaciones.operador_soporte (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  operador_id                        UUID NOT NULL,
  alias                              VARCHAR(40),
  ultima_actividad_en                TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_operador_soporte PRIMARY KEY (id)
);

COMMENT ON TABLE conversaciones.operador_soporte IS 'Módulo 17 — Conversaciones del marketplace. Quién usa la bandeja de soporte, con el alias que ven sus compañeros.';
COMMENT ON COLUMN conversaciones.operador_soporte.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN conversaciones.operador_soporte.operador_id IS 'FK, UQ';
COMMENT ON COLUMN conversaciones.operador_soporte.alias IS 'NULL';
