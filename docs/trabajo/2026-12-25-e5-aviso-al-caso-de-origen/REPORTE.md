# Reporte — Que quien atiende el caso se entere de una devolución rechazada

> **AVANCE: 3 / 16 — 18,8 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e5-soporte-20261225-h18`
- Peldaño de evidencia alcanzado: `TESTED` en H1.S1.M1 a M3. Trabajo abierto: nadie ve todavía la tarea.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Rechazar una devolución pedida por un reclamo avisa una vez, con la forma del pacto; sin reclamo no avisa | `CU33RechazoTest` | PASS |
| H1.S1.M2 | Tabla `tarea_de_reclamo` con sus reglas y seguridad por fila | base nueva y evolucionada | sin diferencias |
| H1.S1.M3 | `cumplimiento` deja una sola tarea, con plazo hábil desde el rechazo | `CU52TareaDeReclamoTest`, `ConsumidorDeDevolucionesRechazadasKafkaTest` | PASS |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M4 y M5, H1.S2, H2, H3 | TODO | nada externo; siguen en esta rama |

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
- Hasta M4 y la pantalla, la tarea existe y nadie la ve.

## Decisiones y ambigüedades
- Dos días hábiles para tomarla es un valor de prueba, sin sustento legal. Lo confirma Legal.
