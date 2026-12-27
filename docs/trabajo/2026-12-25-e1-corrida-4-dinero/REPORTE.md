> **AVANCE: 3 / 6 — 50 %.**

# Reporte — Cuarta corrida del tramo 2 de TEST: dinero

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-t4`
- Peldaño: `RUNS` en los servicios (cada parte se probó en su PR; la unión, todavía no); `TESTED` en base, clientes y front.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Todo el repo compila, con sus pruebas | `./gradlew compileJava compileTestJava` | PASS |
| H1.S1.M2 | Una base nueva y las de `dev` y `test` quedan iguales y sin perder filas; humo 173 de 173; semillas dos veces | [pruebas.txt](./evidencia/pruebas.txt) | PASS |
| H1.S1.M3 | Clientes y simulado al día; front y lint sin fallas, menos los dos paquetes de Flutter | [pruebas.txt](./evidencia/pruebas.txt) | PASS |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M4 | TODO | Las pruebas de los cinco servicios sobre la unión |
| H1.S1.M5 | TODO | `flutter analyze` y pruebas de la app, que corre E4 |
| H1.S1.M6 | TODO | El turno de CI |

## Evidencia
[evidencia/pruebas.txt](./evidencia/pruebas.txt). Sin cambio visual propio: las capturas de cada pantalla están en su PR.

## No cubierto
- TEST.

## Desvíos del plan
ninguno

## Riesgos residuales y deuda
- El aviso de retiro repetido no puede llegar a TEST antes que la app que lo entiende (E2): con una app vieja no se pueden pedir dos retiros iguales mientras el primero está en camino.

## Decisiones y ambigüedades
- «No se sabe a quién va» es 503 y no 422: no es un rechazo.
