-- paso_caso_contable · módulo 03 — Aportes, Pagos QR y Conciliación
-- clase de dominio: PasoCasoContable
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS nucleo_financiero.paso_caso_contable (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  caso_contable_id                   UUID NOT NULL,
  paso                               VARCHAR(10) NOT NULL,
  hecho_por                          UUID,
  nota                               VARCHAR(500),
  ocurrido_en                        TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_paso_caso_contable PRIMARY KEY (id),
  CONSTRAINT ck_paso_caso_contable_paso CHECK (paso IN ('ABIERTO', 'EXPLICADO', 'DEVUELTO', 'CERRADO'))
);

COMMENT ON TABLE nucleo_financiero.paso_caso_contable IS 'Módulo 03 — Aportes, Pagos QR y Conciliación. [append-only] La historia de un caso: cuándo se abrió, quién lo explicó, quién lo devolvió y quién lo cerró.';
COMMENT ON COLUMN nucleo_financiero.paso_caso_contable.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN nucleo_financiero.paso_caso_contable.caso_contable_id IS 'FK, IDX';
COMMENT ON COLUMN nucleo_financiero.paso_caso_contable.paso IS 'CK: ABIERTO|EXPLICADO|DEVUELTO|CERRADO';
COMMENT ON COLUMN nucleo_financiero.paso_caso_contable.hecho_por IS 'FK, NULL';
COMMENT ON COLUMN nucleo_financiero.paso_caso_contable.nota IS 'NULL';
