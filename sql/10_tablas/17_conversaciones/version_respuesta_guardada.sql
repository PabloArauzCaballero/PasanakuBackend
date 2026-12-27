-- version_respuesta_guardada · módulo 17 — Conversaciones del marketplace
-- clase de dominio: VersionRespuestaGuardada
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS conversaciones.version_respuesta_guardada (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  respuesta_guardada_id              UUID NOT NULL,
  version                            BIGINT NOT NULL,
  titulo                             VARCHAR(80) NOT NULL,
  texto                              VARCHAR(4000) NOT NULL,
  categoria                          VARCHAR(20),
  activa                             BOOLEAN DEFAULT FALSE NOT NULL,
  autor_id                           UUID NOT NULL,
  ocurrido_en                        TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_version_respuesta_guardada PRIMARY KEY (id),
  CONSTRAINT ck_version_respuesta_guardada_version CHECK (version >= 1),
  CONSTRAINT ck_version_respuesta_guardada_categoria CHECK (categoria IN ('ACCESO', 'BILLETERA', 'CUENTA', 'GRUPO', 'OTRO', 'PAGOS', 'SEGURIDAD', 'TIENDA'))
);

COMMENT ON TABLE conversaciones.version_respuesta_guardada IS 'Módulo 17 — Conversaciones del marketplace. [append-only] Cómo quedó una respuesta guardada después de cada cambio, y quién lo hizo.';
COMMENT ON COLUMN conversaciones.version_respuesta_guardada.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN conversaciones.version_respuesta_guardada.respuesta_guardada_id IS 'FK, UQ+version';
COMMENT ON COLUMN conversaciones.version_respuesta_guardada.version IS 'CK: >= 1';
COMMENT ON COLUMN conversaciones.version_respuesta_guardada.categoria IS 'CK, NULL';
COMMENT ON COLUMN conversaciones.version_respuesta_guardada.autor_id IS 'FK, IDX';
