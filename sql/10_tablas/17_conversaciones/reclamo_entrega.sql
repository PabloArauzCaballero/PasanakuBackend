-- reclamo_entrega · módulo 17 — Conversaciones del marketplace
-- clase de dominio: ReclamoEntrega
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS conversaciones.reclamo_entrega (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  ticket_atencion_id                 UUID NOT NULL,
  compra_id                          UUID NOT NULL,
  socio_comercial_id                 UUID NOT NULL,
  cliente_id                         UUID NOT NULL,
  abierto_por                        UUID NOT NULL,
  motivo                             VARCHAR(1000) NOT NULL,
  monto                              NUMERIC(14,2) NOT NULL,
  moneda                             CHAR(3) NOT NULL,
  estado                             VARCHAR(20) NOT NULL,
  vence_respuesta_en                 TIMESTAMPTZ NOT NULL,
  respondido_en                      TIMESTAMPTZ,
  resolucion                         VARCHAR(10),
  motivo_resolucion                  VARCHAR(1000),
  resuelto_por                       UUID,
  resuelto_en                        TIMESTAMPTZ,
  propuesta_resolucion               VARCHAR(10),
  propuesta_motivo                   VARCHAR(1000),
  propuesta_por                      UUID,
  propuesta_en                       TIMESTAMPTZ,
  causa_cierre                       VARCHAR(40),
  cerrado_en                         TIMESTAMPTZ,
  abierto_en                         TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_reclamo_entrega PRIMARY KEY (id),
  CONSTRAINT ck_reclamo_entrega_monto CHECK (monto >= 0),
  CONSTRAINT ck_reclamo_entrega_estado CHECK (estado IN ('CERRADO', 'EN_REVISION', 'ESPERANDO_CLIENTE', 'RESUELTO')),
  CONSTRAINT ck_reclamo_entrega_resolucion CHECK (resolucion IN ('CLIENTE', 'NEGOCIO')),
  CONSTRAINT ck_reclamo_entrega_propuesta_resolucion CHECK (propuesta_resolucion IN ('CLIENTE', 'NEGOCIO'))
);

COMMENT ON TABLE conversaciones.reclamo_entrega IS 'Módulo 17 — Conversaciones del marketplace. El reclamo de un negocio que entregó una compra y no recibió el código del cliente.';
COMMENT ON COLUMN conversaciones.reclamo_entrega.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN conversaciones.reclamo_entrega.ticket_atencion_id IS 'FK, UQ';
COMMENT ON COLUMN conversaciones.reclamo_entrega.compra_id IS 'IDX';
COMMENT ON COLUMN conversaciones.reclamo_entrega.socio_comercial_id IS 'IDX';
COMMENT ON COLUMN conversaciones.reclamo_entrega.cliente_id IS 'FK, IDX';
COMMENT ON COLUMN conversaciones.reclamo_entrega.abierto_por IS 'FK';
COMMENT ON COLUMN conversaciones.reclamo_entrega.monto IS 'CK: >= 0';
COMMENT ON COLUMN conversaciones.reclamo_entrega.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
COMMENT ON COLUMN conversaciones.reclamo_entrega.estado IS 'CK, IDX';
COMMENT ON COLUMN conversaciones.reclamo_entrega.respondido_en IS 'NULL';
COMMENT ON COLUMN conversaciones.reclamo_entrega.resolucion IS 'CK, NULL';
COMMENT ON COLUMN conversaciones.reclamo_entrega.motivo_resolucion IS 'NULL';
COMMENT ON COLUMN conversaciones.reclamo_entrega.resuelto_por IS 'FK, NULL';
COMMENT ON COLUMN conversaciones.reclamo_entrega.resuelto_en IS 'NULL';
COMMENT ON COLUMN conversaciones.reclamo_entrega.causa_cierre IS 'NULL';
COMMENT ON COLUMN conversaciones.reclamo_entrega.cerrado_en IS 'NULL';
