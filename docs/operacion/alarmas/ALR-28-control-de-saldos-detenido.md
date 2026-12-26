# ALR-28 · El control de los saldos contables dejó de correr

Regla: `despliegue/alertas/reglas.yml` (`ALR-28`, severidad ALTA). Responsable: rol `SYSTEMS_ADMIN`.
Escala a: `TESORERIA`. Los dos reciben el aviso en la campana del backoffice. Umbral **provisorio**.

## Síntomas

- Pasaron más de 26 horas desde el último control, o nunca corrió. Corre una vez por día, a las 04:10 de La Paz.
- El día que se instala esta versión suena hasta la primera madrugada: es esperable.

## Diagnóstico

1. ¿`nucleo-financiero` está sano? Si no, seguir ALR-38.
2. En sus registros de las 04:10, buscar el control de saldos contables: o falló, o no arrancó.

## Acciones seguras

- Levantar lo que esté caído. Mientras tanto, no cerrar el mes.

## Recuperación

- Automática en la próxima corrida.

## Validación

- `SELECT max(corrido_en) FROM nucleo_financiero.control_saldo_contable` da la fecha de hoy.

## Escalamiento

- Dos madrugadas seguidas sin correr: dueño de `nucleo-financiero`.
