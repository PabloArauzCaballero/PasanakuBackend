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
  listas_simuladas                   BOOLEAN,
  declarado_por                      UUID NOT NULL,
  declarado_en                       TIMESTAMPTZ NOT NULL,
  sustituido_en                      TIMESTAMPTZ,
  usuario_dueno_id                   UUID,
  CONSTRAINT pk_beneficiario_final_socio PRIMARY KEY (id),
  CONSTRAINT ck_beneficiario_final_socio_criterio CHECK (criterio IN ('ALTA_GERENCIA', 'CONTROL', 'PARTICIPACION')),
  CONSTRAINT ck_beneficiario_final_socio_resultado_cribado CHECK (resultado_cribado IN ('COINCIDENCIA_POTENCIAL', 'CONFIRMADA', 'DESCARTADA', 'SIN_COINCIDENCIA'))
);

COMMENT ON TABLE publicidad.beneficiario_final_socio IS 'Módulo 14 — Publicidad y Campañas. una persona natural declarada como beneficiaria final del negocio.

Para qué sirve: saber quién está detrás de la empresa y cribarlo en listas antes de aprobarla.';
COMMENT ON COLUMN publicidad.beneficiario_final_socio.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.beneficiario_final_socio.socio_comercial_id IS 'el negocio.';
COMMENT ON COLUMN publicidad.beneficiario_final_socio.nombre IS 'nombre completo, como figura en su documento. Dato personal: no va a bitácoras.';
COMMENT ON COLUMN publicidad.beneficiario_final_socio.documento IS 'su documento de identidad; hacia afuera sale enmascarado.';
COMMENT ON COLUMN publicidad.beneficiario_final_socio.criterio IS 'PARTICIPACION, CONTROL o ALTA_GERENCIA.';
COMMENT ON COLUMN publicidad.beneficiario_final_socio.porcentaje IS 'su participación; solo con PARTICIPACION y sin pasar de 100 entre todas (R-PUB-34).';
COMMENT ON COLUMN publicidad.beneficiario_final_socio.expuesto_politicamente IS 'si declaró serlo.';
COMMENT ON COLUMN publicidad.beneficiario_final_socio.cribado_id IS 'el cribado de cumplimiento de esa persona, por valor.';
COMMENT ON COLUMN publicidad.beneficiario_final_socio.resultado_cribado IS 'su resultado; sin uno limpio no se aprueba (R-PUB-30).';
COMMENT ON COLUMN publicidad.beneficiario_final_socio.declarado_por IS 'el operador que la cargó.';
COMMENT ON COLUMN publicidad.beneficiario_final_socio.declarado_en IS 'cuándo.';
COMMENT ON COLUMN publicidad.beneficiario_final_socio.sustituido_en IS 'cuándo dejó de valer; vacío mientras es parte de la declaración vigente.';
