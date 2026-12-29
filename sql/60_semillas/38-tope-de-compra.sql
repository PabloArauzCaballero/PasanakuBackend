-- Tope de compra inicial (CU-211, R-CTB-55/56): desde este importe, inclusive, la compra lleva la segunda aprobación de Dirección.
-- GENERADO desde infra/seeders/minimos/38-tope-de-compra.json — no editar a mano.

INSERT INTO tope_de_compra (id, monto, moneda, vigente_desde, provisorio, motivo, propuesto_en) VALUES
  ('7f0d6a52-3c1e-4b8a-9a51-1c6b9e2d4f10', 10000.0, 'BOB', '2026-12-27', TRUE, 'Decisión del dueño (2026-12-27): desde Bs 10.000 se exige la segunda aprobación de Dirección', '2026-12-27T00:00:00-04:00')
ON CONFLICT (id) DO NOTHING;
