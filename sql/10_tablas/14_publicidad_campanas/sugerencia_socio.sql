-- sugerencia_socio · módulo 14 — Publicidad y Campañas
-- clase de dominio: SugerenciaSocio
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.sugerencia_socio (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  socio_comercial_id                 UUID NOT NULL,
  compra_a_aliado_id                 UUID NOT NULL,
  sugerida_por                       UUID NOT NULL,
  tipo                               VARCHAR(10) NOT NULL,
  estrellas                          SMALLINT NOT NULL,
  texto                              VARCHAR(1000) NOT NULL,
  texto_filtrado                     BOOLEAN DEFAULT FALSE NOT NULL,
  estado                             VARCHAR(10) NOT NULL,
  clave_idempotencia                 VARCHAR(100) NOT NULL,
  creada_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_sugerencia_socio PRIMARY KEY (id),
  CONSTRAINT ck_sugerencia_socio_tipo CHECK (tipo IN ('MEJORA', 'OTRO', 'PRODUCTO')),
  CONSTRAINT ck_sugerencia_socio_estrellas CHECK (estrellas BETWEEN 1 AND 5),
  CONSTRAINT ck_sugerencia_socio_estado CHECK (estado IN ('LEIDA', 'OCULTA', 'RECIBIDA'))
);

COMMENT ON TABLE publicidad.sugerencia_socio IS 'Módulo 14 — Publicidad y Campañas. una sugerencia de un cliente a un socio (un producto que le gustaría, una mejora) con 1 a 5 estrellas (D1).

Para qué sirve: que el socio la lea en su portal y entre en su analítica (Ola 2), sin publicarse en la tienda.';
COMMENT ON COLUMN publicidad.sugerencia_socio.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.sugerencia_socio.socio_comercial_id IS 'el socio que la recibe.';
COMMENT ON COLUMN publicidad.sugerencia_socio.compra_a_aliado_id IS 'la compra entregada que habilita la sugerencia; debe ser de quien sugiere y del mismo socio.';
COMMENT ON COLUMN publicidad.sugerencia_socio.sugerida_por IS 'el cliente que sugiere.';
COMMENT ON COLUMN publicidad.sugerencia_socio.tipo IS 'PRODUCTO, MEJORA u OTRO.';
COMMENT ON COLUMN publicidad.sugerencia_socio.estrellas IS 'de 1 a 5.';
COMMENT ON COLUMN publicidad.sugerencia_socio.texto IS 'la sugerencia, filtrada antes de guardarse.';
COMMENT ON COLUMN publicidad.sugerencia_socio.texto_filtrado IS 'verdadero si el filtro enmascaró algo.';
COMMENT ON COLUMN publicidad.sugerencia_socio.estado IS 'RECIBIDA, LEIDA (el socio la abrió) u OCULTA (moderación).';
COMMENT ON COLUMN publicidad.sugerencia_socio.clave_idempotencia IS 'la clave del envío.';
COMMENT ON COLUMN publicidad.sugerencia_socio.creada_en IS 'cuándo se envió.';
