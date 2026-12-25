-- coincidencia_por_aclarar · módulo 14 — Publicidad y Campañas
-- clase de dominio: CoincidenciaPorAclarar
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.coincidencia_por_aclarar (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  socio_comercial_id                 UUID NOT NULL,
  cribado_id                         UUID NOT NULL,
  estado                             VARCHAR(12) NOT NULL,
  confirmada_por                     UUID,
  recibida_en                        TIMESTAMPTZ NOT NULL,
  aclarada_por                       UUID,
  aclarada_en                        TIMESTAMPTZ,
  CONSTRAINT pk_coincidencia_por_aclarar PRIMARY KEY (id),
  CONSTRAINT ck_coincidencia_por_aclarar_estado CHECK (estado IN ('ABIERTA', 'DESCARTADA', 'LIBERADA', 'TRASLADADA'))
);

COMMENT ON TABLE publicidad.coincidencia_por_aclarar IS 'Módulo 14 — Publicidad y Campañas. el aviso de que Cumplimiento confirmó una coincidencia de un negocio y acá no hay un control que la respalde.

Para qué sirve: frenar al negocio de inmediato, sin cobrar ni retirar, mientras se aclara (R-PUB-35).';
COMMENT ON COLUMN publicidad.coincidencia_por_aclarar.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.coincidencia_por_aclarar.socio_comercial_id IS 'el negocio.';
COMMENT ON COLUMN publicidad.coincidencia_por_aclarar.cribado_id IS 'el cribado de cumplimiento, por valor; una fila por cada uno.';
COMMENT ON COLUMN publicidad.coincidencia_por_aclarar.estado IS 'ABIERTA frena. TRASLADADA: apareció el control confirmado y frena él. DESCARTADA: apareció y su resultado vigente es negativo. LIBERADA: la levantó otra persona de Cumplimiento.';
COMMENT ON COLUMN publicidad.coincidencia_por_aclarar.confirmada_por IS 'quien la confirmó; no la libera ni aprueba a este negocio.';
COMMENT ON COLUMN publicidad.coincidencia_por_aclarar.recibida_en IS 'cuándo llegó el aviso. Un resultado negativo pedido antes no la levanta.';
COMMENT ON COLUMN publicidad.coincidencia_por_aclarar.aclarada_por IS 'quien la liberó; vacío si se aclaró sola.';
COMMENT ON COLUMN publicidad.coincidencia_por_aclarar.aclarada_en IS 'cuándo dejó de frenar por sí misma.';
