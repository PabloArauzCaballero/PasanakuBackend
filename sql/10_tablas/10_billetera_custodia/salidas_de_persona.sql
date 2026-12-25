-- salidas_de_persona · módulo 10 — Billetera, Custodia y Dinero Electrónico
-- clase de dominio: SalidasDePersona
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS nucleo_financiero.salidas_de_persona (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  usuario_id                         UUID NOT NULL,
  origen                             VARCHAR(12) NOT NULL,
  habilitadas                        BOOLEAN DEFAULT FALSE NOT NULL,
  decidida_en                        TIMESTAMPTZ NOT NULL,
  actualizada_en                     TIMESTAMPTZ NOT NULL,
  plazo_decidido_en                  TIMESTAMPTZ,
  CONSTRAINT pk_salidas_de_persona PRIMARY KEY (id),
  CONSTRAINT ck_salidas_de_persona_origen CHECK (origen IN ('CUMPLIMIENTO', 'IDENTIDAD'))
);

COMMENT ON TABLE nucleo_financiero.salidas_de_persona IS 'Módulo 10 — Billetera, Custodia y Dinero Electrónico. Si de las billeteras de una persona puede salir dinero, según el último aviso recibido.';
COMMENT ON COLUMN nucleo_financiero.salidas_de_persona.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN nucleo_financiero.salidas_de_persona.usuario_id IS 'UQ+origen, IDX';
COMMENT ON COLUMN nucleo_financiero.salidas_de_persona.origen IS 'CK';
COMMENT ON COLUMN nucleo_financiero.salidas_de_persona.plazo_decidido_en IS 'NULL';
