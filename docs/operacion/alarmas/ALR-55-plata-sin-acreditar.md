# ALR-55 · El banco cobró y la plata no se pudo sumar

Regla: `despliegue/alertas/reglas.yml` (`ALR-55`, severidad ALTA). Responsable: rol `TESORERIA`.
Escala a: `ADMIN_PLATAFORMA`. Los dos reciben el aviso en la campana del backoffice. Umbral **provisorio**.

## Síntomas

- Una persona pagó una recarga o una cuota y no la ve. Ya se le avisó que la recibimos y que no pague de nuevo.
- La plata está registrada, con su asiento contra «pagos por aplicar». No se perdió ni se acreditó de más.

## Diagnóstico

1. En el backoffice, **Operación → Pagos sin aplicar**: una pestaña para cuotas y otra para recargas. Cada fila dice el motivo.
2. Cuántas hay y desde cuándo (solo conteos):

```sql
SELECT * FROM aportes.fn_ops_plata_sin_acreditar(5);
```

## Acciones seguras

- Una persona de Tesorería propone acreditar o anular, con su motivo, y otra lo aprueba. Aprobar no salta un tope: si sigue superado, hay que esperar.
- **Anular** solo si es un aviso repetido del mismo cobro. Si la persona pagó de verdad, no anular: escalar.
- **No** editar el saldo, la orden ni el libro.

## Recuperación

- Al acreditarse, la persona ve su saldo o su cuota y recibe el aviso.
- **Pendiente de una decisión de negocio:** a dónde vuelve la plata que no se puede acreditar.

## Validación

- La consulta no devuelve filas.

## Escalamiento

- Más de 24 horas sin resolver, o varias a la vez: responsable de Tesorería. Puede ser un problema del banco y no de esas personas.
