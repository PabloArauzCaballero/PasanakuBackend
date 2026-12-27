# ALR-61 · Se debitó una cuota cuyo pago figura rechazado o no existe

Regla: `despliegue/alertas/reglas.yml` (`ALR-61`, severidad CRITICA). Responsable: rol `TESORERIA`.
Escala a: `SYSTEMS_ADMIN`. Los dos reciben el aviso en la campana del backoffice.

## Síntomas

- `nucleo-financiero` debitó el saldo de una persona por una cuota, y en `aportes` ese pago figura rechazado (`RECHAZADO`) o no existe (`SIN_PAGO`). La cuota sigue pendiente.
- Se cuenta desde lo guardado: un reinicio de `aportes` no la apaga.

## Diagnóstico

1. En la base de `nucleo-financiero`, los débitos de los últimos 30 días:

   ```sql
   SELECT e.ocurrido_en, e.payload ->> 'pagoId' AS pago_id, e.payload ->> 'transaccionId' AS transaccion_id
     FROM nucleo_financiero.evento_dominio e
    WHERE e.tipo = 'nucleo_financiero.aporte_aplicado' AND e.ocurrido_en > now() - interval '30 days';
   ```

   El pago que buscás es el que en `aportes` figura rechazado o no está. En los registros de `aportes`, «se debito y aca figura rechazado o no existe» también da su identificador, si el servicio no se cayó en ese momento.
2. En la base de `aportes`, ver la cuota y por qué se rechazó. El estado de hoy es el de la última fila del historial; el de `pago` es con el que nació:

   ```sql
   SELECT p.obligacion_id, COALESCE(h.estado_nuevo, p.estado) AS estado_de_hoy, h.motivo, h.fecha_hora
     FROM aportes.pago p
     LEFT JOIN LATERAL (SELECT * FROM aportes.historial_estado_pago x WHERE x.pago_id = p.id
                         ORDER BY x.fecha_hora DESC, x.id DESC LIMIT 1) h ON true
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

- La transacción figura revertida y el saldo volvió. La alarma se apaga sola cuando el reverso devolvió la plata; con el reverso solo autorizado, sigue.

## Escalamiento

- En el momento, al dueño de `aportes`: son dos respuestas distintas para el mismo pago y puede haber más.
