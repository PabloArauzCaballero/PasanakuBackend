-- cierre_de_grupo · módulo 10 — Billetera, Custodia y Dinero Electrónico
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS nucleo_financiero.cierre_de_grupo (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  grupo_id                           UUID NOT NULL,
  estado                             VARCHAR(20) NOT NULL,
  aviso                              JSONB NOT NULL,
  queda_sin_dueno                    NUMERIC(14,2) NOT NULL,
  moneda                             CHAR(3) NOT NULL,
  recibido_en                        TIMESTAMPTZ DEFAULT now() NOT NULL,
  revisado_en                        TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_cierre_de_grupo PRIMARY KEY (id),
  CONSTRAINT ck_cierre_de_grupo_estado CHECK (estado IN ('ESPERA_ENTREGAS', 'REPARTIDO')),
  CONSTRAINT ck_cierre_de_grupo_queda_sin_dueno CHECK (queda_sin_dueno >= 0)
);

COMMENT ON TABLE nucleo_financiero.cierre_de_grupo IS 'Módulo 10 — Billetera, Custodia y Dinero Electrónico. El aviso de que un grupo terminó, guardado al recibirlo, y lo que queda en su billetera sin que le corresponda a nadie.';
COMMENT ON COLUMN nucleo_financiero.cierre_de_grupo.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN nucleo_financiero.cierre_de_grupo.grupo_id IS 'polimorfica';
COMMENT ON COLUMN nucleo_financiero.cierre_de_grupo.estado IS 'CK';
COMMENT ON COLUMN nucleo_financiero.cierre_de_grupo.queda_sin_dueno IS 'CK: >= 0';
COMMENT ON COLUMN nucleo_financiero.cierre_de_grupo.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
