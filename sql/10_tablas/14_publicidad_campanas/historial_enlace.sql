-- historial_enlace · módulo 14 — Publicidad y Campañas
-- clase de dominio: HistorialEnlace
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.historial_enlace (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  enlace_corto_id                    UUID NOT NULL,
  accion                             VARCHAR(20) NOT NULL,
  antes                              VARCHAR(2048),
  despues                            VARCHAR(2048),
  motivo                             VARCHAR(300),
  hecho_por                          UUID NOT NULL,
  hecho_en                           TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_historial_enlace PRIMARY KEY (id),
  CONSTRAINT ck_historial_enlace_accion CHECK (accion IN ('CREADO', 'DATOS_EDITADOS', 'DESTINO_PROPUESTO', 'DESTINO_PUBLICADO', 'DESTINO_RECHAZADO', 'PAUSADO', 'REANUDADO'))
);

COMMENT ON TABLE publicidad.historial_enlace IS 'Módulo 14 — Publicidad y Campañas. [append-only] una fila por cada cambio de un enlace. No se edita ni se borra.

Para qué sirve: responder quién cambió qué y cuándo.';
COMMENT ON COLUMN publicidad.historial_enlace.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.historial_enlace.enlace_corto_id IS 'el enlace que cambió.';
COMMENT ON COLUMN publicidad.historial_enlace.accion IS 'qué se hizo (CREADO, DATOS_EDITADOS, DESTINO_PROPUESTO, DESTINO_PUBLICADO, DESTINO_RECHAZADO, PAUSADO, REANUDADO).';
COMMENT ON COLUMN publicidad.historial_enlace.antes IS 'el valor anterior, si lo había.';
COMMENT ON COLUMN publicidad.historial_enlace.despues IS 'el valor nuevo.';
COMMENT ON COLUMN publicidad.historial_enlace.motivo IS 'lo que escribió quien hizo el cambio.';
COMMENT ON COLUMN publicidad.historial_enlace.hecho_por IS 'quién lo hizo.';
COMMENT ON COLUMN publicidad.historial_enlace.hecho_en IS 'cuándo.';
