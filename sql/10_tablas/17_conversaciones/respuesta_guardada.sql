-- respuesta_guardada · módulo 17 — Conversaciones del marketplace
-- clase de dominio: RespuestaGuardada
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS conversaciones.respuesta_guardada (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  titulo                             VARCHAR(80) NOT NULL,
  texto                              VARCHAR(4000) NOT NULL,
  categoria                          VARCHAR(20),
  activa                             BOOLEAN DEFAULT FALSE NOT NULL,
  version                            BIGINT NOT NULL,
  creada_por                         UUID NOT NULL,
  actualizada_por                    UUID NOT NULL,
  creada_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  actualizada_en                     TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_respuesta_guardada PRIMARY KEY (id),
  CONSTRAINT ck_respuesta_guardada_categoria CHECK (categoria IN ('ACCESO', 'BILLETERA', 'CUENTA', 'GRUPO', 'OTRO', 'PAGOS', 'SEGURIDAD', 'TIENDA')),
  CONSTRAINT ck_respuesta_guardada_version CHECK (version >= 1)
);

COMMENT ON TABLE conversaciones.respuesta_guardada IS 'Módulo 17 — Conversaciones del marketplace. Un texto que el equipo de soporte reutiliza, con un título para encontrarlo.';
COMMENT ON COLUMN conversaciones.respuesta_guardada.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN conversaciones.respuesta_guardada.categoria IS 'CK, NULL';
COMMENT ON COLUMN conversaciones.respuesta_guardada.version IS 'CK: >= 1';
COMMENT ON COLUMN conversaciones.respuesta_guardada.creada_por IS 'FK';
COMMENT ON COLUMN conversaciones.respuesta_guardada.actualizada_por IS 'FK';
