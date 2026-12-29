-- recorrido_de_lista · módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero
-- clase de dominio: RecorridoDeLista
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS cumplimiento.recorrido_de_lista (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  versiones_listas                   VARCHAR(200) NOT NULL,
  ultimo_usuario_id                  UUID,
  personas                           INTEGER NOT NULL,
  empezado_en                        TIMESTAMPTZ NOT NULL,
  terminado_en                       TIMESTAMPTZ,
  CONSTRAINT pk_recorrido_de_lista PRIMARY KEY (id),
  CONSTRAINT ck_recorrido_de_lista_personas CHECK (personas >= 0)
);

COMMENT ON TABLE cumplimiento.recorrido_de_lista IS 'Módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero. El avance de volver a cribar a todas las personas cuando cambia una versión de las listas.';
COMMENT ON COLUMN cumplimiento.recorrido_de_lista.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN cumplimiento.recorrido_de_lista.versiones_listas IS 'qué versiones se aplicaron; hay un recorrido por cada una.';
COMMENT ON COLUMN cumplimiento.recorrido_de_lista.ultimo_usuario_id IS 'hasta dónde llegó y a cuántas miró.';
COMMENT ON COLUMN cumplimiento.recorrido_de_lista.personas IS 'hasta dónde llegó y a cuántas miró.';
COMMENT ON COLUMN cumplimiento.recorrido_de_lista.empezado_en IS 'sin fin, está a medias.';
COMMENT ON COLUMN cumplimiento.recorrido_de_lista.terminado_en IS 'sin fin, está a medias.';
