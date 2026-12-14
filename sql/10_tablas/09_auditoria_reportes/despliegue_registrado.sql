-- despliegue_registrado · módulo 09 — Auditoría, Reportes y Cumplimiento
-- clase de dominio: DespliegueRegistrado
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS auditoria.despliegue_registrado (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  clave_evento                       VARCHAR(120) NOT NULL,
  servicio                           VARCHAR(60) NOT NULL,
  sha                                VARCHAR(40),
  entorno                            VARCHAR(20) NOT NULL,
  iniciado_en                        TIMESTAMPTZ,
  terminado_en                       TIMESTAMPTZ NOT NULL,
  resultado                          VARCHAR(12) NOT NULL,
  desplegado_por                     VARCHAR(120) NOT NULL,
  origen                             VARCHAR(20) NOT NULL,
  registrado_en                      TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_despliegue_registrado PRIMARY KEY (id),
  CONSTRAINT ck_despliegue_registrado_resultado CHECK (resultado IN ('CANCELADO', 'EXITOSO', 'FALLIDO')),
  CONSTRAINT ck_despliegue_registrado_origen CHECK (origen IN ('AUTODESPLIEGUE', 'COOLIFY', 'MANUAL'))
);

COMMENT ON TABLE auditoria.despliegue_registrado IS 'Módulo 09 — Auditoría, Reportes y Cumplimiento. [append-only] Un despliegue terminado de un servicio: qué versión (sha), cuándo empezó y terminó, cómo salió (EXITOSO, FALLIDO, CANCELADO), quién o qué lo disparó y por qué vía (AUTODESPLIEGUE, COOLIFY, MANUAL). Lo escribe el receptor firmado de auditoria cuando el autodespliegue del host le avisa; clave_evento hace que un reintento no duplique.';
COMMENT ON COLUMN auditoria.despliegue_registrado.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN auditoria.despliegue_registrado.clave_evento IS 'UQ';
COMMENT ON COLUMN auditoria.despliegue_registrado.servicio IS 'IDX';
COMMENT ON COLUMN auditoria.despliegue_registrado.sha IS 'NULL';
COMMENT ON COLUMN auditoria.despliegue_registrado.iniciado_en IS 'NULL';
COMMENT ON COLUMN auditoria.despliegue_registrado.terminado_en IS 'IDX';
COMMENT ON COLUMN auditoria.despliegue_registrado.resultado IS 'CK';
COMMENT ON COLUMN auditoria.despliegue_registrado.origen IS 'CK';
