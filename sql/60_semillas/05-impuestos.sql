-- Impuestos vigentes. La alícuota y el método se guardan con vigencia: un cambio es una fila nueva, que carga una persona.
-- GENERADO desde infra/seeders/minimos/05-impuestos.json — no editar a mano.

-- Solo en una base sin impuestos: la semilla corre en cada despliegue y no puede agregar otra version por su cuenta.
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM impuesto) THEN
  INSERT INTO impuesto (codigo, nombre, alicuota, tipo_calculo, base_legal, vigente_desde, cuenta_contable_id) VALUES
    ('IVA', 'Impuesto al Valor Agregado', 0.13, 'INCLUIDO_EN_PRECIO', 'Ley 843 — verificar vigencia con el área tributaria', (now() AT TIME ZONE 'America/La_Paz')::date, (SELECT id FROM cuenta_contable WHERE codigo = '2.2.01')),
    ('IT', 'Impuesto a las Transacciones', 0.03, 'SOBRE_PRECIO', 'Ley 843 — verificar vigencia con el área tributaria', (now() AT TIME ZONE 'America/La_Paz')::date, (SELECT id FROM cuenta_contable WHERE codigo = '2.2.02'))
  ON CONFLICT (codigo, vigente_desde) DO NOTHING;
  END IF;
END $$;
