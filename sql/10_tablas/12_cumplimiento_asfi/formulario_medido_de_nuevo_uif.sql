-- formulario_medido_de_nuevo_uif · módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero
-- clase de dominio: FormularioMedidoDeNuevoUif
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS cumplimiento.formulario_medido_de_nuevo_uif (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  registro_operacion_id              UUID NOT NULL,
  ventana_desde                      DATE,
  usd_medido                         NUMERIC(16,2) NOT NULL,
  alcanza                            BOOLEAN DEFAULT FALSE NOT NULL,
  medido_en                          TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_formulario_medido_de_nuevo_uif PRIMARY KEY (id),
  CONSTRAINT ck_formulario_medido_de_nuevo_uif_usd_medido CHECK (usd_medido >= 0)
);

COMMENT ON TABLE cumplimiento.formulario_medido_de_nuevo_uif IS 'Módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero. [append-only] Lo que se había medido con una cotización que después se corrigió, al lado de lo que da con la corregida; y, para cada formulario ya generado que esa medida toca, si con la medida nueva sigue alcanzando el umbral.';
COMMENT ON COLUMN cumplimiento.formulario_medido_de_nuevo_uif.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN cumplimiento.formulario_medido_de_nuevo_uif.registro_operacion_id IS 'el formulario y lo que su ventana suma ahora.';
COMMENT ON COLUMN cumplimiento.formulario_medido_de_nuevo_uif.ventana_desde IS 'el formulario y lo que su ventana suma ahora.';
COMMENT ON COLUMN cumplimiento.formulario_medido_de_nuevo_uif.usd_medido IS 'el formulario y lo que su ventana suma ahora.';
COMMENT ON COLUMN cumplimiento.formulario_medido_de_nuevo_uif.alcanza IS 'si es falso, ese formulario deja de cerrar la ventana de acumulación y la cuenta sigue. Vale la última fila.';
COMMENT ON COLUMN cumplimiento.formulario_medido_de_nuevo_uif.medido_en IS 'IDX';
