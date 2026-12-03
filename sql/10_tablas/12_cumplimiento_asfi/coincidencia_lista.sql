-- coincidencia_lista · módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero
-- clase de dominio: CoincidenciaLista
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS cumplimiento.coincidencia_lista (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  lista_id                           UUID NOT NULL,
  usuario_id                         UUID NOT NULL,
  revisada_por                       UUID,
  nombre_coincidente                 VARCHAR(150) NOT NULL,
  puntaje_similitud                  NUMERIC(5,4) NOT NULL,
  estado                             VARCHAR(20) NOT NULL,
  revisada_en                        TIMESTAMPTZ,
  CONSTRAINT pk_coincidencia_lista PRIMARY KEY (id),
  CONSTRAINT ck_coincidencia_lista_estado CHECK (estado IN ('CONFIRMADA', 'FALSO_POSITIVO', 'PENDIENTE'))
);

COMMENT ON TABLE cumplimiento.coincidencia_lista IS 'Módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero. Las listas de personas restringidas (PEP, OFAC, ONU, locales) y las coincidencias detectadas contra usuarios.';
COMMENT ON COLUMN cumplimiento.coincidencia_lista.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN cumplimiento.coincidencia_lista.lista_id IS 'FK, IDX';
COMMENT ON COLUMN cumplimiento.coincidencia_lista.usuario_id IS 'FK, IDX';
COMMENT ON COLUMN cumplimiento.coincidencia_lista.revisada_por IS 'FK, NULL';
COMMENT ON COLUMN cumplimiento.coincidencia_lista.estado IS 'CK, IDX';
COMMENT ON COLUMN cumplimiento.coincidencia_lista.revisada_en IS 'NULL';
