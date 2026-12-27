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

COMMENT ON TABLE publicidad.nota_credito_publicidad IS 'Módulo 14 — Publicidad y Campañas. la nota de crédito que anula por el total una factura de publicidad que todavía no se cobró.

Para qué sirve: corregir una liquidación equivocada sin editar ni borrar la factura.';
COMMENT ON COLUMN publicidad.nota_credito_publicidad.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.nota_credito_publicidad.factura_publicidad_id IS 'la factura que corrige.';
COMMENT ON COLUMN publicidad.nota_credito_publicidad.motivo IS 'por qué se corrige, escrito por quien la pide.';
COMMENT ON COLUMN publicidad.nota_credito_publicidad.monto IS 'el total de la factura; no se corrige en parte.';
COMMENT ON COLUMN publicidad.nota_credito_publicidad.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
COMMENT ON COLUMN publicidad.nota_credito_publicidad.estado IS 'PENDIENTE, APROBADA o RECHAZADA.';
COMMENT ON COLUMN publicidad.nota_credito_publicidad.solicitada_por IS 'quién la pidió.';
COMMENT ON COLUMN publicidad.nota_credito_publicidad.solicitada_en IS 'cuándo.';
COMMENT ON COLUMN publicidad.nota_credito_publicidad.resuelta_por IS 'quién la aprobó o rechazó; nunca quien la pidió.';
COMMENT ON COLUMN publicidad.nota_credito_publicidad.resuelta_en IS 'cuándo.';
