-- Los públicos que se pueden elegir para un anuncio (ADR-087). Catálogo interno: cada criterio es uno que el servicio de publicidad sabe comprobar con datos propios.
-- GENERADO desde infra/seeders/minimos/37-publicos-de-anuncios.json — no editar a mano.

INSERT INTO segmento_audiencia (id, nombre, criterios, reutilizable) VALUES
  ('a1870000-0000-4000-8000-000000000001', 'Todas las personas', '{"publico": "TODAS"}'::jsonb, TRUE),
  ('a1870000-0000-4000-8000-000000000002', 'Quienes usan un teléfono Android', '{"publico": "ANDROID"}'::jsonb, TRUE),
  ('a1870000-0000-4000-8000-000000000003', 'Quienes usan un iPhone', '{"publico": "IPHONE"}'::jsonb, TRUE),
  ('a1870000-0000-4000-8000-000000000004', 'Quienes ya compraron en la tienda de aliados', '{"publico": "COMPRO_EN_LA_TIENDA"}'::jsonb, TRUE),
  ('a1870000-0000-4000-8000-000000000005', 'Quienes todavía no compraron en la tienda de aliados', '{"publico": "SIN_COMPRAS"}'::jsonb, TRUE)
ON CONFLICT (id) DO NOTHING;
