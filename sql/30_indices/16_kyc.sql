-- Índices y restricciones de unicidad del módulo 16 — KYC y expediente de identidad
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE INDEX IF NOT EXISTS ix_documento_identidad_usuario_id
  ON kyc.documento_identidad (usuario_id);

DO $nnd$ BEGIN
  IF EXISTS (SELECT 1 FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid
              JOIN pg_namespace n ON n.oid = c.relnamespace
             WHERE n.nspname = 'kyc' AND c.relname = 'uq_documento_identidad_lugar_expedicion_hash_numero'
               AND NOT i.indnullsnotdistinct) THEN
    DROP INDEX kyc.uq_documento_identidad_lugar_expedicion_hash_numero;
  END IF;
END $nnd$;
CREATE UNIQUE INDEX IF NOT EXISTS uq_documento_identidad_lugar_expedicion_hash_numero
  ON kyc.documento_identidad (lugar_expedicion, hash_numero) NULLS NOT DISTINCT;

CREATE INDEX IF NOT EXISTS ix_documento_identidad_huella_numero
  ON kyc.documento_identidad (huella_numero);

CREATE INDEX IF NOT EXISTS ix_verificacion_kyc_usuario_id
  ON kyc.verificacion_kyc (usuario_id);

CREATE INDEX IF NOT EXISTS ix_foto_expediente_usuario_id
  ON kyc.foto_expediente (usuario_id);
