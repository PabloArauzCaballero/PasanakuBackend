-- boleto_tiempo_real · módulo 17 — Conversaciones del marketplace
-- clase de dominio: BoletoTiempoReal
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS conversaciones.boleto_tiempo_real (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  usuario_id                         UUID NOT NULL,
  sesion_id                          UUID NOT NULL,
  hash_boleto                        CHAR(64) NOT NULL,
  emitido_en                         TIMESTAMPTZ DEFAULT now() NOT NULL,
  vence_en                           TIMESTAMPTZ NOT NULL,
  consumido_en                       TIMESTAMPTZ,
  ambito                             VARCHAR(20),
  CONSTRAINT pk_boleto_tiempo_real PRIMARY KEY (id),
  CONSTRAINT ck_boleto_tiempo_real_ambito CHECK (ambito IN ('CHAT', 'SOPORTE_OPERADOR', 'SOPORTE_PERSONA'))
);

COMMENT ON TABLE conversaciones.boleto_tiempo_real IS 'Módulo 17 — Conversaciones del marketplace. Un boleto de un solo uso y 60 segundos para autenticar la conexión WebSocket.';
COMMENT ON COLUMN conversaciones.boleto_tiempo_real.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN conversaciones.boleto_tiempo_real.usuario_id IS 'FK, IDX';
COMMENT ON COLUMN conversaciones.boleto_tiempo_real.sesion_id IS 'M1';
COMMENT ON COLUMN conversaciones.boleto_tiempo_real.hash_boleto IS 'UQ';
COMMENT ON COLUMN conversaciones.boleto_tiempo_real.vence_en IS 'IDX';
COMMENT ON COLUMN conversaciones.boleto_tiempo_real.consumido_en IS 'NULL';
