# ALR-32 · El control del ERP contra el libro no terminó

Regla: `despliegue/alertas/reglas.yml` (`ALR-32`, severidad ALTA). Responsable: rol `SYSTEMS_ADMIN`.
Escala a: `CONTABILIDAD`. Los dos reciben el aviso en la campana del backoffice. Umbral **provisorio**.

## Síntomas

- El control de las 04:40 de La Paz falló, o lleva más de 26 horas sin una corrida buena.

## Diagnóstico

1. ¿`erp` está arriba? Si no, seguir ALR-07.
2. En sus registros, buscar «ERP contra el libro: el control no terminó»: dice la clase del error.
3. Lo más común es que `nucleo-financiero` no conteste.

## Acciones seguras

- Arreglar la causa. El control corre solo a la madrugada siguiente.

## Recuperación

- No se perdió nada: la corrida siguiente revisa todo lo que quedó pendiente.

## Validación

- La métrica `aportaya_erp_libro_control_ultimo_exito_epoch_segundos` avanza.

## Escalamiento

- A las 24 horas, a `CONTABILIDAD`: no cerrar el mes sin una corrida buena.
