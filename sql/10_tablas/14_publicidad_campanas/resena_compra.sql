-- resena_compra · módulo 14 — Publicidad y Campañas
-- clase de dominio: ResenaCompra
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.resena_compra (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  compra_a_aliado_id                 UUID NOT NULL,
  publicacion_comercial_id           UUID NOT NULL,
  socio_comercial_id                 UUID NOT NULL,
  escrita_por                        UUID NOT NULL,
  estrellas_producto                 SMALLINT NOT NULL,
  estrellas_socio                    SMALLINT NOT NULL,
  texto                              VARCHAR(1000),
  texto_filtrado                     BOOLEAN DEFAULT FALSE NOT NULL,
  estado_moderacion                  VARCHAR(15) NOT NULL,
  respuesta_socio                    VARCHAR(1000),
  respondida_por                     UUID,
  respondida_en                      TIMESTAMPTZ,
  clave_respuesta                    VARCHAR(100),
  clave_idempotencia                 VARCHAR(100) NOT NULL,
  creada_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  actualizada_en                     TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_resena_compra PRIMARY KEY (id),
  CONSTRAINT ck_resena_compra_estrellas_producto CHECK (estrellas_producto BETWEEN 1 AND 5),
  CONSTRAINT ck_resena_compra_estrellas_socio CHECK (estrellas_socio BETWEEN 1 AND 5),
  CONSTRAINT ck_resena_compra_estado_moderacion CHECK (estado_moderacion IN ('EN_REVISION', 'OCULTA', 'PUBLICADA'))
);

COMMENT ON TABLE publicidad.resena_compra IS 'Módulo 14 — Publicidad y Campañas. la calificación (1 a 5 estrellas al producto y 1 a 5 al socio) y la reseña opcional que deja quien compró, una por compra, con su estado de moderación y la respuesta del socio.

Para qué sirve: que las estrellas de la tienda sean de compradores verificados (D8): solo existe si la compra es de quien escribe y la entrega está confirmada. Alimenta los promedios de producto y socio y la analítica de sentimiento del portal (Ola 2).';
COMMENT ON COLUMN publicidad.resena_compra.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.resena_compra.compra_a_aliado_id IS 'la compra que habilita la reseña; UNIQUE: una compra, una reseña.';
COMMENT ON COLUMN publicidad.resena_compra.publicacion_comercial_id IS 'copiados de la compra (no los elige quien escribe), para agregar por producto y por socio sin pasar por la compra.';
COMMENT ON COLUMN publicidad.resena_compra.socio_comercial_id IS 'copiados de la compra (no los elige quien escribe), para agregar por producto y por socio sin pasar por la compra.';
COMMENT ON COLUMN publicidad.resena_compra.escrita_por IS 'quien compró; R-PUB-10 exige que sea el mismo comprada_por de la compra.';
COMMENT ON COLUMN publicidad.resena_compra.estrellas_producto IS 'de 1 a 5, enteros; el signo y el rango los fija la base.';
COMMENT ON COLUMN publicidad.resena_compra.estrellas_socio IS 'de 1 a 5, enteros; el signo y el rango los fija la base.';
COMMENT ON COLUMN publicidad.resena_compra.texto IS 'la reseña opcional, ya filtrada (groserías y datos personales enmascarados) antes de guardarse.';
COMMENT ON COLUMN publicidad.resena_compra.texto_filtrado IS 'verdadero si el filtro automático enmascaró algo; queda para la moderación y la analítica.';
COMMENT ON COLUMN publicidad.resena_compra.estado_moderacion IS 'PUBLICADA al instante; EN_REVISION u OCULTA solo por decisión de moderación (una denuncia no la cambia, A11).';
COMMENT ON COLUMN publicidad.resena_compra.respuesta_socio IS 'la respuesta pública del socio, quién de sus representantes la escribió y cuándo; una sola.';
COMMENT ON COLUMN publicidad.resena_compra.respondida_por IS 'la respuesta pública del socio, quién de sus representantes la escribió y cuándo; una sola.';
COMMENT ON COLUMN publicidad.resena_compra.respondida_en IS 'la respuesta pública del socio, quién de sus representantes la escribió y cuándo; una sola.';
COMMENT ON COLUMN publicidad.resena_compra.clave_respuesta IS 'la Idempotency-Key de responderResena; repetirla devuelve la misma respuesta. Única entre las reseñas que la tienen; va junto con la respuesta (las cuatro columnas o ninguna) y, una vez escrita, no cambia (R-PUB-10).';
COMMENT ON COLUMN publicidad.resena_compra.clave_idempotencia IS 'la clave del envío; repetirla devuelve la misma reseña.';
COMMENT ON COLUMN publicidad.resena_compra.creada_en IS 'cuándo se escribió y cuándo cambió su estado o su respuesta.';
COMMENT ON COLUMN publicidad.resena_compra.actualizada_en IS 'cuándo se escribió y cuándo cambió su estado o su respuesta.';
