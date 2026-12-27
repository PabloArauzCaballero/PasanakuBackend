# ALR-67 · El control diario del ERP contra el libro no terminó bien

Regla: `despliegue/alertas/reglas.yml` (`ALR-67`, severidad ALTA). Responsable: rol `SYSTEMS_ADMIN`.
Escala a: `CONTABILIDAD`. Los dos reciben el aviso en la campana del backoffice. Umbral **provisorio**.

## Síntomas

- El control de las 04:40 de La Paz falló, dejó documentos sin informar al libro, o lleva más de 26 horas sin una corrida completa.
- Un documento ya informado que sigue sin asiento no es esta alarma: es ALR-59.

## Diagnóstico

1. ¿`erp` está sano? Si no, seguir ALR-38.
2. En Grafana, `aportaya_erp_libro_control_total` por `hallazgo`: `fallos` (no terminó), `no_informado` (un documento falló al informarse),
   `sin_informar` (los que quedaron al final). La etiqueta `hecho` dice el tipo de documento.
3. En la bitácora de `erp`, buscar «ERP contra el libro»: trae el tipo y el identificador del documento, sin importes ni nombres.

## Acciones seguras

- Levantar lo que esté caído. Con un reinicio de `erp`, el control queda programado para la próxima madrugada.
- No escribir asientos ni eventos a mano: el control vuelve a informar lo que falte, una sola vez por documento.

## Recuperación

- Automática con la próxima corrida buena. Lo que se contó deja de sonar a las 25 horas, aunque `erp` se reinicie en el medio.

## Validación

- `aportaya_erp_libro_control_ultimo_exito_epoch_segundos` tiene la fecha de hoy y los tres hallazgos no subieron en la última corrida.

## Escalamiento

- Dos madrugadas seguidas: dueño de `erp`, y `CONTABILIDAD` antes de cerrar el mes.
