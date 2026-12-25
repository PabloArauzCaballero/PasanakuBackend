# ALR-15 · El control del sello dejó de correr

Regla: `despliegue/alertas/reglas.yml` (`ALR-15`, severidad ALTA). Responsable: rol `SYSTEMS_ADMIN`.
Escala a: `ADMIN_PLATAFORMA`. Los dos reciben el aviso en la campana del backoffice. Umbral **provisorio**.

## Síntomas

- Pasaron más de 26 horas sin una corrida buena del control, que corre una vez por día a las 04:25 de La Paz.

## Diagnóstico

1. ¿`transparencia` está sana? Si no, seguir ALR-07.
2. En Grafana, `aportaya_transparencia_control_del_sello_vueltas_total{resultado="error"}`: si sube, corre pero `nucleo-financiero` o `aportes` no le contestan.
3. Si no sube ninguno de los dos resultados, el trabajo no arranca: buscar su nombre en la bitácora.

## Acciones seguras

- Levantar lo que esté caído. Con un reinicio de `transparencia` el control queda programado para la próxima madrugada.

## Recuperación

- Automática en la próxima corrida buena.

## Validación

- La métrica del último éxito tiene la fecha de hoy.

## Escalamiento

- Dos madrugadas seguidas sin éxito: dueño de `transparencia`.
