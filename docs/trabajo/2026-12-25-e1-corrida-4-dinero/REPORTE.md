> **AVANCE: 6 / 6 — 100 %.**

# Reporte — Cuarta corrida del tramo 2 de TEST: dinero

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-t4`
- Peldaño: `REGRESSION_VERIFIED` para el código (CI completo en verde sobre `e49283b0`, la punta que se fusionó a `dev`). Nada se ejercitó en TEST.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Todo el repo compila, con sus pruebas | `./gradlew compileJava compileTestJava` | PASS |
| H1.S1.M2 | Una base nueva y las de `dev` y `test` quedan iguales y sin perder filas; humo 173 de 173; semillas dos veces | [pruebas.txt](./evidencia/pruebas.txt) | PASS |
| H1.S1.M3 | Clientes y simulado al día; front y lint sin fallas, menos los dos paquetes de Flutter | [pruebas.txt](./evidencia/pruebas.txt) | PASS |
| H1.S1.M4 | Los servicios pasan sobre la unión | CI de #1162: «Formato, reglas propias y compilacion» y «Los cinco corredores» | PASS |
| H1.S1.M5 | La app compila, pasa sus pruebas y navega en iOS | CI de #1162: goldens, simulador, release iOS y Flutter | PASS |
| H1.S1.M6 | El CI entero, 23 en verde y 2 que solo corren en `main` | [ci.txt](./evidencia/ci.txt) | PASS |

## A medias
ninguna

## Pendiente
ninguno

## Evidencia
[evidencia/pruebas.txt](./evidencia/pruebas.txt). Sin cambio visual propio: las capturas de cada pantalla están en su PR.

## No cubierto
- TEST.
- Los dos controles «Punta a punta», que solo corren en `main`.

## Desvíos del plan
ninguno

## Riesgos residuales y deuda
- El aviso de retiro repetido no puede llegar a TEST antes que la app que lo entiende (E2): con una app vieja no se pueden pedir dos retiros iguales mientras el primero está en camino.

## Decisiones y ambigüedades
- «No se sabe a quién va» es 503 y no 422: no es un rechazo.
