-- declaracion_sin_vinculo · módulo 14 — Publicidad y Campañas
-- clase de dominio: DeclaracionSinVinculo
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.declaracion_sin_vinculo (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  socio_comercial_id                 UUID NOT NULL,
  declarante_id                      UUID NOT NULL,
  declarada_en                       TIMESTAMPTZ DEFAULT now() NOT NULL,
  vence_en                           TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_declaracion_sin_vinculo PRIMARY KEY (id)
);

COMMENT ON TABLE publicidad.declaracion_sin_vinculo IS 'Módulo 14 — Publicidad y Campañas. [append-only] lo que declara quien va a firmar por un negocio y no tiene un documento que se pueda comparar: que no tiene relación con él. Solo se agrega: no se edita ni se borra.

Para qué sirve: que esa persona pueda firmar (condición 190). Vale un año, o hasta que cambie el representante legal (R-PUB-54).';
COMMENT ON COLUMN publicidad.declaracion_sin_vinculo.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.declaracion_sin_vinculo.socio_comercial_id IS 'FK, IDX';
COMMENT ON COLUMN publicidad.declaracion_sin_vinculo.declarante_id IS 'FK';
