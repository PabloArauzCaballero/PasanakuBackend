# Cupo de retiros: despliegue y control

El tope de retiro por día y por mes se calcula de las órdenes: lo pedido en la ventana, menos lo rechazado o reversado (`CupoDeRetiro`). Día y mes son los de La Paz.

## Qué pasa el día del despliegue
- **Los retiros ya hechos hoy o este mes cuentan desde el primer pedido.** No hay que migrar nada.
- Quien ya pasó su tope no puede retirar más hasta que empiece el día o el mes siguiente. Conviene avisarlo a Soporte.
- Un retiro anterior que se rechace después devuelve su cupo sin dejar números negativos.

## Contar antes
Cuántas billeteras ya pasaron el tope, por ventana:

```sql
WITH v AS (
  SELECT 'DIA' AS ventana, date_trunc('day', now() AT TIME ZONE 'America/La_Paz') AT TIME ZONE 'America/La_Paz' AS desde
  UNION ALL
  SELECT 'MES', date_trunc('month', now() AT TIME ZONE 'America/La_Paz') AT TIME ZONE 'America/La_Paz')
SELECT ventana, count(*) AS billeteras, count(*) FILTER (WHERE usado > monto_maximo OR veces > cantidad_maxima) AS pasadas
  FROM (SELECT v.ventana, o.cuenta_billetera_id, l.monto_maximo, l.cantidad_maxima,
               sum(o.monto_solicitado) AS usado, count(*) AS veces
          FROM v
          JOIN nucleo_financiero.orden_retiro o
            ON o.solicitada_en >= v.desde AND o.estado NOT IN ('BORRADOR', 'RECHAZADA', 'REVERSADA')
          JOIN nucleo_financiero.cuenta_billetera c ON c.id = o.cuenta_billetera_id
          JOIN catalogo.limite_operativo_billetera l
            ON l.concepto = 'RETIRO' AND l.ventana = v.ventana AND l.activo
           AND l.nivel_debida_diligencia = c.nivel_debida_diligencia
         GROUP BY 1, 2, 3, 4) x
 GROUP BY ventana ORDER BY ventana;
```

## Puesta al día de lo que se muestra
`consumo_limite` se escribe con cada pedido y cada rechazo. Para dejarlo escrito antes del primer retiro nuevo, arrancar `nucleo-financiero` una vez con `RETIROS_CUPO_PONER_AL_DIA=true`: el log dice en cuántas billeteras. Repetirlo da lo mismo. Después, volver a `false`.

## Volver atrás
No hay cambios de esquema ni de datos que deshacer. La versión anterior vuelve a no frenar.
