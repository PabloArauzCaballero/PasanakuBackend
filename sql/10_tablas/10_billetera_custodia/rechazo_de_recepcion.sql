-- rechazo_de_recepcion · módulo 10 — Billetera, Custodia y Dinero Electrónico
-- clase de dominio: RechazoDeRecepcion
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS nucleo_financiero.rechazo_de_recepcion (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  usuario_id                         UUID NOT NULL,
  cuenta_destino_id                  UUID NOT NULL,
  huella                             CHAR(64) NOT NULL,
  ocurrido_en                        TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_rechazo_de_recepcion PRIMARY KEY (id)
);

COMMENT ON TABLE nucleo_financiero.rechazo_de_recepcion IS 'Módulo 10 — Billetera, Custodia y Dinero Electrónico. [append-only] La marca de que a una persona se le rechazó mandarle plata a una billetera.';
COMMENT ON COLUMN nucleo_financiero.rechazo_de_recepcion.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN nucleo_financiero.rechazo_de_recepcion.usuario_id IS 'FK, IDX';
COMMENT ON COLUMN nucleo_financiero.rechazo_de_recepcion.cuenta_destino_id IS 'IDX';
