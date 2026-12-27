-- representante_legal_anterior · módulo 14 — Publicidad y Campañas
-- clase de dominio: RepresentanteLegalAnterior
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.representante_legal_anterior (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  socio_comercial_id                 UUID NOT NULL,
  representante_id                   UUID NOT NULL,
  reemplazado_en                     TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_representante_legal_anterior PRIMARY KEY (id)
);

COMMENT ON TABLE publicidad.representante_legal_anterior IS 'Módulo 14 — Publicidad y Campañas. [append-only] quién fue representante legal de un negocio y ya no lo es. Solo se agrega: no se edita ni se borra.

Para qué sirve: que haber dejado de representar a un negocio no alcance para decidir sobre él (R-PUB-35).';
COMMENT ON COLUMN publicidad.representante_legal_anterior.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.representante_legal_anterior.socio_comercial_id IS 'el negocio.';
COMMENT ON COLUMN publicidad.representante_legal_anterior.representante_id IS 'la persona reemplazada. No se llama usuario_id a propósito: esa columna haría que cada uno vea solo lo suyo.';
COMMENT ON COLUMN publicidad.representante_legal_anterior.reemplazado_en IS 'cuándo dejó de representarlo.';
