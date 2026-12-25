-- lista_restrictiva_externa · módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero
-- clase de dominio: ListaRestrictivaExterna
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS cumplimiento.lista_restrictiva_externa (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  nombre_lista                       VARCHAR(30) NOT NULL,
  version                            VARCHAR(20) NOT NULL,
  fecha_actualizacion                DATE NOT NULL,
  registros                          INTEGER NOT NULL,
  CONSTRAINT pk_lista_restrictiva_externa PRIMARY KEY (id)
);

COMMENT ON TABLE cumplimiento.lista_restrictiva_externa IS 'Módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero. Las listas de personas restringidas (PEP, OFAC, ONU, locales) y las coincidencias detectadas contra usuarios.';
COMMENT ON COLUMN cumplimiento.lista_restrictiva_externa.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN cumplimiento.lista_restrictiva_externa.nombre_lista IS 'UQ+version';
