-- cierre_aviso_incidente · módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero
-- clase de dominio: CierreAvisoIncidente
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS cumplimiento.cierre_aviso_incidente (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  incidente_seguridad_id             UUID NOT NULL,
  estado                             VARCHAR(10) NOT NULL,
  declarados                         INTEGER NOT NULL,
  afectados                          INTEGER NOT NULL,
  avisados                           INTEGER NOT NULL,
  sin_avisar                         INTEGER NOT NULL,
  motivo                             VARCHAR(500) NOT NULL,
  pedido_por                         UUID NOT NULL,
  pedido_en                          TIMESTAMPTZ NOT NULL,
  resuelto_por                       UUID,
  resuelto_en                        TIMESTAMPTZ,
  CONSTRAINT pk_cierre_aviso_incidente PRIMARY KEY (id),
  CONSTRAINT ck_cierre_aviso_incidente_estado CHECK (estado IN ('CONFIRMADO', 'DESCARTADO', 'PEDIDO', 'SIN_EFECTO'))
);

COMMENT ON TABLE cumplimiento.cierre_aviso_incidente IS 'Módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero. El pedido de dar por terminado el aviso de un incidente cuando los números no cierran solos: a alguien no se le pudo avisar, o se declararon más o menos afectados de los que hay en las listas.';
COMMENT ON COLUMN cumplimiento.cierre_aviso_incidente.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN cumplimiento.cierre_aviso_incidente.incidente_seguridad_id IS 'FK, IDX';
COMMENT ON COLUMN cumplimiento.cierre_aviso_incidente.estado IS 'CK';
COMMENT ON COLUMN cumplimiento.cierre_aviso_incidente.pedido_por IS 'FK, M1';
COMMENT ON COLUMN cumplimiento.cierre_aviso_incidente.resuelto_por IS 'FK, NULL, M1';
COMMENT ON COLUMN cumplimiento.cierre_aviso_incidente.resuelto_en IS 'NULL';
