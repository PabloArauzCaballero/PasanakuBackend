-- pagina_enlaces · módulo 14 — Publicidad y Campañas
-- clase de dominio: PaginaEnlaces
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.pagina_enlaces (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  codigo                             VARCHAR(16) NOT NULL,
  nombre                             VARCHAR(80) NOT NULL,
  borrador                           JSONB NOT NULL,
  version                            INTEGER DEFAULT 0 NOT NULL,
  version_publicada_id               UUID,
  creado_por                         UUID NOT NULL,
  creado_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  actualizado_en                     TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_pagina_enlaces PRIMARY KEY (id),
  CONSTRAINT ck_pagina_enlaces_version CHECK (version >= 1)
);

COMMENT ON TABLE publicidad.pagina_enlaces IS 'Módulo 14 — Publicidad y Campañas. una página pública armada con bloques (título, texto y enlace).

Para qué sirve: juntar varios enlaces en una sola dirección que alguien que no programa puede armar.';
COMMENT ON COLUMN publicidad.pagina_enlaces.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.pagina_enlaces.codigo IS 'lo que va en la dirección. Al azar, no cambia nunca.';
COMMENT ON COLUMN publicidad.pagina_enlaces.nombre IS 'cómo lo reconoce quien la administra. No es público.';
COMMENT ON COLUMN publicidad.pagina_enlaces.borrador IS 'los bloques que se están editando. El público no lo ve.';
COMMENT ON COLUMN publicidad.pagina_enlaces.version IS 'sube con cada cambio; evita que dos personas se pisen.';
COMMENT ON COLUMN publicidad.pagina_enlaces.version_publicada_id IS 'la versión que ve el público. Vacío hasta publicar.';
COMMENT ON COLUMN publicidad.pagina_enlaces.creado_por IS 'quién la creó.';
COMMENT ON COLUMN publicidad.pagina_enlaces.creado_en IS 'cuándo se creó.';
COMMENT ON COLUMN publicidad.pagina_enlaces.actualizado_en IS 'cuándo cambió por última vez.';
