# Reporte — El aviso de un reverso dice quién lo pidió y quién lo autorizó

> **AVANCE: 2 / 2 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e11-libro-asientos-20261225-h18`, sobre e49283b03
- Peldaño de evidencia alcanzado: `TESTED`. Lo une E15 a la suya (condición 201).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El aviso lleva `solicitadaPor` y `autorizadaPor`, dos personas distintas, los mismos de la solicitud | `CU14PactoConAportesTest` | PASS, [pruebas.txt](./evidencia/pruebas.txt) |
| H1.S1.M2 | Aportes y garantía siguen leyendo el aviso, con y sin los campos | las de consumo de los dos | PASS, el mismo archivo |

## A medias
Ninguna.

## Pendiente
Ninguna.

## Evidencia
- [pruebas.txt](./evidencia/pruebas.txt): nucleo 135, aportes 27 y garantía 14 de integración, 0 fallos. Con PostgreSQL real.
- Capturas: ninguna, sin cambio visual.

## No cubierto
- Las suites completas de los tres servicios y el recorrido con todos levantados.
- El dato todavía no lo usa nadie: aportes lo guarda recién con la condición 201.

## Desvíos del plan
Ninguno.

## Riesgos residuales
- Un aviso emitido antes de desplegar no los lleva: por eso son opcionales y nadie puede exigirlos.

## Decisiones y ambigüedades
- El motivo escrito no viaja en el aviso: es texto libre y puede traer datos de una persona. El tipo del reverso ya viajaba.
