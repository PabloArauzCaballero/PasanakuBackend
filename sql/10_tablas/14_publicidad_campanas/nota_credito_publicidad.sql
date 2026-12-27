-- nota_credito_publicidad · módulo 14 — Publicidad y Campañas
-- clase de dominio: NotaCreditoPublicidad
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.nota_credito_publicidad (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  factura_publicidad_id              UUID NOT NULL,
  motivo                             VARCHAR(500) NOT NULL,
  monto                              NUMERIC(14,2) NOT NULL,
  moneda                             CHAR(3) NOT NULL,
  estado                             VARCHAR(10) NOT NULL,
  solicitada_por                     UUID NOT NULL,
  solicitada_en                      TIMESTAMPTZ DEFAULT now() NOT NULL,
  resuelta_por                       UUID,
  resuelta_en                        TIMESTAMPTZ,
  CONSTRAINT pk_nota_credito_publicidad PRIMARY KEY (id),
  CONSTRAINT ck_nota_credito_publicidad_monto CHECK (monto > 0),
  CONSTRAINT ck_nota_credito_publicidad_estado CHECK (estado IN ('APROBADA', 'PENDIENTE', 'RECHAZADA'))
);

COMMENT ON TABLE publicidad.nota_credito_publicidad IS 'Módulo 14 — Publicidad y Campañas. Que un partner se anuncie dentro de la app sin inventar un segundo cobro';
COMMENT ON COLUMN publicidad.nota_credito_publicidad.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.nota_credito_publicidad.factura_publicidad_id IS 'FK, IDX';
COMMENT ON COLUMN publicidad.nota_credito_publicidad.monto IS 'CK: > 0';
COMMENT ON COLUMN publicidad.nota_credito_publicidad.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
COMMENT ON COLUMN publicidad.nota_credito_publicidad.estado IS 'CK, IDX';
COMMENT ON COLUMN publicidad.nota_credito_publicidad.resuelta_por IS 'NULL';
COMMENT ON COLUMN publicidad.nota_credito_publicidad.resuelta_en IS 'NULL';
