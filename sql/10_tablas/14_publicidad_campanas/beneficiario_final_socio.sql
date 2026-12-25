-- beneficiario_final_socio · módulo 14 — Publicidad y Campañas
-- clase de dominio: BeneficiarioFinalSocio
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.beneficiario_final_socio (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  socio_comercial_id                 UUID NOT NULL,
  nombre                             VARCHAR(150) NOT NULL,
  documento                          VARCHAR(20) NOT NULL,
  criterio                           VARCHAR(15) NOT NULL,
  porcentaje                         NUMERIC(5,2),
  expuesto_politicamente             BOOLEAN DEFAULT FALSE NOT NULL,
  cribado_id                         UUID,
  resultado_cribado                  VARCHAR(25),
  declarado_por                      UUID NOT NULL,
  declarado_en                       TIMESTAMPTZ NOT NULL,
  sustituido_en                      TIMESTAMPTZ,
  CONSTRAINT pk_beneficiario_final_socio PRIMARY KEY (id),
  CONSTRAINT ck_beneficiario_final_socio_criterio CHECK (criterio IN ('ALTA_GERENCIA', 'CONTROL', 'PARTICIPACION')),
  CONSTRAINT ck_beneficiario_final_socio_resultado_cribado CHECK (resultado_cribado IN ('COINCIDENCIA_POTENCIAL', 'CONFIRMADA', 'DESCARTADA', 'SIN_COINCIDENCIA'))
);

COMMENT ON TABLE publicidad.beneficiario_final_socio IS 'Módulo 14 — Publicidad y Campañas. Que un partner se anuncie dentro de la app sin inventar un segundo cobro';
COMMENT ON COLUMN publicidad.beneficiario_final_socio.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.beneficiario_final_socio.socio_comercial_id IS 'FK, IDX';
COMMENT ON COLUMN publicidad.beneficiario_final_socio.criterio IS 'CK';
COMMENT ON COLUMN publicidad.beneficiario_final_socio.porcentaje IS 'NULL';
COMMENT ON COLUMN publicidad.beneficiario_final_socio.cribado_id IS 'NULL, polimorfica';
COMMENT ON COLUMN publicidad.beneficiario_final_socio.resultado_cribado IS 'CK, NULL';
COMMENT ON COLUMN publicidad.beneficiario_final_socio.declarado_por IS 'FK';
COMMENT ON COLUMN publicidad.beneficiario_final_socio.sustituido_en IS 'NULL';
