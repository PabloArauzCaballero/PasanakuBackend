-- apertura_diaria · módulo 14 — Publicidad y Campañas
-- clase de dominio: AperturaDiaria
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.apertura_diaria (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  recurso_tipo                       VARCHAR(8) NOT NULL,
  recurso_id                         UUID NOT NULL,
  dia                                DATE NOT NULL,
  tipo                               VARCHAR(8) NOT NULL,
  robot                              BOOLEAN DEFAULT FALSE NOT NULL,
  total                              BIGINT NOT NULL,
  CONSTRAINT pk_apertura_diaria PRIMARY KEY (id),
  CONSTRAINT ck_apertura_diaria_recurso_tipo CHECK (recurso_tipo IN ('ENLACE', 'PAGINA')),
  CONSTRAINT ck_apertura_diaria_tipo CHECK (tipo IN ('CLIC', 'ESCANEO', 'VISTA')),
  CONSTRAINT ck_apertura_diaria_total CHECK (total >= 0)
);

COMMENT ON TABLE publicidad.apertura_diaria IS 'Módulo 14 — Publicidad y Campañas. cuántas veces por día se abrió un enlace o una página. Solo un total.

Para qué sirve: saber si un cartel o una publicación se usa.';
COMMENT ON COLUMN publicidad.apertura_diaria.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.apertura_diaria.recurso_tipo IS 'ENLACE o PAGINA.';
COMMENT ON COLUMN publicidad.apertura_diaria.recurso_id IS 'cuál.';
COMMENT ON COLUMN publicidad.apertura_diaria.dia IS 'el día en hora de Bolivia.';
COMMENT ON COLUMN publicidad.apertura_diaria.tipo IS 'CLIC en un enlace, ESCANEO de un QR o VISTA de una página.';
COMMENT ON COLUMN publicidad.apertura_diaria.robot IS 'si parecía un programa (vista previa de un chat, buscador) y no una persona.';
COMMENT ON COLUMN publicidad.apertura_diaria.total IS 'cuántas aperturas.';
