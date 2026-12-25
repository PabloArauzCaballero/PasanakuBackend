-- preferencia_pago_automatico · módulo 03 — Aportes, Pagos QR y Conciliación
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS aportes.preferencia_pago_automatico (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  participante_id                    UUID NOT NULL,
  activo                             BOOLEAN DEFAULT FALSE NOT NULL,
  actualizado_en                     TIMESTAMPTZ NOT NULL,
  encendido_por                      UUID,
  CONSTRAINT pk_preferencia_pago_automatico PRIMARY KEY (id)
);

COMMENT ON TABLE aportes.preferencia_pago_automatico IS 'Módulo 03 — Aportes, Pagos QR y Conciliación. La elección de una persona, en un grupo, de que su cuota se pague sola con el saldo de su billetera. Una fila por participante (UNIQUE), con el interruptor activo.';
COMMENT ON COLUMN aportes.preferencia_pago_automatico.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN aportes.preferencia_pago_automatico.participante_id IS 'FK, UQ';
