-- pagos_a_persona · módulo 04 — Entregas de Fondo
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS entregas.pagos_a_persona (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  usuario_id                         UUID NOT NULL,
  origen                             VARCHAR(12) NOT NULL,
  habilitados                        BOOLEAN DEFAULT FALSE NOT NULL,
  decidida_en                        TIMESTAMPTZ NOT NULL,
  actualizada_en                     TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_pagos_a_persona PRIMARY KEY (id),
  CONSTRAINT ck_pagos_a_persona_origen CHECK (origen IN ('CUMPLIMIENTO', 'IDENTIDAD'))
);

COMMENT ON TABLE entregas.pagos_a_persona IS 'Módulo 04 — Entregas de Fondo. Si a una persona se le puede ordenar un pago, según el último aviso recibido.';
COMMENT ON COLUMN entregas.pagos_a_persona.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN entregas.pagos_a_persona.usuario_id IS 'UQ+origen, IDX';
COMMENT ON COLUMN entregas.pagos_a_persona.origen IS 'CK';
