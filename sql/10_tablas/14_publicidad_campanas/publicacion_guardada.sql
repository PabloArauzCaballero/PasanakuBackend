-- publicacion_guardada · módulo 14 — Publicidad y Campañas
-- clase de dominio: PublicacionGuardada
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.publicacion_guardada (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  usuario_id                         UUID NOT NULL,
  publicacion_comercial_id           UUID NOT NULL,
  guardada_en                        TIMESTAMPTZ NOT NULL,
  quitada_en                         TIMESTAMPTZ,
  CONSTRAINT pk_publicacion_guardada PRIMARY KEY (id)
);

COMMENT ON TABLE publicidad.publicacion_guardada IS 'Módulo 14 — Publicidad y Campañas. una publicación que una persona marcó para ver después.

Para qué sirve: la lista «Guardados» de la tienda.';
COMMENT ON COLUMN publicidad.publicacion_guardada.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.publicacion_guardada.usuario_id IS 'quien la guardó.';
COMMENT ON COLUMN publicidad.publicacion_guardada.publicacion_comercial_id IS 'lo que guardó; una vez por persona (R-PUB-19).';
COMMENT ON COLUMN publicidad.publicacion_guardada.guardada_en IS 'cuándo.';
COMMENT ON COLUMN publicidad.publicacion_guardada.quitada_en IS 'cuándo la quitó; vacía mientras está guardada. Guardarla de nuevo la revive.';
