-- propuesta_politica_marketing · módulo 05 — Notificaciones y Comunicaciones
-- clase de dominio: PropuestaPoliticaMarketing
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS notificaciones.propuesta_politica_marketing (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  descanso_desde                     TIME NOT NULL,
  descanso_hasta                     TIME NOT NULL,
  maximo_envios                      SMALLINT NOT NULL,
  ventana_dias                       SMALLINT NOT NULL,
  estado                             VARCHAR(12) NOT NULL,
  propuesta_por                      UUID NOT NULL,
  propuesta_en                       TIMESTAMPTZ NOT NULL,
  revisada_por                       UUID,
  revisada_en                        TIMESTAMPTZ,
  clave_idempotencia                 UUID NOT NULL,
  CONSTRAINT pk_propuesta_politica_marketing PRIMARY KEY (id),
  CONSTRAINT ck_propuesta_politica_marketing_maximo_envios CHECK (maximo_envios > 0),
  CONSTRAINT ck_propuesta_politica_marketing_ventana_dias CHECK (ventana_dias > 0),
  CONSTRAINT ck_propuesta_politica_marketing_estado CHECK (estado IN ('APROBADA', 'PENDIENTE', 'RECHAZADA'))
);

COMMENT ON TABLE notificaciones.propuesta_politica_marketing IS 'Módulo 05 — Notificaciones y Comunicaciones. Un cambio de horario o de tope que una persona pidió y otra tiene que aprobar.';
COMMENT ON COLUMN notificaciones.propuesta_politica_marketing.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN notificaciones.propuesta_politica_marketing.maximo_envios IS 'CK: > 0';
COMMENT ON COLUMN notificaciones.propuesta_politica_marketing.ventana_dias IS 'CK: > 0';
COMMENT ON COLUMN notificaciones.propuesta_politica_marketing.estado IS 'CK, IDX';
COMMENT ON COLUMN notificaciones.propuesta_politica_marketing.propuesta_por IS 'FK, M1';
COMMENT ON COLUMN notificaciones.propuesta_politica_marketing.revisada_por IS 'FK, NULL, M1';
COMMENT ON COLUMN notificaciones.propuesta_politica_marketing.revisada_en IS 'NULL';
COMMENT ON COLUMN notificaciones.propuesta_politica_marketing.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
