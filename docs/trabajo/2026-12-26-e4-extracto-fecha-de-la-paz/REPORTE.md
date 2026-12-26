# Reporte — El extracto usa el día de La Paz

> **AVANCE: 3 / 3 — 100 %.**

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e4-app-marketplace-20261225-h28`, sobre `6381968a3` (reemplaza a `89e12bcba`), sin CI
- Peldaño de evidencia alcanzado: `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El período parte del día de La Paz | `flutter test test/widget/pantalla_extracto_test.dart` | PASS |
| H1.S1.M2 | Un período imposible pide otras fechas y no ofrece reintentar | la misma | PASS |
| H1.S1.M3 | El calendario abre en el mes de hoy en La Paz, aunque en el teléfono ya sea otro día | la misma, con tres husos | PASS; sin `currentDate` falla |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
Ver [`evidencia/pruebas.txt`](./evidencia/pruebas.txt). Suite de la app sobre esta rama: ver el final del archivo. Sin capturas nuevas: no hay artifact.

## No cubierto
- No se repitió con servicios reales después del arreglo; la falla sí se vio con ellos.

## Desvíos del plan
ninguno

## Riesgos residuales
- Bolivia no cambia la hora: se resta 4 a UTC, igual que en el resto de la app.

## Decisiones y ambigüedades
ninguna
