-- acuerdo · módulo 02 — Grupos, Cupos, Turnos y Gobernanza
-- clase de dominio: Acuerdo
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS grupos.acuerdo (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  grupo_id                           UUID NOT NULL,
  tipo                               VARCHAR(30) NOT NULL,
  descripcion                        VARCHAR(400) NOT NULL,
  propuesto_por                      UUID NOT NULL,
  quorum_requerido                   NUMERIC(4,3) NOT NULL,
  votos_a_favor                      SMALLINT NOT NULL,
  votos_en_contra                    SMALLINT NOT NULL,
  abstenciones                       SMALLINT NOT NULL,
  estado                             VARCHAR(15) NOT NULL,
  referencia_afectada_id             UUID,
  entrante_participante_id           UUID,
  abierto_en                         TIMESTAMPTZ DEFAULT now() NOT NULL,
  cierra_en                          TIMESTAMPTZ NOT NULL,
  resuelto_en                        TIMESTAMPTZ,
  ejecutado_en                       TIMESTAMPTZ,
  CONSTRAINT pk_acuerdo PRIMARY KEY (id),
  CONSTRAINT ck_acuerdo_tipo CHECK (tipo IN ('ADMISION_REEMPLAZO', 'DISOLUCION_ANTICIPADA')),
  CONSTRAINT ck_acuerdo_estado CHECK (estado IN ('ABIERTO', 'APROBADO', 'CANCELADO', 'EJECUTADO', 'EXPIRADO', 'RECHAZADO'))
);

-- Evolucion: CHECK ESTRECHADO (ver CK_ESTRECHADOS en modelo.py). El ADD revalida
-- las filas existentes: falla si queda alguna con un valor retirado, sin tocar el CHECK viejo.
ALTER TABLE grupos.acuerdo DROP CONSTRAINT IF EXISTS ck_acuerdo_tipo,
  ADD CONSTRAINT ck_acuerdo_tipo CHECK (tipo IN ('ADMISION_REEMPLAZO', 'DISOLUCION_ANTICIPADA'));

-- Evolucion: CHECK ampliado (ver CK_AMPLIADOS en modelo.py).
ALTER TABLE grupos.acuerdo DROP CONSTRAINT IF EXISTS ck_acuerdo_estado;
ALTER TABLE grupos.acuerdo ADD CONSTRAINT ck_acuerdo_estado CHECK (estado IN ('ABIERTO', 'APROBADO', 'CANCELADO', 'EJECUTADO', 'EXPIRADO', 'RECHAZADO'));

COMMENT ON TABLE grupos.acuerdo IS 'Módulo 02 — Grupos, Cupos, Turnos y Gobernanza. Una decisión colectiva sometida a votación. El grupo vota solo dos cosas: el reemplazo de un participante por una persona invitada (el entrante toma el cupo con su turno y sus obligaciones) y la disolución anticipada del grupo.';
COMMENT ON COLUMN grupos.acuerdo.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN grupos.acuerdo.grupo_id IS 'FK, IDX';
COMMENT ON COLUMN grupos.acuerdo.tipo IS 'CK';
COMMENT ON COLUMN grupos.acuerdo.propuesto_por IS 'FK';
COMMENT ON COLUMN grupos.acuerdo.estado IS 'CK';
COMMENT ON COLUMN grupos.acuerdo.referencia_afectada_id IS 'NULL, polimorfica';
COMMENT ON COLUMN grupos.acuerdo.resuelto_en IS 'NULL';
COMMENT ON COLUMN grupos.acuerdo.ejecutado_en IS 'NULL';
