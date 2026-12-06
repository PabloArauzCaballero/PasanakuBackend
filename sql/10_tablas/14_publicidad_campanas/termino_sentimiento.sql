-- termino_sentimiento · módulo 14 — Publicidad y Campañas
-- clase de dominio: TerminoSentimiento
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.termino_sentimiento (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  termino                            VARCHAR(60) NOT NULL,
  polaridad                          VARCHAR(10) NOT NULL,
  peso                               SMALLINT NOT NULL,
  activo                             BOOLEAN DEFAULT FALSE NOT NULL,
  creado_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_termino_sentimiento PRIMARY KEY (id),
  CONSTRAINT ck_termino_sentimiento_polaridad CHECK (polaridad IN ('NEGATIVA', 'POSITIVA')),
  CONSTRAINT ck_termino_sentimiento_peso CHECK (peso BETWEEN 1 AND 3)
);

COMMENT ON TABLE publicidad.termino_sentimiento IS 'Módulo 14 — Publicidad y Campañas. un término con polaridad y peso para el sentimiento por reglas (D3).

Para qué sirve: que el tablero del socio clasifique reseñas y sugerencias como positivas o negativas sin mandar el texto a ningún proveedor externo.';
COMMENT ON COLUMN publicidad.termino_sentimiento.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.termino_sentimiento.termino IS 'el término normalizado (sin acentos ni mayúsculas); único.';
COMMENT ON COLUMN publicidad.termino_sentimiento.polaridad IS 'POSITIVA o NEGATIVA.';
COMMENT ON COLUMN publicidad.termino_sentimiento.peso IS 'de 1 a 3.';
COMMENT ON COLUMN publicidad.termino_sentimiento.activo IS 'si se usa en el cálculo.';
COMMENT ON COLUMN publicidad.termino_sentimiento.creado_en IS 'cuándo se agregó.';
