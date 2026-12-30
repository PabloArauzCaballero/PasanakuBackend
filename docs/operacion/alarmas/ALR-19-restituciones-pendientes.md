# ALR-19 · Un reverso no se pudo hacer porque la plata ya se había gastado

Regla: `despliegue/alertas/reglas.yml` (`ALR-19`, severidad ALTA). Responsable: rol `TESORERIA`.
Escala a: `ADMIN_PLATAFORMA`. Los dos reciben el aviso en la campana del backoffice. Umbral **provisorio**.

## Síntomas

- Se autorizó un reverso, pero la cuenta que había recibido la plata ya no tenía saldo. No se movió nada, y quien pidió el reverso sigue sin su plata.

## Diagnóstico

En el backoffice, Contabilidad → Restituciones: hace cuánto espera cada una, cuánto falta y qué se hizo. Un acuerdo aparece acá cuando se atrasó más que su tolerancia. Desde la base, sin importes:

```sql
SELECT id, transaccion_original_id, tipo, ejecutada_en
  FROM nucleo_financiero.reverso_transaccion
 WHERE nucleo_financiero.fn_bil_restitucion_pendiente(id) > 0
   AND NOT nucleo_financiero.fn_bil_acuerdo_al_dia(id, (now() AT TIME ZONE 'America/La_Paz')::date)
 ORDER BY ejecutada_en;
```

## Acciones seguras

- Anotar el reverso y la transacción original, y escalar.
- **No** cobrarle a la persona, bloquear su billetera ni marcarle mora por esto: no hay una regla que lo permita.
- **No** cargar un movimiento a mano ni editar el reverso: la base lo rechaza.

## Recuperación

En la misma pantalla, siempre entre dos personas de Tesorería que no hayan pedido ni autorizado el reverso ni tengan parte (CU-245):

1. **Volvió la plata:** se registra lo recuperado, con su constancia. Otra persona lo autoriza y queda el asiento.
2. **La persona devuelve en pagos:** se registra el acuerdo con sus fechas y después cada pago. Mientras va al día, la alarma no suena.
3. **La empresa asume la pérdida:** **no está habilitado** (`RESTITUCION_ASUMIR_PERDIDA_HABILITADO=false`) hasta que el dueño lo decida.

- Hoy no se puede registrar nada: las seis cuentas (`CUENTA_LOGICA_RESTITUCION_{COBRADA,PERDIDA,POR_DEVOLVER}_{BOB,USD}`) **no se cargan** hasta que el dueño decida cómo cobra quien esperaba el reverso. Lo recuperado, los pagos y la pérdida quedan acreditados en «por devolver» y ninguna operación se lo paga a la persona.
- Un cierre equivocado no se borra: se registra su corrección, también entre dos.
- Nada de esto le descuenta ni le acredita saldo a nadie. Cómo cobra quien esperaba el reverso lo deciden Tesorería y Contabilidad.

## Validación

- La consulta de arriba no devuelve filas.

## Escalamiento

- Siempre al responsable de Tesorería. Si el reverso venía de una orden de autoridad (`ORDEN_AUTORIDAD`), el mismo día y también a Cumplimiento.
