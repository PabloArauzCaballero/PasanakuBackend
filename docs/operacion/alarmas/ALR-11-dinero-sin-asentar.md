# ALR-11 · Hay dinero movido que el libro no registró

Regla: `despliegue/alertas/reglas.yml` (`ALR-11`, severidad CRITICA). Responsable: rol `TESORERIA`.
Escala a: `ADMIN_PLATAFORMA`. Los dos reciben el aviso en la campana del backoffice. Umbral **provisorio**.

## Síntomas

- Un cobro, un reembolso, el reparto de un grupo que terminó, un desembolso, una comisión o un movimiento del fondo de garantía ocurrió hace más de 15 minutos y `nucleo-financiero` no lo procesó.
- La persona puede ver su cuota pagada mientras su saldo, o el libro, todavía no cambió.

## Diagnóstico

Ver qué falta y desde cuándo (solo conteos):

```sql
SELECT * FROM aportes.fn_ops_pedidos_de_dinero_sin_aplicar(15);
```

1. **¿Suena también ALR-12?** El consumo está apagado por configuración: seguir ese procedimiento.
2. **¿Suena ALR-03?** El evento no salió del servicio que lo creó: seguir ese procedimiento.
3. **¿`nucleo-financiero` está sano?** Si no, levantarlo: al volver procesa lo pendiente.
4. **¿El `consumidor` es `mayor-de-socios`?** Ese consumo nace apagado: hay pagos o retiros de un socio y `CONSUMO_DE_SOCIOS_HABILITADO` no está en `true`. Encenderlo cuando Contabilidad confirme la cuenta de los socios.
5. **¿Es `fondo-devuelto-billeteras`?** El libro puede tener el asiento y las personas no haber recibido su plata: alguna no tiene billetera activa, o el fondo no tiene saldo.
6. **¿Es `reparto-del-cierre`?** Un grupo terminó y no se repartió lo que quedaba. Usa la misma bandera que los asientos: ver ALR-12.
7. **Si está sano**, lo está rechazando. En su bitácora, buscar el `tipo` y el código: `AP-CU24-02` es una cuenta contable sin mapear; `AP-CU24-06`, un asiento que todavía no llegó; `AP-CU12-01`, falta de saldo.

## Acciones seguras

- Corregir la causa (levantar el servicio, completar el mapeo de cuentas con Contabilidad). El reintento aplica cada operación una sola vez.
- **No** cargar el asiento a mano ni editar el libro o las billeteras: cuando el evento se procese quedaría dos veces.

## Recuperación

- Automática si el evento sigue en reintento. Si agotó los intentos está en la cola muerta (`<tema>.DLT`) y hay que volver a publicarlo.

## Validación

- La consulta de arriba no devuelve filas, y la conciliación de custodia del día cierra sin diferencia.

## Escalamiento

- Más de una hora sin causa clara, o más de una persona afectada: dueño de `nucleo-financiero` y responsable de Tesorería.
- Hasta que se resuelva, no cerrar el período contable.
