-- destinatario_campana · módulo 05 — Notificaciones y Comunicaciones
-- clase de dominio: DestinatarioCampana
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS notificaciones.destinatario_campana (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  campana_id                         UUID NOT NULL,
  usuario_id                         UUID NOT NULL,
  estado                             VARCHAR(12) NOT NULL,
  motivo                             VARCHAR(40),
  intentos                           SMALLINT DEFAULT 0 NOT NULL,
  reservado_hasta                    TIMESTAMPTZ,
  contado_en                         TIMESTAMPTZ,
  aceptado_en                        TIMESTAMPTZ,
  tocado_en                          TIMESTAMPTZ,
  convertido_en                      TIMESTAMPTZ,
  CONSTRAINT pk_destinatario_campana PRIMARY KEY (id),
  CONSTRAINT ck_destinatario_campana_estado CHECK (estado IN ('ACEPTADO', 'FALLIDO', 'OMITIDO', 'PENDIENTE', 'RECLAMADO'))
);

COMMENT ON TABLE notificaciones.destinatario_campana IS 'Módulo 05 — Notificaciones y Comunicaciones. Una persona dentro de una campaña y lo que pasó con su envío.';
COMMENT ON COLUMN notificaciones.destinatario_campana.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN notificaciones.destinatario_campana.campana_id IS 'FK, IDX';
COMMENT ON COLUMN notificaciones.destinatario_campana.usuario_id IS 'FK, IDX, UQ+campana_id, M1';
COMMENT ON COLUMN notificaciones.destinatario_campana.estado IS 'CK, IDX';
COMMENT ON COLUMN notificaciones.destinatario_campana.motivo IS 'NULL';
COMMENT ON COLUMN notificaciones.destinatario_campana.reservado_hasta IS 'NULL';
COMMENT ON COLUMN notificaciones.destinatario_campana.contado_en IS 'NULL';
COMMENT ON COLUMN notificaciones.destinatario_campana.aceptado_en IS 'NULL';
COMMENT ON COLUMN notificaciones.destinatario_campana.tocado_en IS 'NULL';
COMMENT ON COLUMN notificaciones.destinatario_campana.convertido_en IS 'NULL';
