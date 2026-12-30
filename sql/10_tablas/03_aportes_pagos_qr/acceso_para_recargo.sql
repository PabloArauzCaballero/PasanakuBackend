-- acceso_para_recargo · módulo 03 — Aportes, Pagos QR y Conciliación
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS aportes.acceso_para_recargo (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  usuario_id                         UUID NOT NULL,
  acceso                             VARCHAR(12) NOT NULL,
  desde                              TIMESTAMPTZ NOT NULL,
  evento_id                          UUID NOT NULL,
  registrada_en                      TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_acceso_para_recargo PRIMARY KEY (id),
  CONSTRAINT ck_acceso_para_recargo_acceso CHECK (acceso IN ('COMPLETO', 'NINGUNO', 'RESTRINGIDO'))
);

COMMENT ON TABLE aportes.acceso_para_recargo IS 'Módulo 03 — Aportes, Pagos QR y Conciliación. [append-only] La copia de cada cambio de acceso de una cuenta (completo, sin acceso, restringido) que publica identidad.';
COMMENT ON COLUMN aportes.acceso_para_recargo.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN aportes.acceso_para_recargo.usuario_id IS 'FK, IDX';
COMMENT ON COLUMN aportes.acceso_para_recargo.acceso IS 'CK: COMPLETO | NINGUNO | RESTRINGIDO';
