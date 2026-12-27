-- hecho_contable_recibido · módulo 03 — Aportes, Pagos QR y Conciliación
-- clase de dominio: HechoContableRecibido
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS nucleo_financiero.hecho_contable_recibido (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  hecho                              VARCHAR(30) NOT NULL,
  origen_tipo                        VARCHAR(20) NOT NULL,
  origen_id                          UUID NOT NULL,
  anulacion_id                       UUID,
  fecha                              DATE NOT NULL,
  moneda                             CHAR(3),
  conceptos                          JSONB,
  documento_tipo                     VARCHAR(25),
  documento_id                       UUID,
  cuenta_gasto_id                    UUID,
  centro_costo_id                    UUID,
  evento_id                          UUID NOT NULL,
  correlacion_id                     UUID NOT NULL,
  recibido_en                        TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_hecho_contable_recibido PRIMARY KEY (id),
  CONSTRAINT ck_hecho_contable_recibido_hecho CHECK (hecho IN ('COBRO_REGISTRADO', 'CUENTA_ABIERTA', 'FACTURA_APROBADA', 'NOTA_DE_CREDITO_EMITIDA', 'PAGO_REGISTRADO')),
  CONSTRAINT ck_hecho_contable_recibido_origen_tipo CHECK (origen_tipo IN ('COBRO_ERP', 'CUENTA_POR_COBRAR', 'FACTURA_PROVEEDOR', 'NOTA_DE_CREDITO', 'PAGO_PROVEEDOR'))
);

-- Evolucion: texto mas largo (ver LARGOS_AMPLIADOS en generar_ddl.py).
DO $$ BEGIN
  IF EXISTS (SELECT 1 FROM information_schema.columns
              WHERE table_schema = 'nucleo_financiero' AND table_name = 'hecho_contable_recibido'
                AND column_name = 'hecho' AND character_maximum_length < 30) THEN
    ALTER TABLE nucleo_financiero.hecho_contable_recibido ALTER COLUMN hecho TYPE VARCHAR(30);
  END IF;
END $$;

-- Evolucion: CHECK ampliado (ver CK_AMPLIADOS en modelo.py).
ALTER TABLE nucleo_financiero.hecho_contable_recibido DROP CONSTRAINT IF EXISTS ck_hecho_contable_recibido_hecho;
ALTER TABLE nucleo_financiero.hecho_contable_recibido ADD CONSTRAINT ck_hecho_contable_recibido_hecho CHECK (hecho IN ('COBRO_REGISTRADO', 'CUENTA_ABIERTA', 'FACTURA_APROBADA', 'NOTA_DE_CREDITO_EMITIDA', 'PAGO_REGISTRADO'));

-- Evolucion: CHECK ampliado (ver CK_AMPLIADOS en modelo.py).
ALTER TABLE nucleo_financiero.hecho_contable_recibido DROP CONSTRAINT IF EXISTS ck_hecho_contable_recibido_origen_tipo;
ALTER TABLE nucleo_financiero.hecho_contable_recibido ADD CONSTRAINT ck_hecho_contable_recibido_origen_tipo CHECK (origen_tipo IN ('COBRO_ERP', 'CUENTA_POR_COBRAR', 'FACTURA_PROVEEDOR', 'NOTA_DE_CREDITO', 'PAGO_PROVEEDOR'));

COMMENT ON TABLE nucleo_financiero.hecho_contable_recibido IS 'Módulo 03 — Aportes, Pagos QR y Conciliación. [append-only] Cada aviso del ERP que tiene que llegar al libro, tal como llegó: una factura aprobada, un pago a proveedor, una cuenta por cobrar, un cobro, o la anulación de uno de ellos.';
COMMENT ON COLUMN nucleo_financiero.hecho_contable_recibido.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN nucleo_financiero.hecho_contable_recibido.hecho IS 'CK';
COMMENT ON COLUMN nucleo_financiero.hecho_contable_recibido.origen_tipo IS 'CK';
COMMENT ON COLUMN nucleo_financiero.hecho_contable_recibido.origen_id IS 'IDX, polimorfica';
COMMENT ON COLUMN nucleo_financiero.hecho_contable_recibido.anulacion_id IS 'NULL, polimorfica';
COMMENT ON COLUMN nucleo_financiero.hecho_contable_recibido.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
COMMENT ON COLUMN nucleo_financiero.hecho_contable_recibido.conceptos IS 'NULL';
COMMENT ON COLUMN nucleo_financiero.hecho_contable_recibido.documento_tipo IS 'NULL';
COMMENT ON COLUMN nucleo_financiero.hecho_contable_recibido.documento_id IS 'NULL, polimorfica';
COMMENT ON COLUMN nucleo_financiero.hecho_contable_recibido.cuenta_gasto_id IS 'NULL, polimorfica';
COMMENT ON COLUMN nucleo_financiero.hecho_contable_recibido.centro_costo_id IS 'NULL, polimorfica';
COMMENT ON COLUMN nucleo_financiero.hecho_contable_recibido.evento_id IS 'polimorfica';
COMMENT ON COLUMN nucleo_financiero.hecho_contable_recibido.correlacion_id IS 'polimorfica';
COMMENT ON COLUMN nucleo_financiero.hecho_contable_recibido.recibido_en IS 'IDX';
