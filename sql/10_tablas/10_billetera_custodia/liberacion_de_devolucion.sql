-- liberacion_de_devolucion · módulo 10 — Billetera, Custodia y Dinero Electrónico
-- clase de dominio: LiberacionDeDevolucion
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS nucleo_financiero.liberacion_de_devolucion (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  solicitud_reverso_id               UUID NOT NULL,
  socio_comercial_id                 UUID NOT NULL,
  motivo                             VARCHAR(300) NOT NULL,
  pedida_por                         UUID NOT NULL,
  pedida_en                          TIMESTAMPTZ NOT NULL,
  aprobada_por                       UUID,
  aprobada_en                        TIMESTAMPTZ,
  usada_en                           TIMESTAMPTZ,
  CONSTRAINT pk_liberacion_de_devolucion PRIMARY KEY (id)
);

COMMENT ON TABLE nucleo_financiero.liberacion_de_devolucion IS 'Módulo 10 — Billetera, Custodia y Dinero Electrónico. El permiso de una sola vez para que salga una devolución concreta de un negocio frenado.';
COMMENT ON COLUMN nucleo_financiero.liberacion_de_devolucion.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN nucleo_financiero.liberacion_de_devolucion.solicitud_reverso_id IS 'FK, UQ';
COMMENT ON COLUMN nucleo_financiero.liberacion_de_devolucion.socio_comercial_id IS 'IDX';
COMMENT ON COLUMN nucleo_financiero.liberacion_de_devolucion.pedida_por IS 'FK';
COMMENT ON COLUMN nucleo_financiero.liberacion_de_devolucion.aprobada_por IS 'FK, NULL';
COMMENT ON COLUMN nucleo_financiero.liberacion_de_devolucion.aprobada_en IS 'NULL';
COMMENT ON COLUMN nucleo_financiero.liberacion_de_devolucion.usada_en IS 'NULL';
