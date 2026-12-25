-- cuenta_publicitaria · módulo 14 — Publicidad y Campañas
-- clase de dominio: CuentaPublicitaria
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.cuenta_publicitaria (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  anunciante_id                      UUID NOT NULL,
  limite_gasto_mensual               NUMERIC(14,2),
  moneda                             CHAR(3) NOT NULL,
  saldo_consumido_mes                NUMERIC(16,4) DEFAULT 0 NOT NULL,
  estado                             VARCHAR(15) NOT NULL,
  creada_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  mes_consumido                      CHAR(7),
  CONSTRAINT pk_cuenta_publicitaria PRIMARY KEY (id),
  CONSTRAINT ck_cuenta_publicitaria_estado CHECK (estado IN ('ACTIVA', 'CERRADA', 'SUSPENDIDA'))
);

COMMENT ON TABLE publicidad.cuenta_publicitaria IS 'Módulo 14 — Publicidad y Campañas. La cuenta de facturación de un anunciante: límite de gasto mensual, saldo consumido, estado.';
COMMENT ON COLUMN publicidad.cuenta_publicitaria.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.cuenta_publicitaria.anunciante_id IS 'FK';
COMMENT ON COLUMN publicidad.cuenta_publicitaria.limite_gasto_mensual IS 'NULL';
COMMENT ON COLUMN publicidad.cuenta_publicitaria.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
COMMENT ON COLUMN publicidad.cuenta_publicitaria.estado IS 'CK, IDX';
