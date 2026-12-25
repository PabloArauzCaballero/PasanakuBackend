-- tarea_de_reclamo · módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS cumplimiento.tarea_de_reclamo (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  reclamo_id                         UUID NOT NULL,
  origen_clase                       VARCHAR(15) NOT NULL,
  origen_id                          UUID NOT NULL,
  motivo                             VARCHAR(30) NOT NULL,
  retirada                           BOOLEAN DEFAULT FALSE NOT NULL,
  rechazada_por                      UUID NOT NULL,
  rechazada_en                       TIMESTAMPTZ NOT NULL,
  vence_en                           TIMESTAMPTZ NOT NULL,
  estado                             VARCHAR(15) NOT NULL,
  tomada_por                         UUID,
  tomada_en                          TIMESTAMPTZ,
  resuelta_por                       UUID,
  resuelta_en                        TIMESTAMPTZ,
  decision                           VARCHAR(30),
  nota                               VARCHAR(500),
  avisada_en                         TIMESTAMPTZ,
  CONSTRAINT pk_tarea_de_reclamo PRIMARY KEY (id),
  CONSTRAINT ck_tarea_de_reclamo_origen_clase CHECK (origen_clase IN ('COMISION', 'REEMBOLSO')),
  CONSTRAINT ck_tarea_de_reclamo_estado CHECK (estado IN ('PENDIENTE', 'RESUELTA', 'TOMADA')),
  CONSTRAINT ck_tarea_de_reclamo_decision CHECK (decision IN ('NO_CORRESPONDE', 'SE_PIDIO_OTRA', 'SE_VOLVIO_A_RESPONDER'))
);

COMMENT ON TABLE cumplimiento.tarea_de_reclamo IS 'Módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero. Lo que queda por hacer en un reclamo cuando se rechaza la devolución que se había pedido por él.';
COMMENT ON COLUMN cumplimiento.tarea_de_reclamo.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN cumplimiento.tarea_de_reclamo.reclamo_id IS 'FK, IDX';
COMMENT ON COLUMN cumplimiento.tarea_de_reclamo.origen_clase IS 'CK';
COMMENT ON COLUMN cumplimiento.tarea_de_reclamo.vence_en IS 'IDX';
COMMENT ON COLUMN cumplimiento.tarea_de_reclamo.estado IS 'CK';
COMMENT ON COLUMN cumplimiento.tarea_de_reclamo.tomada_por IS 'NULL';
COMMENT ON COLUMN cumplimiento.tarea_de_reclamo.tomada_en IS 'NULL';
COMMENT ON COLUMN cumplimiento.tarea_de_reclamo.resuelta_por IS 'NULL';
COMMENT ON COLUMN cumplimiento.tarea_de_reclamo.resuelta_en IS 'NULL';
COMMENT ON COLUMN cumplimiento.tarea_de_reclamo.decision IS 'CK, NULL';
COMMENT ON COLUMN cumplimiento.tarea_de_reclamo.nota IS 'NULL';
COMMENT ON COLUMN cumplimiento.tarea_de_reclamo.avisada_en IS 'NULL';
