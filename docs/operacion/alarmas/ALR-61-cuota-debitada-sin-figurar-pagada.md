# ALR-61 · Se debitó una cuota cuyo pago figura rechazado

Regla: `despliegue/alertas/reglas.yml` (`ALR-61`, severidad CRITICA). Responsable: rol `TESORERIA`.
Escala a: `SYSTEMS_ADMIN`. Los dos reciben el aviso en la campana del backoffice.

## Síntomas

- `nucleo-financiero` debitó el saldo de una persona por una cuota, y en `aportes` ese pago ya figura rechazado. La cuota sigue pendiente.

## Diagnóstico

1. En los registros de `aportes`, buscar «se debito y aca figura rechazado»: da el identificador del pago.
2. En la base de `aportes`, ver la cuota y por qué se rechazó:

   ```sql
   SELECT p.obligacion_id, p.estado, h.estado_nuevo, h.motivo
     FROM aportes.pago p LEFT JOIN aportes.historial_estado_pago h ON h.pago_id = p.id
    WHERE p.id = '<pago_id>';
   ```
3. En la base de `nucleo-financiero`, confirmar el débito:

   ```sql
   SELECT id, estado FROM nucleo_financiero.transaccion_billetera
    WHERE clave_idempotencia = 'aporte-cobrado:' || '<pago_id>';
   ```

## Acciones seguras

- Anotar los dos identificadores y escalar.
- No cambiar a mano el pago, la cuota ni el libro. No pedirle a la persona que pague de nuevo.

## Recuperación

- Si el débito está aplicado, Tesorería pide su reverso desde el backoffice, con otra persona que lo autorice. El saldo vuelve a la persona y la cuota queda como estaba, para pagarla.
- Avisarle a la persona qué pasó y hasta cuándo tiene para pagar.

## Validación

- La transacción figura revertida y el saldo volvió. La alarma se apaga 24 horas después del último caso.

## Escalamiento

- En el momento, al dueño de `aportes`: son dos respuestas distintas para el mismo pago y puede haber más.
