-- lista_afectados_incidente · módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero
-- clase de dominio: ListaAfectadosIncidente
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS cumplimiento.lista_afectados_incidente (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  incidente_seguridad_id             UUID NOT NULL,
  estado                             VARCHAR(10) NOT NULL,
  cantidad                           INTEGER NOT NULL,
  tipos_de_dato                      VARCHAR(120) NOT NULL,
  datos_desde                        DATE,
  cargada_por                        UUID NOT NULL,
  cargada_en                         TIMESTAMPTZ NOT NULL,
  resuelta_por                       UUID,
  resuelta_en                        TIMESTAMPTZ,
  CONSTRAINT pk_lista_afectados_incidente PRIMARY KEY (id),
  CONSTRAINT ck_lista_afectados_incidente_estado CHECK (estado IN ('CARGADA', 'CONFIRMADA', 'DESCARTADA'))
);

COMMENT ON TABLE cumplimiento.lista_afectados_incidente IS 'Módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero. A quiénes afectó un incidente: la lista que cargó Seguridad y, por cada persona, cuándo se le guardó el aviso.';
COMMENT ON COLUMN cumplimiento.lista_afectados_incidente.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN cumplimiento.lista_afectados_incidente.incidente_seguridad_id IS 'FK, IDX';
COMMENT ON COLUMN cumplimiento.lista_afectados_incidente.estado IS 'CK';
COMMENT ON COLUMN cumplimiento.lista_afectados_incidente.datos_desde IS 'NULL';
COMMENT ON COLUMN cumplimiento.lista_afectados_incidente.cargada_por IS 'FK, M1';
COMMENT ON COLUMN cumplimiento.lista_afectados_incidente.resuelta_por IS 'FK, NULL, M1';
COMMENT ON COLUMN cumplimiento.lista_afectados_incidente.resuelta_en IS 'NULL';
