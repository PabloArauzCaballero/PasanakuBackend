-- evidencia_step_up_entrega · módulo 04 — Entregas de Fondo
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS entregas.evidencia_step_up_entrega (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  jti                                UUID NOT NULL,
  usuario_id                         UUID NOT NULL,
  entrega_id                         UUID NOT NULL,
  acto                               VARCHAR(20) NOT NULL,
  consumida_en                       TIMESTAMPTZ NOT NULL,
  vence_en                           TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_evidencia_step_up_entrega PRIMARY KEY (id),
  CONSTRAINT ck_evidencia_step_up_entrega_acto CHECK (acto IN ('AUTORIZAR_ENTREGA', 'EMITIR_DESEMBOLSO', 'ANULAR_DESEMBOLSO'))
);

-- Evolucion: CHECK ampliado (ver CK_AMPLIADOS en modelo.py).
ALTER TABLE entregas.evidencia_step_up_entrega DROP CONSTRAINT IF EXISTS ck_evidencia_step_up_entrega_acto;
ALTER TABLE entregas.evidencia_step_up_entrega ADD CONSTRAINT ck_evidencia_step_up_entrega_acto CHECK (acto IN ('AUTORIZAR_ENTREGA', 'EMITIR_DESEMBOLSO', 'ANULAR_DESEMBOLSO'));

COMMENT ON TABLE entregas.evidencia_step_up_entrega IS 'Módulo 04 — Entregas de Fondo. [append-only] La marca de que una evidencia de segundo factor (el jti del JWT de step-up que emite identidad, propósito ADMIN) ya se usó para autorizar una entrega o para emitir su orden de desembolso.';
COMMENT ON COLUMN entregas.evidencia_step_up_entrega.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN entregas.evidencia_step_up_entrega.jti IS 'UQ, la evidencia step-up de un acto de entregas se usa una sola vez';
COMMENT ON COLUMN entregas.evidencia_step_up_entrega.usuario_id IS 'FK, IDX';
COMMENT ON COLUMN entregas.evidencia_step_up_entrega.entrega_id IS 'FK, IDX';
COMMENT ON COLUMN entregas.evidencia_step_up_entrega.acto IS 'CK: AUTORIZAR_ENTREGA|EMITIR_DESEMBOLSO|ANULAR_DESEMBOLSO';
