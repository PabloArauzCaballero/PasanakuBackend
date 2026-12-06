-- fila_importacion_catalogo · módulo 14 — Publicidad y Campañas
-- clase de dominio: FilaImportacionCatalogo
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.fila_importacion_catalogo (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  importacion_catalogo_id            UUID NOT NULL,
  numero_fila                        INTEGER NOT NULL,
  datos                              JSONB NOT NULL,
  errores                            JSONB,
  estado                             VARCHAR(10) NOT NULL,
  publicacion_comercial_id           UUID,
  CONSTRAINT pk_fila_importacion_catalogo PRIMARY KEY (id),
  CONSTRAINT ck_fila_importacion_catalogo_estado CHECK (estado IN ('CON_ERROR', 'CREADA', 'VALIDA'))
);

COMMENT ON TABLE publicidad.fila_importacion_catalogo IS 'Módulo 14 — Publicidad y Campañas. una fila de la planilla, con lo leído y sus errores por celda.

Para qué sirve: la vista previa y, al confirmar, el vínculo con la publicación que nació de ella.';
COMMENT ON COLUMN publicidad.fila_importacion_catalogo.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.fila_importacion_catalogo.importacion_catalogo_id IS 'la importación.';
COMMENT ON COLUMN publicidad.fila_importacion_catalogo.numero_fila IS 'el número de fila en la planilla; único dentro de la importación.';
COMMENT ON COLUMN publicidad.fila_importacion_catalogo.datos IS 'los valores leídos de la fila.';
COMMENT ON COLUMN publicidad.fila_importacion_catalogo.errores IS 'la lista de errores por columna (código y mensaje).';
COMMENT ON COLUMN publicidad.fila_importacion_catalogo.estado IS 'VALIDA, CON_ERROR o CREADA.';
COMMENT ON COLUMN publicidad.fila_importacion_catalogo.publicacion_comercial_id IS 'la publicación creada al confirmar.';
