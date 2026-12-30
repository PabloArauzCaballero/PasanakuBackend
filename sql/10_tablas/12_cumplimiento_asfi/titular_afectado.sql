-- titular_afectado · módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero
-- clase de dominio: TitularAfectado
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS cumplimiento.titular_afectado (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  lista_afectados_incidente_id       UUID NOT NULL,
  incidente_seguridad_id             UUID NOT NULL,
  usuario_id                         UUID NOT NULL,
  descartado                         BOOLEAN DEFAULT FALSE NOT NULL,
  avisado_en                         TIMESTAMPTZ,
  avisado_a_mano_en                  TIMESTAMPTZ,
  avisado_a_mano_por                 UUID,
  avisado_a_mano_medio               VARCHAR(12),
  CONSTRAINT pk_titular_afectado PRIMARY KEY (id),
  CONSTRAINT ck_titular_afectado_avisado_a_mano_medio CHECK (avisado_a_mano_medio IN ('CARTA', 'EN_PERSONA', 'LLAMADA'))
);

COMMENT ON TABLE cumplimiento.titular_afectado IS 'Módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero. A quiénes afectó un incidente: la lista que cargó Seguridad y, por cada persona, cuándo se le guardó el aviso.';
COMMENT ON COLUMN cumplimiento.titular_afectado.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN cumplimiento.titular_afectado.lista_afectados_incidente_id IS 'FK, IDX';
COMMENT ON COLUMN cumplimiento.titular_afectado.incidente_seguridad_id IS 'FK, IDX';
COMMENT ON COLUMN cumplimiento.titular_afectado.usuario_id IS 'FK, IDX, M1';
COMMENT ON COLUMN cumplimiento.titular_afectado.avisado_en IS 'NULL';
COMMENT ON COLUMN cumplimiento.titular_afectado.avisado_a_mano_en IS 'NULL';
COMMENT ON COLUMN cumplimiento.titular_afectado.avisado_a_mano_por IS 'FK, NULL, M1';
COMMENT ON COLUMN cumplimiento.titular_afectado.avisado_a_mano_medio IS 'NULL, CK';
