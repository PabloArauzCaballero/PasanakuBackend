-- evidencia_step_up_mensajeria · módulo 05 — Notificaciones y Comunicaciones
-- clase de dominio: EvidenciaStepUpMensajeria
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS notificaciones.evidencia_step_up_mensajeria (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  jti                                UUID NOT NULL,
  operador_id                        UUID NOT NULL,
  cambio_id                          UUID NOT NULL,
  acto                               VARCHAR(10) NOT NULL,
  consumida_en                       TIMESTAMPTZ NOT NULL,
  vence_en                           TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_evidencia_step_up_mensajeria PRIMARY KEY (id),
  CONSTRAINT ck_evidencia_step_up_mensajeria_acto CHECK (acto IN ('PROPONER', 'APROBAR'))
);

COMMENT ON TABLE notificaciones.evidencia_step_up_mensajeria IS 'Módulo 05 — Notificaciones y Comunicaciones. [append-only] La marca de que una evidencia de segundo factor (el jti del JWT de step-up que emite identidad) ya se usó para proponer o para aprobar un cambio de proveedor.';
COMMENT ON COLUMN notificaciones.evidencia_step_up_mensajeria.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN notificaciones.evidencia_step_up_mensajeria.jti IS 'UQ, la evidencia step-up de un cambio de proveedor se usa una sola vez';
COMMENT ON COLUMN notificaciones.evidencia_step_up_mensajeria.operador_id IS 'IDX';
COMMENT ON COLUMN notificaciones.evidencia_step_up_mensajeria.cambio_id IS 'FK, IDX';
COMMENT ON COLUMN notificaciones.evidencia_step_up_mensajeria.acto IS 'CK: PROPONER|APROBAR';
