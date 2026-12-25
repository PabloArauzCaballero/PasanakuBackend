-- resolucion_orden · módulo 15 — Inversiones voluntarias
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS inversiones.resolucion_orden (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  orden_inversion_id                 UUID NOT NULL,
  desenlace                          VARCHAR(12) NOT NULL,
  comprobante                        VARCHAR(80) NOT NULL,
  motivo                             VARCHAR(300) NOT NULL,
  confirmacion                       JSONB,
  clave_idempotencia                 VARCHAR(80) NOT NULL,
  estado                             VARCHAR(10) NOT NULL,
  solicitada_por                     UUID NOT NULL,
  solicitada_en                      TIMESTAMPTZ DEFAULT now() NOT NULL,
  resuelta_por                       UUID,
  resuelta_en                        TIMESTAMPTZ,
  motivo_descarte                    VARCHAR(300),
  confirmacion_tardia                JSONB,
  confirmacion_tardia_en             TIMESTAMPTZ,
  CONSTRAINT pk_resolucion_orden PRIMARY KEY (id),
  CONSTRAINT ck_resolucion_orden_desenlace CHECK (desenlace IN ('CONFIRMADA', 'NO_INVERTIDA')),
  CONSTRAINT ck_resolucion_orden_estado CHECK (estado IN ('SOLICITADA', 'APLICADA', 'DESCARTADA'))
);

COMMENT ON TABLE inversiones.resolucion_orden IS 'Módulo 15 — Inversiones voluntarias. El cierre a mano de una orden que el aliado no contesta: si se invirtió o no, con el comprobante del aliado, quién lo pidió y quién lo autorizó.';
COMMENT ON COLUMN inversiones.resolucion_orden.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN inversiones.resolucion_orden.orden_inversion_id IS 'FK, IDX';
COMMENT ON COLUMN inversiones.resolucion_orden.desenlace IS 'CK: CONFIRMADA | NO_INVERTIDA';
COMMENT ON COLUMN inversiones.resolucion_orden.confirmacion IS 'NULL';
COMMENT ON COLUMN inversiones.resolucion_orden.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
COMMENT ON COLUMN inversiones.resolucion_orden.estado IS 'CK: SOLICITADA | APLICADA | DESCARTADA, IDX';
COMMENT ON COLUMN inversiones.resolucion_orden.resuelta_por IS 'NULL';
COMMENT ON COLUMN inversiones.resolucion_orden.resuelta_en IS 'NULL';
COMMENT ON COLUMN inversiones.resolucion_orden.motivo_descarte IS 'NULL';
COMMENT ON COLUMN inversiones.resolucion_orden.confirmacion_tardia IS 'NULL';
COMMENT ON COLUMN inversiones.resolucion_orden.confirmacion_tardia_en IS 'NULL';
