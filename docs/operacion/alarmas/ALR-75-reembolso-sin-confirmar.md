# ALR-75 · Reembolsos aprobados que todavía no llegaron

Regla: `despliegue/alertas/reglas.yml` (`ALR-75`, severidad ALTA). Responsable: rol `SYSTEMS_ADMIN`.
Escala a: `CONTABILIDAD`. Umbral **provisorio**: 30 minutos.

## Síntomas

- Un reembolso aprobado hace más de media hora sigue «en camino»: la persona no ve la plata en su billetera.

## Diagnóstico

Cuáles son: backoffice, Operación › Reversos › «Reembolsos por devolver». Cuántos y desde cuándo (sólo conteos):

```sql
SELECT * FROM aportes.fn_ops_reembolsos_sin_confirmar(30);
```

1. **¿Suena ALR-03?** El aviso no salió de `aportes`: seguir ese procedimiento.
2. **¿`nucleo-financiero` está sano?** Si no, levantarlo: al volver procesa lo pendiente.
3. **Sano y sin aplicar**: buscar el reembolso en su bitácora. Lo común es que la cuenta del grupo no tenga saldo (reintenta solo).
4. **Agotó los reintentos**: está en `aportaya.aportes.reembolso_ejecutado.DLT`.
5. **¿El libro lo aplicó y `aportes` no se enteró?** Mirar `aportaya.nucleo_financiero.reembolso_aplicado.DLT`.
6. **El pago no salió de la billetera** (solo con los otros canales encendidos): no hay confirmación automática.

## Acciones seguras

- Corregida la causa, volver a mandar la cola muerta: repetir el aviso no devuelve dos veces.
- **No** cargar el movimiento ni cambiar el estado a mano.

## Recuperación

- Sola cuando llega la confirmación: el reembolso pasa a ejecutado y la alarma calla.
- Si el libro lo rechaza, pasa a rechazado, la cuota recupera lo pagado y también calla.

## Validación

- La consulta de arriba devuelve 0.

## Escalamiento

- Un día en camino: `CONTABILIDAD` y el dueño de `nucleo-financiero`.
