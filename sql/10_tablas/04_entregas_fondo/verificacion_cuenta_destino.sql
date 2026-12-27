-- verificacion_cuenta_destino · módulo 04 — Entregas de Fondo
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS entregas.verificacion_cuenta_destino (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  cuenta_destino_id                  UUID NOT NULL,
  verificada_por                     UUID NOT NULL,
  revisa_a_id                        UUID,
  decision                           VARCHAR(10) NOT NULL,
  motivo                             VARCHAR(300) NOT NULL,
  jti                                UUID NOT NULL,
  clave_idempotencia                 VARCHAR(80) NOT NULL,
  decidida_en                        TIMESTAMPTZ NOT NULL,
  bloqueada_hasta                    TIMESTAMPTZ,
  entidad_decidida                   VARCHAR(60),
  tipo_decidido                      VARCHAR(15),
  moneda_decidida                    CHAR(3),
  CONSTRAINT pk_verificacion_cuenta_destino PRIMARY KEY (id),
  CONSTRAINT ck_verificacion_cuenta_destino_decision CHECK (decision IN ('VERIFICADA', 'RECHAZADA'))
);

COMMENT ON TABLE entregas.verificacion_cuenta_destino IS 'Módulo 04 — Entregas de Fondo. [append-only] La decisión de un operador de backoffice sobre la titularidad de una cuenta destino (VERIFICADA o RECHAZADA), con su motivo, la evidencia step-up que la confirmó y la Idempotency-Key del pedido.';
COMMENT ON COLUMN entregas.verificacion_cuenta_destino.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN entregas.verificacion_cuenta_destino.cuenta_destino_id IS 'FK, IDX';
COMMENT ON COLUMN entregas.verificacion_cuenta_destino.verificada_por IS 'FK, IDX';
COMMENT ON COLUMN entregas.verificacion_cuenta_destino.decision IS 'CK: VERIFICADA|RECHAZADA';
COMMENT ON COLUMN entregas.verificacion_cuenta_destino.jti IS 'UQ, la evidencia step-up de la verificacion se usa una sola vez';
COMMENT ON COLUMN entregas.verificacion_cuenta_destino.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
COMMENT ON COLUMN entregas.verificacion_cuenta_destino.bloqueada_hasta IS 'NULL';
