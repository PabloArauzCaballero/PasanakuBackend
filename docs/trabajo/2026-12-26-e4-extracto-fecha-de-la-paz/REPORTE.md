# Reporte — El extracto usa el día de La Paz

> **AVANCE: 2 / 2 — 100 %.**

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e4-app-marketplace-20261225-h25`, sobre `57fd5adc1`, sin CI
- Peldaño de evidencia alcanzado: `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El período parte del día de La Paz | `flutter test test/widget/pantalla_extracto_test.dart` | PASS |
| H1.S1.M2 | Un período imposible pide otras fechas y no ofrece reintentar | la misma | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
Ver [`evidencia/pruebas.txt`](./evidencia/pruebas.txt). Sin capturas nuevas: no hay artifact.

## No cubierto
- No se repitió con servicios reales después del arreglo; la falla sí se vio con ellos.

## Desvíos del plan
ninguno

## Riesgos residuales
- Bolivia no cambia la hora: se resta 4 a UTC, igual que en el resto de la app.

## Decisiones y ambigüedades
ninguna
