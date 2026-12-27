# Filas de semilla pedidas por el lote D (reclamo de entrega, CU-162)

Para quien escribe `10-roles-y-permisos.json`. El lote D no la toca.

Confirmar la resolución de un reclamo de entrega exige `REVERSO_AUTORIZAR`, que hoy tienen `RESPONSABLE_RIESGOS` y
`RISK_MANAGER`. La decisión del dueño es que confirme la jefatura de soporte o un cargo que ya autorice devoluciones.

| Rol | Permiso | Para qué |
|---|---|---|
| `SUPPORT_MANAGER` | `REVERSO_AUTORIZAR` | que la jefatura de soporte confirme desde la ficha del ticket |

**A decidir antes de cargarla:** ese permiso habilita también las demás autorizaciones de reverso, y la descripción de
`SUPPORT_MANAGER` dice que no mueve dinero. Si no se quiere eso, la alternativa es un permiso propio
(`RECLAMO_ENTREGA_AUTORIZAR` para `SUPPORT_MANAGER`, `RESPONSABLE_RIESGOS` y `RISK_MANAGER`) y cambiar la anotación de
`confirmarResolucionDeEntrega` y la comprobación de la ficha.

Sin esta fila, quienes hoy pueden confirmar no tienen `TICKET_ATENDER` y por lo tanto no abren la ficha: confirman solo por
la API.
