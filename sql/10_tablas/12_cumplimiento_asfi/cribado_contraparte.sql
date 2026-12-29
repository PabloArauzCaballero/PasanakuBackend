-- cribado_contraparte · módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero
-- clase de dominio: CribadoContraparte
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS cumplimiento.cribado_contraparte (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  tipo_contraparte                   VARCHAR(20) NOT NULL,
  referencia_id                      UUID NOT NULL,
  usuario_id                         UUID,
  resultado                          VARCHAR(25) NOT NULL,
  coincidencias                      SMALLINT NOT NULL,
  fuerza                             VARCHAR(10),
  documento_comparado                BOOLEAN,
  huella_coincidencias               VARCHAR(64),
  decision_previa_id                 UUID,
  versiones_listas                   VARCHAR(200) NOT NULL,
  listas_simuladas                   BOOLEAN,
  solicitado_por                     VARCHAR(40) NOT NULL,
  resuelto_por                       UUID,
  resuelto_en                        TIMESTAMPTZ,
  fundamento                         VARCHAR(1000),
  clave_idempotencia                 VARCHAR(100) NOT NULL,
  creado_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  liberado_por                       UUID,
  liberado_en                        TIMESTAMPTZ,
  motivo_liberacion                  VARCHAR(1000),
  CONSTRAINT pk_cribado_contraparte PRIMARY KEY (id),
  CONSTRAINT ck_cribado_contraparte_tipo_contraparte CHECK (tipo_contraparte IN ('BENEFICIARIO_FINAL', 'PERSONA_JURIDICA', 'PERSONA_NATURAL')),
  CONSTRAINT ck_cribado_contraparte_resultado CHECK (resultado IN ('COINCIDENCIA_POTENCIAL', 'CONFIRMADA', 'DESCARTADA', 'DESCARTE_VIGENTE', 'SIN_COINCIDENCIA')),
  CONSTRAINT ck_cribado_contraparte_coincidencias CHECK (coincidencias >= 0),
  CONSTRAINT ck_cribado_contraparte_fuerza CHECK (fuerza IN ('A_REVISAR', 'FUERTE'))
);

-- Evolucion: CHECK ampliado (ver CK_AMPLIADOS en modelo.py).
ALTER TABLE cumplimiento.cribado_contraparte DROP CONSTRAINT IF EXISTS ck_cribado_contraparte_tipo_contraparte;
ALTER TABLE cumplimiento.cribado_contraparte ADD CONSTRAINT ck_cribado_contraparte_tipo_contraparte CHECK (tipo_contraparte IN ('BENEFICIARIO_FINAL', 'PERSONA_JURIDICA', 'PERSONA_NATURAL'));

-- Evolucion: CHECK ampliado (ver CK_AMPLIADOS en modelo.py).
ALTER TABLE cumplimiento.cribado_contraparte DROP CONSTRAINT IF EXISTS ck_cribado_contraparte_resultado;
ALTER TABLE cumplimiento.cribado_contraparte ADD CONSTRAINT ck_cribado_contraparte_resultado CHECK (resultado IN ('COINCIDENCIA_POTENCIAL', 'CONFIRMADA', 'DESCARTADA', 'DESCARTE_VIGENTE', 'SIN_COINCIDENCIA'));

COMMENT ON TABLE cumplimiento.cribado_contraparte IS 'Módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero. El cribado de una contraparte (hoy: un socio comercial y su representante legal) contra las listas restrictivas vigentes (MKT Ola 2, CU-143, D11).';
COMMENT ON COLUMN cumplimiento.cribado_contraparte.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN cumplimiento.cribado_contraparte.tipo_contraparte IS 'PERSONA_JURIDICA o PERSONA_NATURAL.';
COMMENT ON COLUMN cumplimiento.cribado_contraparte.referencia_id IS 'la contraparte por valor (el socio comercial de publicidad), sin FK entre servicios.';
COMMENT ON COLUMN cumplimiento.cribado_contraparte.usuario_id IS 'el representante, cuando se cribó también a la persona.';
COMMENT ON COLUMN cumplimiento.cribado_contraparte.resultado IS 'SIN_COINCIDENCIA, COINCIDENCIA_POTENCIAL, CONFIRMADA, DESCARTADA o DESCARTE_VIGENTE (coincide con lo mismo que una persona ya descartó, en decision_previa_id, y nada cambió).';
COMMENT ON COLUMN cumplimiento.cribado_contraparte.coincidencias IS 'cuántas coincidencias encontró; cero o más.';
COMMENT ON COLUMN cumplimiento.cribado_contraparte.versiones_listas IS 'qué versiones de las listas se consultaron.';
COMMENT ON COLUMN cumplimiento.cribado_contraparte.solicitado_por IS 'el servicio que lo pidió.';
COMMENT ON COLUMN cumplimiento.cribado_contraparte.resuelto_por IS 'el oficial que resolvió la coincidencia.';
COMMENT ON COLUMN cumplimiento.cribado_contraparte.resuelto_en IS 'cuándo se resolvió.';
COMMENT ON COLUMN cumplimiento.cribado_contraparte.clave_idempotencia IS 'la clave del pedido; reintentar devuelve el mismo cribado.';
COMMENT ON COLUMN cumplimiento.cribado_contraparte.creado_en IS 'cuándo se cribó.';
