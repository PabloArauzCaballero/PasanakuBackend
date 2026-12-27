# ALR-77 · Hay reclamos por vencer sin contestar

Regla: `despliegue/alertas/reglas.yml` (`ALR-77`, severidad ALTA). Responsable: rol `PUNTO_RECLAMO`.
Escala a: `ADMIN_PLATAFORMA`. Cuenta reclamos y el límite más cercano; no dice cuáles ni de quién. El umbral
(`reclamo_horas`) es provisorio: no es un plazo legal.

## Síntomas

- En Reclamos, filas «Vencido» o con el límite vigente dentro del próximo día.
- En Devoluciones por autorizar, una devolución de comisión que muestra «El reclamo vence…».

## Diagnóstico

Cuántos y el límite más cercano:

```sql
SELECT cuantos, desde FROM aportes.fn_ops_reclamos_por_vencer(24);
```

Cuáles: la bandeja de Reclamos, ordenada por límite vigente. Si la respuesta depende de una devolución, está en
Devoluciones por autorizar con la misma fecha límite.

## Acciones seguras

- Contestar el reclamo dentro de su plazo.
- Si espera una devolución, pedir a una persona con permiso de autorizar que la firme o la rechace. Rechazada, queda
  una tarea en la bandeja de reclamos.
- **No** cerrar un reclamo sin respuesta para que deje de contar, ni cambiar su fecha.

## Recuperación

Cada reclamo contestado deja de contar.

## Validación

La consulta de diagnóstico llega a cero y la alarma se da por resuelta.

## Escalamiento

Si venció alguno o no hay quién atienda o autorice: `ADMIN_PLATAFORMA`, y avisar al Oficial de Cumplimiento.
