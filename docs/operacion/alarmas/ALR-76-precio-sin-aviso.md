# ALR-76 · Un precio nuevo publicado sin que conste el aviso

Regla: `despliegue/alertas/reglas.yml` (`ALR-76`, severidad NORMAL). Responsable: rol `SYSTEMS_ADMIN`.
Umbral de una hora **provisorio**.

## Síntomas

- Hay un precio en preaviso publicado hace más de una hora y sin fecha de aviso. Su plazo no corre.

## Diagnóstico

1. ¿`tarifas` y el servicio de avisos están sanos? Si no, seguir ALR-07.
2. ¿El aviso quedó en la cola muerta? Ver ALR de mensajes en cola muerta.

## Acciones seguras

- Levantar lo que esté caído y reprocesar el mensaje. No escribir la fecha del aviso a mano.

## Recuperación

- Automática cuando el aviso queda registrado.

## Validación

- `SELECT cuantos FROM aportes.fn_ops_tarifarios_sin_aviso()` da cero.

## Escalamiento

- Si sigue al día siguiente: responsable de finanzas, porque la vigencia del precio se corre.
