-- campana_push · módulo 05 — Notificaciones y Comunicaciones
-- clase de dominio: CampanaPush
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS notificaciones.campana_push (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  nombre                             VARCHAR(80) NOT NULL,
  titulo                             VARCHAR(50) NOT NULL,
  cuerpo                             VARCHAR(150) NOT NULL,
  ruta                               VARCHAR(120) NOT NULL,
  publico                            VARCHAR(20) NOT NULL,
  objetivo                           VARCHAR(20) NOT NULL,
  estado                             VARCHAR(15) NOT NULL,
  programada_para                    TIMESTAMPTZ,
  creada_por                         UUID NOT NULL,
  creada_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  edicion                            INTEGER NOT NULL,
  revisada_por                       UUID,
  revisada_en                        TIMESTAMPTZ,
  motivo_rechazo                     VARCHAR(300),
  preparada_en                       TIMESTAMPTZ,
  finalizada_en                      TIMESTAMPTZ,
  clave_idempotencia                 UUID NOT NULL,
  CONSTRAINT pk_campana_push PRIMARY KEY (id),
  CONSTRAINT ck_campana_push_publico CHECK (publico IN ('ANDROID', 'IOS', 'TOCARON_ANTES', 'TODOS')),
  CONSTRAINT ck_campana_push_objetivo CHECK (objetivo IN ('INFORMAR', 'PAGAR_APORTE')),
  CONSTRAINT ck_campana_push_estado CHECK (estado IN ('APROBADA', 'BORRADOR', 'CANCELADA', 'ENVIADA', 'ENVIANDO', 'EN_REVISION', 'PAUSADA', 'RECHAZADA'))
);

COMMENT ON TABLE notificaciones.campana_push IS 'Módulo 05 — Notificaciones y Comunicaciones. Un aviso comercial que una persona de marketing escribe, otra aprueba y el sistema manda a un público.';
COMMENT ON COLUMN notificaciones.campana_push.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN notificaciones.campana_push.publico IS 'CK';
COMMENT ON COLUMN notificaciones.campana_push.objetivo IS 'CK';
COMMENT ON COLUMN notificaciones.campana_push.estado IS 'CK, IDX';
COMMENT ON COLUMN notificaciones.campana_push.programada_para IS 'NULL, IDX';
COMMENT ON COLUMN notificaciones.campana_push.creada_por IS 'FK, M1';
COMMENT ON COLUMN notificaciones.campana_push.creada_en IS 'IDX';
COMMENT ON COLUMN notificaciones.campana_push.revisada_por IS 'FK, NULL, M1';
COMMENT ON COLUMN notificaciones.campana_push.revisada_en IS 'NULL';
COMMENT ON COLUMN notificaciones.campana_push.motivo_rechazo IS 'NULL';
COMMENT ON COLUMN notificaciones.campana_push.preparada_en IS 'NULL';
COMMENT ON COLUMN notificaciones.campana_push.finalizada_en IS 'NULL';
COMMENT ON COLUMN notificaciones.campana_push.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
