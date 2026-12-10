-- pago_automatico · módulo 03 — Aportes, Pagos QR y Conciliación
-- clase de dominio: PagoAutomatico
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS aportes.pago_automatico (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  participante_id                    UUID NOT NULL,
  usuario_id                         UUID NOT NULL,
  activo                             BOOLEAN DEFAULT FALSE NOT NULL,
  activado_en                        TIMESTAMPTZ,
  actualizado_en                     TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_pago_automatico PRIMARY KEY (id)
);

COMMENT ON TABLE aportes.pago_automatico IS 'Módulo 03 — Aportes, Pagos QR y Conciliación. La preferencia de una persona, por participación, de que su cuota se pague sola con el saldo de su billetera el día en que vence.';
COMMENT ON COLUMN aportes.pago_automatico.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN aportes.pago_automatico.participante_id IS 'UQ';
COMMENT ON COLUMN aportes.pago_automatico.usuario_id IS 'IDX';
COMMENT ON COLUMN aportes.pago_automatico.activado_en IS 'NULL';
