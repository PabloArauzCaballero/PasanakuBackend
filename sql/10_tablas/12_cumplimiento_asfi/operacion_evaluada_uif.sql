-- operacion_evaluada_uif · módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero
-- clase de dominio: OperacionEvaluadaUif
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS cumplimiento.operacion_evaluada_uif (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  transaccion_id                     UUID NOT NULL,
  secuencia                          BIGINT NOT NULL,
  usuario_id                         UUID,
  tipo_transaccion                   VARCHAR(30) NOT NULL,
  concepto_operacion                 VARCHAR(30) NOT NULL,
  monto                              NUMERIC(16,2) NOT NULL,
  moneda                             CHAR(3) NOT NULL,
  tipo_cambio_aplicado               NUMERIC(12,6),
  cotizacion_id                      UUID,
  cotizacion_fecha                   DATE,
  cotizacion_fuente                  VARCHAR(15),
  monto_equivalente_usd              NUMERIC(16,2),
  fecha_operacion                    DATE NOT NULL,
  ocurrida_en                        TIMESTAMPTZ DEFAULT now() NOT NULL,
  estado                             VARCHAR(25) NOT NULL,
  evaluada_en                        TIMESTAMPTZ,
  cotejada_en                        TIMESTAMPTZ,
  registrada_en                      TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_operacion_evaluada_uif PRIMARY KEY (id),
  CONSTRAINT ck_operacion_evaluada_uif_concepto_operacion CHECK (concepto_operacion IN ('ACTIVO_VIRTUAL', 'CAMBIO_MONEDA', 'CARGA_BILLETERA', 'EFECTIVO', 'ELECTRONICA', 'GIRO', 'REMESA', 'RETIRO_BILLETERA', 'TRANSFERENCIA_BILLETERA')),
  CONSTRAINT ck_operacion_evaluada_uif_monto CHECK (monto > 0),
  CONSTRAINT ck_operacion_evaluada_uif_estado CHECK (estado IN ('EVALUADA', 'PENDIENTE_TIPO_CAMBIO', 'PENDIENTE_UMBRAL', 'SIN_TITULAR'))
);

COMMENT ON TABLE cumplimiento.operacion_evaluada_uif IS 'Módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero. Una fila por cada transacción confirmada del libro que cumplimiento ya recibió, con el resultado de medirla contra los umbrales de la UIF.';
COMMENT ON COLUMN cumplimiento.operacion_evaluada_uif.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN cumplimiento.operacion_evaluada_uif.transaccion_id IS 'la transacción del libro, por valor y sin clave foránea entre servicios.';
COMMENT ON COLUMN cumplimiento.operacion_evaluada_uif.secuencia IS 'su orden en el libro; la usa la puesta al día para detectar huecos.';
COMMENT ON COLUMN cumplimiento.operacion_evaluada_uif.usuario_id IS 'el titular. Vacío cuando ninguna de las cuentas es de una persona.';
COMMENT ON COLUMN cumplimiento.operacion_evaluada_uif.tipo_transaccion IS 'el tipo del libro y su concepto en el instructivo.';
COMMENT ON COLUMN cumplimiento.operacion_evaluada_uif.concepto_operacion IS 'el tipo del libro y su concepto en el instructivo.';
COMMENT ON COLUMN cumplimiento.operacion_evaluada_uif.monto IS 'los de la transacción.';
COMMENT ON COLUMN cumplimiento.operacion_evaluada_uif.moneda IS 'los de la transacción.';
COMMENT ON COLUMN cumplimiento.operacion_evaluada_uif.tipo_cambio_aplicado IS 'con qué cotización se midió; vacíos mientras falte.';
COMMENT ON COLUMN cumplimiento.operacion_evaluada_uif.monto_equivalente_usd IS 'con qué cotización se midió; vacíos mientras falte.';
COMMENT ON COLUMN cumplimiento.operacion_evaluada_uif.fecha_operacion IS 'el día calendario de La Paz, que es el que cuenta para la ventana y el período.';
COMMENT ON COLUMN cumplimiento.operacion_evaluada_uif.ocurrida_en IS 'el instante en que ocurrió.';
COMMENT ON COLUMN cumplimiento.operacion_evaluada_uif.estado IS 'EVALUADA, PENDIENTE_TIPO_CAMBIO, PENDIENTE_UMBRAL o SIN_TITULAR.';
COMMENT ON COLUMN cumplimiento.operacion_evaluada_uif.evaluada_en IS 'cuándo se midió.';
COMMENT ON COLUMN cumplimiento.operacion_evaluada_uif.cotejada_en IS 'cuándo la puesta al día confirmó que el libro la tiene y cumplimiento también.';
COMMENT ON COLUMN cumplimiento.operacion_evaluada_uif.registrada_en IS 'cuándo se recibió.';
