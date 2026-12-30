-- reparto_de_recargos · módulo 08 — Garantía, Incumplimiento, Cobranza y Sanciones
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS garantia.reparto_de_recargos (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  fondo_id                           UUID NOT NULL,
  grupo_id                           UUID NOT NULL,
  monto                              NUMERIC(14,2) NOT NULL,
  moneda                             CHAR(3) NOT NULL,
  anotado_en                         TIMESTAMPTZ NOT NULL,
  preparado_por                      UUID,
  preparado_en                       TIMESTAMPTZ,
  autorizado_por                     UUID,
  autorizado_en                      TIMESTAMPTZ,
  CONSTRAINT pk_reparto_de_recargos PRIMARY KEY (id)
);

COMMENT ON TABLE garantia.reparto_de_recargos IS 'Módulo 08 — Garantía, Incumplimiento, Cobranza y Sanciones. El reparto de los recargos por atraso que sobraron de un fondo, esperando dos firmas.';
COMMENT ON COLUMN garantia.reparto_de_recargos.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN garantia.reparto_de_recargos.fondo_id IS 'FK, UQ';
COMMENT ON COLUMN garantia.reparto_de_recargos.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
COMMENT ON COLUMN garantia.reparto_de_recargos.preparado_por IS 'FK, NULL';
COMMENT ON COLUMN garantia.reparto_de_recargos.preparado_en IS 'NULL';
COMMENT ON COLUMN garantia.reparto_de_recargos.autorizado_por IS 'FK, NULL';
COMMENT ON COLUMN garantia.reparto_de_recargos.autorizado_en IS 'NULL';
