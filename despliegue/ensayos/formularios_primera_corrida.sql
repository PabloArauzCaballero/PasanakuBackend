-- Cuantos formularios de operaciones con fecha pasada va a crear la primera corrida de cumplimiento, por mes y formulario.
-- SOLO LEE: la transaccion es READ ONLY. Se corre ANTES de desplegar, sobre el esquema viejo o el nuevo.
-- Sale solo numeros, sin personas ni operaciones. La fila TOTAL sale siempre, aunque sea 0.
--
--   psql -v ON_ERROR_STOP=1 -f despliegue/ensayos/formularios_primera_corrida.sql
--
-- Usa los umbrales ACTIVOS de la base y su fecha de vigencia: si se cambian, se vuelve a correr. Las operaciones sin umbral vigente
-- o sin cotizacion a dolares no se cuentan aca: quedan pendientes de medir y salen en la segunda parte.
-- La cotizacion se elige y se aplica como en el motor. La vigencia (los dias marcados «vigencia») es provisoria: si el despliegue
-- cambia TIPO_CAMBIO_ANTIGUEDAD_MAXIMA_DIAS, hay que cambiarla aca tambien.
BEGIN TRANSACTION READ ONLY;

WITH RECURSIVE libro AS MATERIALIZED (
  SELECT t.id, t.secuencia, t.ocurrida_en, (t.ocurrida_en AT TIME ZONE 'America/La_Paz')::date AS fecha,
         CASE t.tipo WHEN 'RECARGA' THEN 'CARGA_BILLETERA' WHEN 'RETIRO' THEN 'RETIRO_BILLETERA'
              WHEN 'TRANSFERENCIA_P2P' THEN 'TRANSFERENCIA_BILLETERA' WHEN 'APORTE_A_GRUPO' THEN 'TRANSFERENCIA_BILLETERA'
              ELSE 'ELECTRONICA' END AS concepto,
         t.monto_total, t.moneda,
         (SELECT c.usuario_id
            FROM nucleo_financiero.movimiento_billetera m
            JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
           WHERE m.transaccion_id = t.id AND c.usuario_id IS NOT NULL
           ORDER BY (m.sentido = 'DEBITO') DESC, m.orden LIMIT 1) AS persona
    FROM nucleo_financiero.transaccion_billetera t WHERE t.estado = 'APLICADA'
), medibles AS MATERIALIZED (
  SELECT l.id, l.secuencia, l.ocurrida_en, l.fecha, l.concepto, l.persona,
         -- La misma cuenta del motor: dividir por los bolivianos por dolar y redondear a dos decimales, el empate al par.
         CASE WHEN l.moneda = 'USD' THEN l.monto_total
              ELSE round((div(l.monto_total * 100, k.tipo_cambio)
                     + CASE WHEN 2 * mod(l.monto_total * 100, k.tipo_cambio) > k.tipo_cambio
                              OR (2 * mod(l.monto_total * 100, k.tipo_cambio) = k.tipo_cambio
                                  AND mod(div(l.monto_total * 100, k.tipo_cambio), 2) = 1) THEN 1 ELSE 0 END) / 100, 2)
          END AS usd
    FROM libro l
    LEFT JOIN LATERAL (SELECT f.tipo_cambio FROM catalogo.tipo_cambio f
                        WHERE f.moneda_origen = 'USD' AND f.moneda_destino = 'BOB' AND f.fuente IN ('BCB', 'MANUAL')
                          AND f.fecha BETWEEN cumplimiento.fn_uif_cotizacion_desde(l.fecha, 5 /* vigencia */) AND l.fecha AND to_jsonb(f) ->> 'reemplazado_en' IS NULL
                        ORDER BY f.fecha DESC, (f.fuente = 'BCB') DESC LIMIT 1) k ON l.moneda = 'BOB'
   WHERE l.persona IS NOT NULL AND (l.moneda = 'USD' OR (l.moneda = 'BOB' AND k.tipo_cambio IS NOT NULL))
), reglas AS MATERIALIZED (
  SELECT m.id, m.secuencia, m.ocurrida_en, m.fecha, m.persona, m.usd,
         u.id AS umbral, u.formulario, u.inciso, u.es_acumulado, u.umbral_usd, u.ventana_dias_calendario AS dias
    FROM medibles m
    JOIN catalogo.umbral_reporte_uif u
      ON u.activo AND u.concepto_operacion = m.concepto AND u.vigente_desde <= m.fecha
     AND (u.vigente_hasta IS NULL OR u.vigente_hasta >= m.fecha)
), en_fila AS MATERIALIZED (
  SELECT r.*, row_number() OVER (PARTITION BY r.persona, r.formulario, r.inciso ORDER BY r.ocurrida_en, r.secuencia) AS n,
         EXISTS (SELECT 1 FROM cumplimiento.registro_operacion_relevante g
                   JOIN catalogo.umbral_reporte_uif k ON k.id = g.umbral_reporte_id
                  WHERE g.transaccion_id = r.id AND k.es_acumulado
                    AND k.formulario = r.formulario AND k.inciso = r.inciso) AS registrada
    FROM reglas r
   WHERE r.es_acumulado
     -- En los ROG acumulan solo las menores al umbral individual (art. 53 I d).
     AND NOT (r.formulario LIKE 'ROG-%' AND EXISTS (
           SELECT 1 FROM reglas i WHERE i.id = r.id AND NOT i.es_acumulado AND i.formulario = r.formulario
              AND i.usd >= i.umbral_usd))
), recorrido AS (
  -- De a una operacion por persona: la que alcanza cierra la ventana y la siguiente abre otra.
  SELECT e.persona, e.formulario, e.inciso, e.n, e.fecha, e.registrada, e.usd >= e.umbral_usd AS alcanza,
         CASE WHEN e.registrada OR e.usd >= e.umbral_usd THEN 2::bigint ELSE 1::bigint END AS inicio
    FROM en_fila e WHERE e.n = 1
  UNION ALL
  SELECT e.persona, e.formulario, e.inciso, e.n, e.fecha, e.registrada, s.suma >= e.umbral_usd,
         CASE WHEN e.registrada OR s.suma >= e.umbral_usd THEN e.n + 1 ELSE a.inicio END
    FROM recorrido a
    JOIN en_fila e ON e.persona = a.persona AND e.formulario = a.formulario AND e.inciso = a.inciso AND e.n = a.n + 1
   CROSS JOIN LATERAL (SELECT sum(x.usd) AS suma FROM en_fila x
                        WHERE x.persona = e.persona AND x.formulario = e.formulario AND x.inciso = e.inciso
                          AND x.n BETWEEN a.inicio AND e.n AND x.fecha > e.fecha - e.dias) s
), nuevos AS (
  SELECT to_char(r.fecha, 'YYYY-MM') AS mes, r.formulario FROM recorrido r WHERE r.alcanza AND NOT r.registrada
  UNION ALL
  SELECT to_char(i.fecha, 'YYYY-MM'), i.formulario FROM reglas i
   WHERE NOT i.es_acumulado AND i.usd >= i.umbral_usd
     AND NOT EXISTS (SELECT 1 FROM cumplimiento.registro_operacion_relevante g
                      WHERE g.transaccion_id = i.id AND g.umbral_reporte_id = i.umbral)
)
SELECT COALESCE(mes, 'TOTAL') AS mes, COALESCE(formulario, '-') AS formulario, count(*) AS formularios_nuevos
  FROM nuevos GROUP BY GROUPING SETS ((mes, formulario), ()) ORDER BY mes, formulario;

-- Lo que la primera corrida no va a poder medir, por motivo y mes.
SELECT CASE WHEN NOT EXISTS (SELECT 1 FROM catalogo.umbral_reporte_uif u
                              WHERE u.activo AND u.vigente_desde <= d.fecha
                                AND (u.vigente_hasta IS NULL OR u.vigente_hasta >= d.fecha))
            THEN 'sin umbral vigente' ELSE 'sin cotizacion' END AS motivo,
       to_char(d.fecha, 'YYYY-MM') AS mes, count(*) AS operaciones
  FROM (SELECT t.moneda, (t.ocurrida_en AT TIME ZONE 'America/La_Paz')::date AS fecha
          FROM nucleo_financiero.transaccion_billetera t
         WHERE t.estado = 'APLICADA'
           AND EXISTS (SELECT 1 FROM nucleo_financiero.movimiento_billetera m
                         JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
                        WHERE m.transaccion_id = t.id AND c.usuario_id IS NOT NULL)) d
 WHERE NOT EXISTS (SELECT 1 FROM catalogo.umbral_reporte_uif u
                    WHERE u.activo AND u.vigente_desde <= d.fecha
                      AND (u.vigente_hasta IS NULL OR u.vigente_hasta >= d.fecha))
    OR (d.moneda <> 'USD' AND (d.moneda <> 'BOB' OR NOT EXISTS (
          SELECT 1 FROM catalogo.tipo_cambio f
           WHERE f.moneda_origen = 'USD' AND f.moneda_destino = 'BOB' AND f.fuente IN ('BCB', 'MANUAL')
             AND f.fecha BETWEEN cumplimiento.fn_uif_cotizacion_desde(d.fecha, 5 /* vigencia */) AND d.fecha AND to_jsonb(f) ->> 'reemplazado_en' IS NULL)))
 GROUP BY 1, 2 ORDER BY 1, 2;

ROLLBACK;
