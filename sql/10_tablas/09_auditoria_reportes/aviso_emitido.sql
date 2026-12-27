-- aviso_emitido · módulo 09 — Auditoría, Reportes y Cumplimiento
-- clase de dominio: AvisoEmitido
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS auditoria.aviso_emitido (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  aviso_de_umbral_id                 UUID NOT NULL,
  dia                                DATE NOT NULL,
  periodo                            VARCHAR(10) NOT NULL,
  valor                              NUMERIC(16,4) NOT NULL,
  emitido_en                         TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_aviso_emitido PRIMARY KEY (id)
);

COMMENT ON TABLE auditoria.aviso_emitido IS 'Módulo 09 — Auditoría, Reportes y Cumplimiento. [append-only] Cada aviso de umbral que salió, con el día, el periodo y el valor que lo disparó.';
COMMENT ON COLUMN auditoria.aviso_emitido.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN auditoria.aviso_emitido.aviso_de_umbral_id IS 'FK, UQ+dia';
