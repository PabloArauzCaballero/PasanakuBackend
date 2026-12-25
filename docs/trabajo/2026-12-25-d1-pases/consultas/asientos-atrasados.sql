-- Avisos con asiento que nadie marco como atendidos. SOLO LECTURA. Origen: T1, docs/operacion/asentar-atrasados.md (#1172, 566c93736).
SET default_transaction_read_only = on;
WITH hechos AS (
  SELECT id, tipo, ocurrido_en, payload FROM entregas.evento_dominio WHERE estado = 'PUBLICADO'
  UNION ALL SELECT id, tipo, ocurrido_en, payload FROM garantia.evento_dominio WHERE estado = 'PUBLICADO'
  UNION ALL SELECT id, tipo, ocurrido_en, payload FROM tarifas.evento_dominio WHERE estado = 'PUBLICADO'),
oyente (tipo, consumidor) AS (VALUES
  ('entregas.desembolso_acreditado', 'nucleo-financiero.asientos-de-eventos'),
  ('garantia.cobertura_aplicada', 'nucleo-financiero.asientos-de-eventos'),
  ('garantia.deuda_abonada', 'nucleo-financiero.asientos-de-eventos'),
  ('garantia.recargo_aplicado', 'nucleo-financiero.asientos-de-eventos'),
  ('garantia.recargo_anulado', 'nucleo-financiero.asientos-de-eventos'),
  ('garantia.fondo_cerrado', 'nucleo-financiero.asientos-de-eventos'),
  ('garantia.fondo_devuelto', 'nucleo-financiero.asientos-de-eventos'),
  ('garantia.fondo_devuelto', 'nucleo-financiero.fondo-devuelto-billeteras'),
  ('tarifas.comision_devengada', 'nucleo-financiero.asientos-de-eventos'),
  ('tarifas.comision_devuelta', 'nucleo-financiero.comision-devuelta'))
SELECT o.tipo, o.consumidor, count(*) AS sin_atender, min(h.ocurrido_en) AS desde, max(h.ocurrido_en) AS hasta
  FROM oyente o JOIN hechos h USING (tipo)
 WHERE NOT EXISTS (SELECT 1 FROM nucleo_financiero.evento_consumido c WHERE c.id_evento = h.id AND c.consumidor = o.consumidor)
   AND (o.consumidor <> 'nucleo-financiero.asientos-de-eventos'
        OR (jsonb_typeof(h.payload -> 'asiento' -> 'partidas') = 'array'
            AND jsonb_array_length(h.payload -> 'asiento' -> 'partidas') > 0))
 GROUP BY o.tipo, o.consumidor ORDER BY o.tipo;
