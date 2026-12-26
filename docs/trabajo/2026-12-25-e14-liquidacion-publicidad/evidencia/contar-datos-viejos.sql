-- Solo lectura. La ultima cuenta necesita un rol que vea las vistas y los clics (administrador o sistema): con otro da de mas. Cuenta lo que ya estaba guardado y hoy no se aceptaria. No devuelve importes ni nombres.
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
                    WHERE f.id = c.origen_id AND f.monto_total = c.monto AND f.moneda = c.moneda)
UNION ALL
SELECT 'mes facturado de mas: esa cuenta no se liquida hasta corregirlo', count(*)
  FROM (SELECT f.cuenta_publicitaria_id AS cuenta, f.periodo AS mes, sum(f.monto_total) AS facturado
          FROM publicidad.factura_publicidad f
         WHERE NOT EXISTS (SELECT 1 FROM publicidad.linea_factura_publicidad l WHERE l.factura_publicidad_id = f.id)
         GROUP BY 1, 2) f
  LEFT JOIN (SELECT c.cuenta_publicitaria_id AS cuenta, to_char(x.cuando AT TIME ZONE 'America/La_Paz', 'YYYY-MM') AS mes,
                    sum(x.costo) AS consumido
               FROM (SELECT i.anuncio_id, i.mostrada_en AS cuando, i.costo, i.moneda FROM publicidad.impresion_anuncio i
                     UNION ALL
                     SELECT i.anuncio_id, k.clic_en, k.costo, k.moneda FROM publicidad.clic_anuncio k
                       JOIN publicidad.impresion_anuncio i ON i.id = k.impresion_id) x
               JOIN publicidad.anuncio a ON a.id = x.anuncio_id
               JOIN publicidad.conjunto_anuncios cj ON cj.id = a.conjunto_anuncios_id
               JOIN publicidad.campana_publicitaria c ON c.id = cj.campana_publicitaria_id
               JOIN publicidad.cuenta_publicitaria cta ON cta.id = c.cuenta_publicitaria_id AND cta.moneda = x.moneda
              GROUP BY 1, 2) g ON g.cuenta = f.cuenta AND g.mes = f.mes
 WHERE f.facturado > round(coalesce(g.consumido, 0), 2);
