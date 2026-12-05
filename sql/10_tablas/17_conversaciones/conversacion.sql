-- conversacion · módulo 17 — Conversaciones del marketplace
-- clase de dominio: Conversacion
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS conversaciones.conversacion (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  cliente_id                         UUID NOT NULL,
  socio_comercial_id                 UUID NOT NULL,
  publicacion_origen_id              UUID,
  nombre_socio                       VARCHAR(150) NOT NULL,
  estado                             VARCHAR(15) NOT NULL,
  carpeta_chat_id                    UUID,
  bloqueada_por_cliente_en           TIMESTAMPTZ,
  bloqueada_por_socio_en             TIMESTAMPTZ,
  ultima_secuencia                   BIGINT NOT NULL,
  ultima_version                     BIGINT NOT NULL,
  ultimo_mensaje_en                  TIMESTAMPTZ,
  creada_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_conversacion PRIMARY KEY (id),
  CONSTRAINT ck_conversacion_estado CHECK (estado IN ('ACTIVA', 'CERRADA')),
  CONSTRAINT ck_conversacion_ultima_secuencia CHECK (ultima_secuencia >= 0),
  CONSTRAINT ck_conversacion_ultima_version CHECK (ultima_version >= 0)
);

COMMENT ON TABLE conversaciones.conversacion IS 'Módulo 17 — Conversaciones del marketplace. El hilo único entre un cliente y un socio comercial. Hay a lo sumo uno por par (cliente, socio).';
COMMENT ON COLUMN conversaciones.conversacion.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN conversaciones.conversacion.cliente_id IS 'FK, IDX';
COMMENT ON COLUMN conversaciones.conversacion.socio_comercial_id IS 'IDX, M14, UQ+cliente_id';
COMMENT ON COLUMN conversaciones.conversacion.publicacion_origen_id IS 'NULL, M14';
COMMENT ON COLUMN conversaciones.conversacion.estado IS 'CK, IDX';
COMMENT ON COLUMN conversaciones.conversacion.carpeta_chat_id IS 'FK, NULL, IDX';
COMMENT ON COLUMN conversaciones.conversacion.bloqueada_por_cliente_en IS 'NULL';
COMMENT ON COLUMN conversaciones.conversacion.bloqueada_por_socio_en IS 'NULL';
COMMENT ON COLUMN conversaciones.conversacion.ultima_secuencia IS 'CK: >= 0';
COMMENT ON COLUMN conversaciones.conversacion.ultima_version IS 'CK: >= 0';
COMMENT ON COLUMN conversaciones.conversacion.ultimo_mensaje_en IS 'NULL, IDX';
