# ALR-19 · Un reverso no se pudo hacer porque la plata ya se había gastado

Regla: `despliegue/alertas/reglas.yml` (`ALR-19`, severidad ALTA). Responsable: rol `TESORERIA`.
Escala a: `ADMIN_PLATAFORMA`. Los dos reciben el aviso en la campana del backoffice. Umbral **provisorio**.

## Síntomas

- Se autorizó un reverso, pero la cuenta que había recibido la plata ya no tenía saldo. No se movió nada, y quien pidió el reverso sigue sin su plata.

## Diagnóstico

En el backoffice, Operación → Reversos, con el estado «Pendiente de restitución» (llega con #1041). Dice hace cuánto espera cada uno. Desde la base, sin importes:

```sql
SELECT id, transaccion_original_id, tipo, ejecutada_en
  FROM nucleo_financiero.reverso_transaccion
 WHERE estado = 'EJECUTADO' AND transaccion_reverso_id IS NULL
 ORDER BY ejecutada_en;
```

## Acciones seguras

- Anotar el reverso y la transacción original, y escalar.
- **No** cobrarle a la persona, bloquear su billetera ni marcarle mora por esto: no hay una regla que lo permita.
- **No** cargar un movimiento a mano ni editar el reverso: la base lo rechaza.

## Recuperación

- **Pendiente de una decisión de negocio:** si se cobra, se perdona o la asume la empresa. Todavía no hay una operación para cerrarlo, y el mismo reverso no se puede volver a pedir.

## Validación

- La consulta de arriba no devuelve filas.

## Escalamiento

- Siempre al responsable de Tesorería. Si el reverso venía de una orden de autoridad (`ORDEN_AUTORIDAD`), el mismo día y también a Cumplimiento.
