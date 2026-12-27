-- expediente_kyb_socio · módulo 14 — Publicidad y Campañas
-- clase de dominio: ExpedienteKybSocio
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.expediente_kyb_socio (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  socio_comercial_id                 UUID NOT NULL,
  estado                             VARCHAR(12) NOT NULL,
  cribado_id                         UUID,
  resultado_cribado                  VARCHAR(25),
  listas_simuladas                   BOOLEAN,
  kyc_representante_aprobado         BOOLEAN DEFAULT FALSE NOT NULL,
  motivo_decision                    VARCHAR(500),
  abierto_por                        UUID NOT NULL,
  resuelto_por                       UUID,
  resuelto_en                        TIMESTAMPTZ,
  clave_idempotencia                 VARCHAR(100) NOT NULL,
  creado_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  actualizado_en                     TIMESTAMPTZ NOT NULL,
  version                            INTEGER,
  CONSTRAINT pk_expediente_kyb_socio PRIMARY KEY (id),
  CONSTRAINT ck_expediente_kyb_socio_estado CHECK (estado IN ('APROBADO', 'BORRADOR', 'EN_REVISION', 'OBSERVADO', 'RECHAZADO')),
  CONSTRAINT ck_expediente_kyb_socio_resultado_cribado CHECK (resultado_cribado IN ('COINCIDENCIA_POTENCIAL', 'CONFIRMADA', 'DESCARTADA', 'SIN_COINCIDENCIA'))
);

COMMENT ON TABLE publicidad.expediente_kyb_socio IS 'Módulo 14 — Publicidad y Campañas. el expediente de debida diligencia de la empresa (KYB) y de su representante (KYP), uno por socio.

Para qué sirve: reúne el estado de la verificación —documentos, KYC del representante, cribado en listas— y la decisión de Operaciones; el socio pasa a ACTIVO solo con el expediente APROBADO (R-PUB-12).';
COMMENT ON COLUMN publicidad.expediente_kyb_socio.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.expediente_kyb_socio.socio_comercial_id IS 'el socio; uno por socio.';
COMMENT ON COLUMN publicidad.expediente_kyb_socio.estado IS 'BORRADOR, EN_REVISION, OBSERVADO, APROBADO o RECHAZADO.';
COMMENT ON COLUMN publicidad.expediente_kyb_socio.cribado_id IS 'el cribado de cumplimiento que respalda la decisión, por valor (sin FK entre servicios).';
COMMENT ON COLUMN publicidad.expediente_kyb_socio.resultado_cribado IS 'SIN_COINCIDENCIA, COINCIDENCIA_POTENCIAL, CONFIRMADA o DESCARTADA.';
COMMENT ON COLUMN publicidad.expediente_kyb_socio.kyc_representante_aprobado IS 'si identidad informó el KYC del representante legal aprobado.';
COMMENT ON COLUMN publicidad.expediente_kyb_socio.motivo_decision IS 'por qué se observó o rechazó; sin datos personales.';
COMMENT ON COLUMN publicidad.expediente_kyb_socio.abierto_por IS 'el operador que abrió el expediente.';
COMMENT ON COLUMN publicidad.expediente_kyb_socio.resuelto_por IS 'el operador que decidió; distinto de quien lo abrió (segregación de funciones).';
COMMENT ON COLUMN publicidad.expediente_kyb_socio.resuelto_en IS 'cuándo se decidió.';
COMMENT ON COLUMN publicidad.expediente_kyb_socio.clave_idempotencia IS 'la clave del alta; reintentar devuelve el mismo expediente.';
COMMENT ON COLUMN publicidad.expediente_kyb_socio.creado_en IS 'cuándo se abrió.';
COMMENT ON COLUMN publicidad.expediente_kyb_socio.actualizado_en IS 'el último cambio de estado.';
