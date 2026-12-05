-- diligencia_reforzada_comprobada · módulo 07 — Organizador y Automatización
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS organizador.diligencia_reforzada_comprobada (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  usuario_id                         UUID NOT NULL,
  nivel                              VARCHAR(15),
  comprobada_en                      TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_diligencia_reforzada_comprobada PRIMARY KEY (id)
);

COMMENT ON TABLE organizador.diligencia_reforzada_comprobada IS 'Módulo 07 — Organizador y Automatización. La constancia local de que kyc confirmó, para una persona, la verificación que presentó como diligencia reforzada al postular.';
COMMENT ON COLUMN organizador.diligencia_reforzada_comprobada.id IS 'el identificador de la verificación en kyc, referencia lógica y no FK.';
COMMENT ON COLUMN organizador.diligencia_reforzada_comprobada.usuario_id IS 'la persona para la que kyc dijo que la verificación es suya.';
COMMENT ON COLUMN organizador.diligencia_reforzada_comprobada.nivel IS 'el nivel que informó kyc. Queda vacío en las filas heredadas de antes del corte.';
COMMENT ON COLUMN organizador.diligencia_reforzada_comprobada.comprobada_en IS 'cuándo se comprobó, o la fecha de la solicitud en las filas heredadas.';
