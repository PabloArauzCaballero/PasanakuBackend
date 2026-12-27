-- version_pagina_enlaces · módulo 14 — Publicidad y Campañas
-- clase de dominio: VersionPaginaEnlaces
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.version_pagina_enlaces (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  pagina_enlaces_id                  UUID NOT NULL,
  numero                             INTEGER NOT NULL,
  contenido                          JSONB NOT NULL,
  estado                             VARCHAR(12) NOT NULL,
  via                                VARCHAR(16) NOT NULL,
  restaurada_de                      INTEGER,
  propuesta_por                      UUID NOT NULL,
  propuesta_en                       TIMESTAMPTZ NOT NULL,
  resuelta_por                       UUID,
  resuelta_en                        TIMESTAMPTZ,
  motivo_decision                    VARCHAR(300),
  CONSTRAINT pk_version_pagina_enlaces PRIMARY KEY (id),
  CONSTRAINT ck_version_pagina_enlaces_numero CHECK (numero >= 1),
  CONSTRAINT ck_version_pagina_enlaces_estado CHECK (estado IN ('PENDIENTE', 'PUBLICADA', 'RECHAZADA', 'REEMPLAZADA')),
  CONSTRAINT ck_version_pagina_enlaces_via CHECK (via IN ('LISTA_PERMITIDA', 'OTRA_PERSONA'))
);

COMMENT ON TABLE publicidad.version_pagina_enlaces IS 'Módulo 14 — Publicidad y Campañas. una foto de la página en el momento en que se pidió publicarla.

Para qué sirve: saber qué vio el público y volver atrás.';
COMMENT ON COLUMN publicidad.version_pagina_enlaces.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.version_pagina_enlaces.pagina_enlaces_id IS 'la página.';
COMMENT ON COLUMN publicidad.version_pagina_enlaces.numero IS 'el orden de la versión dentro de la página.';
COMMENT ON COLUMN publicidad.version_pagina_enlaces.contenido IS 'los bloques publicados. No se edita.';
COMMENT ON COLUMN publicidad.version_pagina_enlaces.estado IS 'PENDIENTE, PUBLICADA, RECHAZADA o REEMPLAZADA.';
COMMENT ON COLUMN publicidad.version_pagina_enlaces.via IS 'LISTA_PERMITIDA si todos los destinos estaban autorizados, OTRA_PERSONA si hubo que pedir aprobación.';
COMMENT ON COLUMN publicidad.version_pagina_enlaces.restaurada_de IS 'el número de la versión que se volvió a publicar; vacío en las nuevas.';
COMMENT ON COLUMN publicidad.version_pagina_enlaces.propuesta_por IS 'quién pidió publicarla.';
COMMENT ON COLUMN publicidad.version_pagina_enlaces.propuesta_en IS 'cuándo.';
COMMENT ON COLUMN publicidad.version_pagina_enlaces.resuelta_por IS 'quién la aprobó o rechazó; nunca quien la pidió.';
COMMENT ON COLUMN publicidad.version_pagina_enlaces.resuelta_en IS 'cuándo.';
COMMENT ON COLUMN publicidad.version_pagina_enlaces.motivo_decision IS 'por qué se rechazó.';
