# Encendido del reclamo de entrega (CU-162)

Interruptor: `PUBLICIDAD_RECLAMOS_HABILITADOS` (servicio `publicidad`). Por defecto `false`.

**No se enciende hasta que TODAS las réplicas de `nucleo-financiero` tengan el código nuevo** (las operaciones
`congelarRetencionDeCompra` y `resolverReclamoDeCompra`). Se comprueba por esas operaciones, no por el número de versión
del contrato.

## Orden de encendido

1. `sql/aplicar.sql`.
2. `identidad` con la audiencia `aportaya-conversaciones` y el acto `CONFIRMAR_RECLAMO_DE_ENTREGA`.
3. `conversaciones` y backoffice.
4. `nucleo-financiero` con la congelación, en **todas** las réplicas. No queda ninguna con la versión anterior.
5. `publicidad`, todavía con el interruptor en `false`.
6. Permiso de confirmar cargado a quien corresponde.
7. Recorrido de un reclamo completo en el ambiente de pruebas.
8. Recién ahí, `PUBLICIDAD_RECLAMOS_HABILITADOS=true`.

## Volver atrás

- **Apagar el interruptor** solo impide abrir reclamos nuevos. Los abiertos se siguen decidiendo y ejecutando.
- **Volver `nucleo-financiero` a la versión anterior con reclamos abiertos deja esas compras retenidas**: ese código no
  sabe resolverlas. Antes de volver atrás: apagar el interruptor y decidir los reclamos abiertos.
- **Si ya se volvió atrás:** se vuelve a desplegar `nucleo-financiero` con la congelación en todas las réplicas. La
  decisión que quedó anotada en `publicidad` se reintenta sola con la misma clave, y los reclamos sin decidir se deciden
  desde la ficha del ticket. **No se corrige en la base.**

Cuántos quedan abiertos:

```sql
SELECT count(*) FROM publicidad.compra_a_aliado WHERE reclamo_id IS NOT NULL AND reclamo_terminado_en IS NULL;
```
