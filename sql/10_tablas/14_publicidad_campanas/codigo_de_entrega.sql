-- codigo_de_entrega · módulo 14 — Publicidad y Campañas
-- clase de dominio: CodigoDeEntrega
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.codigo_de_entrega (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  compra_a_aliado_id                 UUID NOT NULL,
  codigo_hash                        VARCHAR(64) NOT NULL,
  emitido_en                         TIMESTAMPTZ DEFAULT now() NOT NULL,
  vence_en                           TIMESTAMPTZ NOT NULL,
  intentos                           SMALLINT DEFAULT 0 NOT NULL,
  usado_en                           TIMESTAMPTZ,
  anulado_en                         TIMESTAMPTZ,
  CONSTRAINT pk_codigo_de_entrega PRIMARY KEY (id),
  CONSTRAINT ck_codigo_de_entrega_intentos CHECK (intentos >= 0)
);

COMMENT ON TABLE publicidad.codigo_de_entrega IS 'Módulo 14 — Publicidad y Campañas. un código de ocho dígitos, de un solo uso, que quien compró muestra al recibir.

Para qué sirve: que la entrega la autorice quien pagó. Con él, el negocio confirma y cobra.';
COMMENT ON COLUMN publicidad.codigo_de_entrega.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.codigo_de_entrega.compra_a_aliado_id IS 'la compra que entrega.';
COMMENT ON COLUMN publicidad.codigo_de_entrega.codigo_hash IS 'HMAC-SHA-256 del código con un secreto del servicio; el código nunca se guarda.';
COMMENT ON COLUMN publicidad.codigo_de_entrega.emitido_en IS 'cuándo se pidió.';
COMMENT ON COLUMN publicidad.codigo_de_entrega.vence_en IS 'hasta cuándo sirve (10 minutos, sin pasar del vencimiento de la compra).';
COMMENT ON COLUMN publicidad.codigo_de_entrega.intentos IS 'cuántas veces se escribió mal; al llegar al tope hay que pedir otro.';
COMMENT ON COLUMN publicidad.codigo_de_entrega.usado_en IS 'cuándo se usó; una sola vez.';
COMMENT ON COLUMN publicidad.codigo_de_entrega.anulado_en IS 'cuándo dejó de valer porque se pidió otro.';
