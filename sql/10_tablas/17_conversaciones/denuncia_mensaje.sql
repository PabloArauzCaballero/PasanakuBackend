-- denuncia_mensaje · módulo 17 — Conversaciones del marketplace
-- clase de dominio: DenunciaMensaje
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS conversaciones.denuncia_mensaje (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  mensaje_chat_id                    UUID NOT NULL,
  denunciada_por                     UUID NOT NULL,
  motivo                             VARCHAR(20) NOT NULL,
  detalle                            VARCHAR(500),
  estado                             VARCHAR(15) NOT NULL,
  resuelta_por                       UUID,
  resuelta_en                        TIMESTAMPTZ,
  creada_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_denuncia_mensaje PRIMARY KEY (id),
  CONSTRAINT ck_denuncia_mensaje_motivo CHECK (motivo IN ('ACOSO', 'CONTENIDO_SEXUAL', 'DATOS_PERSONALES', 'FRAUDE', 'OTRO', 'SPAM')),
  CONSTRAINT ck_denuncia_mensaje_estado CHECK (estado IN ('ABIERTA', 'IMPROCEDENTE', 'PROCEDENTE'))
);

COMMENT ON TABLE conversaciones.denuncia_mensaje IS 'Módulo 17 — Conversaciones del marketplace. La denuncia de un mensaje por quien lo recibió, con su motivo y su resolución por un moderador.';
COMMENT ON COLUMN conversaciones.denuncia_mensaje.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN conversaciones.denuncia_mensaje.mensaje_chat_id IS 'FK, IDX';
COMMENT ON COLUMN conversaciones.denuncia_mensaje.denunciada_por IS 'FK, UQ+mensaje_chat_id';
COMMENT ON COLUMN conversaciones.denuncia_mensaje.motivo IS 'CK';
COMMENT ON COLUMN conversaciones.denuncia_mensaje.detalle IS 'NULL';
COMMENT ON COLUMN conversaciones.denuncia_mensaje.estado IS 'CK, IDX';
COMMENT ON COLUMN conversaciones.denuncia_mensaje.resuelta_por IS 'FK, NULL';
COMMENT ON COLUMN conversaciones.denuncia_mensaje.resuelta_en IS 'NULL';
