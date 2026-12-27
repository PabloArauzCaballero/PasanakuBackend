# ALR-24 · Cambió la cuenta de cobro de un negocio y nadie se enteró

Regla: `despliegue/alertas/reglas.yml` (`ALR-24`, severidad CRITICA). Responsable: rol `TESORERIA`.
Escala a: `SYSTEMS_ADMIN`. Los dos reciben el aviso en la campana del backoffice. La métrica llega con la publicación de E3 que la agrega; antes, la alarma no tiene qué medir.

## Síntomas

- `publicidad` cargó o cambió la cuenta donde cobra un negocio y nadie del negocio podía recibir el aviso.

## Diagnóstico

1. En los registros de `publicidad`, buscar «nadie del negocio puede recibir el aviso»: trae el identificador del negocio y si fue `ALTA` o `CAMBIO`.
2. `ALTA`, y el negocio todavía no tiene personas activas: es esperable. Comprobar que la invitación salió.
3. `CAMBIO`: tratarlo como posible fraude.

## Acciones seguras

- Confirmar el cambio con el negocio por un contacto que ya se conocía, **nunca** por uno que venga en el pedido de cambio.
- Si el negocio no lo reconoce, pedirle a Cumplimiento que lo frene antes de que termine la espera de la cuenta nueva.

## Recuperación

- Que el negocio tenga al menos una persona activa que reciba los avisos.

## Validación

- El negocio confirmó la cuenta. La alarma se apaga 24 horas después del último caso.

## Escalamiento

- En el momento a Cumplimiento si el negocio dice que no fue: cambiar la cuenta y cobrar enseguida es el fraude más común.
