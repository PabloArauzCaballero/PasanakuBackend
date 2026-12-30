-- estimacion_afectados_incidente · módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero
-- clase de dominio: EstimacionAfectadosIncidente
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS cumplimiento.estimacion_afectados_incidente (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  incidente_seguridad_id             UUID NOT NULL,
  numero                             INTEGER NOT NULL,
  anterior                           INTEGER NOT NULL,
  cantidad                           INTEGER NOT NULL,
  motivo                             VARCHAR(500) NOT NULL,
  estado                             VARCHAR(10) NOT NULL,
  pedida_por                         UUID NOT NULL,
  pedida_en                          TIMESTAMPTZ NOT NULL,
  resuelta_por                       UUID,
  resuelta_en                        TIMESTAMPTZ,
  CONSTRAINT pk_estimacion_afectados_incidente PRIMARY KEY (id),
  CONSTRAINT ck_estimacion_afectados_incidente_estado CHECK (estado IN ('APLICADA', 'DESCARTADA', 'PEDIDA'))
);

COMMENT ON TABLE cumplimiento.estimacion_afectados_incidente IS 'Módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero. Cada vez que cambia cuántas personas se cree que afectó un incidente: cuántas eran, cuántas son ahora, por qué, quién lo dijo y cuándo.';
COMMENT ON COLUMN cumplimiento.estimacion_afectados_incidente.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN cumplimiento.estimacion_afectados_incidente.incidente_seguridad_id IS 'FK, IDX';
COMMENT ON COLUMN cumplimiento.estimacion_afectados_incidente.estado IS 'CK';
COMMENT ON COLUMN cumplimiento.estimacion_afectados_incidente.pedida_por IS 'FK, M1';
COMMENT ON COLUMN cumplimiento.estimacion_afectados_incidente.resuelta_por IS 'FK, NULL, M1';
COMMENT ON COLUMN cumplimiento.estimacion_afectados_incidente.resuelta_en IS 'NULL';
