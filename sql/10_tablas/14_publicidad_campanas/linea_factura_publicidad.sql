-- linea_factura_publicidad · módulo 14 — Publicidad y Campañas
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.linea_factura_publicidad (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  factura_publicidad_id              UUID NOT NULL,
  campana_publicitaria_id            UUID NOT NULL,
  periodo_consumo                    VARCHAR(7),
  consumo                            NUMERIC(14,4) NOT NULL,
  monto                              NUMERIC(14,2) NOT NULL,
  moneda                             CHAR(3) NOT NULL,
  CONSTRAINT pk_linea_factura_publicidad PRIMARY KEY (id),
  CONSTRAINT ck_linea_factura_publicidad_consumo CHECK (consumo >= 0),
  CONSTRAINT ck_linea_factura_publicidad_monto CHECK (monto >= 0)
);

COMMENT ON TABLE publicidad.linea_factura_publicidad IS 'Módulo 14 — Publicidad y Campañas. [append-only] Lo que esa factura cobra por cada campaña.';
COMMENT ON COLUMN publicidad.linea_factura_publicidad.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.linea_factura_publicidad.factura_publicidad_id IS 'FK, UQ+campana_publicitaria_id+periodo_consumo';
COMMENT ON COLUMN publicidad.linea_factura_publicidad.campana_publicitaria_id IS 'FK, IDX';
COMMENT ON COLUMN publicidad.linea_factura_publicidad.consumo IS 'CK: >= 0';
COMMENT ON COLUMN publicidad.linea_factura_publicidad.monto IS 'CK: >= 0';
COMMENT ON COLUMN publicidad.linea_factura_publicidad.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
