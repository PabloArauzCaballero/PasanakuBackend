# ALR-87 · Los recordatorios de cuota no salen bien

Regla: `despliegue/alertas/reglas.yml` (`ALR-87`, severidad ALTA). Responsable: rol `SYSTEMS_ADMIN`.
Escala a: `ADMIN_PLATAFORMA`. Los dos reciben el aviso en la campana del backoffice. Umbral **provisorio**.

## Síntomas

- Pasaron más de 26 horas sin una vuelta limpia de recordatorios, con `NOTIFICACIONES_RECORDATORIOS_HABILITADO` en true.
- O una fila activa de la escalera no se puede cumplir: suena en la primera vuelta que la ve.

## Diagnóstico

1. ¿`notificaciones`, `aportes` y `grupos` están sanos? Si no, seguir ALR-38.
2. En los registros de `notificaciones`, buscar «recordatorios»: el resumen dice el estado y cuántas fallaron.
3. `CORTADO`: aportes no contesta o la cuenta de servicio está mal (`NOTIFICACIONES_SERVICIO_*`).
4. `conGruposCaido`: grupos no contesta o la cuenta no tiene el rol `SERVICIO_NOTIFICACIONES`.
5. `fallos`: el registro nombra la cuota («cuota … ilegible» u «obligacion …»).
6. `filasRechazadas`: el registro nombra la fila de `programacion_recordatorio` y qué pide que no se cumple. Solo se
   pierde el escalón de esa fila. Cómo tiene que ser: [Encendido de los recordatorios](../Encendido%20de%20los%20recordatorios%20de%20cuota.md).
7. `sinTitular` igual o mayor que la mitad de `revisadas`: revisar qué está devolviendo `grupos`.
8. `SIN_ESCALERA`: se encendió sin cargar los días.

## Acciones seguras

- Comprobar la cuenta con `despliegue/ensayos/aprovisionar_cuentas_servicio_test.sh notificaciones --comprobar`.
- Apagar los recordatorios si la escalera está mal: no se pierde lo ya avisado y la alarma se calla sola.

## Recuperación

- Automática en la próxima vuelta limpia (cada hora de 8 a 19). Un escalón cuyo día pasó no se vuelve a mandar.

## Validación

- La métrica `aportaya_notificaciones_recordatorios_ultimo_exito_epoch_segundos` tiene la fecha de hoy.

## Escalamiento

- Dos días seguidos sin una vuelta limpia: dueño de `notificaciones`.
