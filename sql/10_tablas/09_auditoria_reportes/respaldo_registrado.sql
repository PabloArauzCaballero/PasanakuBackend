-- respaldo_registrado · módulo 09 — Auditoría, Reportes y Cumplimiento
-- clase de dominio: RespaldoRegistrado
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS auditoria.respaldo_registrado (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  clave_evento                       VARCHAR(120) NOT NULL,
  tipo                               VARCHAR(25) NOT NULL,
  origen                             VARCHAR(60) NOT NULL,
  archivo                            VARCHAR(200) NOT NULL,
  tamano_bytes                       BIGINT NOT NULL,
  sha256                             CHAR(64) NOT NULL,
  resultado                          VARCHAR(10) NOT NULL,
  ocurrido_en                        TIMESTAMPTZ NOT NULL,
  registrado_por                     VARCHAR(120) NOT NULL,
  registrado_en                      TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_respaldo_registrado PRIMARY KEY (id),
  CONSTRAINT ck_respaldo_registrado_tipo CHECK (tipo IN ('RESPALDO', 'RESTAURACION_PROBADA')),
  CONSTRAINT ck_respaldo_registrado_tamano_bytes CHECK (tamano_bytes >= 0),
  CONSTRAINT ck_respaldo_registrado_resultado CHECK (resultado IN ('EXITOSO', 'FALLIDO'))
);

COMMENT ON TABLE auditoria.respaldo_registrado IS 'Módulo 09 — Auditoría, Reportes y Cumplimiento. [append-only] Un hecho de respaldo: un volcado tomado (RESPALDO) o una restauración probada de un volcado (RESTAURACION_PROBADA), con su archivo, tamaño, sha256, resultado y momento. Lo escriben el paso de respaldo del autodespliegue y el ensayo de restauración, a través del receptor firmado.';
COMMENT ON COLUMN auditoria.respaldo_registrado.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN auditoria.respaldo_registrado.clave_evento IS 'UQ';
COMMENT ON COLUMN auditoria.respaldo_registrado.tipo IS 'CK';
COMMENT ON COLUMN auditoria.respaldo_registrado.tamano_bytes IS 'CK: >= 0';
COMMENT ON COLUMN auditoria.respaldo_registrado.sha256 IS 'IDX';
COMMENT ON COLUMN auditoria.respaldo_registrado.resultado IS 'CK';
COMMENT ON COLUMN auditoria.respaldo_registrado.ocurrido_en IS 'IDX';
