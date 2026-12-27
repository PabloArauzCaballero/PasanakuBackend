# Banco: entregas devueltas, cuentas por verificar y a quién se transfiere — plan

Base: `b192dbb85`. Rama: `claude/f1-g1-banco-20261227`. Va en la tanda siguiente a la del domingo. El proveedor bancario sigue apagado
y no se cambia ningún interruptor.

Se trasladan solo los commits propios de cada pedido, adaptados a lo que la base cambió desde entonces.

## Qué ya existe y se reutiliza

- `AsentarConBilletera` (nucleo-financiero) ya asienta la entrega y mueve la billetera en una transacción.
- `CU28EjecutarDesembolso` y `RetomarEntregaFallida` ya deciden sobre una orden con dos personas.
- `ConsumidorDeMovimientosKafka` (notificaciones) ya avisa de los movimientos de plata: el aviso nuevo entra ahí.
- `MarcarTurnoCobrado` (grupos) ya cierra el turno con `entregas.turno_entregado`.
- La cola de cuentas rechazadas la cambia otro equipo (`claude/f1-cuentas-rechazadas-20261227`): no se toca esa decisión.

## Piezas

1. **El banco devuelve una entrega confirmada** (#1064 y #1078, juntos).
   - `entregas`: el retorno de una orden acreditada la deja devuelta, la entrega vuelve a autorizada y se emiten
     `entrega_reversada`, `desembolso_devuelto` y `turno_devuelto` por la bandeja de salida.
   - `nucleo-financiero`: contra-asiento y espejo del movimiento de billetera, en la misma transacción.
   - `grupos`: el turno y su período se reabren; decide la fecha si los avisos llegan al revés.
   - `notificaciones`: la persona se entera, una vez por pago devuelto.
2. **Cola de cuentas destino por verificar** (#1086).
3. **Transferir viendo a quién va** (lo que falta de #1138).

## Reglas del dinero

- Importes con moneda, `numeric`/`Dinero`, nunca `float`. Los asientos solo se agregan: una devolución es un contra-asiento.
- Idempotencia por hecho (entrega + número de pago) y no solo por identificador de evento.

| Caso | Qué tiene que pasar |
|---|---|
| La misma devolución dos veces | un solo contra-asiento y un solo aviso |
| Devolución antes de la confirmación | en el mayor se reintenta; en `grupos` queda anotada y la confirmación vieja no marca |
| Devolución parcial | no se aplica: queda para una persona, sin tocar el libro |
| Saldo ya gastado | nada a medias: va a la cola muerta |
| Aviso repetido o en otro orden | mismo resultado final |

## Verificación

Pruebas con PostgreSQL y rol de servicio reales, y Kafka real en la unión entre servicios; que fallen sin el cambio. Esquema aplicado dos
veces. `scripts/regenerar.sh --rapido` y todos los `scripts/verificar_*.py`.

## Riesgos

- Orden de despliegue: quien escucha va antes que `entregas`, y los temas nuevos se crean antes.
- Números de contrato: `nucleo-financiero` 3.48.0, `entregas` 6.5.0 y `grupos` 3.14.0 se contrastan con las otras ramas.
