-- Términos del sentimiento por reglas del portal del socio (MKT Ola 2, CU-150, D3): sin IA ni proveedor externo.
-- GENERADO desde infra/seeders/minimos/28-terminos-sentimiento.json — no editar a mano.

-- Procedencia: lista propuesta en OLA-2/PLAN.md (2026-12-05), catálogo interno de AportaYa sin fuente externa. Términos ya normalizados (sin acentos ni mayúsculas), como los compara el motor de L1. La negación simple («no», «nunca» antes del término) la resuelve el motor, no esta tabla.
INSERT INTO termino_sentimiento (termino, polaridad, peso, activo) VALUES
  ('excelente', 'POSITIVA', 3, TRUE),
  ('buenisimo', 'POSITIVA', 3, TRUE),
  ('recomendado', 'POSITIVA', 2, TRUE),
  ('bueno', 'POSITIVA', 1, TRUE),
  ('rapido', 'POSITIVA', 1, TRUE),
  ('puntual', 'POSITIVA', 2, TRUE),
  ('amable', 'POSITIVA', 2, TRUE),
  ('calidad', 'POSITIVA', 1, TRUE),
  ('gracias', 'POSITIVA', 1, TRUE),
  ('encanto', 'POSITIVA', 2, TRUE),
  ('perfecto', 'POSITIVA', 3, TRUE),
  ('fresco', 'POSITIVA', 1, TRUE),
  ('malo', 'NEGATIVA', 2, TRUE),
  ('pesimo', 'NEGATIVA', 3, TRUE),
  ('tarde', 'NEGATIVA', 1, TRUE),
  ('demora', 'NEGATIVA', 2, TRUE),
  ('roto', 'NEGATIVA', 3, TRUE),
  ('danado', 'NEGATIVA', 3, TRUE),
  ('caro', 'NEGATIVA', 1, TRUE),
  ('estafa', 'NEGATIVA', 3, TRUE),
  ('nunca llego', 'NEGATIVA', 3, TRUE),
  ('incompleto', 'NEGATIVA', 2, TRUE),
  ('grosero', 'NEGATIVA', 2, TRUE),
  ('vencido', 'NEGATIVA', 3, TRUE)
ON CONFLICT (termino) DO UPDATE SET polaridad = EXCLUDED.polaridad, peso = EXCLUDED.peso, activo = EXCLUDED.activo
  WHERE termino_sentimiento.polaridad IS DISTINCT FROM EXCLUDED.polaridad OR termino_sentimiento.peso IS DISTINCT FROM EXCLUDED.peso OR termino_sentimiento.activo IS DISTINCT FROM EXCLUDED.activo;
