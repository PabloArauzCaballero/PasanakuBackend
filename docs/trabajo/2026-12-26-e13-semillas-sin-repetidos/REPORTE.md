> **AVANCE: 4 / 6 — 66,7 %.**

# Reporte — 303, semillas de tarifas sin repetidos

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e13-semillas-sin-repetidos-20261226`
- Peldaño de evidencia: `VERIFIED` contra PostgreSQL 16 para el esquema y las semillas; las suites no se corrieron.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Sembrar diez días después no agrega filas (60 y 60) | escenario A | PASS |
| H1.S1.M2 | Una base con repetidos queda con uno vigente por código; no se borra ninguna fila (63 y 63) | escenario B, aplicado dos veces | PASS |
| H1.S1.M3 | Con alícuotas distintas el esquema se detiene y nombra el código | escenario C | PASS |
| H1.S1.M4 | La base rechaza un segundo impuesto vigente | escenario D | PASS |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M5 | TODO | Escribir la prueba |
| H1.S1.M6 | TODO | Correr las suites |

## Evidencia
- `evidencia/siembra-en-dos-dias.txt`: los cuatro escenarios con su salida.
- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- El volumen real de TEST: no se aplicó a ningún servidor.

## Desvíos del plan
ninguno

## Riesgos residuales
- Si TEST tiene dos filas vigentes con alícuotas distintas, el esquema no se aplica hasta que alguien cierre una. Es a propósito.
- La corrección no recalcula lo ya cobrado mientras hubo repetidos.

## Decisiones y ambigüedades
- De las filas repetidas rige la más nueva; las anteriores terminan el día previo. Así cada día tiene una sola y nada se borra.
- Lo que haya que hacer con cálculos anteriores lo decide el responsable de tarifas.
