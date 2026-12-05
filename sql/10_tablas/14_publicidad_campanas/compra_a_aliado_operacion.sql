-- compra_a_aliado_operacion · módulo 14 — Publicidad y Campañas
-- clase de dominio: CompraAAliadoOperacion
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.compra_a_aliado_operacion (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  compra_a_aliado_id                 UUID NOT NULL,
  tipo                               VARCHAR(15) NOT NULL,
  clave_idempotencia                 VARCHAR(100) NOT NULL,
  creada_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_compra_a_aliado_operacion PRIMARY KEY (id),
  CONSTRAINT ck_compra_a_aliado_operacion_tipo CHECK (tipo IN ('CANCELACION', 'ENTREGA'))
);

COMMENT ON TABLE publicidad.compra_a_aliado_operacion IS 'Módulo 14 — Publicidad y Campañas. una fila por cada confirmación de entrega o cancelación pedida con su Idempotency-Key.

Para qué sirve: que repetir la misma operación con la misma clave devuelva lo mismo, y que la misma clave usada para otra compra se rechace (AP-CU139-08).';
COMMENT ON COLUMN publicidad.compra_a_aliado_operacion.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.compra_a_aliado_operacion.compra_a_aliado_id IS 'FK, IDX';
COMMENT ON COLUMN publicidad.compra_a_aliado_operacion.tipo IS 'CK';
COMMENT ON COLUMN publicidad.compra_a_aliado_operacion.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
