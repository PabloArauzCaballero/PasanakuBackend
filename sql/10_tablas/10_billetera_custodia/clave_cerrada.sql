-- clave_cerrada · módulo 10 — Billetera, Custodia y Dinero Electrónico
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS nucleo_financiero.clave_cerrada (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  recurso                            VARCHAR(30) NOT NULL,
  alcance                            VARCHAR(80) NOT NULL,
  clave_idempotencia                 VARCHAR(100) NOT NULL,
  cerrada_por                        UUID NOT NULL,
  cerrada_en                         TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_clave_cerrada PRIMARY KEY (id),
  CONSTRAINT ck_clave_cerrada_recurso CHECK (recurso IN ('orden_retiro', 'transaccion_billetera'))
);

COMMENT ON TABLE nucleo_financiero.clave_cerrada IS 'Módulo 10 — Billetera, Custodia y Dinero Electrónico. [append-only] La constancia de que un pedido de retirar, transferir o pagar no se hizo y ya no se puede hacer.';
COMMENT ON COLUMN nucleo_financiero.clave_cerrada.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN nucleo_financiero.clave_cerrada.recurso IS 'CK';
COMMENT ON COLUMN nucleo_financiero.clave_cerrada.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
COMMENT ON COLUMN nucleo_financiero.clave_cerrada.cerrada_por IS 'polimorfica';
