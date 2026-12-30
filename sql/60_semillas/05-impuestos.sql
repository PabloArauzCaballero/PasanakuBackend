-- Impuestos vigentes. La alícuota se guarda con vigencia: un cambio es una fila nueva.
-- GENERADO desde infra/seeders/minimos/05-impuestos.json — no editar a mano.

-- Sin destino en el conflicto a propósito: si ya hay uno del mismo código que rige desde hoy en adelante, ex_impuesto_vigencia (R-TAR-32) lo frena y no se agrega otro, aunque se siembre otro día.
INSERT INTO impuesto (codigo, nombre, alicuota, tipo_calculo, segun_tipo_calculo, base_legal, vigente_desde, cuenta_contable_id) VALUES
  ('IVA', 'Impuesto al Valor Agregado', 0.13, 'INCLUIDO_EN_PRECIO', TRUE, 'Ley 843. Decisión del dueño, 2026-12-30: IVA por dentro, provisorio y solo para pruebas, a confirmar por Contabilidad', (now() AT TIME ZONE 'America/La_Paz')::date, (SELECT id FROM cuenta_contable WHERE codigo = '2.2.01')),
  ('IT', 'Impuesto a las Transacciones', 0.03, 'SOBRE_PRECIO', FALSE, 'Ley 843. Decisión del dueño, 2026-12-30: provisorio, a confirmar por Contabilidad', (now() AT TIME ZONE 'America/La_Paz')::date, (SELECT id FROM cuenta_contable WHERE codigo = '2.2.02'))
ON CONFLICT DO NOTHING;
