-- area_de_tablero · módulo 09 — Auditoría, Reportes y Cumplimiento
-- clase de dominio: AreaDeTablero
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS auditoria.area_de_tablero (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  tablero_id                         UUID NOT NULL,
  area                               VARCHAR(20) NOT NULL,
  CONSTRAINT pk_area_de_tablero PRIMARY KEY (id),
  CONSTRAINT ck_area_de_tablero_area CHECK (area IN ('COMERCIAL', 'CONTABILIDAD', 'CUMPLIMIENTO', 'FINANCIERO', 'MARKETING', 'OPERACIONES', 'RIESGOS', 'SISTEMAS', 'SOPORTE'))
);

-- Evolucion: CHECK ampliado (ver CK_AMPLIADOS en modelo.py).
ALTER TABLE auditoria.area_de_tablero DROP CONSTRAINT IF EXISTS ck_area_de_tablero_area;
ALTER TABLE auditoria.area_de_tablero ADD CONSTRAINT ck_area_de_tablero_area CHECK (area IN ('COMERCIAL', 'CONTABILIDAD', 'CUMPLIMIENTO', 'FINANCIERO', 'MARKETING', 'OPERACIONES', 'RIESGOS', 'SISTEMAS', 'SOPORTE'));

COMMENT ON TABLE auditoria.area_de_tablero IS 'Módulo 09 — Auditoría, Reportes y Cumplimiento. Con qué área se comparte un tablero.';
COMMENT ON COLUMN auditoria.area_de_tablero.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN auditoria.area_de_tablero.tablero_id IS 'FK, UQ+area';
COMMENT ON COLUMN auditoria.area_de_tablero.area IS 'CK';
