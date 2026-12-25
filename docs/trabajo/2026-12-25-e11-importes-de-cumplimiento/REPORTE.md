> **AVANCE: 3 / 3 — 100 %.**

# Reporte — Importes legibles en Cumplimiento

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e11-libro-asientos-20261225-h22`, sobre dev 9c52b00de
- Peldaño: `REGRESSION_VERIFIED` en `rutas/cumplimiento`, con API simulada.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Lista y ficha de Descargos muestran «Bs 500,00» | `ng test`, Cumplimiento | PASS, 297 (`evidencia/pruebas.txt`) |
| H1.S1.M2 | Colas y Bloqueos descargan y buscan con el mismo formato que se ve | ídem | PASS |
| H1.S1.M3 | Capturas de Descargos | `playwright test e2e/descargos-p12.e2e.ts` | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
- `evidencia/pruebas.txt`. Capturas sin versionar; las publica CI cuando haya PR. Miré la lista en los tres anchos en claro y en el teléfono en oscuro, y la ficha en los tres anchos en claro.

## No cubierto
- El archivo descargado abierto en una planilla.
- La ficha y los anchos grandes de la lista en oscuro: se generaron, no los miré.

## Desvíos del plan
ninguno

## Riesgos residuales
- La descarga pasa de «500.00 BOB» a «Bs 500,00», como en Operación: una planilla ya no la toma como número.
- En esas bandejas se busca por el importe como se ve; «500.00» ya no encuentra «500,00».

## Decisiones y ambigüedades
- Dos pruebas afirmaban el formato viejo y ahora afirman el nuevo: cambió lo pedido, no se aflojaron.
