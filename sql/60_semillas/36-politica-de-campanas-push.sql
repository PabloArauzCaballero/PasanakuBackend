-- Política inicial de los avisos comerciales por push (ADR-086): horario de descanso y tope por persona.
-- GENERADO desde infra/seeders/minimos/36-politica-de-campanas-push.json — no editar a mano.

-- Dos avisos comerciales por persona cada siete días, y ninguno entre las 20:00 y las 09:00 de La Paz.
INSERT INTO politica_marketing (descanso_desde, descanso_hasta, maximo_envios, ventana_dias, provisoria, definida_por, vigente_desde) VALUES
  ('20:00', '09:00', 2, 7, FALSE, NULL, '2026-12-25T00:00:00-04:00')
ON CONFLICT (vigente_desde) DO NOTHING;
