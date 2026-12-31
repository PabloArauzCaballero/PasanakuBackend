-- compra_a_aliado · módulo 14 — Publicidad y Campañas
-- clase de dominio: CompraAAliado
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.compra_a_aliado (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  publicacion_comercial_id           UUID NOT NULL,
  socio_comercial_id                 UUID NOT NULL,
  comprada_por                       UUID NOT NULL,
  cuenta_billetera_id                UUID NOT NULL,
  retencion_id                       UUID,
  monto                              NUMERIC(14,2) NOT NULL,
  moneda                             CHAR(3) NOT NULL,
  estado                             VARCHAR(20) NOT NULL,
  clave_idempotencia                 VARCHAR(100) NOT NULL,
  expira_en                          TIMESTAMPTZ,
  transaccion_pago_id                UUID,
  motivo_cierre                      VARCHAR(40),
  pieza_creativa_id                  UUID,
  creada_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  actualizada_en                     TIMESTAMPTZ NOT NULL,
  sucursal_socio_id                  UUID,
  entregada_en                       TIMESTAMPTZ,
  entregada_por                      UUID,
  cancelacion_pedida_en              TIMESTAMPTZ,
  intentos_de_cierre                 INTEGER,
  proximo_intento_en                 TIMESTAMPTZ,
  pago_revertido_en                  TIMESTAMPTZ,
  ultimo_error                       VARCHAR(20),
  reclamo_id                         UUID,
  reclamo_motivo                     VARCHAR(1000),
  reclamo_abierto_por                UUID,
  reclamo_abierto_en                 TIMESTAMPTZ,
  reclamo_responder_hasta            TIMESTAMPTZ,
  reclamo_decision                   VARCHAR(10),
  reclamo_terminado_en               TIMESTAMPTZ,
  reclamo_respuesta                  VARCHAR(1000),
  reclamo_respondido_en              TIMESTAMPTZ,
  CONSTRAINT pk_compra_a_aliado PRIMARY KEY (id),
  CONSTRAINT ck_compra_a_aliado_monto CHECK (monto > 0),
  CONSTRAINT ck_compra_a_aliado_estado CHECK (estado IN ('ENTREGA_CONFIRMADA', 'LIBERADA', 'PAGADA', 'PAGO_FALLIDO', 'PENDIENTE_RETENCION', 'RECHAZADA', 'RETENIDA'))
);

COMMENT ON TABLE publicidad.compra_a_aliado IS 'Módulo 14 — Publicidad y Campañas. la compra de una oferta de la tienda por una persona, con su estado (PENDIENTE_RETENCION → RETENIDA → ENTREGA_CONFIRMADA → PAGADA, o LIBERADA / RECHAZADA / PAGO_FALLIDO), el precio fijado por el servidor y su moneda.

Para qué sirve: orquesta la saga de CU-139 desde publicidad y atribuye cada pago al aliado que corresponde, cosa que el libro no hace (núcleo acredita una sola obligación con aliados por moneda). La plata no pasa por acá: cuenta_billetera_id, retencion_id y transaccion_pago_id son referencias lógicas a nucleo_financiero, sin clave foránea (regla 98.1.1).';
COMMENT ON COLUMN publicidad.compra_a_aliado.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.compra_a_aliado.publicacion_comercial_id IS 'FK, IDX';
COMMENT ON COLUMN publicidad.compra_a_aliado.socio_comercial_id IS 'FK, IDX';
COMMENT ON COLUMN publicidad.compra_a_aliado.comprada_por IS 'FK, IDX';
COMMENT ON COLUMN publicidad.compra_a_aliado.cuenta_billetera_id IS 'polimorfica';
COMMENT ON COLUMN publicidad.compra_a_aliado.retencion_id IS 'NULL, UQ';
COMMENT ON COLUMN publicidad.compra_a_aliado.monto IS 'CK: > 0';
COMMENT ON COLUMN publicidad.compra_a_aliado.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
COMMENT ON COLUMN publicidad.compra_a_aliado.estado IS 'CK, IDX';
COMMENT ON COLUMN publicidad.compra_a_aliado.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
COMMENT ON COLUMN publicidad.compra_a_aliado.expira_en IS 'NULL';
COMMENT ON COLUMN publicidad.compra_a_aliado.transaccion_pago_id IS 'NULL';
COMMENT ON COLUMN publicidad.compra_a_aliado.motivo_cierre IS 'NULL';
