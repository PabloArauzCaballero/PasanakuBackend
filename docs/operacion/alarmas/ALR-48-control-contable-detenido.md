# ALR-48 · El control diario del libro contable dejó de correr

Regla: `despliegue/alertas/reglas.yml` (`ALR-48`, severidad ALTA). Responsable: rol `SYSTEMS_ADMIN`.
Escala a: `CONTABILIDAD`. Los dos reciben el aviso en la campana del backoffice. Umbral **provisorio**.

## Síntomas

- Pasaron más de 26 horas desde el último control, o nunca corrió. Corre a las 04:20 y a las 04:50 de La Paz.
- El día que se instala esta versión suena hasta la primera madrugada: es esperable.

## Diagnóstico

1. ¿`nucleo-financiero` está sano? Si no, seguir ALR-07.
2. En sus registros de esas horas, buscar «control contable»: o falló, o no arrancó.

## Acciones seguras

- Levantar lo que esté caído. Mientras tanto, no cerrar casos ni el mes.

## Recuperación

- Automática en la próxima corrida.

## Validación

- `SELECT max(corrido_en) FROM nucleo_financiero.control_contable` da la fecha de hoy.

## Escalamiento

- Dos madrugadas seguidas sin correr: dueño de `nucleo-financiero`.
