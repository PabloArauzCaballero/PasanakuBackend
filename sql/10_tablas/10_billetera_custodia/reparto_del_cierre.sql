-- reparto_del_cierre · módulo 10 — Billetera, Custodia y Dinero Electrónico
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS nucleo_financiero.reparto_del_cierre (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  grupo_id                           UUID NOT NULL,
  tipo                               VARCHAR(20) NOT NULL,
  referencia_id                      UUID NOT NULL,
  participante_id                    UUID NOT NULL,
  usuario_id                         UUID NOT NULL,
  orden                              INTEGER NOT NULL,
  monto                              NUMERIC(14,2) NOT NULL,
  moneda                             CHAR(3) NOT NULL,
  estado                             VARCHAR(15) NOT NULL,
  motivo_espera                      VARCHAR(40),
  transaccion_id                     UUID,
  creado_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  pagado_en                          TIMESTAMPTZ,
  CONSTRAINT pk_reparto_del_cierre PRIMARY KEY (id),
  CONSTRAINT ck_reparto_del_cierre_tipo CHECK (tipo IN ('COMPLETA_BOLSA', 'DEVOLUCION')),
  CONSTRAINT ck_reparto_del_cierre_monto CHECK (monto > 0),
  CONSTRAINT ck_reparto_del_cierre_estado CHECK (estado IN ('ANULADO', 'PAGADO', 'PENDIENTE'))
);

COMMENT ON TABLE nucleo_financiero.reparto_del_cierre IS 'Módulo 10 — Billetera, Custodia y Dinero Electrónico. Un pago que corresponde al terminar un grupo: completar una bolsa que salió corta o devolverle lo aportado a quien se retiró.';
COMMENT ON COLUMN nucleo_financiero.reparto_del_cierre.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN nucleo_financiero.reparto_del_cierre.grupo_id IS 'IDX, polimorfica';
COMMENT ON COLUMN nucleo_financiero.reparto_del_cierre.tipo IS 'CK';
COMMENT ON COLUMN nucleo_financiero.reparto_del_cierre.referencia_id IS 'polimorfica';
COMMENT ON COLUMN nucleo_financiero.reparto_del_cierre.participante_id IS 'polimorfica';
COMMENT ON COLUMN nucleo_financiero.reparto_del_cierre.usuario_id IS 'IDX, polimorfica';
COMMENT ON COLUMN nucleo_financiero.reparto_del_cierre.monto IS 'CK: > 0';
COMMENT ON COLUMN nucleo_financiero.reparto_del_cierre.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
COMMENT ON COLUMN nucleo_financiero.reparto_del_cierre.estado IS 'CK, IDX';
COMMENT ON COLUMN nucleo_financiero.reparto_del_cierre.motivo_espera IS 'NULL';
COMMENT ON COLUMN nucleo_financiero.reparto_del_cierre.transaccion_id IS 'FK, NULL';
COMMENT ON COLUMN nucleo_financiero.reparto_del_cierre.pagado_en IS 'NULL';
