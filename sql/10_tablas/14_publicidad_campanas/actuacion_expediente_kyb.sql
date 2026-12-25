-- actuacion_expediente_kyb · módulo 14 — Publicidad y Campañas
-- clase de dominio: ActuacionExpedienteKyb
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.actuacion_expediente_kyb (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  socio_comercial_id                 UUID NOT NULL,
  realizada_por                      UUID NOT NULL,
  tipo                               VARCHAR(20) NOT NULL,
  realizada_en                       TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_actuacion_expediente_kyb PRIMARY KEY (id),
  CONSTRAINT ck_actuacion_expediente_kyb_tipo CHECK (tipo IN ('BENEFICIARIOS', 'CRIBADO', 'DATOS', 'DECISION', 'DOCUMENTO', 'ENVIO_A_REVISION', 'REPRESENTANTE'))
);

COMMENT ON TABLE publicidad.actuacion_expediente_kyb IS 'Módulo 14 — Publicidad y Campañas. [append-only] quién hizo qué en un expediente. Solo se agrega: no se edita ni se borra.

Para qué sirve: que nadie que cargó algo del expediente lo apruebe (R-PUB-30), y reconstruirlo.';
COMMENT ON COLUMN publicidad.actuacion_expediente_kyb.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.actuacion_expediente_kyb.socio_comercial_id IS 'el negocio.';
COMMENT ON COLUMN publicidad.actuacion_expediente_kyb.realizada_por IS 'el operador.';
COMMENT ON COLUMN publicidad.actuacion_expediente_kyb.tipo IS 'DATOS, DOCUMENTO, REPRESENTANTE, BENEFICIARIOS, CRIBADO, ENVIO_A_REVISION o DECISION.';
COMMENT ON COLUMN publicidad.actuacion_expediente_kyb.realizada_en IS 'cuándo.';
