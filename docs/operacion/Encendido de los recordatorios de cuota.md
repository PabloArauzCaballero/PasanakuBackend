# Encendido de los recordatorios de cuota (CU-81)

Interruptor: `NOTIFICACIONES_RECORDATORIOS_HABILITADO` (servicio `notificaciones`). Por defecto `false`. No hay escalera
sembrada: sin filas activas no sale ningún aviso.

## Cómo tiene que ser cada fila activa de `programacion_recordatorio`

| Columna | Valor que el trabajo cumple |
|---|---|
| `max_repeticiones` | `1` |
| `repetir_cada` | nulo |
| `condicion` | `SIEMPRE` |
| `hora_envio` | como máximo `19:15` (la última vuelta del día; cambia si cambia el cron) |
| `evento_id` | según el signo de `desfase_dias`: menor o igual a 0, `APORTE_POR_VENCER`; mayor que 0, `APORTE_VENCIDO` |

Una fila que no cumple algo de esto no se interpreta a medias: **su escalón no avisa**, los demás sí. Cada vuelta la
anota en el registro y suena ALR-87 sin esperar al día que le toca.

Un grupo con filas propias en un tramo (antes, el día, gracia, después) usa solo las suyas en ese tramo: si la suya está
mal, no se reemplaza por la general.

## Orden de encendido

1. Cargar la escalera con las filas como arriba.
2. Comprobar la cuenta de servicio:
   `despliegue/ensayos/aprovisionar_cuentas_servicio_test.sh notificaciones --comprobar`.
3. `NOTIFICACIONES_RECORDATORIOS_HABILITADO=true`.
4. En la primera vuelta, el registro dice `COMPLETO` con `filasRechazadas=0`.

## Volver atrás

Apagar el interruptor: no se pierde lo ya avisado y la alarma se calla sola.
