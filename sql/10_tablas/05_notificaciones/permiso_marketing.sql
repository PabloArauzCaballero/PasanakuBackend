-- permiso_marketing · módulo 05 — Notificaciones y Comunicaciones
-- clase de dominio: PermisoMarketing
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS notificaciones.permiso_marketing (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  usuario_id                         UUID NOT NULL,
  canal                              VARCHAR(15) NOT NULL,
  otorgado                           BOOLEAN DEFAULT FALSE NOT NULL,
  version_texto                      VARCHAR(20) NOT NULL,
  ocurrido_en                        TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_permiso_marketing PRIMARY KEY (id),
  CONSTRAINT ck_permiso_marketing_canal CHECK (canal IN ('CORREO', 'IN_APP', 'LLAMADA_VOZ', 'PUSH', 'SMS', 'WHATSAPP'))
);

COMMENT ON TABLE notificaciones.permiso_marketing IS 'Módulo 05 — Notificaciones y Comunicaciones. La copia local del consentimiento de marketing vigente por canal. El dueño es identidad (consentimiento).';
COMMENT ON COLUMN notificaciones.permiso_marketing.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN notificaciones.permiso_marketing.usuario_id IS 'FK, UQ+canal, M1';
COMMENT ON COLUMN notificaciones.permiso_marketing.canal IS 'CK';
