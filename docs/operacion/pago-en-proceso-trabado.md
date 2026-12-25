# Un pago de cuota quedó «en proceso»

Pagar una cuota con saldo tiene dos pasos: `aportes` registra el pago como `EN_PROCESO` y `nucleo-financiero` debita. Lo normal son segundos. La métrica `aportes_pagos_en_proceso_trabados` cuenta los que llevan más de diez minutos; debería ser 0.

Mientras tanto, la persona ve «procesando», no puede volver a pagar esa cuota y no le corre la mora.

## Cuáles son

```sql
SELECT q.id AS pago_id, q.obligacion_id, q.fecha_hora_pago
  FROM aportes.pago q
 WHERE q.estado = 'EN_PROCESO'
   AND NOT EXISTS (SELECT 1 FROM aportes.historial_estado_pago h WHERE h.pago_id = q.id)
   AND q.fecha_hora_pago < now() - interval '10 minutes'
 ORDER BY q.fecha_hora_pago;
```

## Qué mirar, en orden

1. **`nucleo-financiero` caído o atrasado.** Al volver, los procesa solo. No hay que hacer nada más.
2. **¿Se debitó?** En la base de `nucleo-financiero`:

   ```sql
   SELECT id, estado FROM nucleo_financiero.transaccion_billetera
    WHERE clave_idempotencia = 'aporte-cobrado:' || '<pago_id>';
   ```
   - **Hay fila:** el débito ocurrió y se perdió la confirmación. Reprocesá `aportaya.nucleo_financiero.aporte_aplicado` desde la cola muerta (`reproceso-cola-muerta.md`).
   - **No hay fila:** no se movió plata. El pedido está en la cola muerta de `aportaya.aportes.aporte_cobrado`: mirá el motivo, corregilo y reprocesalo. El motivo más común es que el grupo no tiene billetera en esa moneda.

## Qué no hacer

No cambies el estado del pago a mano. Si se marca pagado sin débito, falta plata en el pozo; si se rechaza después de un débito, la persona pagó y su cuota sigue pendiente.
