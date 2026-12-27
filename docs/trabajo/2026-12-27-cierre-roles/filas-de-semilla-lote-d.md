# Filas de semilla pedidas por el lote D (reclamo de entrega, CU-162)

Para quien escribe `10-roles-y-permisos.json`. El lote D no la toca.

## Permiso nuevo

| codigo | descripcion | recurso | accion | requiere_mfa | nivel_riesgo | exige_motivo |
|---|---|---|---|---|---|---|
| `RECLAMO_DE_ENTREGA_CONFIRMAR` | Confirmar la resolución de un reclamo de entrega | `reclamo_entrega` | `CONFIRMAR` | true | ALTO | false |

## Asignaciones

| Rol | Permiso |
|---|---|
| `SUPPORT_MANAGER` | `RECLAMO_DE_ENTREGA_CONFIRMAR` |
| `RESPONSABLE_RIESGOS` | `RECLAMO_DE_ENTREGA_CONFIRMAR` |
| `RISK_MANAGER` | `RECLAMO_DE_ENTREGA_CONFIRMAR` |

`SUPPORT_MANAGER` **no** recibe `REVERSO_AUTORIZAR`. El permiso nuevo abre confirmar o rechazar la propuesta y leer la
ficha de un ticket con reclamo; nada más. Hasta que la fila esté, `verificar_pruebas_web` falla y nadie puede confirmar.

Quien tiene `REVERSO_AUTORIZAR` no puede ejecutar entregas (incompatibilidad sembrada): revisar si este permiso lleva la
misma fila frente a `ENTREGA_EJECUTAR`.
