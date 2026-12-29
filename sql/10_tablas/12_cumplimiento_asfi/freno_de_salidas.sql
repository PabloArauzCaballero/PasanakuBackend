-- freno_de_salidas · módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero
-- clase de dominio: FrenoDeSalidas
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS cumplimiento.freno_de_salidas (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  usuario_id                         UUID NOT NULL,
  causa                              VARCHAR(20) NOT NULL,
  origen_id                          UUID NOT NULL,
  puesto_en                          TIMESTAMPTZ NOT NULL,
  liberado_por                       UUID,
  liberado_en                        TIMESTAMPTZ,
  CONSTRAINT pk_freno_de_salidas PRIMARY KEY (id),
  CONSTRAINT ck_freno_de_salidas_causa CHECK (causa IN ('COINCIDENCIA', 'CONTROL_DE_ALTA'))
);

COMMENT ON TABLE cumplimiento.freno_de_salidas IS 'Módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero. El registro de que una persona no puede sacar dinero por ahora, de qué control lo puso y de quién lo levantó.';
COMMENT ON COLUMN cumplimiento.freno_de_salidas.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN cumplimiento.freno_de_salidas.usuario_id IS 'IDX';
COMMENT ON COLUMN cumplimiento.freno_de_salidas.causa IS 'el control de alta (la espera) o una coincidencia (el cribado). Hay un freno por origen.';
COMMENT ON COLUMN cumplimiento.freno_de_salidas.origen_id IS 'el control de alta (la espera) o una coincidencia (el cribado). Hay un freno por origen.';
COMMENT ON COLUMN cumplimiento.freno_de_salidas.puesto_en IS 'quién lo levantó y cuándo; vacío mientras rige. R-UIF-22.';
COMMENT ON COLUMN cumplimiento.freno_de_salidas.liberado_por IS 'quién lo levantó y cuándo; vacío mientras rige. R-UIF-22.';
COMMENT ON COLUMN cumplimiento.freno_de_salidas.liberado_en IS 'quién lo levantó y cuándo; vacío mientras rige. R-UIF-22.';
