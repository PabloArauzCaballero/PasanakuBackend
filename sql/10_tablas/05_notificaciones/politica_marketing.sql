-- politica_marketing · módulo 05 — Notificaciones y Comunicaciones
-- clase de dominio: PoliticaMarketing
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS notificaciones.politica_marketing (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  descanso_desde                     TIME NOT NULL,
  descanso_hasta                     TIME NOT NULL,
  maximo_envios                      SMALLINT NOT NULL,
  ventana_dias                       SMALLINT NOT NULL,
  provisoria                         BOOLEAN DEFAULT FALSE NOT NULL,
  definida_por                       UUID,
  aprobada_por                       UUID,
  propuesta_id                       UUID,
  vigente_desde                      TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_politica_marketing PRIMARY KEY (id),
  CONSTRAINT ck_politica_marketing_maximo_envios CHECK (maximo_envios > 0),
  CONSTRAINT ck_politica_marketing_ventana_dias CHECK (ventana_dias > 0)
);

COMMENT ON TABLE notificaciones.politica_marketing IS 'Módulo 05 — Notificaciones y Comunicaciones. [append-only] El horario de descanso y cuántos avisos comerciales puede recibir una persona en un período.';
COMMENT ON COLUMN notificaciones.politica_marketing.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN notificaciones.politica_marketing.maximo_envios IS 'CK: > 0';
COMMENT ON COLUMN notificaciones.politica_marketing.ventana_dias IS 'CK: > 0';
COMMENT ON COLUMN notificaciones.politica_marketing.definida_por IS 'FK, NULL, M1';
COMMENT ON COLUMN notificaciones.politica_marketing.aprobada_por IS 'FK, NULL, M1';
COMMENT ON COLUMN notificaciones.politica_marketing.propuesta_id IS 'FK, NULL, UQ';
COMMENT ON COLUMN notificaciones.politica_marketing.vigente_desde IS 'Desde cuándo rige esta versión de la fila: las condiciones se versionan, no se pisan.';
