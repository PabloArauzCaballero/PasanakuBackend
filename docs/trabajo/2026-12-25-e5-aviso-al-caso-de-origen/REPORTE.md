# Reporte — Que quien atiende el caso se entere de una devolución rechazada

> **AVANCE: 8 / 16 — 50.0 %.** En pausa desde el 2026-12-26, a la espera de que se retome.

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
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S2, H2, H3.S1.M4 | TODO | nada externo |

## Cómo seguir
1. Unir la base para TEST vigente en esta rama y regenerar.
2. Pedido de la revisión: un resultado PARCIAL con monto tiene que exigir la devolución igual que FAVORABLE, en el servicio y en la base; y el cambio de manos de una tarea vencida tiene que quedar en la bitácora.
3. Salida escrita para los reclamos viejos sin moneda.
4. Pantalla (H1.S2): tareas en la bandeja de reclamos, con «urgente» en palabras; la tarea abierta en la pantalla de respuesta; sacar «hoy no se entera solo» del diálogo de rechazo.
5. H3.S1.M4: `tarifas` devuelve el reclamo en lo pendiente de autorizar y el backoffice muestra su fecha límite (`GET /reclamos/limites` ya existe).
6. H2 completo: que quien atiende el caso se entere si se rechaza el reembolso de una cuota, y un aviso en la campana a quien lo pidió.

## Evidencia
```text
:servicios:tarifas:integrationTest :servicios:cumplimiento:integrationTest  BUILD SUCCESSFUL
check de los dos servicios, comun-pruebas:test y testBarrido               BUILD SUCCESSFUL
esquema desde test y desde dev, dos veces cada uno: 0 errores
regenerar.sh, segunda corrida: Todo al dia: no cambio ningun archivo generado.
```
- Artifact de capturas: ninguno: sin cambio visual todavía.

## No cubierto
- El mensaje cruzando un Kafka real entre los dos servicios. Cada lado se probó contra el pacto.

## Desvíos del plan
ninguno

## Riesgos residuales
- Hasta tener la pantalla, la tarea existe y nadie la ve.
- La regla de una devolución por reclamo es un índice único: si hubiera repetidos viejos, la base lo rechaza al crearlo. Hay que mirarlo antes de desplegar.

## Decisiones y ambigüedades
- Dos días hábiles para tomarla es un valor de prueba, sin sustento legal. Lo confirma Legal.
