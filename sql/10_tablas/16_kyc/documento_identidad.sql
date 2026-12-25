-- documento_identidad · módulo 16 — KYC y expediente de identidad
-- clase de dominio: DocumentoIdentidad
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS kyc.documento_identidad (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  usuario_id                         UUID NOT NULL,
  tipo                               VARCHAR(25) NOT NULL,
  numero_cifrado                     VARCHAR(255) NOT NULL,
  version_llave                      SMALLINT NOT NULL,
  hash_numero                        VARCHAR(64) NOT NULL,
  lugar_expedicion                   VARCHAR(2),
  complemento                        VARCHAR(10),
  pais_emision                       CHAR(2) NOT NULL,
  fecha_emision                      DATE,
  fecha_expiracion                   DATE,
  url_anverso                        VARCHAR(255),
  url_reverso                        VARCHAR(255),
  hash_archivo                       VARCHAR(64),
  huella_numero                      VARCHAR(64),
  huella_completa                    VARCHAR(64),
  huella_clave                       VARCHAR(16),
  estado                             VARCHAR(20) NOT NULL,
  CONSTRAINT pk_documento_identidad PRIMARY KEY (id),
  CONSTRAINT ck_documento_identidad_tipo CHECK (tipo IN ('CARNET_EXTRANJERIA', 'CI', 'PASAPORTE')),
  CONSTRAINT ck_documento_identidad_lugar_expedicion CHECK (lugar_expedicion IN ('BE', 'CB', 'CH', 'LP', 'OR', 'PD', 'PT', 'SC', 'TJ')),
  CONSTRAINT ck_documento_identidad_estado CHECK (estado IN ('APROBADA', 'EN_REVISION', 'NO_INICIADA', 'PENDIENTE', 'RECHAZADA', 'VENCIDA'))
);

COMMENT ON TABLE kyc.documento_identidad IS 'Módulo 16 — KYC y expediente de identidad. La cédula, pasaporte o carnet de extranjería del usuario, con imágenes.';
COMMENT ON COLUMN kyc.documento_identidad.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN kyc.documento_identidad.usuario_id IS 'IDX, ref. logica a identidad.usuario (98.1.1)';
COMMENT ON COLUMN kyc.documento_identidad.tipo IS 'CK';
COMMENT ON COLUMN kyc.documento_identidad.hash_numero IS 'UQ+lugar_expedicion, busqueda sin descifrar';
COMMENT ON COLUMN kyc.documento_identidad.lugar_expedicion IS 'NULL, CK';
COMMENT ON COLUMN kyc.documento_identidad.complemento IS 'NULL';
COMMENT ON COLUMN kyc.documento_identidad.fecha_emision IS 'NULL';
COMMENT ON COLUMN kyc.documento_identidad.fecha_expiracion IS 'NULL';
COMMENT ON COLUMN kyc.documento_identidad.url_anverso IS 'NULL, llega con la foto, no con el alta';
COMMENT ON COLUMN kyc.documento_identidad.url_reverso IS 'NULL';
COMMENT ON COLUMN kyc.documento_identidad.hash_archivo IS 'NULL, es el hash del anverso';
COMMENT ON COLUMN kyc.documento_identidad.estado IS 'CK';
