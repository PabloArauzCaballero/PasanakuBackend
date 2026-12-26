-- plazo_de_cumplimiento · módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS cumplimiento.plazo_de_cumplimiento (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  tipo                               VARCHAR(25) NOT NULL,
  dias_de_aviso                      SMALLINT NOT NULL,
  horas_para_tomarla                 INTEGER,
  rige_desde                         DATE NOT NULL,
  actualizado_en                     TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_plazo_de_cumplimiento PRIMARY KEY (id),
  CONSTRAINT ck_plazo_de_cumplimiento_tipo CHECK (tipo IN ('ALERTA_SIN_ANALISTA', 'CONTINUIDAD', 'OFICIO', 'RECLAMO', 'REPORTE', 'REVISION_CONOCIMIENTO'))
);

COMMENT ON TABLE cumplimiento.plazo_de_cumplimiento IS 'Módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero. Con cuánta anticipación se avisa cada plazo de Cumplimiento.';
COMMENT ON COLUMN cumplimiento.plazo_de_cumplimiento.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN cumplimiento.plazo_de_cumplimiento.tipo IS 'CK, UQ';
COMMENT ON COLUMN cumplimiento.plazo_de_cumplimiento.horas_para_tomarla IS 'NULL';
