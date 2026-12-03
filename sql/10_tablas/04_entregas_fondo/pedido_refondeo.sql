-- pedido_refondeo · módulo 04 — Entregas de Fondo
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS entregas.pedido_refondeo (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  clave_idempotencia                 VARCHAR(80) NOT NULL,
  entrega_id                         UUID NOT NULL,
  pedido_por                         UUID NOT NULL,
  pedido_en                          TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_pedido_refondeo PRIMARY KEY (id)
);

COMMENT ON TABLE entregas.pedido_refondeo IS 'Módulo 04 — Entregas de Fondo. [append-only] Cada pedido de refondeo de una entrega (POST /entregas/{id}/refondeo) con la Idempotency-Key que lo identifica y quién lo pidió.';
COMMENT ON COLUMN entregas.pedido_refondeo.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN entregas.pedido_refondeo.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
COMMENT ON COLUMN entregas.pedido_refondeo.entrega_id IS 'FK, IDX';
COMMENT ON COLUMN entregas.pedido_refondeo.pedido_por IS 'FK';
