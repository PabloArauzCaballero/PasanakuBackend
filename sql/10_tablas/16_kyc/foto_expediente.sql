-- foto_expediente · módulo 16 — KYC y expediente de identidad
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS kyc.foto_expediente (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  verificacion_id                    UUID NOT NULL,
  usuario_id                         UUID NOT NULL,
  cara                               VARCHAR(20) NOT NULL,
  clave_objeto                       VARCHAR(255) NOT NULL,
  hash_sha256                        CHAR(64) NOT NULL,
  tipo_contenido                     VARCHAR(40) NOT NULL,
  tamano_bytes                       INTEGER NOT NULL,
  capturada_en                       TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_foto_expediente PRIMARY KEY (id),
  CONSTRAINT ck_foto_expediente_cara CHECK (cara IN ('ANVERSO', 'REVERSO', 'SELFIE', 'PERFIL_IZQUIERDO', 'PERFIL_DERECHO')),
  CONSTRAINT ck_foto_expediente_tamano_bytes CHECK (tamano_bytes > 0)
);

COMMENT ON TABLE kyc.foto_expediente IS 'Módulo 16 — KYC y expediente de identidad. [append-only] Cada foto que una persona sube a su expediente de identidad (anverso, reverso, selfie o perfiles de la prueba de vida): la clave del objeto guardado, su hash y la verificación sobre la que se capturó. Es una fila que se agrega y no se toca.';
COMMENT ON COLUMN kyc.foto_expediente.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN kyc.foto_expediente.verificacion_id IS 'FK';
COMMENT ON COLUMN kyc.foto_expediente.usuario_id IS 'IDX, ref. logica a identidad.usuario (98.1.1)';
COMMENT ON COLUMN kyc.foto_expediente.cara IS 'CK: ANVERSO|REVERSO|SELFIE|PERFIL_IZQUIERDO|PERFIL_DERECHO';
COMMENT ON COLUMN kyc.foto_expediente.clave_objeto IS 'clave de objeto del archivo (ADR-034), nunca una URL';
COMMENT ON COLUMN kyc.foto_expediente.hash_sha256 IS 'hash del archivo guardado';
COMMENT ON COLUMN kyc.foto_expediente.tamano_bytes IS 'CK: > 0';
