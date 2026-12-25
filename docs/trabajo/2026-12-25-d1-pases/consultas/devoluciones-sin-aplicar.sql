-- Solo lectura. Devoluciones del fondo de garantia (mueven billeteras) y comisiones devueltas (solo el mayor): cuantas esperan y
-- por cuanto, y si las ya aplicadas entraron una sola vez y cuadran. Cantidades e importes sumados, sin personas ni identificadores.
WITH hecho AS (
  SELECT 'fondo' AS que, e.id, e.agregado_id, e.payload, EXISTS (SELECT 1 FROM nucleo_financiero.evento_consumido c WHERE c.id_evento = e.id AND c.consumidor = 'nucleo-financiero.fondo-devuelto-billeteras') AS hecho
    FROM garantia.evento_dominio e WHERE e.tipo = 'garantia.fondo_devuelto'
  UNION ALL
  SELECT 'comision', e.id, e.agregado_id, e.payload, EXISTS (SELECT 1 FROM nucleo_financiero.evento_consumido c WHERE c.id_evento = e.id AND c.consumidor = 'nucleo-financiero.comision-devuelta')
    FROM tarifas.evento_dominio e WHERE e.tipo = 'tarifas.comision_devuelta'
), parte AS (
  SELECT h.id, h.agregado_id AS fondo, h.hecho, d->>'participanteId' AS quien, d->>'moneda' AS moneda, (d->>'monto')::numeric AS monto
    FROM hecho h CROSS JOIN LATERAL jsonb_array_elements(COALESCE(h.payload->'devoluciones', '[]'::jsonb)) d WHERE h.que = 'fondo'
), comision AS (
  SELECT h.id, h.hecho, (h.payload->>'devengoId')::uuid AS devengo, (h.payload->>'monto')::numeric AS monto,
         COALESCE(h.payload->>'moneda', (SELECT v.moneda::text FROM tarifas.devengo_comision v WHERE v.id = (h.payload->>'devengoId')::uuid), '?') AS moneda
    FROM hecho h WHERE h.que = 'comision'
), acreditada AS (
  SELECT p.fondo, p.quien, p.monto, count(t.id) AS veces, sum(t.monto_total) AS acreditado
    FROM parte p LEFT JOIN nucleo_financiero.transaccion_billetera t ON t.clave_idempotencia = 'fondo-devuelto:' || p.fondo || ':' || p.quien AND t.estado = 'APLICADA'
   WHERE p.hecho GROUP BY 1, 2, 3
), del_mayor AS (
  SELECT a.origen_tipo, a.origen_id, a.id, a.numero, a.asiento_reversa_id, (SELECT COALESCE(sum(m.debe), 0) FROM nucleo_financiero.movimiento_contable m WHERE m.asiento_id = a.id) AS total
    FROM nucleo_financiero.asiento_contable a WHERE a.origen_tipo IN ('AJUSTE', 'COMISION')
)
SELECT 1 AS n, 'espera: devolucion del fondo (mueve billeteras)' AS que, COALESCE(moneda, '-') AS moneda, count(DISTINCT id) AS cuantas, sum(monto) AS importe FROM parte WHERE NOT hecho GROUP BY 3
UNION ALL SELECT 2, 'espera: comision devuelta (solo el mayor)', moneda, count(*), sum(monto) FROM comision WHERE NOT hecho GROUP BY 3
UNION ALL SELECT 3, 'esperan en total', '-', count(*), NULL FROM hecho WHERE NOT hecho
UNION ALL SELECT 4, 'mal: partes del fondo no acreditadas una vez y por su importe', '-', count(*), NULL FROM acreditada WHERE veces <> 1 OR acreditado <> monto
UNION ALL SELECT 5, 'mal: fondos donde el mayor no da lo devuelto', '-', count(*), NULL
  FROM (SELECT p.fondo, sum(p.monto) AS monto FROM parte p WHERE p.hecho GROUP BY 1) f
 WHERE f.monto IS DISTINCT FROM (SELECT sum(d.total) FROM del_mayor d WHERE d.origen_tipo = 'AJUSTE' AND d.origen_id = f.fondo)
UNION ALL SELECT 6, 'mal: comisiones donde el mayor no da lo devuelto', '-', count(*), NULL
  FROM (SELECT c.devengo, sum(c.monto) AS monto FROM comision c WHERE c.hecho GROUP BY 1) v
 WHERE v.monto IS DISTINCT FROM (SELECT sum(d.total) FROM del_mayor d WHERE d.origen_tipo = 'COMISION' AND d.origen_id = v.devengo
        AND d.numero > (SELECT min(o.numero) FROM del_mayor o WHERE o.origen_tipo = 'COMISION' AND o.origen_id = v.devengo AND o.asiento_reversa_id IS NULL))
ORDER BY 1, 3;
