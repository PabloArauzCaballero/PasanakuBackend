# ALR-13 · Un fondo de garantía no pudo descontar una devolución

Regla: `despliegue/alertas/reglas.yml` (`ALR-13`, severidad ALTA). Responsable: rol `TESORERIA`.
Escala a: `ADMIN_PLATAFORMA`. Los dos reciben el aviso en la campana del backoffice. Umbral **provisorio**.

## Síntomas

- A una persona se le devolvió un recargo por mora que su fondo ya había gastado. Ella recibió todo; al fondo le falta descontarlo.
- Mientras siga así, el fondo de ese grupo no se reparte ni se cierra.

## Diagnóstico

```sql
SELECT d.fondo_id, d.camino, d.transaccion_devolucion_id, d.monto, d.moneda, d.saldo_del_fondo, d.detectado_en
  FROM garantia.devolucion_sin_saldo d
 WHERE NOT EXISTS (SELECT 1 FROM garantia.movimiento_fondo m
                    WHERE m.fondo_id = d.fondo_id AND m.tipo = 'AJUSTE_CONTABLE'
                      AND m.referencia_tipo = d.camino AND m.referencia_id = d.transaccion_devolucion_id)
 ORDER BY d.detectado_en;
```

## Acciones seguras

- Anotar el fondo, el importe y la transacción, y escalar.
- **No** editar el saldo del fondo ni borrar el pendiente: la base lo rechaza, y la diferencia seguiría existiendo.

## Recuperación

- **Pendiente de una decisión de negocio:** quién cubre la diferencia. Todavía no hay una operación para resolverlo.

## Validación

- La consulta de arriba no devuelve filas.

## Escalamiento

- Siempre al responsable de Tesorería. Si el grupo está por terminar, el mismo día: su fondo queda retenido.
