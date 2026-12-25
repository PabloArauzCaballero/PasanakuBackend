-- documento_socio_comercial · módulo 14 — Publicidad y Campañas
-- clase de dominio: DocumentoSocioComercial
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.documento_socio_comercial (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  socio_comercial_id                 UUID NOT NULL,
  tipo                               VARCHAR(25) NOT NULL,
  clave_objeto                       VARCHAR(300) NOT NULL,
  tipo_contenido                     VARCHAR(60) NOT NULL,
  tamano_bytes                       INTEGER NOT NULL,
  huella_sha256                      CHAR(64) NOT NULL,
  estado                             VARCHAR(12) NOT NULL,
  subido_por                         UUID NOT NULL,
  clave_idempotencia                 VARCHAR(100) NOT NULL,
  creado_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_documento_socio_comercial PRIMARY KEY (id),
  CONSTRAINT ck_documento_socio_comercial_tipo CHECK (tipo IN ('MATRICULA_SEPREC', 'NIT', 'OTRO', 'PODER_REPRESENTANTE')),
  CONSTRAINT ck_documento_socio_comercial_tamano_bytes CHECK (tamano_bytes > 0),
  CONSTRAINT ck_documento_socio_comercial_estado CHECK (estado IN ('REEMPLAZADO', 'VIGENTE'))
);

COMMENT ON TABLE publicidad.documento_socio_comercial IS 'Módulo 14 — Publicidad y Campañas. un documento del expediente (NIT, matrícula, poder del representante u otro) guardado en el almacén de archivos privado.

Para qué sirve: que Operaciones lo revise y quede la huella de qué se presentó.';
COMMENT ON COLUMN publicidad.documento_socio_comercial.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.documento_socio_comercial.socio_comercial_id IS 'el socio dueño del documento.';
COMMENT ON COLUMN publicidad.documento_socio_comercial.tipo IS 'NIT, MATRICULA_SEPREC, PODER_REPRESENTANTE u OTRO.';
COMMENT ON COLUMN publicidad.documento_socio_comercial.clave_objeto IS 'la clave del objeto en el bucket privado; única.';
COMMENT ON COLUMN publicidad.documento_socio_comercial.tipo_contenido IS 'el tipo real detectado por el servidor, no el que dijo el navegador.';
COMMENT ON COLUMN publicidad.documento_socio_comercial.tamano_bytes IS 'el tamaño; mayor que cero.';
COMMENT ON COLUMN publicidad.documento_socio_comercial.huella_sha256 IS 'la huella del contenido.';
COMMENT ON COLUMN publicidad.documento_socio_comercial.estado IS 'VIGENTE o REEMPLAZADO (un documento nuevo del mismo tipo reemplaza al anterior).';
COMMENT ON COLUMN publicidad.documento_socio_comercial.subido_por IS 'quién lo subió.';
COMMENT ON COLUMN publicidad.documento_socio_comercial.clave_idempotencia IS 'la clave de la subida.';
COMMENT ON COLUMN publicidad.documento_socio_comercial.creado_en IS 'cuándo se subió.';
