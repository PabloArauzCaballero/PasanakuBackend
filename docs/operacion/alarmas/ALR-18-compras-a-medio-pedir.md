# ALR-18 · Hay compras que quedaron a medio pedir

Regla: `despliegue/alertas/reglas.yml` (`ALR-18`, severidad ALTA). Responsable: rol `TESORERIA`.
Escala a: `ADMIN_PLATAFORMA`. Los dos reciben el aviso en la campana del backoffice. Umbral **provisorio**.

## Síntomas

- Una compra del marketplace lleva más de 30 minutos en `PENDIENTE_RETENCION`. `nucleo-financiero` pudo haber apartado el dinero de la persona sin que `publicidad` llegara a anotarlo.

## Diagnóstico

```sql
SELECT c.id, c.creada_en, r.estado AS retencion
  FROM publicidad.compra_a_aliado c
  LEFT JOIN nucleo_financiero.retencion_saldo r ON r.referencia_id = c.id
 WHERE c.estado = 'PENDIENTE_RETENCION' AND c.creada_en < now() - interval '30 minutes'
 ORDER BY c.creada_en;
```

- Sin retención: no hay dinero apartado; quedó el producto reservado.
- Con una retención activa: hay dinero apartado. Vence y vuelve solo a la persona, por omisión a los 7 días.

## Acciones seguras

- Si la persona repite la compra desde la misma pantalla, se retoma y no se aparta dos veces.
- **No** liberar la retención ni editar la compra en la base.

## Recuperación

- **Pendiente:** todavía no hay una operación para terminar o cancelar una compra en este estado. El arreglo de fondo es de `publicidad`.

## Validación

- La consulta no devuelve filas.

## Escalamiento

- Con dinero apartado: dueño de `publicidad`, con el identificador de la compra, el mismo día.
