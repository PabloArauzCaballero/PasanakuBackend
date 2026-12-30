-- aviso_de_restitucion · módulo 10 — Billetera, Custodia y Dinero Electrónico
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS nucleo_financiero.aviso_de_restitucion (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  reverso_transaccion_id             UUID NOT NULL,
  usuario_id                         UUID NOT NULL,
  pedido_en                          TIMESTAMPTZ NOT NULL,
  guardado_en                        TIMESTAMPTZ,
  fecha_limite                       TIMESTAMPTZ,
  reclamo_motivo                     VARCHAR(300),
  reclamado_en                       TIMESTAMPTZ,
  estado_del_reclamo                 VARCHAR(10),
  resuelto_por                       UUID,
  resuelto_en                        TIMESTAMPTZ,
  motivo_de_la_resolucion            VARCHAR(300),
  socios_representados               UUID[],
  CONSTRAINT pk_aviso_de_restitucion PRIMARY KEY (id),
  CONSTRAINT ck_aviso_de_restitucion_estado_del_reclamo CHECK (estado_del_reclamo IN ('ABIERTO', 'ACEPTADO', 'RECHAZADO'))
);

COMMENT ON TABLE nucleo_financiero.aviso_de_restitucion IS 'Módulo 10 — Billetera, Custodia y Dinero Electrónico. El aviso a una persona que debe por un reverso sin plata, con su plazo, su reclamo y lo que se resolvió.';
COMMENT ON COLUMN nucleo_financiero.aviso_de_restitucion.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN nucleo_financiero.aviso_de_restitucion.reverso_transaccion_id IS 'FK, UQ+usuario_id';
COMMENT ON COLUMN nucleo_financiero.aviso_de_restitucion.usuario_id IS 'FK';
COMMENT ON COLUMN nucleo_financiero.aviso_de_restitucion.guardado_en IS 'NULL';
COMMENT ON COLUMN nucleo_financiero.aviso_de_restitucion.fecha_limite IS 'NULL';
COMMENT ON COLUMN nucleo_financiero.aviso_de_restitucion.reclamo_motivo IS 'NULL';
COMMENT ON COLUMN nucleo_financiero.aviso_de_restitucion.reclamado_en IS 'NULL';
COMMENT ON COLUMN nucleo_financiero.aviso_de_restitucion.estado_del_reclamo IS 'CK: ABIERTO | ACEPTADO | RECHAZADO, NULL';
COMMENT ON COLUMN nucleo_financiero.aviso_de_restitucion.resuelto_por IS 'FK, NULL';
COMMENT ON COLUMN nucleo_financiero.aviso_de_restitucion.resuelto_en IS 'NULL';
COMMENT ON COLUMN nucleo_financiero.aviso_de_restitucion.motivo_de_la_resolucion IS 'NULL';
