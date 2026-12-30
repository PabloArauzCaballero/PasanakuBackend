-- rendicion_de_gastos · módulo 13 — Contabilidad Financiera y ERP
-- clase de dominio: RendicionDeGastos
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS erp.rendicion_de_gastos (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  rendida_por                        UUID NOT NULL,
  motivo                             VARCHAR(300) NOT NULL,
  moneda                             CHAR(3) NOT NULL,
  registrada_en                      TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_rendicion_de_gastos PRIMARY KEY (id)
);

COMMENT ON TABLE erp.rendicion_de_gastos IS 'Módulo 13 — Contabilidad Financiera y ERP. [append-only] Gastos que una persona pagó por la empresa y presenta para que otra los revise.';
COMMENT ON COLUMN erp.rendicion_de_gastos.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN erp.rendicion_de_gastos.rendida_por IS 'FK, IDX';
COMMENT ON COLUMN erp.rendicion_de_gastos.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
