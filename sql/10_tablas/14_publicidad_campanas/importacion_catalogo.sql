-- importacion_catalogo · módulo 14 — Publicidad y Campañas
-- clase de dominio: ImportacionCatalogo
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.importacion_catalogo (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  socio_comercial_id                 UUID NOT NULL,
  formato                            VARCHAR(5) NOT NULL,
  estado                             VARCHAR(12) NOT NULL,
  clave_objeto_planilla              VARCHAR(300) NOT NULL,
  clave_objeto_imagenes              VARCHAR(300),
  filas_total                        INTEGER NOT NULL,
  filas_validas                      INTEGER NOT NULL,
  filas_con_error                    INTEGER NOT NULL,
  cargada_por                        UUID NOT NULL,
  confirmada_por                     UUID,
  confirmada_en                      TIMESTAMPTZ,
  clave_idempotencia                 VARCHAR(100) NOT NULL,
  creada_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  actualizada_en                     TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_importacion_catalogo PRIMARY KEY (id),
  CONSTRAINT ck_importacion_catalogo_formato CHECK (formato IN ('CSV', 'XLSX')),
  CONSTRAINT ck_importacion_catalogo_estado CHECK (estado IN ('CONFIRMADA', 'CON_ERRORES', 'DESCARTADA', 'LISTA')),
  CONSTRAINT ck_importacion_catalogo_filas_total CHECK (filas_total >= 0),
  CONSTRAINT ck_importacion_catalogo_filas_validas CHECK (filas_validas >= 0),
  CONSTRAINT ck_importacion_catalogo_filas_con_error CHECK (filas_con_error >= 0)
);

COMMENT ON TABLE publicidad.importacion_catalogo IS 'Módulo 14 — Publicidad y Campañas. una carga masiva del catálogo de un socio desde una planilla CSV o XLSX, con un ZIP de imágenes opcional.

Para qué sirve: mostrar una vista previa con los errores de cada celda antes de crear nada, y crear las publicaciones recién al confirmar (D12).';
COMMENT ON COLUMN publicidad.importacion_catalogo.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.importacion_catalogo.socio_comercial_id IS 'el socio del catálogo.';
COMMENT ON COLUMN publicidad.importacion_catalogo.formato IS 'CSV o XLSX.';
COMMENT ON COLUMN publicidad.importacion_catalogo.estado IS 'CON_ERRORES, LISTA, CONFIRMADA o DESCARTADA.';
COMMENT ON COLUMN publicidad.importacion_catalogo.clave_objeto_planilla IS 'la planilla en el almacén privado.';
COMMENT ON COLUMN publicidad.importacion_catalogo.clave_objeto_imagenes IS 'el ZIP de imágenes, si lo hubo.';
COMMENT ON COLUMN publicidad.importacion_catalogo.filas_total IS 'filas leídas.';
COMMENT ON COLUMN publicidad.importacion_catalogo.filas_validas IS 'filas sin errores.';
COMMENT ON COLUMN publicidad.importacion_catalogo.filas_con_error IS 'filas con al menos un error.';
COMMENT ON COLUMN publicidad.importacion_catalogo.cargada_por IS 'quién subió la planilla.';
COMMENT ON COLUMN publicidad.importacion_catalogo.confirmada_por IS 'quién la confirmó.';
COMMENT ON COLUMN publicidad.importacion_catalogo.confirmada_en IS 'cuándo se confirmó.';
COMMENT ON COLUMN publicidad.importacion_catalogo.clave_idempotencia IS 'la clave de la carga.';
COMMENT ON COLUMN publicidad.importacion_catalogo.creada_en IS 'cuándo se cargó.';
COMMENT ON COLUMN publicidad.importacion_catalogo.actualizada_en IS 'el último cambio de estado.';
