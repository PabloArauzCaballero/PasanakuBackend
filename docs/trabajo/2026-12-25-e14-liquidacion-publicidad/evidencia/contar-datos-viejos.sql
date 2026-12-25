-- Solo lectura. Cuenta lo que ya estaba guardado y hoy no se aceptaria. No devuelve importes ni nombres.
SELECT 'factura de un mes que no habia terminado al emitirla' AS caso, count(*) AS cuantas
  FROM publicidad.factura_publicidad
 WHERE generada_en < (((periodo || '-01')::date + INTERVAL '1 month') AT TIME ZONE 'America/La_Paz') + INTERVAL '1 hour'
UNION ALL
SELECT 'factura sin lineas', count(*)
  FROM publicidad.factura_publicidad f
 WHERE NOT EXISTS (SELECT 1 FROM publicidad.linea_factura_publicidad l WHERE l.factura_publicidad_id = f.id)
UNION ALL
SELECT 'cuenta por cobrar que no coincide con su factura', count(*)
  FROM erp.cuenta_por_cobrar c
 WHERE c.origen_tipo = 'FACTURA_PUBLICIDAD'
   AND NOT EXISTS (SELECT 1 FROM publicidad.factura_publicidad f
                    WHERE f.id = c.origen_id AND f.monto_total = c.monto AND f.moneda = c.moneda);
