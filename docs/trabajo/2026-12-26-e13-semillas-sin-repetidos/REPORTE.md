> **AVANCE: 6 / 6 — 100 %.**

# Reporte — 303, semillas de tarifas sin repetidos

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e13-semillas-sin-repetidos-20261226`
- Peldaño de evidencia: `REGRESSION_VERIFIED` en tarifas y cumplimiento; no se aplicó a ningún servidor. R7 lo revisó en 4d2f017f0: conforme.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Sembrar diez días después no agrega filas (60 y 60) | escenario A | PASS |
| H1.S1.M2 | Una base con repetidos queda con uno vigente por código; no se borra ninguna fila (63 y 63) | escenario B, aplicado dos veces | PASS |
| H1.S1.M3 | Con alícuotas distintas el esquema se detiene y nombra el código | escenario C | PASS |
| H1.S1.M4 | La base rechaza un segundo impuesto vigente | escenario D | PASS |
| H1.S1.M5 | `CU30SemillasSinRepetidosTest` siembra con los archivos reales en dos fechas; con la semilla anterior falla | `integrationTest --tests '*SemillasSinRepetidos*'` | PASS, 3 |
| H1.S1.M6 | Suites completas | tarifas 448 y cumplimiento 711 pruebas | PASS, 0 fallas |

## A medias
ninguna

## Pendiente
ninguno

## Evidencia
- `evidencia/siembra-en-dos-dias.txt`: los cuatro escenarios con su salida.
- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- El volumen real de TEST: no se aplicó a ningún servidor.

## Desvíos del plan
ninguno

## Riesgos residuales
- `RutasPorRolContratoTest` está en rojo en la base de la que parte esta rama, por un archivo de soporte que este cambio no toca.
- Si TEST tiene dos filas vigentes con alícuotas distintas, el esquema no se aplica hasta que alguien cierre una. Es a propósito.
- La corrección no recalcula lo ya cobrado mientras hubo repetidos.

## Decisiones y ambigüedades
- De las filas repetidas rige la más nueva; las anteriores terminan el día previo. Así cada día tiene una sola y nada se borra.
- Lo que haya que hacer con cálculos anteriores lo decide el responsable de tarifas.
