# Reporte — Que quien atiende el caso se entere de una devolución rechazada

> **AVANCE: 16 / 16 — 100 %.** Sin Kafka real ni recorrido entre servicios levantados.

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e5-soporte-20261225-h18`
- Peldaño de evidencia alcanzado: `TESTED` en el servidor. Falta toda la pantalla: nadie ve todavía la tarea.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Rechazar una devolución pedida por un reclamo avisa una vez, con la forma del pacto; sin reclamo no avisa | `CU33RechazoTest` | PASS |
| H1.S1.M2 | Tabla `tarea_de_reclamo` con sus reglas y seguridad por fila | base nueva y evolucionada | sin diferencias |
| H1.S1.M3 | `cumplimiento` deja una sola tarea, con plazo hábil desde el rechazo | `CU52TareaDeReclamoTest`, `ConsumidorDeDevolucionesRechazadasKafkaTest` | PASS |
| H1.S1.M4 | Listar, tomar y resolver una tarea; dos a la vez, la toma una | integración y web de `cumplimiento` | PASS |
| H1.S1.M5 | Una tarea que vence sin dueño avisa una vez | ídem | PASS |
| H3.S1.M1 a M3 | La devolución que cita una respuesta se comprueba con `tarifas` y sirve para un solo reclamo | integración de los dos: `cumplimiento` 661, `tarifas` 445, 0 fallas | PASS |

## A medias
ninguna

## Pendiente
ninguna microtarea del plan

## Completado el 2026-12-27 (sobre la rama de cierre de roles)
| ID | Qué se logró | Prueba | Resultado |
|---|---|---|---|
| H1.S2.M1, M2 | Tareas arriba de la bandeja de reclamos: tomar y cerrar; el diálogo de rechazo dice que se avisa | unitarias de `operacion` 298, E2E `tareas-de-reclamo` y `por-autorizar` (backend simulado) | PASS |
| H2.S1.M1 a M5 | El reembolso de cuota guarda su caso; si se rechaza, el reclamo recibe la tarea o el ticket la nota | suites de `aportes`, `cumplimiento`, `conversaciones` | PASS |
| H3.S1.M4 | Lo por autorizar muestra el plazo del reclamo y ALR-77 avisa antes de que venza | suites de `tarifas`, unitaria, E2E | PASS |

## Cómo seguir
Del pedido de la revisión, fuera de este plan y sin hacer: que PARCIAL con monto exija devolución igual que FAVORABLE; que el cambio de
manos de una tarea vencida quede en la bitácora; salida para reclamos viejos sin moneda; aviso en la campana a quien pidió el reembolso.
La app todavía no manda `origen` al pedir un reembolso.

## Evidencia
```text
:servicios:tarifas:integrationTest :servicios:cumplimiento:integrationTest  BUILD SUCCESSFUL
check de los dos servicios, comun-pruebas:test y testBarrido               BUILD SUCCESSFUL
esquema desde test y desde dev, dos veces cada uno: 0 errores
regenerar.sh, segunda corrida: Todo al dia: no cambio ningun archivo generado.
```
- Artifact de capturas: no se versionan; quedaron en la máquina de la sesión y se miraron (móvil, tableta, escritorio, claro y oscuro).

## No cubierto
- El mensaje cruzando un Kafka real entre los dos servicios. Cada lado se probó contra el pacto.

## Desvíos del plan
ninguno

## Riesgos residuales
- Un ticket cerrado solo recibe la nota: no se reabre. Uno resuelto vuelve a quien lo atiende. A confirmar con Soporte.
- ALR-77 avisa a 24 h del límite: valor provisorio.
- La regla de una devolución por reclamo es un índice único: si hubiera repetidos viejos, la base lo rechaza al crearlo. Hay que mirarlo antes de desplegar.

## Decisiones y ambigüedades
- Dos días hábiles para tomarla es un valor de prueba, sin sustento legal. Lo confirma Legal.
